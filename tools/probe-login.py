import json
import urllib.error
import urllib.request

BASE = "http://localhost:8090"


def post(path, body):
    d = json.dumps(body).encode()
    r = urllib.request.Request(BASE + path, data=d, method="POST")
    r.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(r, timeout=10) as x:
            return x.status, json.loads(x.read().decode("utf-8", "replace"))
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try:
            return e.code, json.loads(raw)
        except json.JSONDecodeError:
            return e.code, {"_raw": raw[:200]}


for u in ["s_wangze", "s_hanxue", "s_lipeng", "t_liuwei", "labadmin2", "admin"]:
    st, js = post("/api/auth/login", {"username": u, "password": "Lab@123456"})
    data = js.get("data") if isinstance(js, dict) else None
    has_token = bool(data and data.get("token"))
    roles = (data or {}).get("user", {}).get("roles") if data else None
    print("%-10s http=%s code=%s token=%s roles=%s msg=%s"
          % (u, st, js.get("code") if isinstance(js, dict) else None,
             has_token, roles, js.get("message") if isinstance(js, dict) else None))
