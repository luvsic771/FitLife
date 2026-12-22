# -*- coding: utf-8 -*-
"""Stage 2 API + business tests (QA database only)."""
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "http://127.0.0.1:8081/api"
ACC_USER = "qa_accept"
ACC_PASS = os.environ.get("QA_ACCEPT_PASSWORD", "")
TEST_PASS = os.environ.get("QA_TEST_PASSWORD", "qa_test_password")
results = []


def req(method, path, data=None, token=None):
    url = urllib.parse.quote(BASE + path, safe=":/?=&")
    body = json.dumps(data, ensure_ascii=False).encode("utf-8") if data is not None else None
    headers = {"Content-Type": "application/json; charset=UTF-8"}
    if token:
        headers["Authorization"] = token
    request = urllib.request.Request(url, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=20) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        try:
            return json.loads(e.read().decode("utf-8"))
        except Exception:
            return {"code": e.code, "message": "HTTP " + str(e.code), "data": None}


def check(name, ok, detail=""):
    results.append((name, ok, detail))
    print(("[PASS] " if ok else "[FAIL] ") + name + ((" :: " + str(detail)) if detail else ""))
    return ok


def login(username, password):
    return req("POST", "/user/login", {"username": username, "password": password})


def ensure_user(username, password):
    req("POST", "/user/register", {"username": username, "password": password, "nickname": username})
    return login(username, password)


