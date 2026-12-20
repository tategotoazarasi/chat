package com.example.chat;

import com.example.chat.datastructures.CommonResponse;
import com.example.chat.datastructures.TalkDeleteRequest;
import com.example.chat.datastructures.TalkListData;
import com.example.chat.datastructures.TalkListResponse;
import com.example.chat.datastructures.TalkMessageTextRequest;
import com.example.chat.datastructures.TalkRecordsResponse;
import com.example.chat.exceptions.BadGatewayException;
import com.example.chat.exceptions.BadRequestException;
import com.example.chat.exceptions.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 聊天业务入口。
 *
 * <p>所有读写操作先完成身份认证，再根据登录角色确定会话中的买卖双方。
 * 数据库写入由 {@link MessageStore} 在同一事务中完成；
 * 图片上传和 WebSocket 推送均在数据库事务之外执行，避免慢网络长时间占用数据库连接。</p>
 */
@Service
public class ChatService {
	/**
	 * 聊天记录与会话列表的数据访问接口。
	 */
	private final ChatRecordRepository records;
	/**
	 * 负责消息和会话列表原子写入的存储组件。
	 */
	private final MessageStore         store;
	/**
	 * 图片上传服务客户端。
	 */
	private final ImageUploader        uploader;
	/**
	 * 用户认证器。
	 */
	private final UserAuthenticator    authenticator;

	/**
	 * 创建聊天业务服务。
	 *
	 * @param records       数据访问接口
	 * @param store         消息事务存储组件
	 * @param uploader      图片上传客户端
	 * @param authenticator 用户认证器
	 */
	public ChatService(ChatRecordRepository records, MessageStore store, ImageUploader uploader,
	                   UserAuthenticator authenticator) {
		this.authenticator = authenticator;
		this.records       = records;
		this.store         = store;
		this.uploader      = uploader;
	}

	/**
	 * 校验文本消息并保存、推送。
	 *
	 * @param token   请求头中的访问令牌
	 * @param request 包含接收者、会话类型及消息内容的请求
	 * @return 消息持久化成功的通用响应
	 * @throws ForbiddenException  用户未通过认证
	 * @throws BadRequestException 请求体、接收者、会话类型或消息内容不合法
	 */
	public CommonResponse postTalkMessageText(String token, TalkMessageTextRequest request)
	throws ForbiddenException, BadRequestException {
		UserInfo sender = authenticator.authenticate(token);
		if (request == null) {
			throw new BadRequestException();
		}
		Conversation pair = Conversation.of(sender, request.getReceiverId());
		Conversation.checkType(request.getTalkType());
		Conversation.checkText(request.getText());
		return publish(sender, pair, request.getText(), ChatRecord.TYP_TEXT);
	}

	/**
	 * 上传非空图片并保存、推送图片消息。
	 *
	 * <p>上传失败或图片读取失败时不会创建消息或会话；只有上传返回有效地址后才进入数据库写入。</p>
	 *
	 * @param token      用于认证及向受信任上传服务证明身份的令牌
	 * @param talkType   会话类型，当前支持 1
	 * @param receiverId 对方 ID
	 * @param image      上传的图片
	 * @return 消息持久化结果
	 * @throws ForbiddenException  认证失败
	 * @throws BadGatewayException 上传服务不可用、返回无效地址或配置无效
	 * @throws BadRequestException 参数错误或文件不可读
	 */
	public CommonResponse postTalkMessageImage(String token, Integer talkType, String receiverId, MultipartFile image)
	throws ForbiddenException, BadGatewayException, BadRequestException {
		UserInfo     sender = authenticator.authenticate(token);
		Conversation pair   = Conversation.of(sender, receiverId);
		Conversation.checkType(talkType);
		if (image == null || image.isEmpty()) {
			throw new BadRequestException();
		}
		byte[] data;
		try {
			data = image.getBytes();
		} catch (IOException e) {
			throw new BadRequestException();
		}
		String url = uploader.upload(token, data);
		if (url == null || url.trim().isEmpty()) {
			throw new BadGatewayException();
		}
		return publish(sender, pair, url, ChatRecord.TYP_IMG);
	}

