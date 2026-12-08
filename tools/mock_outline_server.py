#!/usr/bin/env python3
"""Tiny mock Outline Management API server (Python stdlib only).

Used to test the KHP Outline Manager API layer without touching any real
server. Implements the confirmed v1 endpoints only:

  GET    /<SECRET>/server
  GET    /<SECRET>/access-keys
  POST   /<SECRET>/access-keys
  PUT    /<SECRET>/access-keys/<id>/name
  PUT    /<SECRET>/access-keys/<id>/data-limit
  DELETE /<SECRET>/access-keys/<id>/data-limit
  DELETE /<SECRET>/access-keys/<id>
  GET    /<SECRET>/metrics/transfer

Run:  python3 tools/mock_outline_server.py [port]
Then point the app at http://127.0.0.1:<port>/SECRET with "trust
self-signed" off (plain HTTP needs no trust mode). The secret path segment
is still required: any other first segment returns 404, like the real API.

No secrets are baked in: the secret is the literal string "SECRET" and the
key passwords are obviously fake ("test-password-...").
"""
import base64
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

SECRET = "SECRET"
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 18080

keys = {}
next_id = [0]
traffic = {}


def ss_url(key_id, name, password=None):
    method = "chacha20-ietf-poly1305"
    if password is None:
        password = "test-password-%s" % key_id
    userinfo = base64.urlsafe_b64encode(
        ("%s:%s" % (method, password)).encode()).decode().rstrip("=")
    tag = name.replace(" ", "%20")
    return "ss://%s@127.0.0.1:8388/?outline=1#%s" % (userinfo, tag)


def make_key(key_id, name, password=None):
    if password is None:
        password = "test-password-%s" % key_id
    return {
        "id": str(key_id),
        "name": name,
        "password": password,
        "port": 8388,
        "method": "chacha20-ietf-poly1305",
        "accessUrl": ss_url(key_id, name, password),
    }


# Seed two keys so the list is never empty.
for seed_name in ("Key 1", "Alice"):
    kid = next_id[0]
    next_id[0] += 1
    keys[str(kid)] = make_key(kid, seed_name)
    traffic[str(kid)] = 123456789 * (kid + 1)


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def _check_secret(self):
        parts = self.path.strip("/").split("/")
        if not parts or parts[0] != SECRET:
            self._send(404, {"code": "NotFound", "message": "wrong secret"})
            return None
        return parts[1:]

    def _send(self, code, obj=None):
        body = b"" if obj is None else json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if body:
            self.wfile.write(body)

    def _read_json(self):
        length = int(self.headers.get("Content-Length") or 0)
        if not length:
            return {}
        return json.loads(self.rfile.read(length) or b"{}")

    def do_GET(self):
        parts = self._check_secret()
        if parts is None:
            return
        if parts == ["server"]:
            self._send(200, {
                "name": "Mock Outline Server",
                "serverId": "mock-server-id",
                "metricsEnabled": True,
                "accessKeyDataLimit": None,
            })
        elif parts == ["access-keys"]:
            self._send(200, {"accessKeys": list(keys.values())})
        elif parts == ["metrics", "transfer"]:
            self._send(200, {"bytesTransferredByUserId": dict(traffic)})
        elif len(parts) == 2 and parts[0] == "access-keys":
            key = keys.get(parts[1])
            if key is None:
                self._send(404, {"code": "NotFound",
                                 "message": "Access key not found"})
            else:
                self._send(200, key)
        else:
            self._send(404, {"code": "NotFound", "message": "unknown path"})

    def do_POST(self):
        parts = self._check_secret()
        if parts is None:
            return
        if parts == ["access-keys"]:
            body = self._read_json()
            kid = next_id[0]
            next_id[0] += 1
            # v1.0.3: honour a requested password (like the real API) so
            # restore-with-the-same-password can be tested end to end.
            password = body.get("password") or None
            key = make_key(kid, body.get("name", ""), password)
            if isinstance(body.get("limit"), dict):
                key["dataLimit"] = {"bytes": body["limit"]["bytes"]}
            keys[str(kid)] = key
            traffic[str(kid)] = 0
            self._send(201, key)
        else:
            self._send(404, {"code": "NotFound", "message": "unknown path"})

    def do_PUT(self):
        parts = self._check_secret()
        if parts is None:
            return
        if len(parts) == 3 and parts[0] == "access-keys" and parts[2] == "name":
            key = keys.get(parts[1])
            if key is None:
                self._send(404, {"code": "NotFound",
                                 "message": "Access key not found"})
                return
            key["name"] = self._read_json().get("name", key["name"])
            key["accessUrl"] = ss_url(parts[1], key["name"], key["password"])
            self._send(204)
        elif len(parts) == 3 and parts[0] == "access-keys" and parts[2] == "data-limit":
            key = keys.get(parts[1])
            if key is None:
                self._send(404, {"code": "NotFound",
                                 "message": "Access key not found"})
                return
            key["dataLimit"] = self._read_json().get("limit")
            self._send(204)
        else:
            self._send(404, {"code": "NotFound", "message": "unknown path"})

    def do_DELETE(self):
        parts = self._check_secret()
        if parts is None:
            return
        if len(parts) == 3 and parts[0] == "access-keys" and parts[2] == "data-limit":
            key = keys.get(parts[1])
            if key is None:
                self._send(404, {"code": "NotFound",
                                 "message": "Access key not found"})
                return
            key.pop("dataLimit", None)
            self._send(204)
        elif len(parts) == 2 and parts[0] == "access-keys":
            if parts[1] not in keys:
                self._send(404, {"code": "NotFound",
                                 "message": "Access key not found"})
                return
            del keys[parts[1]]
            traffic.pop(parts[1], None)
            self._send(204)
        else:
            self._send(404, {"code": "NotFound", "message": "unknown path"})


if __name__ == "__main__":
    print("Mock Outline API on http://127.0.0.1:%d/%s" % (PORT, SECRET))
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
