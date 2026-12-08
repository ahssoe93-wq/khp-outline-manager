#!/usr/bin/env python3
"""End-to-end restore test against the mock Outline server (v1.0.3).

Simulates what the app's full backup/restore does, at the API level:
  1. create a key with a chosen password (+ 400 GB limit)  -> "backup" the link
  2. delete the key (server dies / key lost)
  3. restore: POST the same name + SAME password, re-apply the limit
  4. verify the restored accessUrl is IDENTICAL to the original link,
     so the old customer link works again.

Exit 0 on PASS, 1 on FAIL.
"""
import json
import subprocess
import sys
import time
import urllib.request

PORT = 18081
BASE = "http://127.0.0.1:%d/SECRET" % PORT
NAME = "E2E-Restore-Test"
PASSWORD = "restore-pw-123"
LIMIT_BYTES = 400_000_000_000


def req(method, path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    r = urllib.request.Request(BASE + path, data=data, method=method)
    r.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(r, timeout=10) as resp:
            raw = resp.read()
            return resp.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        return e.code, None


def main():
    proc = subprocess.Popen(
        [sys.executable, "tools/mock_outline_server.py", str(PORT)],
        cwd="/home/hatch/workspace/khp-outline-manager",
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    try:
        # Wait for the server to answer.
        for _ in range(50):
            try:
                status, _ = req("GET", "/server")
                if status == 200:
                    break
            except Exception:
                pass
            time.sleep(0.1)
        else:
            print("FAIL: mock server did not start")
            return 1

        # 1. Create with a chosen password + limit (the "sale").
        status, created = req("POST", "/access-keys", {"name": NAME, "password": PASSWORD})
        assert status == 201, "create failed: %s" % status
        original_url = created["accessUrl"]
        key_id = created["id"]
        print("created id=%s url=%s" % (key_id, original_url))
        assert created.get("password") == PASSWORD, "server did not echo password"

        status, _ = req("PUT", "/access-keys/%s/data-limit" % key_id, {"limit": {"bytes": LIMIT_BYTES}})
        assert status == 204, "set limit failed: %s" % status

        status, listing = req("GET", "/access-keys")
        listed = [k for k in listing["accessKeys"] if k["id"] == key_id]
        assert len(listed) == 1 and listed[0]["dataLimit"]["bytes"] == LIMIT_BYTES, "limit not on server"

        # 2. Delete the key (simulates the server dying / key lost).
        status, _ = req("DELETE", "/access-keys/%s" % key_id)
        assert status == 204, "delete failed: %s" % status
        status, listing = req("GET", "/access-keys")
        assert all(k["id"] != key_id for k in listing["accessKeys"]), "key still listed after delete"

        # 3. Restore with the SAME password.
        status, restored = req("POST", "/access-keys", {"name": NAME, "password": PASSWORD})
        assert status == 201, "restore create failed: %s" % status
        restored_url = restored["accessUrl"]
        restored_id = restored["id"]
        print("restored id=%s url=%s" % (restored_id, restored_url))
        status, _ = req("PUT", "/access-keys/%s/data-limit" % restored_id, {"limit": {"bytes": LIMIT_BYTES}})
        assert status == 204, "restore set limit failed: %s" % status

        # 4. The old link must work again: identical accessUrl.
        if restored_url != original_url:
            print("FAIL: restored link differs")
            print("  original: %s" % original_url)
            print("  restored: %s" % restored_url)
            return 1
        status, listing = req("GET", "/access-keys")
        listed = [k for k in listing["accessKeys"] if k["id"] == restored_id]
        assert len(listed) == 1 and listed[0]["dataLimit"]["bytes"] == LIMIT_BYTES, "limit missing after restore"

        print("PASS: restore recreates the identical link (old link works again)")
        return 0
    finally:
        proc.terminate()
        proc.wait(timeout=5)


if __name__ == "__main__":
    sys.exit(main())