def main():
    if not ACC_PASS:
        print("请通过环境变量 QA_ACCEPT_PASSWORD 提供 QA 验收账号密码")
        return 1
    suffix = str(int(time.time()))[-6:]
    ua = "s2_a_" + suffix
    ub = "s2_b_" + suffix
    ra = ensure_user(ua, TEST_PASS)
    rb = ensure_user(ub, TEST_PASS)
    if not (check("测试用户A登录", ra.get("code") == 200) and check("测试用户B登录", rb.get("code") == 200)):
        return 1
    ta, tb = ra["data"]["token"], rb["data"]["token"]
    acc = login(ACC_USER, ACC_PASS)
    if not check("QA验收账号登录", acc.get("code") == 200, acc.get("message")):
        return 1

    actions = req("GET", "/action/list", token=ta).get("data") or []
    public_actions = [a for a in actions if a.get("isPublic") == 1]
    if len(public_actions) < 3:
        check("动作库可用", False, len(public_actions))
        return 1
    a1, a2, a3 = public_actions[0], public_actions[1], public_actions[2]

    start = "2026-11-16"  # Monday
    end = "2026-11-29"
    base_items = [
        {"actionId": a1["id"], "trainingDay": 1, "plannedSets": 2, "plannedReps": 10,
         "plannedWeight": 20.5, "sortOrder": 1},
        {"actionId": a2["id"], "trainingDay": 3, "plannedSets": 3, "plannedReps": 8,
         "plannedWeight": 10.0, "sortOrder": 2},
    ]
    schedule_name = "S2安排-" + suffix
    payload = {
        "scheduleName": schedule_name, "description": "阶段2测试安排", "trainingGoal": "增肌",
        "startDate": start, "endDate": end, "periodWeeks": 2, "weeklyFrequency": 2,
        "isPrimary": 1, "remark": "自动化测试", "items": base_items,
    }
    r = req("POST", "/training-schedules", payload, ta)
    sched = r.get("data") or {}
    sid = sched.get("id")
    check("创建训练安排（含明细）", r.get("code") == 200 and sid, r.get("message"))
    check("安排字段持久化", sched.get("periodWeeks") == 2 and sched.get("isPrimary") == 1
          and sched.get("status") == 1 and sched.get("itemCount") == 2, str(sched))
    check("创建安排中文回读", sched.get("scheduleName") == schedule_name)

    r = req("GET", "/training-schedules", token=ta)
    check("安排列表", r.get("code") == 200 and any(x["id"] == sid for x in (r.get("data") or [])))
    r = req("GET", "/training-schedules?status=1", token=ta)
    check("按状态筛选", r.get("code") == 200 and all(x["status"] == 1 for x in (r.get("data") or [])))
    r = req("GET", "/training-schedules/" + str(sid), token=ta)
    detail = r.get("data") or {}
    check("安排详情+明细+周视图", r.get("code") == 200 and len(detail.get("items") or []) == 2
          and len(detail.get("weeklyPlan") or []) == 7, str(len(detail.get("items") or [])))

    r = req("GET", "/training-schedules/calendar?startDate=2026-11-15&endDate=2026-11-21", token=ta)
    days = r.get("data") or []
    mon = [d for d in days if d["date"] == "2026-11-16"]
    check("周日历任务（周一）", r.get("code") == 200 and len(days) == 7 and mon and len(mon[0]["tasks"]) == 1,
          str(mon))
    r = req("GET", "/training-schedules/today", token=ta)
    check("今日任务接口", r.get("code") == 200)

    # 明细编辑
    item0 = (detail.get("items") or [])[0]
    r = req("PUT", "/training-schedules/%d/items/%d" % (sid, item0["id"]),
            {"actionId": item0["actionId"], "trainingDay": 2, "plannedSets": 4, "plannedReps": 12,
             "plannedWeight": 22.5, "sortOrder": 1}, ta)
    check("明细编辑", r.get("code") == 200 and r["data"].get("plannedSets") == 4, r.get("message"))
    r = req("POST", "/training-schedules/%d/items" % sid,
            {"actionId": a3["id"], "trainingDay": 5, "plannedSets": 3, "plannedReps": 10,
             "plannedWeight": 0, "sortOrder": 9}, ta)
    new_item = r.get("data") or {}
    check("明细新增", r.get("code") == 200 and new_item.get("id"), r.get("message"))
    r = req("GET", "/training-schedules/" + str(sid), token=ta)
    added = [x for x in ((r.get("data") or {}).get("items") or []) if x.get("id") == new_item.get("id")]
    check("明细新增持久化排序", bool(added) and added[0].get("sortOrder") == 9, str(added[:1]))
    r = req("PUT", "/training-schedules/%d/items/%d" % (sid, new_item.get("id")),
            {"actionId": a3["id"], "trainingDay": 5, "plannedSets": 3, "plannedReps": 10,
             "plannedWeight": 0, "sortOrder": 7}, ta)
    r = req("GET", "/training-schedules/" + str(sid), token=ta)
    added = [x for x in ((r.get("data") or {}).get("items") or []) if x.get("id") == new_item.get("id")]
    check("明细编辑持久化排序", bool(added) and added[0].get("sortOrder") == 7, str(added[:1]))
    r = req("DELETE", "/training-schedules/%d/items/%d" % (sid, new_item.get("id")), token=ta)
    check("明细删除", r.get("code") == 200)

    # 更新安排（整体明细替换为 2 条，训练日 1/3）
    upd = dict(payload)
    upd["scheduleName"] = schedule_name + "-改"
    upd["items"] = base_items
    r = req("PUT", "/training-schedules/" + str(sid), upd, ta)
    check("安排整体编辑", r.get("code") == 200 and r["data"].get("scheduleName", "").endswith("-改"), r.get("message"))

    # 复制
    r = req("POST", "/training-schedules/%d/copy" % sid, {"name": "S2副本-" + suffix}, ta)
    copy_id = (r.get("data") or {}).get("id")
    check("安排复制", r.get("code") == 200 and copy_id and copy_id != sid, r.get("message"))
    r = req("GET", "/training-schedules/" + str(copy_id), token=ta)
    check("副本明细独立", len((r.get("data") or {}).get("items") or []) == 2)

    # 生命周期（独立安排）
    r = req("POST", "/training-schedules", {"scheduleName": "S2生命周期-" + suffix,
                                            "startDate": start, "endDate": end, "periodWeeks": 1,
                                            "items": []}, ta)
    life_id = (r.get("data") or {}).get("id")
    check("创建生命周期安排", r.get("code") == 200 and life_id)
    r = req("POST", "/training-schedules/%d/pause" % life_id, token=ta)
    check("暂停", r.get("code") == 200 and r["data"].get("status") == 2, r.get("message"))
    r = req("POST", "/training-schedules/%d/resume" % life_id, token=ta)
    check("恢复", r.get("code") == 200 and r["data"].get("status") == 1)
    r = req("POST", "/training-schedules/%d/early-end" % life_id, token=ta)
    check("提前结束", r.get("code") == 200 and r["data"].get("status") == 3
          and r["data"].get("earlyEnd") == 1, r.get("message"))
    r = req("POST", "/training-schedules/%d/pause" % life_id, token=ta)
    check("非法状态流转被拒绝", r.get("code") == 409, r.get("message"))

    r = req("POST", "/training-schedules", {"scheduleName": "S2归档-" + suffix,
                                            "startDate": start, "endDate": end, "periodWeeks": 1,
                                            "items": []}, ta)
    arch_id = (r.get("data") or {}).get("id")
    r = req("POST", "/training-schedules/%d/archive" % arch_id, token=ta)
    check("归档", r.get("code") == 200 and r["data"].get("status") == 4)
    r = req("PUT", "/training-schedules/" + str(arch_id), {"scheduleName": "归档改名",
                                                           "startDate": start, "endDate": end,
                                                           "items": []}, ta)
    check("归档后不可编辑", r.get("code") == 409, r.get("message"))
    r = req("DELETE", "/training-schedules/" + str(arch_id), token=ta)
    check("归档安排可逻辑删除", r.get("code") == 200)

    # 主安排唯一
    r = req("POST", "/training-schedules", {"scheduleName": "S2主安排-" + suffix,
                                            "startDate": start, "endDate": end, "periodWeeks": 1,
                                            "isPrimary": 1, "items": []}, ta)
    third_id = (r.get("data") or {}).get("id")
    r = req("GET", "/training-schedules", token=ta)
    primaries = [x for x in (r.get("data") or []) if x.get("isPrimary") == 1]
    check("主安排唯一", len(primaries) == 1 and primaries[0]["id"] == third_id, str([p["id"] for p in primaries]))

    # 从模板生成安排（阶段1链路 + 阶段2字段）
    tpls = req("GET", "/training-templates?type=system", token=ta).get("data") or []
    r = req("POST", "/training-templates/%d/generate-schedule" % tpls[0]["id"],
            {"name": "S2模板安排-" + suffix, "startDate": start, "periodWeeks": 2}, ta)
    gen = r.get("data") or {}
    check("模板生成安排仍可用", r.get("code") == 200 and gen.get("scheduleId"), r.get("message"))
    r = req("GET", "/training-schedules/" + str(gen.get("scheduleId")), token=ta)
    gd = (r.get("data") or {}).get("schedule") or {}
    check("生成安排带周期/来源/目标", gd.get("periodWeeks") == 2 and gd.get("sourceTemplateId") == tpls[0]["id"]
          and gd.get("trainingGoal"), str(gd))

    # 训练会话：从安排开始（周一 = trainingDay 1；更新后的明细 day=1/3）
    r = req("POST", "/training-sessions", {"scheduleId": sid, "sessionDate": start}, ta)
    sess = r.get("data") or {}
    sess_id = (sess.get("session") or {}).get("id")
    check("从安排开始训练", r.get("code") == 200 and sess_id, r.get("message"))
    check("计划参数自动带入", len(sess.get("actions") or []) == 1
          and len((sess.get("actions") or [{}])[0].get("sets") or []) == 2, str(sess.get("totalSets")))
    action0 = (sess.get("actions") or [{}])[0]
    set0 = (action0.get("sets") or [{}])[0]
    check("逐组计划值", set0.get("plannedWeight") is not None and set0.get("plannedReps") == 10, str(set0))

    # 暂停/恢复
    r = req("POST", "/training-sessions/%d/pause" % sess_id, token=ta)
    check("会话暂停（paused=1）", r.get("code") == 200 and r.get("data", {}).get("paused") == 1, r.get("message"))
    time.sleep(2)
    r = req("POST", "/training-sessions/%d/resume" % sess_id, token=ta)
    check("会话恢复", r.get("code") == 200 and r.get("data", {}).get("paused") == 0)
    r = req("GET", "/training-sessions/" + str(sess_id), token=ta)
    check("暂停秒数累计", (r.get("data", {}).get("session", {}).get("pausedSeconds") or 0) >= 1,
          str((r.get("data", {}).get("session", {}) or {}).get("pausedSeconds")))

    # 保存逐组实际数据
    r = req("PUT", "/training-sessions/%d/sets/%d" % (sess_id, set0["id"]),
            {"sessionActionId": action0["id"], "actualWeight": 22.5, "actualReps": 10,
             "completed": 1, "note": "第一组"}, ta)
    check("逐组实际数据保存", r.get("code") == 200 and r["data"].get("completed") == 1, r.get("message"))
    r = req("GET", "/training-sessions/" + str(sess_id), token=ta)
    sd = r.get("data") or {}
    check("会话完成度更新", sd.get("completedSets") == 1 and sd.get("progress", 0) > 0, str(sd.get("progress")))
    r = req("GET", "/training-sessions/active", token=ta)
    check("进行中会话查询", r.get("code") == 200 and (r.get("data") or {}).get("session", {}).get("id") == sess_id)
    r = req("POST", "/training-sessions/%d/finish" % sess_id, {"note": "测试完成"}, ta)
    check("结束训练并汇总记录", r.get("code") == 200 and r.get("data", {}).get("recordCount") == 1, r.get("message"))
    r = req("PUT", "/training-sessions/%d/sets/%d" % (sess_id, set0["id"]),
            {"actualWeight": 30, "actualReps": 10, "completed": 1}, ta)
    check("结束后逐组不可修改", r.get("code") == 409, r.get("message"))

    r = req("GET", "/training-sessions", token=ta)
    check("会话历史列表", r.get("code") == 200 and any(x["id"] == sess_id for x in (r.get("data") or [])))

    r = req("GET", "/record/range?startDate=%s&endDate=%s" % (start, start), token=ta)
    recs = r.get("data") or []
    summary = [x for x in recs if x.get("sessionId") == sess_id]
    check("会话汇总写入训练记录", r.get("code") == 200 and len(summary) == 1, str(len(summary)))
    check("记录快照（动作/安排）", bool(summary) and summary[0].get("actionNameSnapshot")
          and summary[0].get("scheduleNameSnapshot"), str(summary[0] if summary else None))
    check("结束日边界包含当天", len(recs) >= 1, str(len(recs)))

    # 自由训练
    r = req("POST", "/training-sessions", {"sessionDate": start, "actionIds": [a1["id"]], "note": "自由训练"}, ta)
    free = r.get("data") or {}
    free_id = (free.get("session") or {}).get("id")
    check("自由训练开始（无需安排）", r.get("code") == 200 and free_id, r.get("message"))
    fa = (free.get("actions") or [{}])[0]
    fs = (fa.get("sets") or [{}])[0]
    r = req("PUT", "/training-sessions/%d/sets/%d" % (free_id, fs["id"]),
            {"sessionActionId": fa["id"], "actualWeight": 15.0, "actualReps": 12, "completed": 1}, ta)
    check("自由训练逐组保存", r.get("code") == 200)
    r = req("POST", "/training-sessions/%d/finish" % free_id, {}, ta)
    check("自由训练结束", r.get("code") == 200 and r.get("data", {}).get("recordCount") == 1)
    r = req("GET", "/record/range?startDate=%s&endDate=%s" % (start, start), token=ta)
    free_recs = [x for x in (r.get("data") or []) if x.get("sessionId") == free_id]
    check("自由训练记录无安排ID", bool(free_recs) and free_recs[0].get("scheduleId") is None
          and free_recs[0].get("sourceType") == 1, str(free_recs[:1]))

    # 删除安排保护
    r = req("DELETE", "/training-schedules/" + str(sid), token=ta)
    check("删除安排（逻辑）", r.get("code") == 200, r.get("message"))
    r = req("GET", "/training-schedules/" + str(sid), token=ta)
    check("删除后安排不可见", r.get("code") == 404, r.get("message"))
    r = req("GET", "/training-sessions/" + str(sess_id), token=ta)
    check("删除安排后会话仍可查", r.get("code") == 200, r.get("message"))
    r = req("GET", "/record/range?startDate=%s&endDate=%s" % (start, start), token=ta)
    keep = [x for x in (r.get("data") or []) if x.get("sessionId") == sess_id]
    check("删除安排后记录仍可查且保留名称快照", bool(keep) and keep[0].get("scheduleNameSnapshot"), str(keep[:1]))

    # 记录关联校验
    r = req("POST", "/record/create", {"actionId": a1["id"], "sets": 3, "reps": 10, "weight": 10,
                                       "recordDate": start, "scheduleId": gen.get("scheduleId"),
                                       "scheduleItemId": 999999}, ta)
    check("记录关联不属于安排的动作被拒绝", r.get("code") == 400, r.get("message"))
    r = req("POST", "/record/create", {"actionId": a1["id"], "sets": 3, "reps": 10, "weight": 10,
                                       "recordDate": start, "scheduleItemId": 1}, ta)
    check("只传安排动作ID被拒绝", r.get("code") == 400, r.get("message"))
    r = req("POST", "/record/create", {"actionId": 999999, "sets": 3, "reps": 10, "weight": 10,
                                       "recordDate": start}, ta)
    check("非法动作记录被拒绝", r.get("code") == 400, r.get("message"))

    # 用户隔离
    r = req("GET", "/training-schedules/" + str(third_id), token=tb)
    check("用户B不能查看A安排", r.get("code") in (403, 404), r.get("message"))
    r = req("PUT", "/training-schedules/" + str(third_id), {"scheduleName": "越权", "startDate": start,
                                                            "endDate": end, "items": []}, tb)
    check("用户B不能修改A安排", r.get("code") in (403, 404), r.get("message"))
    r = req("DELETE", "/training-schedules/" + str(third_id), token=tb)
    check("用户B不能删除A安排", r.get("code") in (403, 404), r.get("message"))
    r = req("GET", "/training-sessions/" + str(free_id), token=tb)
    check("用户B不能查看A会话", r.get("code") == 404, r.get("message"))
    r = req("POST", "/training-sessions", {"scheduleId": third_id, "sessionDate": start}, tb)
    check("用户B不能用A安排开始训练", r.get("code") in (403, 404), r.get("message"))

    # 非法输入
    r = req("POST", "/training-schedules", {"scheduleName": "非法动作-" + suffix, "startDate": start,
                                            "endDate": end, "items": [{"actionId": 999999, "trainingDay": 1}]}, ta)
    check("安排明细非法动作被拒绝", r.get("code") == 400, r.get("message"))
    r = req("POST", "/training-sessions", {"scheduleId": third_id, "sessionDate": "2026-11-22", "trainingDay": 2}, ta)
    check("无该训练日动作时开始被拒绝", r.get("code") == 409, r.get("message"))
    r = req("POST", "/training-sessions", {"sessionDate": start, "actionIds": []}, ta)
    check("自由训练未选动作被拒绝", r.get("code") == 400, r.get("message"))

    # 清理测试安排（逻辑删除）
    req("DELETE", "/training-schedules/" + str(copy_id), token=ta)
    req("DELETE", "/training-schedules/" + str(life_id), token=ta)
    req("DELETE", "/training-schedules/" + str(third_id), token=ta)

    failed = [x for x in results if not x[1]]
    print("\n=== SUMMARY: %d passed, %d failed ===" % (len(results) - len(failed), len(failed)))
    for name, _, detail in failed:
        print("FAILED:", name, detail)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
