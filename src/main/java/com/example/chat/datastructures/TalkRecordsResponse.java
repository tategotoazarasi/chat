package com.example.chat.datastructures;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * {@code GET /talk/records/{record_id}/{receiver_id}/{talk_type}/{limit}} 响应。
 *
 * <p>包含状态码、说明信息以及一页按时间和主键倒序排列的聊天记录。</p>
 */
public class TalkRecordsResponse {
	/**
	 * 响应状态码。
	 */
	private Integer code;
	/**
	 * 响应说明。
	 */
	private String  message;
	/**
	 * 分页数据。
	 */
	private Data    data;

	/**
	 * 创建历史消息响应。
	 *
	 * @param code    响应状态码
	 * @param message 响应说明
	 * @param data    分页数据
	 */
	public TalkRecordsResponse(Integer code, String message, Data data) {
		this.code    = code;
		this.message = message;
		this.data    = data;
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
	 * 获取响应说明。
	 *
	 * @return 响应说明
	 */
	public String getMessage() {
		return message;
	}

	/**
	 * 设置响应说明。
	 *
	 * @param message 响应说明
	 */
	public void setMessage(String message) {
		this.message = message;
	}

	/**
	 * 获取分页数据。
	 *
	 * @return 分页数据
	 */
	public Data getData() {
		return data;
	}

	/**
	 * 设置分页数据。
	 *
	 * @param data 分页数据
	 */
	public void setData(Data data) {
		this.data = data;
	}

	/**
	 * 历史消息分页数据。
	 */
	public static class Data {
		/**
		 * 本次请求的数量上限。
		 */
		private Long                 limit;
		/**
		 * 本页最后一条记录 ID，空页时为 0。
		 */
		@SerializedName("record_id")
		private Integer              recordId;
		/**
		 * 按时间和主键倒序排列的消息列表。
		 */
		private List<ChatRecordData> rows;

		/**
		 * 创建分页数据。
		 *
		 * @param limit    本次请求的数量上限
		 * @param recordId 本页最后一条记录 ID
		 * @param rows     消息列表
		 */
		public Data(Long limit, Integer recordId, List<ChatRecordData> rows) {
			this.limit    = limit;
			this.recordId = recordId;
			this.rows     = rows;
		}

		/**
		 * 获取数量上限。
		 *
		 * @return 数量上限
		 */
		public Long getLimit() {
			return limit;
		}

		/**
		 * 设置数量上限。
		 *
		 * @param limit 数量上限
		 */
		public void setLimit(Long limit) {
			this.limit = limit;
		}

		/**
		 * 获取本页最后一条记录 ID。
		 *
		 * @return 最后一条记录 ID
		 */
		public Integer getRecordId() {
			return recordId;
		}

		/**
		 * 设置本页最后一条记录 ID。
		 *
		 * @param recordId 最后一条记录 ID
		 */
		public void setRecordId(Integer recordId) {
			this.recordId = recordId;
		}

		/**
		 * 获取消息列表。
		 *
		 * @return 消息列表
		 */
		public List<ChatRecordData> getRows() {
			return rows;
		}

		/**
		 * 设置消息列表。
		 *
		 * @param rows 消息列表
		 */
		public void setRows(List<ChatRecordData> rows) {
			this.rows = rows;
		}
	}
}
