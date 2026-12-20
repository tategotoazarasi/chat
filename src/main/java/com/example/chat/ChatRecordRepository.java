package com.example.chat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 聊天记录及会话列表的数据访问接口。
 *
 * <p>排序、分页和视图查询使用 MySQL 8 原生语法，所有外部输入均通过参数占位符绑定，
 * 不拼接 SQL 字符串。历史查询以 {@code (buyer_id, shop_id, timestamp, id)} 索引为读取基础。</p>
 */
public interface ChatRecordRepository extends JpaRepository<ChatRecord, Integer> {
	/**
	 * 从指定游标开始读取历史记录，结果包含游标记录本身。
	 *
	 * <p>使用时间和主键作为稳定排序条件。锚点记录必须与查询的买家、商家属于同一会话，
	 * 否则查询结果为空，避免跨会话读取数据。</p>
	 *
	 * @param recordId 起始消息 ID，包含该条记录
	 * @param buyerId  买家 ID
	 * @param shopId   商家 ID
	 * @param limit    本页记录数上限
	 * @return 从新到旧的消息，游标无效时为空列表
	 */
	@Query(value = "SELECT m.* FROM chat_record m JOIN chat_record anchor " +
	               "ON anchor.id = ?1 AND anchor.buyer_id = m.buyer_id AND anchor.shop_id = m.shop_id " +
	               "WHERE m.buyer_id = ?2 AND m.shop_id = ?3 AND (m.timestamp < anchor.timestamp " +
	               "OR (m.timestamp = anchor.timestamp AND m.id <= anchor.id)) " +
	               "ORDER BY m.timestamp DESC, m.id DESC LIMIT ?4", nativeQuery = true)
	List<ChatRecord> getTalkRecordsById(Integer recordId, String buyerId, String shopId, Long limit);

	/**
	 * 未指定游标时按会话索引读取最新消息。
	 *
	 * @param buyerId 买家 ID
	 * @param shopId  商家 ID
	 * @param limit   本页记录数上限
	 * @return 从新到旧的消息
	 */
	@Query(value = "SELECT * FROM chat_record WHERE buyer_id = ?1 AND shop_id = ?2 " +
	               "ORDER BY timestamp DESC, id DESC LIMIT ?3", nativeQuery = true)
	List<ChatRecord> getLatestTalkRecords(String buyerId, String shopId, Long limit);

	/**
	 * 接收者连接写入成功后更新持久化投递状态，重复调用保持结果不变。
	 *
	 * @param id 消息主键
	 */
	@Modifying
	@Transactional
	@Query("UPDATE ChatRecord SET sent = true WHERE id = ?1")
	void updateChatRecord(Integer id);

	/**
	 * 仅返回当前登录角色对应的活动会话，按最新消息时间和主键降序排列。
	 *
	 * @param uid   当前用户或商家 ID
	 * @param shop  是否为商家身份
	 * @param limit 返回的会话数量上限
	 * @return 每个活动会话的最新一条消息
	 */
	@Query(value = "SELECT * FROM talkrank WHERE (CASE WHEN ?2 THEN shop_id ELSE buyer_id END) = ?1 " +
	               "ORDER BY timestamp DESC, id DESC LIMIT ?3", nativeQuery = true)
	List<ChatRecord> getTalkRank(String uid, boolean shop, int limit);

	/**
	 * 在消息事务中插入会话记录。
	 *
	 * <p>{@code INSERT IGNORE} 仅利用复合主键避免并发重复插入：新建返回 1，已存在返回 0。
	 * 调用方据此决定是否向双方推送会话列表更新事件。</p>
	 *
	 * @param buyerId 买家 ID
	 * @param shopId  商家 ID
	 * @return 本次插入新建记录时返回 1，已存在时返回 0
	 */
	@Transactional
	@Modifying
	@Query(value = "INSERT IGNORE INTO talk (buyer_id, shop_id) VALUES (?1, ?2)", nativeQuery = true)
	int addTalkList(String buyerId, String shopId);

	/**
	 * 以完整复合主键删除会话，保留消息历史。
	 *
	 * @param buyerId 买家 ID
	 * @param shopId  商家 ID
	 */
	@Transactional
	@Modifying
	@Query(value = "DELETE FROM talk WHERE buyer_id = ?1 AND shop_id = ?2", nativeQuery = true)
	void talkDelete(String buyerId, String shopId);
}
