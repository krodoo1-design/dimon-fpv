#!/usr/bin/env bash
# ветка data хранит только последнее состояние, без истории, поэтому репозиторий не растёт
set -euo pipefail
rm -rf /tmp/data && mkdir /tmp/data
if git fetch -q --depth 1 origin data 2>/dev/null; then git archive FETCH_HEAD | tar -x -C /tmp/data; fi
DIR=/tmp/data node .github/admin.mjs | tee /tmp/admin.log
grep -q "записано" /tmp/admin.log || exit 0
url=$(git remote get-url origin); auth=$(git config --get http.https://github.com/.extraheader || true)
cd /tmp/data && git init -q -b data && git config user.name "names-bot" && git config user.email "names-bot@users.noreply.github.com"
if [ -n "$auth" ]; then git config http.https://github.com/.extraheader "$auth"; fi
git add -A && git commit -qm "Состояние админки" && git push -q -f "$url" data
