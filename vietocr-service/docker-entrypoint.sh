#!/bin/sh
set -e

mkdir -p /home/app/.vietocr
chown -R app:app /home/app/.vietocr

exec su -s /bin/sh app -c 'exec uvicorn app.main:app --host 0.0.0.0 --port 8089 --workers 1'
