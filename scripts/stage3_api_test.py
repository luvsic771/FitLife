# -*- coding: utf-8 -*-
"""Stage 3 core API acceptance (QA only)."""
import json, os, time, urllib.error, urllib.request

API = "http://127.0.0.1:8081/api"
PASS = FAIL = 0


def req(method, path, data=None, token=None):
    body = json.dumps(data, ensure_ascii=False).encode() if data is not None else None
    h = {"Content-Type": "application/json; charset=UTF-8"}
    if token:
        h["Authorization"] = token
    r = urllib.request.Request(API + path, data=body, headers=h, method=method)
    try:
        with urllib.request.urlopen(r, timeout=20) as resp:
            return json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try:
            return json.loads(raw)
        except Exception:
            return {"code": e.code, "message": raw[:120]}


def check(name, ok, detail=""):
    global PASS, FAIL
    if ok:
        PASS += 1
        print("[PASS]", name, detail)
    else:
        FAIL += 1
        print("[FAIL]", name, detail)


def main():
    pwd = os.environ.get("QA_ACCEPT_PASSWORD", "")
    if not pwd:
        print("missing QA_ACCEPT_PASSWORD")
        return 1
    r = req("POST", "/user/login", {"username": "qa_accept", "password": pwd})
    check("登录", r.get("code") == 200, r.get("message"))
    t = r["data"]["token"]
    # cleanup active session
    active = req("GET", "/training-sessions/active", token=t).get("data")
    if active:
        sid = (active.get("session") or {}).get("id")
        if sid:
            req("POST", "/training-sessions/%d/interrupt" % sid, {"endReason": "test cleanup"}, t)
    actions = req("GET", "/action/list", token=t).get("data") or []
    action = [a for a in actions if a.get("isPublic") == 1][0]
    day = time.strftime("%Y-%m-%d")
    name = "S3验收-" + str(int(time.time()))
    r = req("POST", "/training-schedules", {"scheduleName": name, "scheduleDate": day,
            "items": [{"actionId": action["id"], "plannedSets": 2, "plannedReps": 10, "plannedWeight": 30}]}, t)
    check("创建具体日期安排", r.get("code") == 200, r.get("message"))
    sid = r["data"]["id"]
    check("计划组自动生成", r["data"].get("totalPlanSets") == 2, str(r["data"].get("totalPlanSets")))
    r = req("POST", "/training-sessions", {"scheduleId": sid}, t)
    check("开始训练", r.get("code") == 200, r.get("message"))
    sess = r["data"]["session"]["id"]
    D = req("GET", "/training-sessions/%d" % sess, token=t).get("data") or {}
    sets = D["actions"][0]["sets"]
    check("会话加载计划组尝试", len(sets) == 2, str(len(sets)))
    r = req("POST", "/training-sessions/%d/sets/%d/complete" % (sess, sets[0]["id"]),
            {"actualWeight": 30, "actualReps": 10}, t)
    check("完成逐组", r.get("code") == 200, r.get("message"))
    r = req("PATCH", "/training-sessions/%d/sets/%d/actual" % (sess, sets[0]["id"]),
            {"actualWeight": 32, "actualReps": 9, "expectedVersion": 0}, t)
    check("纠错有效完成数据", r.get("code") == 200, r.get("message"))
    r = req("POST", "/training-sessions/%d/sets/%d/skip" % (sess, sets[1]["id"]), None, t)
    check("本次跳过", r.get("code") == 200, r.get("message"))
    r = req("POST", "/training-sessions/%d/finish" % sess, {"note": "验收"}, t)
    check("正常结束", r.get("code") == 200, r.get("message"))
    r = req("GET", "/training-schedules/%d" % sid, token=t)
    ps = r["data"]["planSummary"]
    check("本次跳过仍剩余", ps["remainingPlanSets"] == 1 and ps["completedPlanSets"] == 1, str(ps))
    # start second session; skip remains pending, then abandon
    r = req("POST", "/training-sessions", {"scheduleId": sid}, t)
    check("多会话再次开始", r.get("code") == 200, r.get("message"))
    sess2 = r["data"]["session"]["id"]
    D2 = req("GET", "/training-sessions/%d" % sess2, token=t).get("data") or {}
    sets2 = D2["actions"][0]["sets"]
    r = req("POST", "/training-sessions/%d/sets/%d/abandon" % (sess2, sets2[0]["id"]), None, t)
    check("永久放弃", r.get("code") == 200, r.get("message"))
    r = req("POST", "/training-sessions/%d/interrupt" % sess2, {"endReason": "验收"}, t)
    check("中断训练", r.get("code") == 200, r.get("message"))
    r = req("GET", "/training-schedules/%d" % sid, token=t)
    ps = r["data"]["planSummary"]
    check("放弃不计完成", ps["abandonedPlanSets"] == 1 and ps["completedPlanSets"] == 1, str(ps))
    # body / reminder / today / profile
    check("体重录入", req("POST", "/body-weights", {"weight": 68.5, "recordDate": day}, t).get("code") == 200)
    check("体重查询", req("GET", "/body-weights", token=t).get("code") == 200)
    check("提醒创建", req("POST", "/reminders", {"title": "验收提醒", "remindTime": day + " 19:00:00"}, t).get("code") == 200)
    check("今日首页", req("GET", "/today/overview", token=t).get("code") == 200)
    check("训练档案", req("GET", "/user/training-profile", token=t).get("code") == 200)
    # isolation: unauthenticated
    check("未登录拦截", req("GET", "/training-schedules").get("code") == 401)
    # cleanup schedule body/reminder optional logical delete
    req("DELETE", "/training-schedules/%d" % sid, token=t)
    print("\n=== STAGE3 API SUMMARY: %d passed, %d failed ===" % (PASS, FAIL))
    return 0 if FAIL == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
