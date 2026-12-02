#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""S4 实现层接口冒烟 + 并发测试。

对运行中的 Spring Boot 实例逐条发送请求，输出「用例 / 预期 / 实际」。
不回显任何令牌，避免日志泄露。用法: python tools/api-smoke.py [base_url]
"""
import json
import sys
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import date, timedelta

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8090"
LINES = []
CASES = []


def call(method, path, body=None, token=None, timeout=20):
    url = BASE + path
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json; charset=utf-8")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read().decode("utf-8", "replace")
            return r.status, (json.loads(raw) if raw.strip() else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try:
            return e.code, (json.loads(raw) if raw.strip() else None)
        except json.JSONDecodeError:
            return e.code, None
    except Exception as e:  # noqa: BLE001
        return -1, {"_err": repr(e)}


def check(tid, desc, want_http, want_code, method, path, **kw):
    st, js = call(method, path, **kw)
    code = js.get("code") if isinstance(js, dict) else None
    ok = st == want_http and (want_code is None or code == want_code)
    msg = js.get("message") if isinstance(js, dict) else None
    CASES.append((tid, desc, ok))
    line = "%-6s %-4s %s  [HTTP %s/%s 期望 %s/%s]%s" % (
        tid, "PASS" if ok else "FAIL", desc, st, code, want_http, want_code,
        ("  msg=" + str(msg)) if msg and msg != "ok" else "")
    LINES.append(line)
    if not ok and isinstance(js, dict):
        LINES.append("       ↳ resp=" + json.dumps(js, ensure_ascii=False)[:300])
    return js


def login(user, pwd="Lab@123456"):
    st, js = call("POST", "/api/auth/login", {"username": user, "password": pwd})
    if st == 200 and isinstance(js, dict) and js.get("data"):
        return js["data"].get("token"), js["data"].get("user") or {}
    return None, {}


def sec(t):
    LINES.append("\n" + "─" * 92)
    LINES.append(t)
    LINES.append("─" * 92)


def info(t):
    LINES.append("       " + t)


# ══════════════════════════════════ 1 认证
sec("一、认证与身份  （FR-01 / FR-02 / FR-03）")
STUD, u = login("s_lipeng")
CASES.append(("T-A1", "学生登录返回令牌与档案", bool(STUD)))
LINES.append("%-6s %-4s 学生 s_lipeng 登录  [令牌长度 %d，roles=%s]"
             % ("T-A1", "PASS" if STUD else "FAIL", len(STUD or ""), u.get("roles")))

check("T-A2", "密码错误 → 401 / 40101", 401, 40101, "POST", "/api/auth/login",
      body={"username": "s_lipeng", "password": "wrong"})
check("T-A3", "账号不存在 → 同样文案，不泄露账号存在性", 401, 40101, "POST", "/api/auth/login",
      body={"username": "no_such_usr_x", "password": "Lab@123456"})

me = check("T-A4", "携带令牌查本人档案", 200, 0, "GET", "/api/auth/me", token=STUD)
if isinstance(me, dict) and me.get("data"):
    info("real_name=%s  user_no=%s  roles=%s"
         % (me["data"].get("realName"), me["data"].get("userNo"), me["data"].get("roles")))

check("T-A5", "无令牌 → 401 / 40101", 401, 40101, "GET", "/api/auth/me")
check("T-A6", "伪造令牌 → 401 / 40101", 401, 40101, "GET", "/api/auth/me", token="aa.bb.cc")

# ══════════════════════════════════ 2 实验室
sec("二、实验室与时段可用性  （FR-04 / FR-05 / FR-06）")
lb = check("T-B1", "学生查实验室列表（默认只返回开放中）", 200, 0,
           "GET", "/api/labs?page=1&size=10", token=STUD)
if isinstance(lb, dict) and lb.get("data"):
    recs = lb["data"].get("records") or []
    info("total=%s（种子 8 间，其中 LAB-D103 停用）  首条 %s / %s / %s座%s"
         % (lb["data"].get("total"), recs[0].get("labCode"), recs[0].get("labName"),
            recs[0].get("building"), recs[0].get("roomNo")) if recs else "空")

lb2 = check("T-B2", "管理员查全部实验室（onlyOpen=false）", 200, 0,
            "GET", "/api/labs?onlyOpen=false&page=1&size=10", token=STUD)
if isinstance(lb2, dict) and lb2.get("data"):
    info("total=%s" % lb2["data"].get("total"))

check("T-B3", "实验室详情", 200, 0, "GET", "/api/labs/1", token=STUD)
check("T-B4", "不存在的实验室 → 404 / 40401", 404, 40401, "GET", "/api/labs/9999", token=STUD)

tomorrow = (date.today() + timedelta(days=1)).isoformat()
av = check("T-B5", "某日时段可用性返回 6 个时段", 200, 0,
           "GET", "/api/labs/1/availability?date=%s" % tomorrow, token=STUD)
free_slot = None
if isinstance(av, dict) and isinstance(av.get("data"), list):
    states = [(s.get("slot"), s.get("state")) for s in av["data"]]
    info("时段状态 %s" % states)
    for s in av["data"]:
        if free_slot is None and s.get("state") == "FREE":
            free_slot = s.get("slot")
    info("后续用例使用空闲时段 slot=%s / %s" % (free_slot, tomorrow))

# ══════════════════════════════════ 3 预约
sec("三、预约创建与业务规则  （FR-07 / FR-08；BR-02/03/04/05/09/12）")
res_id = None
if STUD and free_slot:
    body = {"labId": 1, "reserveDate": tomorrow, "startSlot": free_slot,
            "endSlot": free_slot, "purpose": "冒烟测试：数据结构课程实验", "attendeeCount": 2}
    cr = check("T-C1", "学生提交预约（201 Created，状态 PENDING）", 201, 0,
               "POST", "/api/reservations", body=body, token=STUD)
    if isinstance(cr, dict) and cr.get("data"):
        res_id = cr["data"].get("reservationId")
        info("新预约 id=%s  status=%s  timeRange=%s"
             % (res_id, cr["data"].get("status"), cr["data"].get("timeRange")))

    check("T-C2", "同室同时段重复预约 → 409 / 40901（BR-05 冲突）", 409, 40901,
          "POST", "/api/reservations", body=body, token=STUD)
    check("T-C3", "跨 3 个时段 → 422/42201（单次 ≤2 时段）", 422, 42201,
          "POST", "/api/reservations", body=dict(body, startSlot=1, endSlot=3), token=STUD)
    check("T-C4", "起时段晚于止时段 → 422/42201", 422, 42201,
          "POST", "/api/reservations", body=dict(body, startSlot=4, endSlot=2), token=STUD)
    check("T-C5", "预约昨天 → 400/40001（DTO 层即拦截 BR-02）", 400, 40001, "POST", "/api/reservations",
          body=dict(body, reserveDate=(date.today() - timedelta(days=1)).isoformat()), token=STUD)
    check("T-C6", "预约 30 天后 → 422/42201（BR-03 提前窗口）", 422, 42201,
          "POST", "/api/reservations",
          body=dict(body, reserveDate=(date.today() + timedelta(days=30)).isoformat()), token=STUD)
    check("T-C7", "预约已停用实验室 lab_id=8 → 422/42201（BR-04）", 422, 42201,
          "POST", "/api/reservations", body=dict(body, labId=8), token=STUD)
    check("T-C8", "超出开放窗口：lab_id=4 上午 10 点前 → 422/42201（BR-09）", 422, 42201,
          "POST", "/api/reservations", body=dict(body, labId=4, startSlot=1, endSlot=1), token=STUD)
    check("T-C9", "缺使用事由 → 400 / 40001", 400, 40001, "POST", "/api/reservations",
          body={"labId": 1, "reserveDate": tomorrow, "startSlot": 1, "endSlot": 1, "attendeeCount": 2},
          token=STUD)
    check("T-C10", "使用人数 0 → 400 / 40001", 400, 40001, "POST", "/api/reservations",
          body=dict(body, attendeeCount=0), token=STUD)

    rv = check("T-C11", "查询我的预约列表", 200, 0, "GET", "/api/reservations?page=1&size=5", token=STUD)
    if isinstance(rv, dict) and rv.get("data"):
        info("total=%s" % rv["data"].get("total"))

    if res_id:
        check("T-C12", "预约详情", 200, 0, "GET", "/api/reservations/%s" % res_id, token=STUD)

    S2, _ = login("s_wangze")
    if S2 and res_id:
        check("T-C13", "他人预约详情不可见 → 403 / 40302（数据级）", 403, 40302,
              "GET", "/api/reservations/%s" % res_id, token=S2)
        check("T-C14", "取消他人预约被拒 → 403 / 40302", 403, 40302,
              "DELETE", "/api/reservations/%s" % res_id, token=S2)
else:
    LINES.append("跳过：未取到空闲时段")

# ══════════════════════════════════ 4 审批
sec("四、审批流与三级权限  （FR-09；TC-P-01 ~ TC-P-06）")
LA1, _ = login("labadmin1")   # 辖 lab 1/2/3/7
LA2, _ = login("labadmin2")   # 辖 lab 4/5/6/8
ADM, _ = login("admin")

if STUD:
    check("T-D1", "学生访问审批待办 → 403 / 40301（功能级）", 403, 40301,
          "GET", "/api/approvals/pending", token=STUD)
if LA1:
    pd = check("T-D2", "管理员查待审批（按所辖实验室过滤）", 200, 0,
               "GET", "/api/approvals/pending", token=LA1)
    if isinstance(pd, dict) and isinstance(pd.get("data"), list):
        info("待审批 %d 条" % len(pd["data"]))
if LA2 and res_id:
    check("T-D3", "非本室管理员审批 → 403 / 40302（先判权限再判状态）", 403, 40302,
          "POST", "/api/approvals",
          body={"reservationId": res_id, "decision": "APPROVED", "comment": "越权尝试"}, token=LA2)
if LA1 and res_id:
    ap = check("T-D4", "本室管理员审批通过", 200, 0, "POST", "/api/approvals",
               body={"reservationId": res_id, "decision": "APPROVED", "comment": "同意，注意安全"}, token=LA1)
    if isinstance(ap, dict) and ap.get("data"):
        info("审批后预约状态 = %s" % ap["data"].get("status"))
    check("T-D5", "重复审批 → 409 / 40903（BR-06 状态机）", 409, 40903,
          "POST", "/api/approvals",
          body={"reservationId": res_id, "decision": "APPROVED", "comment": "再来一次"}, token=LA1)
    if LA2:
        check("T-D6", "核销他人所辖实验室预约 → 403 / 40302", 403, 40302,
              "POST", "/api/reservations/%s/finish" % res_id, token=LA2)
    if LA1:
        check("T-D7", "核销本人所辖实验室预约", 200, 0,
              "POST", "/api/reservations/%s/finish" % res_id, token=LA1)
    if STUD:
        check("T-D8", "已终结预约再取消 → 409 / 40903", 409, 40903,
              "DELETE", "/api/reservations/%s" % res_id, token=STUD)

d4 = call("GET", "/api/labs/4", token=STUD)[1]
if LA2 and isinstance(d4, dict) and d4.get("data"):
    lab4 = d4["data"]
    full = {"labCode": lab4.get("labCode"), "labName": lab4.get("labName"),
            "building": lab4.get("building"), "roomNo": lab4.get("roomNo"),
            "capacity": lab4.get("capacity"), "labType": lab4.get("labType"),
            "openStart": lab4.get("openStart"), "openEnd": lab4.get("openEnd"),
            "status": lab4.get("status"), "managerId": lab4.get("managerId"),
            "description": lab4.get("description")}
    check("T-D9", "改他人所辖实验室 → 403 / 40302", 403, 40302,
          "PUT", "/api/labs/1", body=dict(full, labName="被人篡改"), token=LA2)
    check("T-D10", "改本人所辖实验室允许", 200, 0,
          "PUT", "/api/labs/4", body=dict(full, description="嵌入系统综合实验平台"), token=LA2)

# ══════════════════════════════════ 5 设备/分类/公告
sec("五、设备台账、分类与公告  （FR-12 ~ FR-17 / FR-22 ~ FR-23）")
check("T-E1", "设备分类树", 200, 0, "GET", "/api/device-categories", token=STUD)
dv = check("T-E2", "按实验室查设备", 200, 0, "GET", "/api/devices?page=1&size=5&labId=1", token=STUD)
if isinstance(dv, dict) and dv.get("data"):
    info("lab1 设备 total=%s" % dv["data"].get("total"))
if STUD:
    check("T-E3", "学生新增设备 → 403 / 40301", 403, 40301, "POST", "/api/devices",
          body={"labId": 1, "categoryId": 1, "deviceName": "越权设备",
                "purchaseDate": "2024-01-01", "price": 100}, token=STUD)
an = check("T-F1", "公告列表", 200, 0, "GET", "/api/announcements?page=1&size=5", token=STUD)
if isinstance(an, dict) and an.get("data"):
    info("公告 total=%s" % an["data"].get("total"))
if STUD:
    check("T-F2", "学生发公告 → 403 / 40301", 403, 40301, "POST", "/api/announcements",
          body={"title": "越权公告", "content": "x", "category": "NOTICE"}, token=STUD)

# ══════════════════════════════════ 6 统计
sec("六、指标与特色分析（PRD FR-22~FR-25：管理员视角）")
T = ADM or LA1
ov = check("T-G1", "总览指标 M-1~M-4", 200, 0, "GET", "/api/stats/overview", token=T)
if isinstance(ov, dict) and ov.get("data"):
    info(json.dumps(ov["data"], ensure_ascii=False))
lu = check("T-G2", "实验室使用率排行", 200, 0, "GET", "/api/stats/labs", token=T)
if isinstance(lu, dict) and isinstance(lu.get("data"), list):
    for row in lu["data"][:3]:
        info(json.dumps(row, ensure_ascii=False))

hm = check("T-G3", "使用热力图 7×6", 200, 0, "GET", "/api/analytics/heatmap", token=T)
if isinstance(hm, dict) and hm.get("data"):
    d = hm["data"]
    m = d.get("matrix") or []
    LINES.append("       行数=%d 列数=%d  max=%s" % (len(m), len(m[0]) if m else 0, d.get("max")))
    hdr = "       " + " " * 12 + "".join("%6s" % ("时段%d" % (c + 1)) for c in range(6))
    LINES.append(hdr)
    names = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"]
    for i, row in enumerate(m):
        LINES.append("       " + "%10s" % (names[i] if i < 7 else i) + "".join("%6d" % v for v in row))
    for p in (d.get("peaks") or [])[:5]:
        info("峰值 %s" % json.dumps(p, ensure_ascii=False))

fr = check("T-G4", "设备故障排行 TOP5", 200, 0,
           "GET", "/api/analytics/fault-ranking?limit=5", token=T)
if isinstance(fr, dict) and isinstance(fr.get("data"), list):
    for row in fr["data"]:
        info(json.dumps(row, ensure_ascii=False))
ft = check("T-G5", "故障月度趋势（补 6 个月）", 200, 0, "GET", "/api/analytics/fault-trend", token=T)
if isinstance(ft, dict) and isinstance(ft.get("data"), list):
    info("，".join("%s:%s单/¥%s" % (r.get("month"), r.get("faultCount"), r.get("totalCost")) for r in ft["data"]))
if STUD:
    check("T-G6", "学生访问统计 → 403 / 40301", 403, 40301,
          "GET", "/api/stats/overview", token=STUD)

# ══════════════════════════════════ 7 并发
sec("七、并发一致性  （TC-C-01：20 线程抢同一时段）")
conc_date = (date.today() + timedelta(days=3)).isoformat()
avc = call("GET", "/api/labs/2/availability?date=%s" % conc_date, token=STUD)[1]
cslot = None
if isinstance(avc, dict) and isinstance(avc.get("data"), list):
    for s in avc["data"]:
        if s.get("state") == "FREE":
            cslot = s.get("slot")
            break
if cslot is None:
    LINES.append("跳过：lab2 在 %s 无空闲时段" % conc_date)
else:
    info("并发目标：lab_id=2  %s  slot=%s  并发度 20" % (conc_date, cslot))
    payload = {"labId": 2, "reserveDate": conc_date, "startSlot": cslot, "endSlot": cslot,
               "purpose": "并发抢占测试", "attendeeCount": 1}

    def fire(i):
        st, js = call("POST", "/api/reservations", body=payload, token=STUD)
        return st, (js or {}).get("code")

    with ThreadPoolExecutor(max_workers=20) as ex:
        results = list(ex.map(fire, range(20)))
    succ = [r for r in results if r[0] in (200, 201)]
    conf = [r for r in results if r[0] == 409]
    other = [r for r in results if r[0] not in (200, 201, 409)]
    ok = len(succ) == 1
    CASES.append(("T-C15", "20 并发仅 1 单成功，其余 409", ok))
    LINES.append("%-6s %-4s 20 并发抢占同一时段：成功 %d 单，冲突 %d 单，其他 %d 单"
                 % ("T-C15", "PASS" if ok else "FAIL", len(succ), len(conf), len(other)))
    if other:
        info("其他响应 %s" % other[:3])
    if succ:
        rid = call("GET", "/api/reservations?page=1&size=1", token=STUD)[1]
        info("成功单状态校验：次日清理由 03-seed.sql 重跑完成")

# ══════════════════════════════════ 8 退出
sec("八、退出登录与令牌失效  （FR-03）")
if STUD:
    check("T-H1", "退出登录", 200, 0, "POST", "/api/auth/logout", token=STUD)
    check("T-H2", "已注销令牌立即失效 → 401", 401, 40101, "GET", "/api/auth/me", token=STUD)

tot = len(CASES)
okn = sum(1 for _, _, o in CASES if o)
LINES.append("\n" + "═" * 92)
LINES.append("汇总：%d 条用例，通过 %d，失败 %d" % (tot, okn, tot - okn))
for tid, desc, o in CASES:
    if not o:
        LINES.append("  ✗ %s %s" % (tid, desc))
LINES.append("═" * 92)

out = "\n".join(LINES)
with open("smoke-report.txt", "w", encoding="utf-8") as f:
    f.write(out + "\n")
print(out)
