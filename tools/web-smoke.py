import json
import sys
import urllib.request
import urllib.error

base = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:5173"


def get(path):
    try:
        with urllib.request.urlopen(base + path, timeout=15) as r:
            return r.status, r.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "replace")
    except Exception as e:
        return -1, repr(e)

st, body = get("/")
has_app = '<div id="app">' in body
has_entry = "/src/main.js" in body
print("GET /            ->", st, "| 含 #app 挂载点:", has_app, "| 含入口脚本:", has_entry)
st2, body2 = get("/src/main.js")
print("GET /src/main.js ->", st2, "| 字节:", len(body2))
st3, body3 = get("/api/labs?page=1&size=2")
try:
    payload = json.loads(body3)
except ValueError:
    payload = None
code = payload.get("code") if isinstance(payload, dict) else None
proxied = (st3, code) == (401, 40101)
print("GET /api/labs    ->", st3, "| 代理到后端:", proxied, "| 业务码:", code)
sys.exit(0 if st == 200 and has_app and has_entry and st2 == 200 and body2 and proxied else 1)
