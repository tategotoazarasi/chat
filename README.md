# Chat 服务

本文档说明 Chat 服务的数据库初始化、配置、接口调用和测试方法，供部署人员、开发人员和接口调用方阅读。

- 适用版本：`0.0.1-SNAPSHOT`
- 更新日期：2026-12-20

## 目录

1. [概述](#概述)
2. [准备运行环境](#准备运行环境)
    - [初始化新数据库](#初始化新数据库)
    - [升级旧数据库](#升级旧数据库)
3. [配置和启动](#配置和启动)
    - [设置数据库连接](#设置数据库连接)
    - [配置访问令牌](#配置访问令牌)
    - [配置图片上传](#配置图片上传)
    - [启动和构建](#启动和构建)
4. [数据库结构](#数据库结构)
5. [HTTP 接口](#http-接口)
    - [发送文本消息](#发送文本消息)
    - [发送图片消息](#发送图片消息)
    - [获取会话列表](#获取会话列表)
    - [获取聊天记录](#获取聊天记录)
    - [删除会话](#删除会话)
6. [WebSocket 接口](#websocket-接口)
    - [连接和心跳](#连接和心跳)
    - [消息事件 event_talk](#消息事件-event_talk)
    - [会话列表事件 event_talk_list](#会话列表事件-event_talk_list)
7. [兼容性与行为约束](#兼容性与行为约束)
8. [测试与文档生成](#测试与文档生成)

## 概述

Chat 服务提供一对一会话的文本和图片消息读写能力。服务通过 HTTP（Hypertext Transfer Protocol，超文本传输协议）接口处理发送、查询和删除请求。服务通过 WebSocket（一种双向通信协议）向在线用户推送消息，并把消息和会话保存到 MySQL 8 数据库。

旧表结构的数据库必须先执行迁移，不能直接连接新代码。接口使用 `accessToken` 请求头认证。部署时必须使用 HTTPS（HTTP Secure，安全的 HTTP）和 WSS（WebSocket Secure，安全的 WebSocket）。

主要组件及其职责如下表所示。

| 组件 | 职责 |
|:---|:---|
| `ChatRecordController` | 接收 HTTP 请求，并把参数错误、认证失败和上传服务错误映射为统一响应。 |
| `ChatService` | 校验请求和身份，协调消息持久化、图片上传和消息推送。 |
| `MessageStore`、`ChatRecordRepository` | 在事务中写入消息和会话，读取会话列表和历史记录。 |
| `ImageUploader` | 调用受信任的 HTTPS 上传服务，并校验返回的图片地址。 |
| `WebSocketConfig`、`ChatServerWs`、`WebSocketUtil` | 校验 WebSocket 令牌，维护在线连接，并推送事件。 |
| MySQL 8 | 保存 `chat_record`、`talk` 和视图 `talkrank`。 |

`talk_type` 固定为 1。消息正文使用 UTF-8（8 位 Unicode 转换格式）编码。分页参数、身份格式和投递状态的具体规则见[兼容性与行为约束](#兼容性与行为约束)。只调用接口的读者可以直接阅读 [HTTP 接口](#http-接口)和 [WebSocket 接口](#websocket-接口)。

## 准备运行环境

运行服务前，需要准备以下环境：

- JDK 8（Java Development Kit，Java 开发工具包）。项目以 Java 8 为目标版本。
- 一个独立的 MySQL 8 数据库。
- 与数据库对应的三个数据源环境变量，详见[设置数据库连接](#设置数据库连接)。

### 初始化新数据库

首次部署时，在独立数据库中执行[数据库结构](#数据库结构)中的 SQL（Structured Query Language，结构化查询语言），创建 `chat_record`、`talk` 和视图 `talkrank`。

### 升级旧数据库

使用旧版 README 表结构的数据库不能直接连接新代码。升级前按以下步骤操作：

1. 停止向旧数据库写入，并完成备份。
2. 在数据库副本上使用 MySQL 客户端执行 [SQL 迁移脚本](sql/migrate-talk.sql)。遇到第一个错误时立即停止。
3. 检查迁移结果。脚本会把 `talk` 重命名为 `talk_legacy`，把 `chat_record.id` 改为自增，并为 `talk` 建立 `(buyer_id, shop_id)` 复合主键。
4. 如果旧会话匹配不到记录，或匹配到多组买卖双方，脚本会中止。此时核对并修正历史数据，删除残留的 `migrate_chat_talk` 存储过程，再重新执行脚本。

> **警告：** DDL（Data Definition Language，数据定义语言）无法整体回滚。不要把新代码直接连接到旧表结构的数据库。

## 配置和启动

服务从环境变量读取数据库连接、访问令牌和上传服务配置。不要把本地凭据提交到版本库。

### 设置数据库连接

启动服务前，必须设置以下环境变量：

| 环境变量 | 说明 |
|:---|:---|
| `SPRING_DATASOURCE_URL` | MySQL 8 数据库连接地址。 |
| `SPRING_DATASOURCE_USERNAME` | 数据库用户名。 |
| `SPRING_DATASOURCE_PASSWORD` | 数据库密码。 |

本地凭据应保存在环境变量或未纳入版本控制的本地文件中，不要提交到版本库。

### 配置访问令牌

HTTP 和 WebSocket 共用请求头 `accessToken`。服务端通过 `CHAT_ACCESS_TOKENS` 配置逗号分隔的令牌映射，格式如下：

```text
<随机令牌A>=c111,<随机令牌B>=s222
```

尖括号内容表示占位符。前缀 `c` 表示买家，前缀 `s` 表示商家。每个令牌使用独立的随机值，格式为 32 至 128 个字母、数字、下划线或连字符。客户端只发送等号左侧的令牌，不发送角色和用户 ID（Identifier，标识符）。

未配置 `CHAT_ACCESS_TOKENS` 时，服务拒绝全部请求。修改令牌配置后，需要重启服务。测试代码中的角色前缀登录方式只在测试类路径有效。

### 配置图片上传

`CHAT_UPLOAD_URL` 是可选配置。它仅接受受信任的 HTTPS 上传服务，地址不得包含内嵌用户名或密码。服务端会向该地址发送用户令牌和图片，上传服务必须返回如下 JSON（JavaScript Object Notation，JavaScript 对象表示法）响应：

```json
{"success":true,"url":"/images/example.png"}
```

响应体上限为 64 KiB（65,536 字节），返回的 URL（Uniform Resource Locator，统一资源定位符）上限为 2,048 个字符。单个图片文件上限为 1 MiB（1,048,576 字节）。未配置或校验失败时，图片接口返回 502。

### 启动和构建

在仓库根目录使用 Maven Wrapper 启动服务：

```bash
./mvnw spring-boot:run
```

使用以下命令构建可执行包：

```bash
./mvnw clean package
```

构建产物位于 `target/chat-0.0.1-SNAPSHOT.jar`。部署时使用 HTTPS 和 WSS。静态令牌适合小规模环境，不支持自动过期或即时撤销。需要这些能力时，替换 `UserAuthenticator` Bean。

## 数据库结构

新建数据库时执行以下 SQL：

```sql
CREATE TABLE `chat_record`
(
    `id`        int(11)                                NOT NULL AUTO_INCREMENT,
    `buyer_id`  varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
    `shop_id`   varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
    `content`   text COLLATE utf8mb4_unicode_ci        NOT NULL,
    `timestamp` bigint(20)                             NOT NULL,
    `type`      int(11)                                NOT NULL,
    `sent`      tinyint(1)                             NOT NULL,
    `direction` tinyint(1)                             NOT NULL,
    PRIMARY KEY (`id`),
    KEY idx_history (buyer_id, shop_id, timestamp, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE `talk`
(
    buyer_id varchar(20) NOT NULL,
    shop_id varchar(20) NOT NULL,
    PRIMARY KEY (buyer_id, shop_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE OR REPLACE VIEW talkrank AS
SELECT id, buyer_id, shop_id, timestamp, content, type, sent, direction
FROM (
    SELECT m.*, ROW_NUMBER() OVER (
        PARTITION BY m.buyer_id, m.shop_id ORDER BY m.timestamp DESC, m.id DESC
    ) AS rn
    FROM chat_record m
    JOIN talk t ON t.buyer_id = m.buyer_id AND t.shop_id = m.shop_id
) ranked
WHERE rn = 1;
```

`chat_record` 保存每条消息。`talk` 保存当前活动会话。`talkrank` 视图为每个会话返回最新一条消息，供会话列表查询使用。

## HTTP 接口

所有 HTTP 接口都要求请求头 `accessToken`。除图片上传接口使用 `multipart/form-data` 外，请求和响应都使用 JSON。响应状态码如下表所示，WebSocket 推送格式见 [WebSocket 接口](#websocket-接口)。

| 状态码 | 说明 |
|:---|:---|
| 200 | 请求成功。 |
| 400 | 请求头、参数或请求体无效，或者图片文件不符合要求。 |
| 403 | 令牌无效，或者当前用户无权操作目标会话。 |
| 502 | 图片上传服务不可用，或者返回结果无效。 |

错误响应同样使用 `code` 和 `message` 字段，并返回对应的 HTTP 状态码。

机器可读的 OpenAPI 3.0 描述见 [OpenAPI 规范](docs/openapi.yaml)。

### 发送文本消息

使用 `POST /talk/message/text` 发送文本消息。

**请求参数**

| 参数 | 位置 | 类型 | 说明 |
|:---|:---|:---|:---|
| `accessToken` | 请求头 | 字符串 | 发送者的用户令牌。 |
| `receiver_id` | JSON 请求体 | 字符串 | 接收者的 ID。 |
| `talk_type` | JSON 请求体 | 整数 | 会话类型，固定为 `1`。 |
| `text` | JSON 请求体 | 字符串 | 消息文本，不能为空或仅含空白。 |

**请求示例**

```json
{
  "receiver_id": "111",
  "talk_type": 1,
  "text": "Test"
}
```

**响应**

成功时返回 HTTP 状态码 200，响应体如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `code` | 整数 | 状态码。 |
| `message` | 字符串 | 状态说明。 |

```json
{
  "code": 200,
  "message": "OK"
}
```

消息保存成功后，服务端按[消息事件 event_talk](#消息事件-event_talk)向在线的发送者和接收者推送消息。如果是新会话，服务端会先推送[会话列表事件 event_talk_list](#会话列表事件-event_talk_list)。

### 发送图片消息

使用 `POST /talk/message/image` 发送图片消息。请求类型为 `multipart/form-data`。

**请求参数**

| 参数 | 位置 | 类型 | 说明 |
|:---|:---|:---|:---|
| `accessToken` | 请求头 | 字符串 | 发送者的用户令牌。 |
| `receiver_id` | 表单字段 | 字符串 | 接收者的 ID。 |
| `talk_type` | 表单字段 | 整数 | 会话类型，固定为 `1`。 |
| `image` | 文件字段 | 二进制 | 图片文件，大小不能超过 1 MiB，且不能为空。 |

**响应**

成功时返回 HTTP 状态码 200，响应体与[发送文本消息](#发送文本消息)相同。文件为空或读取失败时返回 400。上传服务未配置、调用失败或返回无效结果时返回 502。

消息保存成功后，服务端按[消息事件 event_talk](#消息事件-event_talk)向在线用户推送图片消息。上传服务的响应要求见[配置图片上传](#配置图片上传)。

### 获取会话列表

使用 `GET /talk/list/{limit}` 获取当前用户的会话列表。

**路径参数**

| 参数 | 位置 | 类型 | 说明 |
|:---|:---|:---|:---|
| `limit` | 路径 | 整数 | 返回的会话数量上限，范围为 1 至 100。 |

**响应**

成功时返回 HTTP 状态码 200，响应体如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `code` | 整数 | 状态码。 |
| `data` | 对象数组 | 会话摘要列表。 |

`data` 中每个对象的字段如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `avatar` | 字符串 | 对方头像。 |
| `id` | 字符串 | 会话 ID，可作为删除接口的 `list_id`。 |
| `msg_text` | 字符串 | 最新消息摘要；图片消息显示为 `[图片]`。 |
| `name` | 字符串 | 对方名称。 |
| `receiver_id` | 字符串 | 对方 ID。 |
| `updated_at` | 字符串 | 最后更新时间，格式为 `yyyy-MM-dd HH:mm:ss`，时区为东八区。 |
| `talk_type` | 整数 | 会话类型，固定为 `1`。 |

**响应示例**

```json
{
  "code": 200,
  "data": [
    {
      "avatar": "",
      "id": "12",
      "name": "",
      "msg_text": "示例消息",
      "receiver_id": "2",
      "updated_at": "2022-08-03 17:25:43",
      "talk_type": 1
    },
    {
      "avatar": "",
      "id": "13",
      "name": "",
      "msg_text": "示例消息",
      "receiver_id": "3",
      "updated_at": "2022-08-03 17:25:21",
      "talk_type": 1
    },
    {
      "avatar": "",
      "id": "14",
      "name": "",
      "msg_text": "示例消息",
      "receiver_id": "4",
      "updated_at": "2022-08-03 17:25:02",
      "talk_type": 1
    }
  ]
}
```

### 获取聊天记录

使用 `GET /talk/records/{record_id}/{receiver_id}/{talk_type}/{limit}` 获取当前会话的历史消息。

**路径参数**

| 参数 | 位置 | 类型 | 说明 |
|:---|:---|:---|:---|
| `record_id` | 路径 | 整数 | 为 `0` 时取最新一页；不为 `0` 时从该消息 ID 开始向前取一页，结果包含该消息。 |
| `receiver_id` | 路径 | 字符串 | 对方 ID。 |
| `talk_type` | 路径 | 整数 | 会话类型，固定为 `1`。 |
| `limit` | 路径 | 整数 | 每页记录数，范围为 1 至 100。 |

**响应**

成功时返回 HTTP 状态码 200，响应体如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `code` | 整数 | 状态码。 |
| `message` | 字符串 | 状态说明。 |
| `data` | 对象 | 分页数据。 |

`data` 对象的字段如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `limit` | 整数 | 本次请求的每页记录数上限。 |
| `record_id` | 整数 | 本页最后一条记录的 ID；空页时为 `0`。 |
| `rows` | 对象数组 | 消息记录，结构见[消息事件 event_talk](#消息事件-event_talk)中的 `data` 字段。 |

**响应示例**

```json
{
  "code": 200,
  "message": "OK",
  "data": {
    "limit": 50,
    "record_id": 217321,
    "rows": [
      {
        "avatar": "",
        "content": "600",
        "created_at": "2022-08-02 14:03:50",
        "id": 357331,
        "msg_type": 1,
        "nickname": "",
        "receiver_id": "600",
        "talk_type": 1,
        "user_id": "600"
      },
      {
        "avatar": "",
        "content": "600",
        "created_at": "2022-08-02 12:13:59",
        "id": 217321,
        "msg_type": 1,
        "nickname": "",
        "receiver_id": "600",
        "talk_type": 1,
        "user_id": "600"
      }
    ]
  }
}
```

### 删除会话

使用 `POST /talk/delete` 删除当前用户的会话。请求体使用会话列表返回的 `id`。

**请求参数**

| 参数 | 位置 | 类型 | 说明 |
|:---|:---|:---|:---|
| `accessToken` | 请求头 | 字符串 | 当前用户的令牌。 |
| `list_id` | JSON 请求体 | 字符串 | 会话列表返回的会话 ID。 |

**请求示例**

```json
{"list_id":"123"}
```

**响应**

成功时返回 HTTP 状态码 200 和通用响应 `{"code":200,"message":"OK"}`。

删除操作会从双方的会话列表中移除该会话，但保留历史消息。双方下一次发送消息时，会话会重新出现在列表中。

## WebSocket 接口

WebSocket 接口只用于接收消息事件和心跳响应。发送消息、查询历史记录和删除会话使用 HTTP 接口。

### 连接和心跳

使用以下地址建立 WebSocket 连接：

```text
wss://chat.example.invalid/chat
```

建立连接时，在 HTTP 握手请求头中附上一个非空的 `accessToken`。令牌缺失、无效或重复时，服务端关闭连接。

客户端可以发送心跳请求：

```json
{"event":"heartbeat"}
```

服务端返回：

```json
{"event":"heartbeat","content":"pong"}
```

其他格式的消息或未知事件会被忽略，连接保持打开。

### 消息事件 event_talk

服务端在消息保存成功后，向在线的发送者和接收者推送 `event_talk` 事件。事件格式如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `event` | 字符串 | 事件名称，固定为 `"event_talk"`。 |
| `content` | 对象 | 事件内容。 |

`content` 对象的字段如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `data` | 对象 | 消息数据。 |
| `receiver_id` | 字符串 | 接收者 ID。 |
| `sender_id` | 字符串 | 发送者 ID。 |
| `talk_type` | 整数 | 会话类型，固定为 `1`。 |

`data` 对象的字段如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `avatar` | 字符串 | 发送者头像。 |
| `content` | 字符串 | 文本消息正文，仅文本消息返回。 |
| `created_at` | 字符串 | 消息创建时间，格式为 `yyyy-MM-dd HH:mm:ss`，时区为东八区。 |
| `file` | 对象 | 图片文件信息，仅图片消息返回。 |
| `id` | 整数 | 消息 ID。 |
| `msg_type` | 整数 | 消息类型：`1` 为文本，`2` 为图片，`3` 为卡片。 |
| `nickname` | 字符串 | 发送者昵称。 |
| `receiver_id` | 字符串 | 接收者 ID。 |
| `talk_type` | 整数 | 会话类型，固定为 `1`。 |
| `user_id` | 字符串 | 发送者 ID。 |

图片消息的 `file` 对象包含 `url` 字段，值为图片地址。值为 `null` 的字段不会出现在 JSON 中。因此，文本消息只带 `content`，图片消息只带 `file`。

**文本消息示例**

```json
{
  "event": "event_talk",
  "content": {
    "data": {
      "avatar": "",
      "content": "消息文本",
      "created_at": "2022-08-04 13:41:49",
      "id": 421970,
      "msg_type": 1,
      "nickname": "",
      "receiver_id": "222",
      "talk_type": 1,
      "user_id": "111"
    },
    "receiver_id": "222",
    "sender_id": "111",
    "talk_type": 1
  }
}
```

**图片消息示例**

```json
{
  "event": "event_talk",
  "content": {
    "data": {
      "avatar": "",
      "file": {
        "url": "/images/example.png"
      },
      "created_at": "2022-08-04 13:41:50",
      "id": 421971,
      "msg_type": 2,
      "nickname": "",
      "receiver_id": "222",
      "talk_type": 1,
      "user_id": "111"
    },
    "receiver_id": "222",
    "sender_id": "111",
    "talk_type": 1
  }
}
```

### 会话列表事件 event_talk_list

当消息创建了新会话，或已删除的会话因新消息重新出现时，服务端先向双方推送 `event_talk_list`，再推送 `event_talk`。事件格式如下：

| 键 | 值类型 | 说明 |
|:---|:---|:---|
| `event` | 字符串 | 事件名称，固定为 `"event_talk_list"`。 |
| `content` | 对象 | 当前查看者视角下的会话摘要，字段与[获取会话列表](#获取会话列表)的 `data` 元素相同。 |

**事件示例**

```json
{
  "event": "event_talk_list",
  "content": {
    "avatar": "",
    "id": "111222",
    "msg_text": "Test",
    "name": "",
    "receiver_id": "222",
    "updated_at": "2022-08-04 13:41:49",
    "talk_type": 1
  }
}
```

## 兼容性与行为约束

升级前核对旧数据库和客户端的会话参数。以下规则适用于所有接口：

- 用户和商家 ID 统一为 1 至 20 个小写英文字母、数字、下划线或连字符。旧库中不合规的 ID 需要单独核对。迁移脚本不会改写身份。
- 会话类型 `talk_type` 必须为 `1`。
- 会话列表和历史记录的数量参数 `limit` 取值范围均为 1 至 100。
- 消息文本不能为空或仅含空白，按 UTF-8 编码后最多 65,535 字节。
- 参数无效时返回 400，令牌无效或没有权限时返回 403。

会话列表按最新消息倒序排列；同一毫秒内，按消息 ID 倒序排列。历史查询包含游标记录本身。跨会话游标返回空页，防止调用方读取其他会话的数据。

`sent` 为 `true` 表示服务端已把消息写入接收方的 WebSocket 连接；离线消息保持 `false`，但仍可通过历史接口读取。单进程内每个账号只保留最新的一条 WebSocket 连接，新连接会替换旧连接。

## 测试与文档生成

以下命令都在仓库根目录执行，并使用 Maven Wrapper（`./mvnw`）。

| 命令 | 验证范围 |
|:---|:---|
| `./scripts/test-domain.sh` | 使用纯 JDK 运行认证、边界、固定种子随机测试和 8 线程并发读取。 |
| `./mvnw test` | 运行 JUnit Jupiter、MockMvc 和 OpenAPI 契约测试，校验文档示例、引用以及全部 HTTP 响应，并生成 `target/site/jacoco/index.html`。当前主代码的指令、分支、行和方法覆盖率均为 100%。 |
| `CHAT_INTEGRATION_TESTS=true ./mvnw test` | 增加本地回环真实 HTTP、WebSocket 和 WSS 测试，覆盖 HTTPS 图片上传、认证失败、畸形帧、重连替换、心跳、数据库持久化和响应契约。 |
| `CHAT_INTEGRATION_TESTS=true CHAT_STRESS_TESTS=true ./mvnw test` | 增加 8 个工作线程共 200 次 HTTP 写入，并核对消息数量、投递状态和会话唯一性。 |
| `mkdir -p target && doxygen Doxyfile` | 生成 `target/doxygen/html/index.html` 和 LaTeX 文档。 |
| `./mvnw -q javadoc:javadoc` | 生成 API（Application Programming Interface，应用程序编程接口）Javadoc 文档。 |

使用 JDK 8 运行 Maven 测试。项目目标版本为 Java 8，当前 JaCoCo（Java Code Coverage，Java 代码覆盖率工具）版本不保证兼容更高版本的 JDK 类文件。

集成测试和压力测试需要已初始化的独立测试库，以及对应的三个数据源环境变量。测试进程绑定 `127.0.0.1` 的随机端口，生成临时身份并在结束时清理。WSS 测试在运行时用 `keytool` 生成临时自签名证书，只信任回环地址，不访问外部网络。

> **警告：** 不要将集成测试或压力测试连接到生产数据库。

测试覆盖语句、分支、判定、路径、黑盒协议、白盒边界、固定种子随机输入、并发读写压力以及 OpenAPI 契约校验。循环和并发调度的组合没有穷举。
