# OfferFlow · 求职投递管理系统

一站式管理求职全流程：投递记录、状态流转、简历版本、JD 解析与定制简历、面试通知解析、数据统计。
为「一个人同时投几十家公司」的场景设计，解决记录的分散、简历按岗位反复修改、招聘邮件信息靠手抄这三个实际问题。

## 功能

- **投递管理**：公司 / 岗位 / 投递记录三级结构，按状态筛选、按时间排序
- **状态流转**：收藏 → 已投递 → 笔试 → 面试 → Offer / 已拒，非法流转由状态机拦截
- **简历事实库**：把真实经历拆成结构化条目（项目 / 实习 / 技能 / 获奖 / 教育），作为简历生成的唯一事实来源
- **JD 解析**：粘贴招聘原文，自动抽取公司、岗位、标签，保留 JD 快照
- **定制简历**：基于事实库按岗位生成简历版本，每个版本绑定 JD 快照与差异摘要
- **匹配分析**：对比 JD 要求与事实库，给出匹配度、已满足项、缺口与补强建议
- **通知解析**：从招聘邮件中抽取公司、岗位、面试时间，自动建立关联记录
- **截止提醒**：面试或投递截止前定时提醒，支持多实例部署下的幂等执行
- **数据统计**：投递漏斗、状态分布、周报

## 技术栈

| 层 | 选型 |
|---|---|
| 后端 | Java 17 · Spring Boot 3.2.5 · MyBatis-Plus · Spring Security + JWT |
| 数据 | MySQL 8.0 · Redis 7（分布式锁 / 幂等） |
| 前端 | Vue 3 · TypeScript · Vite · Element Plus · Pinia · Vue Router |
| 部署 | Docker Compose（MySQL / Redis / Backend）· PowerShell 启停脚本 |
| 大模型 | OpenAI 兼容接口（默认 DeepSeek） |

## 快速开始

前置：已安装 Docker Desktop，Node.js 18+。

```bash
git clone https://github.com/<your-name>/offerflow.git
cd offerflow

# 1. 复制环境变量模板并填写
cp .env.example .env

# 2. 生成密钥（JWT 签名 / 凭证加密）
openssl rand -base64 48   # 填入 JWT_SECRET
openssl rand -base64 32   # 填入 CRED_ENCRYPTION_KEY

# 3. 启动数据库、缓存与后端
docker compose up -d --build

# 4. 启动前端
cd frontend && npm install && npm run dev
```

访问 `http://localhost:5173`。首次启动时 MySQL 会自动执行 `sql/schema.sql` 建表。

Windows 用户可直接双击 `start.bat`，脚本会检查并拉起全部依赖。

### 端口

| 服务 | 端口 |
|---|---|
| 前端（Vite） | 5173 |
| 后端 | 8081 |
| MySQL | 3306 |
| Redis | 6379 |

## 环境变量

全部配置集中在 `.env`，模板见 `.env.example`。`.env` 已被 gitignore 排除。

| 变量 | 说明 |
|---|---|
| `DB_NAME` / `DB_USER` / `DB_PASSWORD` | MySQL 库名与账号 |
| `JWT_SECRET` | JWT 签名密钥，至少 32 字节随机串 |
| `CRED_ENCRYPTION_KEY` | 投递凭证加密密钥（Base64，32 字节） |
| `MAIL_*` | 提醒邮件发信配置，QQ / 163 需使用授权码而非登录密码 |
| `LLM_BASE_URL` / `LLM_API_KEY` / `LLM_MODEL` | OpenAI 兼容接口配置，未配置时相关功能返回 503 |

## 关键设计

### 投递状态机

状态与合法流转集中在一处维护，避免业务代码里散落 `if (status == ...)` 判断。

- 6 个状态、12 条合法流转，用 `EnumMap` + `EnumSet` 保存转移表
- 非法流转在服务层直接抛出 400，错误信息包含状态中文名，便于排查
- `allowedNext()` 暴露给前端，页面只渲染当前状态允许的按钮，避免用户点到必然失败的路径
- `INTERVIEW → INTERVIEW` 为合法流转，表示进入下一轮
- 单机单表场景未引入 Spring Statemachine，转移表 + 事件表已足够，避免为一个状态图引入整套框架

### 简历定制的防幻觉机制

简历是幻觉代价极高的场景——编造一条没做过的经历，会直接导致 offer 撤销。因此不允许模型自由生成。

三道防线：

1. **事实边界**：经历拆成 `resume_fact` 条目，每条有唯一 ID。生成时逐条带 `[F:id]` 编号注入 prompt，明令只允许引用清单内容。
2. **输出校验**：生成后用正则提取所有 `[F:id]` 引用，与当前用户的事实 ID 集合比对，不存在的引用剔除并计数；一条合法引用都没有时直接拒绝入库（422），不做静默保存。
3. **可追溯**：每次生成都记录 JD 快照、模型名、prompt 版本与差异摘要，出现问题时能还原当时的完整输入。

已知局限：目前只校验「引用是否存在」，未做「引用存在但内容被夸大」的语义一致性检查；未携带引用的句子不会被拦截。后续计划加入逐句强制归因。

### 提醒任务的三层防重

定时扫描在误配多实例或线程重入时可能重复发送提醒，因此做了三层防护：

1. **扫描锁**：Redis `SETNX` + TTL，同一时刻只有一个扫描在执行；TTL 兜底进程崩溃后锁不释放
2. **幂等更新**：`UPDATE ... WHERE remind_sent = 0`，影响行数为 0 即表示已被处理，天然幂等
3. **状态重置**：截止时间变更时把 `remind_sent` 重置为 0，使新截止时间可以重新提醒

## 目录结构

```
offerflow/
├── backend/                  Spring Boot 后端
│   └── src/main/java/com/offerflow/
│       ├── controller/       REST 接口
│       ├── service/          业务逻辑（LLM 集成、提醒扫描、附件处理）
│       ├── statemachine/     投递状态机
│       ├── llm/              大模型客户端
│       ├── security/         JWT 鉴权
│       ├── mapper/           MyBatis-Plus 数据访问
│       └── entity/           实体
├── frontend/                 Vue 3 前端
│   └── src/
│       ├── views/            页面
│       ├── components/       组件
│       ├── api/              接口封装
│       └── stores/           Pinia 状态
├── sql/schema.sql            建表脚本（含初始数据结构）
├── docker-compose.yml        MySQL / Redis / Backend 编排
├── start.ps1 / stop.ps1      一键启停
└── .env.example              环境变量模板
```

## 说明

- `.env`、`uploads/`、`node_modules/`、构建产物均不纳入版本控制
- 所有涉及密钥的调用均从环境变量读取，代码中不含硬编码凭证
