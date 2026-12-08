#!/bin/bash
# SG-FREE Outline backup — same pattern as 3xui_backup.sh (KHP 💜).
# Runs ON SG-GIFT (the VPS where the Outline server lives).
# No sqlite3: Outline keys come from the Management API, not a .db file.
# Reads the API URL from /opt/outline/access.txt and the two bots from
# the existing /root/3xui_backup.sh on this VPS — nothing to paste.
# Sends one app-format (v2) backup file per run to both TG chats.
# NOTE: expiry / credit / price live only in the app, so the script
# remembers them: the last backup file (/root/outline_sg_last.json,
# seeded once from the app export) is matched by password+name each day,
# and dates in key names (Name__10_12_2026) are read from the name itself.
# New keys created after the seed get their dates on the next seed refresh
# (send a fresh app export once a month, or after big changes).

# 1. API URL from the Outline server itself
API_URL=$(jq -r .apiUrl /opt/outline/access.txt 2>/dev/null)
if [ -z "$API_URL" ] || [ "$API_URL" = "null" ]; then
  echo "ERROR: /opt/outline/access.txt not found or has no apiUrl"
  exit 1
fi

# 2. Bots from a SEPARATE config file (user 2026-12-09 ~02:37: keep it
# separate so nothing looks mixed with 3X-UI). Seeded once with:
#   grep -E '^(TOKEN|CHAT_ID)[12]=' /root/3xui_backup.sh > /root/outline_bots.conf
BOTS_CONF="/root/outline_bots.conf"
if [ -f "$BOTS_CONF" ]; then
  # shellcheck disable=SC1090
  . "$BOTS_CONF"
fi
if [ -z "$TOKEN1" ] || [ -z "$CHAT_ID1" ] || [ -z "$TOKEN2" ] || [ -z "$CHAT_ID2" ]; then
  echo "ERROR: bots not found — /root/outline_bots.conf is missing"
  exit 1
fi

TIMESTAMP=$(date +"%Y-%m-%d_%H-%M")
BACKUP_NAME="/tmp/outline_SG-FREE_$TIMESTAMP.json"

# 3. Pull live keys from the Management API
LIVE_JSON="/tmp/outline_SG-FREE_live.json"
curl -sk "$API_URL/access-keys/" -o "$LIVE_JSON"
jq -e '.accessKeys' "$LIVE_JSON" >/dev/null 2>&1 || { echo "ERROR: cannot reach Outline API"; exit 1; }

# 4. Build the app-format backup file (version 2, SG-FREE only).
# outline_backup_build.py merges expiry/price/credit from the last backup
# (seeded once from the app export) and reads dates from key names.
python3 /root/outline_backup_build.py "$LIVE_JSON" "$API_URL" "$BACKUP_NAME" || { echo "ERROR: build failed"; exit 1; }
rm -f "$LIVE_JSON"

# 5. Send to both bots (KHP 💜)
curl -s -F document=@"$BACKUP_NAME" \
     -F caption="💜SG-FREE_$TIMESTAMP" \
     "https://api.telegram.org/bot$TOKEN1/sendDocument?chat_id=$CHAT_ID1"
curl -s -F document=@"$BACKUP_NAME" \
     -F caption="💜SG-FREE_$TIMESTAMP" \
     "https://api.telegram.org/bot$TOKEN2/sendDocument?chat_id=$CHAT_ID2"

# 6. Delete temp file
rm "$BACKUP_NAME"
