# 校园教学 IT 服务台

![Java 21](https://img.shields.io/badge/Java-21-C65D17)
![Spring Boot 3.5.16](https://img.shields.io/badge/Spring%20Boot-3.5.16-4F832E)
![Python 3.12](https://img.shields.io/badge/Python-3.12-3776AB)
![FastAPI 0.142.2](https://img.shields.io/badge/FastAPI-0.142.2-007F73)
![Vue 3.5](https://img.shields.io/badge/Vue-3.5-347D63)

**面向高校多媒体教室和公共机房的智能报修系统。** 上课时遇到投影、终端、课程软件或网络故障，师生可以直接报修，也可以先向教学助手提问。助手结合教室信息和校园知识库给出排查建议；需要检修时，师生选中自己确认过的现象，交给技术员继续处理。

[看一次故障处理](#一次课堂故障如何处理) · [了解系统架构](#系统架构) · [查看评测方法](#测试与文档) · [本地运行](#本地开发)

## 一次课堂故障如何处理

> “讲台电脑能投影，换成我的笔记本就没有画面。现在先用讲台电脑上课，能不能课后再来检查？”

| 阶段 | 师生与运维看到什么 |
| --- | --- |
| 自助排障 | 老师选定教室，说明两种输入源的表现。助手查阅适用于该场所和服务项目的资料，必要时追问。老师确认哪些观察可以写入工单，原始私聊仍由本人查看。 |
| 恢复授课 | 值班员接单，记录“已改用讲台电脑授课”。此时课堂可以继续，工单里的“外接输入无画面”仍待检修。技术员可以在单内追问，也可以开放上门时段供老师预约。 |
| 复测与结单 | 技术员用原笔记本、原接口再次投影，登记实际画面。只有本轮原功能复测通过，才能提交“原功能已恢复”。老师确认后结单，也可以退回工单进入下一轮处理。 |

## 排障助手如何使用知识

**从候选资料读到原文。** 管理员上传 PDF 或 Markdown，设置适用的项目、场所或版本。Elasticsearch 按关键词检索，Qdrant 按语义检索，再用 RRF 合并两路排名。候选标题用于定位资料，助手读取章节正文后才能据此给出带引用的建议。某一修订被撤销访问后，历史对话中依赖它的内容也会隐藏。[检索排序](desk-ai/src/servicedesk_ai/retrieval/ranking.py) · [证据读取与权限核验](desk-ai/src/servicedesk_ai/services/evidence.py)

**等现场反馈，再决定下一步。** 用户的观察、工具查到的事实和模型提出的假设分别记录。需要现场检查时，worker 结束本轮执行；用户保存答复、点击继续后，助手再结合新信息排查。技术员也有自己的工单助手，可以根据正式处理记录拟写补充请求或解决建议。[对话与检查交互](desk-web/src/views/diagnosis/DiagnosisPanel.vue)

**由人确认正式动作。** 师生可以修改建单或预约草稿，技术员可以修改处理记录、补充请求和解决建议。用户确认后，工单服务重新核对权限、版本和业务条件，执行动作并保存回执。预约还要在同一事务中检查时段、扣减名额，取消时回补。[预约处理实现](desk-ticket/src/main/java/com/yangaobo/servicedesk/ticket/service/impl/OnsiteBookingServiceImpl.java)

## 系统架构

### 请求入口与服务边界

师生端和运维端共用 Vue 工作台。浏览器通过网关提交工单、查询知识或发起对话，并通过 SSE 接收排障进度。身份、工单、知识和 AI 服务各自管理一套 MySQL 库。

```mermaid
flowchart LR
    Web["师生端 · 运维端<br/>Vue 3"] --> Gateway["统一网关<br/>Spring Cloud Gateway"]
    Gateway --> User["身份服务 · Java"]
    Gateway --> Ticket["工单服务 · Java"]
    Gateway --> Knowledge["知识服务 · Java"]
    Gateway --> AI["排障 API · Python"]
    User --> UDB[("身份库<br/>账号与学校范围")]
    Ticket --> TDB[("工单库<br/>工单、复测与预约")]
    Knowledge --> KDB[("知识库<br/>修订、权限与发布")]
    AI --> ADB[("AI 库<br/>会话、运行与证据")]
```

Java 服务之间通过 OpenFeign / HTTP 调用，Java 与 Python 之间通过 gRPC / Protobuf 通信。排障助手读取资料前，向知识服务核验当前用户的访问权。师生确认建单时，工单服务向 AI 服务校验草稿，再把工单和动作回执写入工单库。[跨语言接口定义](desk-api/src/main/proto/)

### 知识索引与在线排障

```mermaid
flowchart LR
    MQ["知识服务<br/>RocketMQ 事务消息"] --> Receiver["receiver<br/>受理索引指令"]
    Receiver --> DB[("AI 库<br/>索引任务与诊断运行")]
    API["FastAPI<br/>受理排障请求"] --> DB
    DB --> Worker["worker<br/>领取并执行任务"]
    Worker --> Search["混合检索<br/>Elasticsearch · Qdrant"]
    Worker --> Models["模型服务<br/>对话 · 向量化"]
```

- **一份指南如何进入知识库。** 知识服务保存原件和修订，通过 RocketMQ 提交或取消索引。receiver 将指令处理结果持久化后才确认消息。建立索引时，worker 经知识服务读取指定版本的原件，调用 MinerU 解析 PDF，或在本地解析 Markdown。关键词索引和向量索引就绪、管理员核验发布后，师生即可检索适用于当前教室的指南。[索引接收实现](desk-ai/src/servicedesk_ai/receiver.py)
- **一次排障如何推进。** FastAPI 保存本轮运行，worker 领取后按用户权限和故障环境检索资料、读取正文，再调用模型生成带引用的回答。若需要老师现场检查接口，worker 保存检查项并结束本轮执行。老师提交观察结果并点击继续后，助手结合新证据决定下一步。[后台执行入口](desk-ai/src/servicedesk_ai/worker.py)
- **如何检验助手是否有帮助。** 离线评测用同一条故障首报比较直接填表、固定操作卡和 Agent 对话，运维端按案例回放。比较项包括交接材料是否充分、是否识别仍待复测的故障，以及模型和工具调用次数。[评测方法与样例](#测试与文档)

### 存储与运行保障

| 关注点 | 组件及职责 |
| --- | --- |
| 原件与附件 | 知识服务和工单服务各自授权读取私有 OSS 中的原件和附件，各自的 MySQL 库保存对象标识、内容摘要和业务状态。 |
| 注册与流量保护 | Nacos 管理 Java 服务注册与配置，Sentinel 保护网关和 Java 服务调用。Redis 限制登录尝试和用户每日生成次数，Redisson 在知识上传时对同一用户的同一请求加锁。 |
| 到期处理 | XXL-JOB 触发工单期限检查，以及知识修订在索引准备阶段的超时检查。 |
| 日志与追踪 | ELK 汇集脱敏运行日志，Zipkin 串联跨服务及异步调用。要核对一次建单是否成功，可查工单库的动作回执，要复盘一次回答，可查 AI 库的运行和调用记录。 |

### 源码入口

| 模块 | 主要职责 |
| --- | --- |
| [desk-web](desk-web/) · [desk-gateway](desk-gateway/) | Vue 3 / TypeScript 工作台；Spring Cloud Gateway 路由与流量保护 |
| [desk-user](desk-user/) | 账号、角色、学校服务范围与身份变更审计 |
| [desk-ticket](desk-ticket/) | 教学场所与设备、工单与通知、课堂影响、复测和上门预约 |
| [desk-knowledge](desk-knowledge/) | 知识原件、适用规则、索引指令，以及修订的发布、替换和撤权 |
| [desk-ai](desk-ai/) | FastAPI、索引接收进程和后台 worker；文档解析、混合检索、模型与工具调用 |
| [desk-api](desk-api/) · [desk-common](desk-common/) | 服务间接口和 Protobuf 定义；Java 服务共用的响应、校验与错误类型 |

## 测试与文档

**同一个故障，三种处理方式。** 对同一条合成首报分别走直接填表、阅读固定操作卡、Agent 对话排障三条路径。运维端按案例回放这些记录，查看各自补问了什么、交给技术员的材料是否足够，以及用了多少次模型和工具调用。评测区分“课堂暂时能继续”和“原功能已恢复”，并保留失败和未执行的样本。实际设备修复率仍需现场验证。[领域评测](docs/验收/领域评测.md) · [校园验收样例](docs/验收/验收说明.md#校园验收样例)

| 阅读目的 | 入口 |
| --- | --- |
| 了解权限、工单状态与服务边界 | [系统设计](docs/设计/系统设计.md) · [项目结构](docs/设计/项目结构.md) |
| 查看表结构、跨服务协议与幂等约定 | [数据库设计](docs/设计/数据库设计.md) · [接口约定](docs/设计/接口约定.md) |
| 运行回归测试或参与开发 | [GitHub Actions 工作流](.github/workflows/verify.yml) · [开发规范](docs/开发/开发规范.md) · [完整文档](docs/README.md) |

## 本地开发

校园服务台的代码位于 `master` 分支。工具链使用 JDK 21、Maven 3.9、Python 3.12、uv 和 Node.js 24，具体最低版本以[版本约定](docs/开发/版本约定.md)为准。

```shell
git clone --branch master https://github.com/yangaobo0235/service-desk.git
cd service-desk
```

1. **准备组件和本机配置。** 按部署说明连接 MySQL、Nacos、Redis、RocketMQ、Elasticsearch、Qdrant、对象存储及模型服务。各 Java 应用从自己的 `application-local.example.yml` 复制本机配置；AI 从 `desk-ai/.env.example` 复制为同目录的 `.env`。[部署说明](docs/部署/部署说明.md) · [数据库初始化](docs/sql/README.md) · [AI 配置模板](desk-ai/.env.example)
2. **启动 Java 服务。** 在仓库根目录执行 `mvn -B -ntp clean verify`，从 IDE 分别启动 user、ticket、knowledge 和 gateway，工作目录选仓库根目录。
3. **准备 AI 服务。** 在 `desk-ai` 目录依次执行下列命令，安装依赖并生成跨语言接口。随后在该目录的三个终端分别启动 API、worker 和 receiver。

   ```shell
   uv sync --locked --no-install-project
   uv run --locked --no-sync python ../.github/scripts/generate_contracts.py
   uv sync --locked
   ```

   | 进程 | 启动命令 |
   | --- | --- |
   | API，接收提问、提供进度 | `uv run --locked python -m servicedesk_ai` |
   | worker，生成回答、执行索引 | `uv run --locked python -m servicedesk_ai.worker` |
   | receiver，接收索引消息 | `uv run --locked python -m servicedesk_ai.receiver` |

4. **打开工作台。** 在 `desk-web` 目录执行 `npm ci` 和 `npm run dev`。前端将 `/api` 请求转发到本机网关的 26101 端口。[本地工作台](http://127.0.0.1:26199)

安装依赖并生成接口后，可按模块运行回归测试：Java 在根目录执行 `mvn verify`，Python 在 `desk-ai` 执行 `uv run --locked pytest`，前端在 `desk-web` 执行 `npm run test`。
