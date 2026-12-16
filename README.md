# Fanqie

本地/可信内网使用的番茄钟 Web 应用（支持多账号与自习室），后端为 Spring Boot + MySQL，前端为 React + Vite。内置“小茄”智能体，可基于任务、番茄记录和今日安排生成时间管理建议与计划草稿。

## 项目定位与部署范围

本项目定位为**本地单机 / 可信内网**使用的番茄钟工具，默认**不面向公网开放**。

- 多账号、自习室与小茄 AI 适合同一台机器或可信局域网内使用；不要把应用、MySQL 或 Docker 端口直接暴露到公网。
- 登录 Session 保存在后端进程内存中：重启后端后需重新登录，也不支持多个后端实例共享会话。
- 若确有公网部署需求，请先自行完成：Session 外置（如 Redis）、HTTPS 反向代理、Session Cookie 的 `Secure`/`SameSite` 配置、登录/注册与 AI 接口限流、关闭数据库公网端口等安全加固。

## 本地启动

1. 创建数据库：

```powershell
Get-Content init-mysql.sql | mysql -uroot -p
```

2. 启动后端：

```powershell
$env:FANQIE_DB_USERNAME="root"
$env:FANQIE_DB_PASSWORD="你的 MySQL 密码"
$env:DEEPSEEK_API_KEY="你的 DeepSeek Key"
mvn spring-boot:run
```

3. 启动前端：

```powershell
cd frontend
npm install
npm run dev
```

前端默认地址为 `http://127.0.0.1:5173`，后端默认地址为 `http://127.0.0.1:8080`。

登录身份按浏览器标签页保存，两个页面可以分别登录不同账号，刷新保留当前页面身份，退出仅影响当前页面。REST 请求通过 `X-Fanqie-Tab`、WebSocket 通过 `tab` 参数选择页面身份，仍须携带服务器的 HttpOnly Session Cookie；页面标识本身不能用于登录。浏览器需使用 localhost 或 HTTPS，以启用 Web Locks 对复制标签页和同时登录的保护。

Session 默认在整个浏览器会话连续 12 小时没有 HTTP 请求后过期，后续请求会刷新闲置时间。可在启动后端前设置 `$env:FANQIE_SESSION_TIMEOUT="24h"` 调整。Session 保存在服务进程内，重启后端后需重新登录。

### 计时结算与 AI 超时

番茄到点后不再只依赖前端调用 `/api/timer/complete`：后端每 30 秒扫描一次“到点但仍为运行中”的计时状态，超过截止时间就按整段完成结算（`completion_reason=AUTO_COMPLETED`），同时给当前任务记一次番茄并切到休息，关闭标签页、合盖休眠都不会漏记。扫描间隔可用 `$env:FANQIE_TIMER_SWEEP_INTERVAL_MS="30000"` 调整。

计时器的并发控制从进程内 `synchronized` 改为按用户的数据库行锁（`SELECT ... FOR UPDATE`），不同用户互不阻塞，同一用户的多个标签页也不会重复开会话。

小茄调用 DeepSeek 时带 5 秒连接超时与 45 秒读取超时（`FANQIE_AGENT_CONNECT_TIMEOUT_SECONDS` / `FANQIE_AGENT_TIMEOUT_SECONDS`），超时返回 504、被拒绝返回 502，不会把请求线程一直挂住。

### 复盘、成就与进阶计时

- **复盘页**（顶部导航“复盘”）：支持本周（周一到周日）、本月、最近 30 天三种范围，展示完成番茄、专注时长、活跃天数、打断次数、每日番茄柱状图、24 小时高效时段、任务预估校准，并支持导出 CSV（`GET /api/stats/report?range=WEEK|MONTH|LAST30` 与 `GET /api/stats/report.csv?range=...`；CSV 只统计 POMODORO 会话的专注时长，休息不计入）。
- **成就墙**（`GET /api/achievements`）：连续天数与 10 枚徽章——第一颗番茄、三日连胜、一周不断、月度恒心、高产一天（单日 8 番茄）、五十颗番茄、两百颗番茄、早起鸟（7 点前开始并完成）、首份计划（首次让时间管理大师生成计划）、自习室初聊（首次在自习室/私聊发言）。解锁时间写入 `achievements` 表，之后不再变化。
- **进阶计时**（设置 → 加班模式 / 自动接续下一段，均默认关闭）：加班模式只在番茄钟生效，到点后继续累计超时（上限 60 分钟），由用户点击“完成”结束；自动接续下一段在完成一段后立即开始休息或下一颗番茄（后台自动结算不会自动接续，避免用户离开时整夜连跑）。

## 验证

后端测试需要一个可用的 MySQL 8 实例和 `fanqie_test` 数据库（测试会通过 Flyway 自动建表）。在本地运行：

```powershell
$env:FANQIE_DB_USERNAME="root"
$env:FANQIE_DB_PASSWORD="你的 MySQL 密码"
$env:FANQIE_TEST_DB_URL="jdbc:mysql://localhost:3306/fanqie_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=utf8"
mvn test

cd frontend
npm test
npm run build
```

如需验收完整链路，可启动前后端后在浏览器中手动验证“创建任务 -> 完成番茄 -> 小茄生成计划 -> 确认加入今日安排”。

## 持续集成

仓库包含 [`.github/workflows/ci.yml`](.github/workflows/ci.yml)，在推送到 `main`、向 `main` 提 Pull Request 或手动触发时运行：

- 后端：启动 MySQL 8.0.34 服务并自动创建 `fanqie_test` 数据库，执行 `mvn -B -ntp test`；
- 前端：在 Node 22 下执行 `npm ci`、`npm test`、`npm run build`。

## Docker 部署

本地或可信内网服务器可使用 Docker Compose 同时启动应用和 MySQL（再次提醒：默认按本地单机/内网工具设计，不建议直接暴露公网）。先复制示例环境变量，并把密码和可选的 DeepSeek Key 改成自己的值：

```bash
cp .env.example .env
vim .env
```

然后构建并启动：

```bash
docker compose up -d --build
docker compose ps
```

容器健康检查访问公开的 `GET /api/health` 端点，不会探测需要登录的业务接口。Windows 上也可以直接运行项目根目录的 `deploy.ps1`，按提示完成 `.env` 配置和一键部署。
