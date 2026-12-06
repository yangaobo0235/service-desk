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

```mermaid
flowchart TD
    Web["师生端与运维端 · Vue 3"] --> Gateway["统一网关"]
    Gateway --> Java["Java 业务服务<br/>身份、工单、知识"]
    Gateway --> API["Python API<br/>会话、任务与运行进度"]
    Java -->|知识索引指令| MQ["RocketMQ"]
    MQ --> Receiver["receiver · 持久化索引任务"]
    API --> DB[("AI 服务的 MySQL 库")]
    Receiver --> DB
    DB -->|领取任务| Worker["worker · 排障与索引"]
    Worker --> Search["Elasticsearch + Qdrant"]
    Worker --> Model["对话模型与向量模型"]
```

Java 与 Python 通过 gRPC / Protobuf 核验身份、读取业务上下文和校验动作草稿。各业务服务独立维护自己的 MySQL 数据库。图中展开了 AI 服务的任务存储，便于看清**谁接收请求、谁实际执行**。

| 源码入口 | 主要职责 |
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
