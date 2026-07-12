#!/bin/sh
set -e

mkdir -p /home/app/.insightface/models
chown -R app:app /home/app/.insightface

exec su -s /bin/sh app -c 'exec uvicorn app.main:app --host 0.0.0.0 --port 8088 --workers 1'
