package com.example.chat;

import com.example.chat.datastructures.CommonResponse;
import com.example.chat.datastructures.TalkDeleteRequest;
import com.example.chat.datastructures.TalkListResponse;
import com.example.chat.datastructures.TalkMessageTextRequest;
import com.example.chat.datastructures.TalkRecordsResponse;
import com.example.chat.exceptions.BadGatewayException;
import com.example.chat.exceptions.BadRequestException;
import com.example.chat.exceptions.ForbiddenException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import javax.servlet.http.HttpServletResponse;

/**
 * 聊天记录 HTTP 控制器。
 *
 * <p>对外提供文本消息、图片消息、会话列表、历史记录和删除会话接口。
 * 控制器只负责协议适配与统一错误映射，业务校验和身份确认由 {@link ChatService} 完成。</p>
 */
@RestController
public class ChatRecordController {
	/**
	 * 聊天业务服务。
	 */
	private final ChatService chatService;

	/**
	 * 创建聊天控制器。
	 *
	 * @param chatService 聊天业务服务
	 */
	public ChatRecordController(ChatService chatService) {
		this.chatService = chatService;
	}

	/**
	 * 发送文本消息。
	 *
	 * <p>对应 {@code POST /talk/message/text}。</p>
	 *
	 * @param accessToken 用户访问令牌
	 * @param request     文本消息请求
	 * @return 200 OK 通用响应
	 * @throws BadRequestException 请求体或参数不符合协议
	 * @throws ForbiddenException  认证失败
	 */
	@PostMapping(value = "/talk/message/text")
	public CommonResponse postTalkMessageText(@RequestHeader("accessToken") String accessToken,
	                                          @RequestBody TalkMessageTextRequest request)
	throws ForbiddenException, BadRequestException {
		return chatService.postTalkMessageText(accessToken, request);
	}

	/**
	 * 发送图片消息。
	 *
	 * <p>对应 {@code POST /talk/message/image}，使用 {@code multipart/form-data} 提交。</p>
	 *
	 * @param accessToken 用户访问令牌
	 * @param talkType    会话类型，固定为 1
	 * @param receiverId  接收者 ID
	 * @param image       图片文件
	 * @return 200 OK 通用响应
	 * @throws ForbiddenException  认证失败
	 * @throws BadGatewayException 上传服务不可用或返回无效结果
	 * @throws BadRequestException 参数错误或文件不可读
	 */
	@PostMapping(value = "/talk/message/image")
	public CommonResponse postTalkMessageImage(@RequestHeader("accessToken") String accessToken,
	                                           @RequestParam("talk_type") Integer talkType,
	                                           @RequestParam("receiver_id") String receiverId,
	                                           @RequestParam("image") MultipartFile image)
	throws ForbiddenException, BadGatewayException, BadRequestException {
		return chatService.postTalkMessageImage(accessToken, talkType, receiverId, image);
	}

	/**
	 * 获取聊天记录。
	 *
	 * <p>对应 {@code GET /talk/records/{record_id}/{receiver_id}/{talk_type}/{limit}}。</p>
	 *
	 * @param recordId    为 0 时取最新 limit 条记录，否则从该 ID 开始向前取 limit 条记录
	 * @param receiverId  对方 ID
	 * @param talkType    会话类型，固定为 1
	 * @param limit       每页记录数上限
	 * @param accessToken 发起查询者的用户令牌
	 * @return 历史消息响应
	 * @throws BadRequestException 路径参数不符合协议
	 * @throws ForbiddenException  认证失败
	 */
	@GetMapping(value = "/talk/records/{record_id}/{receiver_id}/{talk_type}/{limit}")
	public TalkRecordsResponse getTalkRecords(@PathVariable("record_id") Integer recordId,
	                                          @PathVariable("receiver_id") String receiverId,
	                                          @PathVariable("talk_type") Integer talkType,
	                                          @PathVariable("limit") Long limit,
	                                          @RequestHeader("accessToken") String accessToken)
	throws ForbiddenException, BadRequestException {
		return chatService.getTalkRecords(recordId, receiverId, talkType, limit, accessToken);
	}

	/**
	 * 获取会话列表。
	 *
	 * <p>对应 {@code GET /talk/list/{limit}}。</p>
	 *
	 * @param limit       返回的会话数量上限
	 * @param accessToken 发起查询者的用户令牌
	 * @return 会话列表响应
	 * @throws BadRequestException 分页参数不符合协议
	 * @throws ForbiddenException  认证失败
	 */
	@GetMapping(value = "/talk/list/{limit}")
	public TalkListResponse getTalkList(@PathVariable("limit") Integer limit,
	                                    @RequestHeader("accessToken") String accessToken)
	throws ForbiddenException, BadRequestException {
		return chatService.getTalkList(limit, accessToken);
	}

	/**
	 * 删除会话。
	 *
	 * <p>对应 {@code POST /talk/delete}。列表 ID 由服务端结合当前用户身份拆分，防止越权删除。</p>
	 *
	 * @param accessToken 当前用户令牌
	 * @param request     删除请求
	 * @return 200 OK 通用响应
	 * @throws ForbiddenException  认证失败或列表 ID 不属于当前用户
	 * @throws BadRequestException 请求体或列表 ID 无效
	 */
	@PostMapping(value = "/talk/delete")
	public CommonResponse talkDelete(@RequestHeader("accessToken") String accessToken,
	                                 @RequestBody TalkDeleteRequest request)
	throws ForbiddenException, BadRequestException {
		return chatService.talkDelete(accessToken, request);
	}

	/**
	 * 将第三方上传服务异常统一映射为 502，屏蔽内部错误细节。
	 *
	 * @param e        上传服务异常
	 * @param response HTTP 响应
	 * @return 不包含内部信息的 502 通用响应
	 */
	@ExceptionHandler(BadGatewayException.class)
	public CommonResponse handleBadGatewayException(BadGatewayException e, HttpServletResponse response) {
		response.setStatus(HttpStatus.BAD_GATEWAY.value());
		return CommonResponse.BAD_GATEWAY;
	}

	/**
	 * 统一处理业务参数错误和 Spring 请求解析错误。
	 *
	 * <p>覆盖请求体 JSON 无法解析、缺少请求头、缺少请求参数或文件分片、
	 * 路径参数类型转换失败、上传大小超限以及业务层参数校验失败。</p>
	 *
	 * @param e        请求解析或参数校验异常
	 * @param response HTTP 响应
	 * @return 不包含请求内容的 400 通用响应
	 */
	@ExceptionHandler({BadRequestException.class,
	                   HttpMessageNotReadableException.class,
	                   MissingRequestHeaderException.class,
	                   MissingServletRequestParameterException.class,
	                   MissingServletRequestPartException.class,
	                   MethodArgumentTypeMismatchException.class,
	                   MultipartException.class})
	public CommonResponse handleBadRequestException(Exception e, HttpServletResponse response) {
		response.setStatus(HttpStatus.BAD_REQUEST.value());
		return CommonResponse.BAD_REQUEST;
	}

	/**
	 * 统一映射认证失败与越权访问。
	 *
	 * <p>不区分无效令牌与会话归属错误，避免向调用方暴露身份细节。</p>
	 *
	 * @param e        认证或越权异常
	 * @param response HTTP 响应
	 * @return 403 通用响应
	 */
	@ExceptionHandler(ForbiddenException.class)
	public CommonResponse handleForbiddenException(ForbiddenException e, HttpServletResponse response) {
		response.setStatus(HttpStatus.FORBIDDEN.value());
		return CommonResponse.FORBIDDEN;
	}
}
