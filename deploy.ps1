# deploy.ps1 —— Fanqie 番茄钟一键部署脚本
# 用法：
#   1) 将本脚本放在项目根目录（与 docker-compose.yml 同级）
#   2) 右键"使用 PowerShell 运行"，或在 PowerShell 中执行： .\deploy.ps1
#   3) 若遇到执行策略限制，先运行： Set-ExecutionPolicy -Scope Process Bypass

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

Write-Host ""
Write-Host "==============================================" -ForegroundColor Cyan
Write-Host "   Fanqie 番茄钟 - 一键部署" -ForegroundColor Cyan
Write-Host "==============================================" -ForegroundColor Cyan
Write-Host ""

# 1. 检查 Docker 命令
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Write-Host "[错误] 未检测到 docker 命令。" -ForegroundColor Red
    Write-Host "       请先安装 Docker Desktop（桌面版 Windows），" -ForegroundColor Red
    Write-Host "       或在 Windows Server 上通过 WSL2 安装 Docker Engine。" -ForegroundColor Red
    exit 1
}

# 2. 检查 Docker 引擎是否在运行
docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host "[错误] Docker 引擎未运行。" -ForegroundColor Red
    Write-Host "       请先启动 Docker Desktop，或确认 dockerd 已启动。" -ForegroundColor Red
    exit 1
}

# 3. 确保 docker compose 可用
$composeOk = $false
if ($null -ne (Get-Command 'docker-compose' -ErrorAction SilentlyContinue)) {
    $composeOk = $true
} else {
    docker compose version *> $null
    if ($LASTEXITCODE -eq 0) { $composeOk = $true }
}
if (-not $composeOk) {
    Write-Host "[错误] 未检测到 docker compose，请安装 Compose 插件。" -ForegroundColor Red
    exit 1
}

# 4. 准备 .env
if (-not (Test-Path '.env')) {
    Copy-Item '.env.example' '.env'
    Write-Host "[提示] 已根据 .env.example 生成 .env。" -ForegroundColor Yellow
    Write-Host "       请先打开 .env，修改 MYSQL_ROOT_PASSWORD 与 MYSQL_PASSWORD，" -ForegroundColor Yellow
    Write-Host "       并按需填入 DEEPSEEK_API_KEY，然后再次运行本脚本。" -ForegroundColor Yellow
    exit 0
}

# 5. 构建并启动
Write-Host "[执行] docker compose up -d --build ..." -ForegroundColor Cyan
docker compose up -d --build
if ($LASTEXITCODE -ne 0) {
    Write-Host "[失败] 构建或启动出错，请检查上方日志。" -ForegroundColor Red
    exit $LASTEXITCODE
}

# 6. 显示状态
Write-Host ""
Write-Host "---------- 容器状态 ----------" -ForegroundColor Cyan
docker compose ps
Write-Host ""
Write-Host "部署完成！浏览器访问 http://localhost:8080" -ForegroundColor Green
Write-Host "（若修改过 .env 中的 APP_PORT，请使用对应端口）" -ForegroundColor Green