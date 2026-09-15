# Fanqie

单用户本地番茄钟 Web 应用，后端为 Spring Boot + MySQL，前端为 React + Vite。内置“小茄”智能体，可基于任务、番茄记录和今日安排生成时间管理建议与计划草稿。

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

## 验证

```powershell
$env:FANQIE_DB_USERNAME="root"
$env:FANQIE_DB_PASSWORD="你的 MySQL 密码"
$env:FANQIE_DB_URL="jdbc:mysql://localhost:3306/fanqie_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=utf8"
mvn test

cd frontend
npm test
npm run build
```

如需验收完整链路，可启动前后端后在浏览器中手动验证“创建任务 -> 完成番茄 -> 小茄生成计划 -> 确认加入今日安排”。

## Docker 部署

远程服务器推荐使用 Docker Compose 同时启动应用和 MySQL。先复制示例环境变量，并把密码和可选的 DeepSeek Key 改成自己的值：

```bash
cp .env.example .env
vim .env
```

然后构建并启动：

```bash
docker compose up -d --build
docker compose ps
```
