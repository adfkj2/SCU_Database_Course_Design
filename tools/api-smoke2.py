#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""补充模块冒烟：报修闭环 / 违规记录 / 用户管理。"""
import json
import sys
import urllib.error
import urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8090"
C = []


def call(method, path, body=None, token=None):
    data = json.dumps(body, ensure_ascii=False).encode() if body is not None else None
    r = urllib.request.Request(BASE + path, data=data, method=method)
    r.add_header("Content-Type", "application/json; charset=utf-8")
    if token:
        r.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(r, timeout=20) as x:
            raw = x.read().decode("utf-8", "replace")
            return x.status, (json.loads(raw) if raw.strip() else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try:
            return e.code, (json.loads(raw) if raw.strip() else None)
        except json.JSONDecodeError:
            return e.code, None


def ck(tid, desc, wh, wc, m, p, **kw):
    st, js = call(m, p, **kw)
    code = js.get("code") if isinstance(js, dict) else None
    ok = st == wh and (wc is None or code == wc)
    C.append((tid, desc, ok))
    msg = js.get("message") if isinstance(js, dict) else None
    print("%-6s %-4s %s  [HTTP %s/%s 期望 %s/%s]%s"
          % (tid, "PASS" if ok else "FAIL", desc, st, code, wh, wc,
             ("  msg=" + str(msg)) if msg and msg != "ok" else ""))
    if not ok and isinstance(js, dict):
        print("       ↳ " + json.dumps(js, ensure_ascii=False)[:260])
    return js


def login(u, pw="Lab@123456"):
    st, js = call("POST", "/api/auth/login", {"username": u, "password": pw})
    return (js["data"]["token"] if st == 200 and js.get("data") else None)


print("\n══ 九、设备报修闭环  （FR-18 / FR-19）══")
S = login("s_lipeng")
LA1 = login("labadmin1")
LA2 = login("labadmin2")
ADM = login("admin")

# 找一台 lab1 的完好设备
devs = call("GET", "/api/devices?page=1&size=20&labId=1&status=NORMAL", token=S)[1]
dev_id = None
if isinstance(devs, dict) and devs.get("data", {}).get("records"):
    dev_id = devs["data"]["records"][0]["deviceId"]
    print("       选用设备 device_id=%s %s" % (dev_id, devs["data"]["records"][0]["deviceName"]))

body = {"deviceId": dev_id, "faultType": "HARDWARE", "faultDesc": "开机无显示，疑似显卡故障"}
rp = ck("T-I1", "学生报修 → 201 生成 REPORTED 工单", 201, 0, "POST", "/api/maintenances", body=body, token=S)
mid = rp["data"]["maintenanceId"] if isinstance(rp, dict) and rp.get("data") else None
if mid:
    print("       工单 id=%s status=%s" % (mid, rp["data"].get("status")))
dv2 = call("GET", "/api/devices?page=1&size=1&keyword=DEV-2023-0001", token=S)[1]
dev_status = None
if isinstance(dv2, dict) and dv2.get("data", {}).get("records"):
    dev_status = dv2["data"]["records"][0]["status"]
ok = dev_status == "MAINTENANCE"
C.append(("T-I1b", "报修后设备状态由触发器置为 MAINTENANCE", ok))
print("%-6s %-4s 报修后设备状态 = %s（期望 MAINTENANCE）"
      % ("T-I1b", "PASS" if ok else "FAIL", dev_status))

ck("T-I2", "同一设备重复报修被拒 → 409 / 40902", 409, 40902, "POST", "/api/maintenances",
   body=body, token=S)
ck("T-I3", "查询报修列表（学生只见本人）", 200, 0, "GET", "/api/maintenances?page=1&size=5", token=S)
ck("T-I4", "学生派单被拒 → 403 / 40301", 403, 40301,
   "PUT", "/api/maintenances/%s/assign" % mid, body={}, token=S)
ck("T-I5", "未派单直接结单 → 409 / 40903", 409, 40903,
   "PUT", "/api/maintenances/%s/finish" % mid, body={"cost": 100}, token=LA1)
ck("T-I6", "非本室管理员派单 → 403 / 40302", 403, 40302,
   "PUT", "/api/maintenances/%s/assign" % mid, body={}, token=LA2)
asg = ck("T-I7", "本室管理员派单 → PROCESSING", 200, 0,
         "PUT", "/api/maintenances/%s/assign" % mid, body={}, token=LA1)
if isinstance(asg, dict) and asg.get("data"):
    print("       status=%s handler=%s" % (asg["data"].get("status"), asg["data"].get("handlerName")))
fin = ck("T-I8", "结单并写入费用 → DONE", 200, 0,
         "PUT", "/api/maintenances/%s/finish" % mid, body={"cost": 320.5}, token=LA1)
if isinstance(fin, dict) and fin.get("data"):
    d = fin["data"]
    print("       status=%s cost=%s fixHours=%s finishTime=%s"
          % (d.get("status"), d.get("cost"), d.get("fixHours"), d.get("finishTime")))
dv3 = call("GET", "/api/devices?page=1&size=1&keyword=DEV-2023-0001", token=S)[1]
dev_status2 = None
if isinstance(dv3, dict) and dv3.get("data", {}).get("records"):
    dev_status2 = dv3["data"]["records"][0]["status"]
ok = dev_status2 == "NORMAL"
C.append(("T-I8b", "结单后设备状态由触发器恢复 NORMAL", ok))
print("%-6s %-4s 结单后设备状态 = %s（期望 NORMAL）"
      % ("T-I8b", "PASS" if ok else "FAIL", dev_status2))

ck("T-I9", "已完成工单再结单 → 409 / 40903", 409, 40903,
   "PUT", "/api/maintenances/%s/finish" % mid, body={"cost": 1}, token=LA1)

print("\n══ 十、违规记录与自动停用  （FR-20 / BR-07）══")
ck("T-J1", "学生记录违规被拒 → 403 / 40301", 403, 40301, "POST", "/api/violations",
   body={"userId": 8, "type": "NO_SHOW", "points": 1}, token=S)
ck("T-J2", "学生只能查看本人违规", 200, 0, "GET", "/api/violations?page=1&size=5", token=S)

# 新建一个 0 分账号，逐步验证 1→2→3 与"满 3 分自动停用"（BUG-02 回归）
_suf = "".join(__import__("random").choice("abcdefghijklmnopqrstuvwxyz0123456789") for _ in range(5))
fresh = {"username": "s_vio_" + _suf, "password": "Vio@123456", "realName": "违规回归账号",
         "userNo": "V9" + _suf.upper(), "email": "vio_%s@stu.scu.edu.cn" % _suf, "roles": ["STUDENT"]}
fu = call("POST", "/api/users", body=fresh, token=ADM)[1]
uid = fu["data"]["userId"] if isinstance(fu, dict) and fu.get("data") else None
print("       回归账号 id=%s（初始 0 分）" % uid)

expect = [(1, 1, 1), (2, 2, 1), (3, 3, 0)]   # (第n次, 期望累计分, 期望状态)
for n, want_cnt, want_status in expect:
    js = ck("T-J3.%d" % n, "第 %d 次记违规（每次 1 分）" % n, 201, 0, "POST", "/api/violations",
            body={"userId": uid, "type": "NO_SHOW", "description": "预约后未到实验 %d" % n,
                  "points": 1}, token=LA1)
    if isinstance(js, dict) and js.get("data"):
        got_cnt = js["data"].get("userViolationCount")
        got_status = js["data"].get("userStatus")
        ok = got_cnt == want_cnt and got_status == want_status
        C.append(("T-J3.%db" % n, "累计分/状态 = %s/%s" % (want_cnt, want_status), ok))
        print("%-6s %-4s 累计扣分=%s（期望 %s） 账号状态=%s（期望 %s）"
              % ("T-J3.%db" % n, "PASS" if ok else "FAIL", got_cnt, want_cnt, got_status, want_status))

after = call("GET", "/api/users?keyword=" + fresh["userNo"], token=ADM)[1]
if isinstance(after, dict) and after.get("data", {}).get("records"):
    r = after["data"]["records"][0]
    ok = r["violationCount"] == 3 and r["status"] == 0
    C.append(("T-J4", "满 3 分自动停用（触发器）", ok))
    print("%-6s %-4s 满 3 分后：violationCount=%s status=%s（期望 3 / 0）"
          % ("T-J4", "PASS" if ok else "FAIL", r["violationCount"], r["status"]))
st, js = call("POST", "/api/auth/login", {"username": fresh["username"], "password": "Vio@123456"})
ok = st == 403
C.append(("T-J5", "被停用账号无法登录", ok))
print("%-6s %-4s 停用后登录：HTTP %s / code %s（期望 403）"
      % ("T-J5", "PASS" if ok else "FAIL", st, js.get("code") if isinstance(js, dict) else None))

print("\n══ 十一、用户与角色管理  （U-01 ~ U-04）══")
import random, string
SUF = "".join(random.choice(string.ascii_lowercase + string.digits) for _ in range(5))
ck("T-K1", "非系统管理员查用户列表 → 403 / 40301", 403, 40301,
   "GET", "/api/users?page=1&size=5", token=LA1)
us = ck("T-K2", "系统管理员查用户列表", 200, 0, "GET", "/api/users?page=1&size=5", token=ADM)
if isinstance(us, dict) and us.get("data"):
    print("       total=%s 首条 roles=%s" % (us["data"].get("total"),
                                           (us["data"]["records"] or [{}])[0].get("roles")))
ck("T-K3", "角色字典", 200, 0, "GET", "/api/users/roles", token=ADM)
newu = {"username": "t_smoke_" + SUF, "password": "Smoke@123456", "realName": "冒烟测试账号",
        "userNo": "T" + SUF.upper(), "email": "smoke_%s@scu.edu.cn" % SUF, "dept": "计算机学院",
        "roles": ["LAB_ADMIN"]}
cr = ck("T-K4", "管理员新建账号并授予 LAB_ADMIN", 201, 0, "POST", "/api/users", body=newu, token=ADM)
nid = cr["data"]["userId"] if isinstance(cr, dict) and cr.get("data") else None
if nid:
    print("       新账号 id=%s roles=%s" % (nid, cr["data"].get("roles")))
ck("T-K5", "用户名重复 → 409 / 40902", 409, 40902, "POST", "/api/users", body=newu, token=ADM)
ck("T-K6", "停用自己 → 403/422 自我保护", 422, 42201,
   "PUT", "/api/users/1/status", body={"status": 0}, token=ADM)
ck("T-K7", "停用新建账号", 200, 0, "PUT", "/api/users/%s/status" % nid, body={"status": 0}, token=ADM)
st, js = call("POST", "/api/auth/login", {"username": newu["username"], "password": "Smoke@123456"})
ok = st == 403
C.append(("T-K8", "新账号停用后无法登录", ok))
print("%-6s %-4s 停用后登录：HTTP %s（期望 403）" % ("T-K8", "PASS" if ok else "FAIL", st))
ck("T-K9a", "路径参数类型错误 → 400/40001（不应报 500）", 400, 40001,
   "PUT", "/api/users/abc/status", body={"status": 0}, token=ADM)
ck("T-K9", "重置密码", 200, 0, "PUT", "/api/users/%s/password" % nid,
   body={"password": "NewPass@2026"}, token=ADM)

tot = len(C)
okn = sum(1 for _, _, o in C if o)
print("\n" + "═" * 78)
print("补充模块汇总：%d 条，通过 %d，失败 %d" % (tot, okn, tot - okn))
for tid, desc, o in C:
    if not o:
        print("  ✗ %s %s" % (tid, desc))