	/**
	 * 持久化消息并通知双方。
	 *
	 * <p>只有接收端 WebSocket 写入成功才更新 {@code sent}，发送者的回显不计入投递状态。
	 * 首次创建或删除后重建会话时，列表更新事件先于消息事件发出，
	 * 保证客户端先收到会话摘要再收到具体消息。</p>
	 *
	 * @param sender  已认证的消息发送者
	 * @param pair    按买家、商家顺序排列的会话
	 * @param content 文本正文或图片地址
	 * @param type    消息类型
	 * @return 消息持久化成功的通用响应
	 */
	private CommonResponse publish(UserInfo sender, Conversation pair, String content, int type) {
		UserInfo     receiver = receiverOf(sender, pair);
		ChatRecord   message  = new ChatRecord(pair.buyer, pair.shop, System.currentTimeMillis(), content,
		                                       type, false, !sender.isShop());
		if (store.append(message)) {
			WebSocketUtil.sendEventTalkList(sender, message);
			WebSocketUtil.sendEventTalkList(receiver, message);
		}
		WebSocketUtil.sendChatRecord(sender, message);
		if (WebSocketUtil.sendChatRecord(receiver, message)) {
			records.updateChatRecord(message.getId());
		}
		return CommonResponse.OK;
	}

	/**
	 * 根据当前用户与会话双方构造接收者身份。
	 *
	 * @param sender 当前发送者
	 * @param pair   会话双方
	 * @return 与会话另一侧对应的接收者
	 */
	private UserInfo receiverOf(UserInfo sender, Conversation pair) {
		return new UserInfo(!sender.isShop(), sender.isShop() ? pair.buyer : pair.shop);
	}

	/**
	 * 按最后一条消息的时间和 ID 倒序返回当前用户的会话列表。
	 *
	 * @param limit 返回的会话数量上限，范围 1 至 100
	 * @param token 当前用户令牌
	 * @return 会话列表响应
	 * @throws ForbiddenException  认证失败
	 * @throws BadRequestException 分页数量为空或超出范围
	 */
	public TalkListResponse getTalkList(Integer limit, String token) throws ForbiddenException, BadRequestException {
		UserInfo user = authenticator.authenticate(token);
		if (limit == null) {
			throw new BadRequestException();
		}
		Conversation.checkLimit(limit);
		List<TalkListData> list = records.getTalkRank(user.getUid(), user.isShop(), limit).stream()
		                                 .map(record -> record.toTalkListResponseData(user.isShop()))
		                                 .collect(Collectors.toList());
		return new TalkListResponse(CommonResponse.OK.getCode(), list);
	}

	/**
	 * 分页读取当前会话的历史消息。
	 *
	 * <p>游标为 0 时返回最新一页；非零游标必须属于当前会话，且结果包含该游标记录本身。
	 * 不存在或不属于本会话的游标返回空列表，避免通过游标探测其他会话的数据。</p>
	 *
	 * @param recordId 消息游标，0 表示最新一页
	 * @param peer     对方 ID
	 * @param talkType 会话类型
	 * @param limit    返回记录数上限
	 * @param token    当前用户令牌
	 * @return 消息列表和本页最后一条消息的 ID，空页游标为 0
	 * @throws ForbiddenException  认证失败
	 * @throws BadRequestException 游标、对方 ID、类型或分页大小无效
	 */
	public TalkRecordsResponse getTalkRecords(Integer recordId, String peer, Integer talkType, Long limit, String token)
	throws ForbiddenException, BadRequestException {
		UserInfo     user = authenticator.authenticate(token);
		Conversation pair = Conversation.of(user, peer);
		Conversation.checkType(talkType);
		if (limit == null) {
			throw new BadRequestException();
		}
		Conversation.checkLimit(limit);
		if (recordId == null || recordId < 0) {
			throw new BadRequestException();
		}
		List<ChatRecord> page = recordId == 0
		                        ? records.getLatestTalkRecords(pair.buyer, pair.shop, limit)
		                        : records.getTalkRecordsById(recordId, pair.buyer, pair.shop, limit);
		int cursor = page.isEmpty() ? 0 : page.get(page.size() - 1).getId();
		return new TalkRecordsResponse(CommonResponse.OK.getCode(), CommonResponse.OK.getMessage(),
		                               new TalkRecordsResponse.Data(limit, cursor,
		                                                            page.stream()
		                                                                .map(ChatRecord::toChatRecordData)
		                                                                .collect(Collectors.toList())));
	}

	/**
	 * 从双方列表中移除指定会话，保留聊天记录以便下次打开。
	 *
	 * @param token   当前用户令牌
	 * @param request 包含由服务端列表 ID 的删除请求
	 * @return 操作成功的通用响应
	 * @throws ForbiddenException  认证失败或列表 ID 不属于当前用户
	 * @throws BadRequestException 请求体或列表 ID 无效
	 */
	public CommonResponse talkDelete(String token, TalkDeleteRequest request)
	throws ForbiddenException, BadRequestException {
		UserInfo user = authenticator.authenticate(token);
		if (request == null) {
			throw new BadRequestException();
		}
		Conversation pair = Conversation.fromList(user, request.getListId());
		records.talkDelete(pair.buyer, pair.shop);
		return CommonResponse.OK;
	}
}
