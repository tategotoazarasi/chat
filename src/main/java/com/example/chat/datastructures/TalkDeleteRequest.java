package com.example.chat.datastructures;

import com.google.gson.annotations.SerializedName;

/**
 * 删除会话请求。
 *
 * <p>{@code list_id} 由服务端在会话列表中返回，控制器结合当前登录身份拆分并校验归属。</p>
 */
public class TalkDeleteRequest {
	/**
	 * 买卖双方 ID 拼接而成的会话列表 ID。
	 */
	@SerializedName("list_id")
	private String listId;

	/**
	 * 创建删除会话请求。
	 *
	 * @param listId 会话列表 ID
	 */
	public TalkDeleteRequest(String listId) {
		this.listId = listId;
	}

	/**
	 * 获取会话列表 ID。
	 *
	 * @return 会话列表 ID
	 */
	public String getListId() {
		return listId;
	}

	/**
	 * 设置会话列表 ID。
	 *
	 * @param listId 会话列表 ID
	 */
	public void setListId(String listId) {
		this.listId = listId;
	}
}
