package com.example.chat;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 聊天消息与会话列表的原子存储组件。
 *
 * <p>独立声明为 Spring Bean，保证 {@code @Transactional} 通过代理生效：
 * 消息插入和会话创建在同一数据库事务中完成，任一写入失败时整体回滚。</p>
 */
@Service
public class MessageStore {
	/**
	 * 聊天记录与会话列表的数据访问接口。
	 */
	private final ChatRecordRepository records;

	/**
	 * 创建消息存储组件。
	 *
	 * @param records 数据访问接口
	 */
	public MessageStore(ChatRecordRepository records) {
		this.records = records;
	}

	/**
	 * 在同一事务中保存消息并尝试创建会话。
	 *
	 * @param message 未持久化的消息，保存后由 JPA 回填自增主键
	 * @return 当前事务创建了新会话时返回 true，用于决定是否发布列表事件
	 */
	@Transactional
	public boolean append(ChatRecord message) {
		records.save(message);
		return records.addTalkList(message.getBuyerId(), message.getShopId()) == 1;
	}
}
