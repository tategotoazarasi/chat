package com.example.chat.datastructures;

import java.util.List;

/**
 * {@code GET /talk/list/{limit}} 响应。
 *
 * <p>包含状态码以及按最新消息时间倒序排列的会话摘要列表。</p>
 */
public class TalkListResponse {
	/**
	 * 响应状态码。
	 */
	private Integer            code;
	/**
	 * 会话摘要列表。
	 */
	private List<TalkListData> data;

	/**
	 * 创建会话列表响应。
	 *
	 * @param code 响应状态码
	 * @param data 会话摘要列表
	 */
	public TalkListResponse(Integer code, List<TalkListData> data) {
		this.code = code;
		this.data = data;
	}

	/**
	 * 获取响应状态码。
	 *
	 * @return 状态码
	 */
	public Integer getCode() {
		return code;
	}

	/**
	 * 设置响应状态码。
	 *
	 * @param code 状态码
	 */
	public void setCode(Integer code) {
		this.code = code;
	}

	/**
	 * 获取会话摘要列表。
	 *
	 * @return 会话摘要列表
	 */
	public List<TalkListData> getData() {
		return data;
	}

	/**
	 * 设置会话摘要列表。
	 *
	 * @param data 会话摘要列表
	 */
	public void setData(List<TalkListData> data) {
		this.data = data;
	}
}
