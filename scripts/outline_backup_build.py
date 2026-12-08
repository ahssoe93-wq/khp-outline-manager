#!/usr/bin/env python3
"""Build the SG-FREE v2 backup from live Outline keys + remembered meta.
Usage: outline_backup_build.py <live_keys.json> <api_url> <out.json>
- live_keys.json: {"accessKeys": [...]} from GET /access-keys/
- Meta (expiry / price / credit / paid) comes from the last backup file
  /root/outline_sg_last.json, matched by PASSWORD first, then by NAME.
  The last file is seeded once from the app export (upload it to the VPS
  as /root/outline_sg_last.json) and maintained by this script afterwards.
- Fallback: a date in the key name (Name__10_12_2026 / Name_9_12_2027)
  is read as the expiry (that date's night 12:00, Myanmar time).
- Output: app-format v2 JSON; also saved as the next run's last file.
"""
import json
import re
import sys
from datetime import datetime, timedelta, timezone

LIVE, API_URL, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
LAST = "/root/outline_sg_last.json"
MM = timezone(timedelta(hours=6, minutes=30))  # Asia/Yangon


def date_from_name(name):
    m = re.search(r"_(\d{1,2})_(\d{1,2})_(\d{4})\s*$", name or "")
    if not m:
        return None
    d, mo, y = map(int, m.groups())
    try:
        dt = datetime(y, mo, d, tzinfo=MM) + timedelta(days=1)
    except ValueError:
        return None
    return int(dt.timestamp() * 1000)


meta_by_pw, meta_by_name = {}, {}
try:
    with open(LAST) as f:
        last = json.load(f)
    for s in last.get("servers", []):
        for k in s.get("keys", []):
            if k.get("password"):
                meta_by_pw.setdefault(k["password"], k)
            if k.get("name"):
                meta_by_name.setdefault(k["name"], k)
except Exception:
    pass

live = json.load(open(LIVE))
keys = []
for ak in live.get("accessKeys", []):
    name = ak.get("name") or ""
    pw = ak.get("password", "")
    k = {"name": name, "password": pw, "isCredit": False}
    dl = ak.get("dataLimit")
    if dl is not None and dl.get("bytes") is not None:
        k["dataLimitBytes"] = dl["bytes"]
    old = meta_by_pw.get(pw) or meta_by_name.get(name)
    if old:
        for fld in ("expiresAtEpochMs", "priceKs", "isCredit", "paidAtEpochMs"):
            if old.get(fld) is not None:
                k[fld] = old[fld]
    if k.get("expiresAtEpochMs") is None:
        ep = date_from_name(name)
        if ep:
            k["expiresAtEpochMs"] = ep
    keys.append(k)

out = {"version": 2, "servers": [{"name": "SG-FREE", "apiUrl": API_URL,
                                  "trustSelfSigned": True, "keys": keys}]}
with open(OUT, "w") as f:
    json.dump(out, f, indent=2)
with open(LAST, "w") as f:
    json.dump(out, f, indent=2)
print(f"wrote {OUT}: {len(keys)} keys")
