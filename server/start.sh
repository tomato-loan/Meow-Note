#!/bin/bash
# 启动喵记云端服务（账号与同步）。配置从同目录的 .env 读取（参考 .env.example），
# 也可以直接在环境变量里设置。SMTP 授权码不要写进仓库。
cd "$(dirname "$0")"
[ -f .env ] && set -a && . ./.env && set +a
pkill -f "miaoji-supervisor" 2>/dev/null; pkill -f "$(pwd)/server.py" 2>/dev/null
if [ -z "$MJ_SMTP_PASS" ]; then read -r -s -p "SMTP 授权码（MJ_SMTP_PASS）：" MJ_SMTP_PASS; echo; export MJ_SMTP_PASS; fi
setsid nohup bash -c "exec -a miaoji-supervisor bash -c 'while :; do python3 $(pwd)/server.py; sleep 2; done'" >/dev/null 2>&1 < /dev/null &
sleep 2
curl -s "http://${MJ_HOST:-127.0.0.1}:${MJ_PORT:-18820}/api/ping" && echo && echo "已启动"
