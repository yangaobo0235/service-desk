# 校园教学 IT 服务台

面向高校多媒体教室和公共机房的故障报修系统。师生可以描述上课时遇到的问题，由排障 Agent 查阅校园知识库、给出带出处的建议；需要现场检修时，师生确认故障记录后提交工单，技术员接单、预约上门并复测原故障。

## 一张工单如何流转

以“讲台电脑能投影，外接笔记本没有画面”为例：

1. **老师描述现象。** 在教学助手中选择教室和“教学影音”，说明两种输入源的表现。助手检索适用于该教室和服务项目的资料，老师可以展开引用核对原文，也可以直接报修。
2. **课堂先恢复授课。** 老师改用讲台电脑继续上课，把“外接仍无画面”作为本人观察交接给值班员。工单分别记录临时措施和待修的原故障。
3. **技术员在原条件下复测。** 处理人可通过工单追问或安排上门。使用原笔记本、原接口复测通过后，才能提交“原功能已恢复”。老师确认后结单；若故障再次出现，可退回处理，开始新一轮复测。

同一套流程也适用于机房终端与外设、课程软件、校园网络与教学资源访问。

## 排障助手如何使用知识

- **检索与引用。** 知识管理员上传 PDF 或 Markdown，设置适用的服务项目、场所或版本。系统结合 Elasticsearch 关键词检索与 Qdrant 向量检索，通过 RRF 合并候选。助手读取章节正文后引用相应段落，资料撤权后，关联的历史回答会隐藏受限内容。
- **多轮排障与人工确认。** 助手记录用户观察、已执行的检查及仍待验证的假设。需要现场反馈时，本轮执行结束，用户答复后再继续。建单、补充请求、处理记录、解决建议和预约都通过草稿交给人确认，正式结果以工单服务的回执为准。
- **运行记录与评测。** 每轮保留实际模型调用、工具结果与知识来源。运维端可回放离线评测，在同一故障案例下对照直接填表、阅读操作卡和使用 Agent 三种处理方式，查看各自收集了哪些信息、是否完成交接。评测采用合成案例，结果和限制见[领域评测](docs/验收/领域评测.md)。

## 服务架构

Java 微服务负责身份、工单和知识发布，Python 服务负责文档解析、检索和排障执行。两端通过 gRPC / Protobuf 通信。知识索引通过 RocketMQ 异步提交，接收进程持久化任务后确认消息，由 worker 完成索引。各业务服务独立管理自己的 MySQL 数据库。

| 模块 | 技术 | 职责 |
| --- | --- | --- |
| [desk-web](desk-web/) | Vue 3、TypeScript | 师生对话与报修、值班队列、资料管理和评测回放 |
| [desk-gateway](desk-gateway/) | Spring Cloud Gateway、Sentinel | 统一访问入口、服务路由与流量保护 |
| [desk-user](desk-user/) | Spring Boot、MyBatis-Plus | 账号、角色、学校服务范围与身份变更审计 |
| [desk-ticket](desk-ticket/) | Spring Boot、MyBatis-Plus | 教学场所与设备、工单状态、复测、预约与通知 |
| [desk-knowledge](desk-knowledge/) | Spring Boot、RocketMQ、OSS | 知识原件与修订、发布与撤权、索引任务提交 |
| [desk-ai](desk-ai/) | Python、FastAPI、Elasticsearch、Qdrant | 解析与检索、私有排障会话、模型与工具调用、草稿生成 |
| [desk-api](desk-api/) / [desk-common](desk-common/) | Protobuf、OpenFeign / Java | 服务间接口与消息定义，以及 Java 应用共用的响应和校验类型 |

## 本地开发

完整运行需要 MySQL、Nacos、Redis、RocketMQ、Elasticsearch、Qdrant、对象存储与模型服务。先准备依赖和各服务的本机配置，再启动应用。具体版本、配置模板和初始化步骤见[版本约定](docs/开发/版本约定.md)、[部署说明](docs/部署/部署说明.md)和[数据库初始化与迁移](docs/sql/README.md)。

**Java 服务**使用 JDK 21。在仓库根目录执行 `mvn -B -ntp clean verify`，从 IDE 分别启动 user、ticket、knowledge 和 gateway，工作目录选仓库根目录。

**AI 服务**使用 Python 3.12。在 `desk-ai` 目录首次安装依赖并生成跨语言接口；修改 `.proto` 后重新生成。

```shell
uv sync --locked --no-install-project
uv run --locked --no-sync python ../.github/scripts/generate_contracts.py
uv sync --locked
```

将 [AI 配置模板](desk-ai/.env.example)复制为同目录的 `.env` 并填写本机配置。在三个终端分别运行以下命令。API 接收提问，worker 生成回答并执行索引，receiver 接收知识服务投递的索引指令。

```shell
uv run --locked python -m servicedesk_ai
uv run --locked python -m servicedesk_ai.worker
uv run --locked python -m servicedesk_ai.receiver
```

**前端**使用 Node.js 24。在 `desk-web` 目录执行 `npm ci` 和 `npm run dev`，打开 [本地工作台](http://127.0.0.1:26199)。前端将 `/api` 请求转发到本机网关的 26101 端口。

## 测试与文档

| 想了解的内容 | 入口 |
| --- | --- |
| 工单状态如何变化，谁能看见原始助手对话 | [系统设计](docs/设计/系统设计.md) |
| 跨服务调用、幂等与运行进度订阅 | [接口约定](docs/设计/接口约定.md) |
| 模块依赖、数据归属与表结构 | [项目结构](docs/设计/项目结构.md) · [数据库设计](docs/设计/数据库设计.md) |
| 校园故障样例、验收方法与评测结果 | [验收说明](docs/验收/验收说明.md) · [领域评测](docs/验收/领域评测.md) |
| 本地检查与持续集成 | [开发规范](docs/开发/开发规范.md) · [GitHub Actions 工作流](.github/workflows/verify.yml) |

按模块运行回归测试：Java 在仓库根目录执行 `mvn verify`，Python 在 `desk-ai` 执行 `uv run --locked pytest`，前端在 `desk-web` 执行 `npm run test`。组件联调需要单独准备测试资源，环境条件见[部署说明](docs/部署/部署说明.md)。
