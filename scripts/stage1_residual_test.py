# -*- coding: utf-8 -*-
"""Stage 1 residual verifications: B-06 logical delete, B-07 ownership, charset read-only."""
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "http://127.0.0.1:8081/api"
MYSQL = r"D:\database\mysql-5.6.21-winx64\bin\mysql.exe"
PASS = os.environ.get("QA_TEST_PASSWORD", "qa_test_password")
results = []


def req(method, path, data=None, token=None):
    url = urllib.parse.quote(BASE + path, safe=":/?=&")
    body = json.dumps(data, ensure_ascii=False).encode() if data is not None else None
    headers = {"Content-Type": "application/json; charset=UTF-8"}
    if token:
        headers["Authorization"] = token
    r = urllib.request.Request(url, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(r, timeout=20) as resp:
            return json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        try:
            return json.loads(e.read().decode())
        except Exception:
            return {"code": e.code, "message": "HTTP " + str(e.code)}


def check(name, ok, detail=""):
    results.append((name, ok, detail))
    print(("[PASS] " if ok else "[FAIL] ") + name + ((" :: " + str(detail)) if detail else ""))
    return ok


def ensure_user(u):
    req("POST", "/user/register", {"username": u, "password": PASS, "nickname": u})
    return req("POST", "/user/login", {"username": u, "password": PASS})


def mysql_scalar(sql):
    out = subprocess.run([MYSQL, "-h", "127.0.0.1", "-P", "3306", "-u", "root", "-p" + os.environ.get("DB_PASSWORD", ""),
                          "-D", "fitness_management_qa", "-N", "-B", "-e", sql],
                         capture_output=True, text=True, encoding="utf-8", errors="replace")
    return out.stdout.strip()


def main():
    suffix = str(int(time.time()))[-6:]
    ra = ensure_user("res_a_" + suffix)
    rb = ensure_user("res_b_" + suffix)
    if not (check("用户A登录", ra.get("code") == 200) and check("用户B登录", rb.get("code") == 200)):
        return 1
    ta, tb = ra["data"]["token"], rb["data"]["token"]
    actions = req("GET", "/action/list", token=ta).get("data") or []
    public = [a for a in actions if a.get("isPublic") == 1]
    a1 = public[0]

    # ---------- B-06 逻辑删除 ----------
    r = req("POST", "/training-schedules", {"scheduleName": "B06-" + suffix, "startDate": "2026-11-16",
                                            "endDate": "2026-11-22", "periodWeeks": 1,
                                            "items": [{"actionId": a1["id"], "trainingDay": 1,
                                                       "plannedSets": 3, "plannedReps": 10,
                                                       "plannedWeight": 10}]}, ta)
    sid = (r.get("data") or {}).get("id")
    check("B-06 创建待删除安排", r.get("code") == 200 and sid, r.get("message"))
    r = req("DELETE", "/training-schedules/" + str(sid), token=ta)
    check("B-06 删除接口成功", r.get("code") == 200)
    s_deleted = mysql_scalar("SELECT deleted FROM t_training_schedule WHERE id=%d" % sid)
    i_deleted = mysql_scalar("SELECT COUNT(*) FROM t_training_schedule_item WHERE schedule_id=%d AND deleted=0" % sid)
    check("B-06 安排为逻辑删除(deleted=1)", s_deleted == "1", s_deleted)
    check("B-06 明细同步逻辑删除", i_deleted == "0", "active_items=" + i_deleted)

    # ---------- B-07 目标归属 ----------
    r = req("POST", "/goal/create", {"title": "B07目标-" + suffix, "type": "weight",
                                     "targetValue": 100, "currentValue": 10}, ta)
    gid = (r.get("data") or {}).get("id")
    check("B-07 创建目标", r.get("code") == 200 and gid)
    r = req("DELETE", "/goal/delete/" + str(gid), token=tb)
    check("B-07 用户B不能删除A目标", r.get("code") == 403, r.get("message"))
    r = req("PUT", "/goal/progress/%d?currentValue=20" % gid, token=tb)
    check("B-07 用户B不能修改A目标进度", r.get("code") == 403, r.get("message"))
    r = req("PUT", "/goal/progress/%d?currentValue=20" % gid, token=ta)
    check("B-07 本人可修改目标进度", r.get("code") == 200, r.get("message"))
    r = req("DELETE", "/goal/delete/" + str(gid), token=ta)
    check("B-07 本人可删除目标", r.get("code") == 200)

    # ---------- B-07 动作可见性 ----------
    r = req("POST", "/action/create", {"name": "B07私有动作-" + suffix, "category": "力量训练",
                                       "muscleGroup": "胸部", "equipment": "哑铃"}, ta)
    private_action = r.get("data") or {}
    check("B-07 创建私有动作", r.get("code") == 200 and private_action.get("id"))
    r = req("POST", "/training-schedules", {"scheduleName": "越权动作-" + suffix,
                                            "startDate": "2026-11-16", "endDate": "2026-11-22",
                                            "items": [{"actionId": private_action.get("id"),
                                                       "trainingDay": 1}]}, tb)
    check("B-07 用户B不能使用A私有动作", r.get("code") == 400, r.get("message"))

    # ---------- B-07 记录/会话归属 ----------
    r = req("POST", "/training-schedules", {"scheduleName": "B07B安排-" + suffix,
                                            "startDate": "2026-11-16", "endDate": "2026-11-22",
                                            "items": [{"actionId": a1["id"], "trainingDay": 1,
                                                       "plannedSets": 2, "plannedReps": 10,
                                                       "plannedWeight": 10}]}, tb)
    bsid = (r.get("data") or {}).get("id")
    r = req("POST", "/record/create", {"actionId": a1["id"], "sets": 3, "reps": 10, "weight": 10,
                                       "recordDate": "2026-11-16", "scheduleId": bsid}, ta)
    check("B-07 用户A不能关联B的安排写记录", r.get("code") == 400, r.get("message"))
    r = req("POST", "/training-sessions", {"scheduleId": bsid, "sessionDate": "2026-11-16"}, ta)
    check("B-07 用户A不能用B安排开始训练", r.get("code") == 404, r.get("message"))

    r = req("POST", "/record/create", {"actionId": a1["id"], "sets": 3, "reps": 10, "weight": 10,
                                       "recordDate": "2026-11-16"}, ta)
    rid = (r.get("data") or {}).get("id")
    check("B-07 创建自有记录", r.get("code") == 200 and rid)
    r = req("DELETE", "/record/delete/" + str(rid), token=tb)
    check("B-07 用户B不能删除A记录", r.get("code") == 403, r.get("message"))
    r = req("PUT", "/record/update", {"id": rid, "sets": 99}, tb)
    check("B-07 用户B不能修改A记录", r.get("code") == 403, r.get("message"))

    # 清理
    req("DELETE", "/training-schedules/" + str(bsid), token=tb)
    req("DELETE", "/action/delete/" + str(private_action.get("id")), token=ta)

    failed = [x for x in results if not x[1]]
    print("\n=== SUMMARY: %d passed, %d failed ===" % (len(results) - len(failed), len(failed)))
    for name, _, detail in failed:
        print("FAILED:", name, detail)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
