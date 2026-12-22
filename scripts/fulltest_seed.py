# -*- coding: utf-8 -*-
"""Seed QA-only data for qa_fulltest. All names carry [AUTO_TEST]."""
import json, os, urllib.request, urllib.error, time
from datetime import date, timedelta
API = "http://127.0.0.1:8081/api"
USER = "qa_fulltest"
PASS = os.environ["QA_FULLTEST_PASSWORD"]

def call(method, path, data=None, token=None):
    body = json.dumps(data, ensure_ascii=False).encode() if data is not None else None
    headers = {"Content-Type": "application/json"}
    if token: headers["Authorization"] = token
    req = urllib.request.Request(API + path, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try: return e.code, json.loads(raw)
        except Exception: return e.code, {"raw": raw[:300]}

def ok(resp): return resp[1].get("code") == 200

def ensure_user():
    s, r = call("POST", "/user/register", {"username": USER, "password": PASS, "nickname": "Auto Full Test"})
    s, r = call("POST", "/user/login", {"username": USER, "password": PASS})
    if not ok((s, r)):
        raise RuntimeError("cannot login qa_fulltest: %s" % r)
    return r["data"]["token"], r["data"]["user"]["id"]

def main():
    token, uid = ensure_user()
    out = {"userId": uid, "token": token, "actions": {}, "templates": {}, "schedules": {}, "sessions": {}, "goals": {}, "weights": [], "reminders": {}}
    # actions: 10 across muscle groups/equipment
    action_defs = [
        ("[AUTO_TEST] 杠铃卧推", "力量", "胸部", "杠铃", 1, 1),
        ("[AUTO_TEST] 哑铃飞鸟", "力量", "胸部", "哑铃", 1, 1),
        ("[AUTO_TEST] 高位下拉", "力量", "背部", "器械", 1, 1),
        ("[AUTO_TEST] 单臂哑铃划船", "力量", "背部", "哑铃", 1, 1),
        ("[AUTO_TEST] 杠铃深蹲", "力量", "腿部", "杠铃", 1, 1),
        ("[AUTO_TEST] 腿举", "力量", "腿部", "器械", 1, 1),
        ("[AUTO_TEST] 哑铃肩推", "力量", "肩部", "哑铃", 1, 1),
        ("[AUTO_TEST] 绳索下压", "力量", "手臂", "绳索", 1, 1),
        ("[AUTO_TEST] 悬垂举腿", "核心", "腹部", "自重", 2, 0),
        ("[AUTO_TEST] 跑步机间歇", "有氧", "全身", "跑步机", 2, 0),
    ]
    existing = call("GET", "/action/list", token=token)
    by_name = {a["name"]: a for a in (existing[1].get("data") or [])}
    for name, cat, muscle, equip, atype, wtype in action_defs:
        if name in by_name:
            out["actions"][name] = by_name[name]["id"]; continue
        s, r = call("POST", "/action/create", {"name": name, "category": cat, "muscleGroup": muscle,
            "equipment": equip, "actionType": atype, "weightType": wtype, "isActive": 1,
            "description": "[AUTO_TEST] 自动造数动作"}, token)
        if not ok((s, r)): raise RuntimeError("action create failed %s %s" % (name, r))
        out["actions"][name] = r["data"]["id"]
    A = out["actions"]
    # templates
    tpl_list = call("GET", "/training-templates", token=token)[1].get("data") or []
    tpl_names = {t.get("name"): t for t in tpl_list}
    tpl_defs = [
        ("[AUTO_TEST] 胸背推拉模板", "胸部", 1, "杠铃,哑铃", [
            (A[ "[AUTO_TEST] 杠铃卧推"], 1, 3, 10, 40), (A["[AUTO_TEST] 高位下拉"], 1, 3, 10, 35),
            (A["[AUTO_TEST] 哑铃飞鸟"], 1, 3, 12, 10)]),
        ("[AUTO_TEST] 腿肩模板", "腿部", 2, "杠铃,器械", [
            (A["[AUTO_TEST] 杠铃深蹲"], 1, 4, 8, 60), (A["[AUTO_TEST] 哑铃肩推"], 1, 3, 10, 12),
            (A["[AUTO_TEST] 腿举"], 1, 3, 12, 80)]),
    ]
    for name, goal, exp, equip, items in tpl_defs:
        if name in tpl_names:
            out["templates"][name] = tpl_names[name]["id"]; continue
        payload = {"name": name, "description": "[AUTO_TEST] 自动造数模板", "trainingGoal": goal,
            "experienceLevel": exp, "equipment": equip, "weeklyFrequency": 3, "difficulty": 2,
            "difficultyReason": "自动测试", "items": [
                {"actionId": aid, "trainingDay": day, "plannedSets": sets, "plannedReps": reps,
                 "plannedWeight": weight, "sortOrder": i + 1}
                for i, (aid, day, sets, reps, weight) in enumerate(items)]}
        s, r = call("POST", "/training-templates", payload, token)
        if not ok((s, r)): raise RuntimeError("template create failed %s %s" % (name, r))
        out["templates"][name] = r["data"]["id"] if isinstance(r.get("data"), dict) else r["data"]
    T = out["templates"]

    def create_schedule(name, dt, items, goal="增肌"):
        payload = {"scheduleName": name, "description": "[AUTO_TEST] 自动造数安排",
            "trainingGoal": goal, "scheduleDate": dt, "startDate": dt, "endDate": dt,
            "periodWeeks": 1, "weeklyFrequency": 1, "status": 0, "isPrimary": 0,
            "items": [{"actionId": aid, "trainingDay": 1, "plannedSets": sets, "plannedReps": reps,
                       "plannedWeight": weight, "sortOrder": i + 1, "restSeconds": 60}
                      for i, (aid, sets, reps, weight) in enumerate(items)]}
        s, r = call("POST", "/training-schedules", payload, token)
        if not ok((s, r)): raise RuntimeError("schedule create failed %s %s" % (name, r))
        return r["data"]["id"]

    today = date.today()
    # schedules in different statuses
    out["schedules"]["future"] = create_schedule("[AUTO_TEST] 未来安排-胸", (today + timedelta(days=4)).isoformat(),
        [(A["[AUTO_TEST] 杠铃卧推"], 3, 10, 40), (A["[AUTO_TEST] 哑铃飞鸟"], 3, 12, 10)])
    out["schedules"]["completed"] = create_schedule("[AUTO_TEST] 已完成-腿", (today - timedelta(days=4)).isoformat(),
        [(A["[AUTO_TEST] 杠铃深蹲"], 3, 8, 60), (A["[AUTO_TEST] 腿举"], 2, 12, 80)])
    out["schedules"]["partial"] = create_schedule("[AUTO_TEST] 部分完成-背", (today - timedelta(days=3)).isoformat(),
        [(A["[AUTO_TEST] 高位下拉"], 3, 10, 35), (A["[AUTO_TEST] 单臂哑铃划船"], 2, 10, 15), (A["[AUTO_TEST] 悬垂举腿"], 2, 12, 0)])
    out["schedules"]["skipped"] = create_schedule("[AUTO_TEST] 已跳过-肩", (today + timedelta(days=2)).isoformat(),
        [(A["[AUTO_TEST] 哑铃肩推"], 3, 10, 12)])
    out["schedules"]["interrupted"] = create_schedule("[AUTO_TEST] 中断会话-手臂", (today - timedelta(days=2)).isoformat(),
        [(A["[AUTO_TEST] 绳索下压"], 3, 12, 20)])
    out["schedules"]["paused"] = create_schedule("[AUTO_TEST] 暂停会话-核心", today.isoformat(),
        [(A["[AUTO_TEST] 悬垂举腿"], 3, 12, 0), (A["[AUTO_TEST] 跑步机间歇"], 2, 20, 0)])
    # skip schedule status
    s, r = call("POST", "/training-schedules/%d/skip" % out["schedules"]["skipped"], token=token)
    out["schedules"]["skippedSkipResult"] = r.get("code")

    def start(schedule_id, dt=None):
        body = {"scheduleId": schedule_id}
        if dt: body["sessionDate"] = dt
        s, r = call("POST", "/training-sessions", body, token)
        if not ok((s, r)): raise RuntimeError("start failed %s %s" % (schedule_id, r))
        d = r["data"]
        return d.get("session", d)["id"]

    def detail(sid):
        return call("GET", "/training-sessions/%d" % sid, token=token)[1]["data"]

    def complete(sid, set_id, w, reps):
        return call("POST", "/training-sessions/%d/sets/%d/complete" % (sid, set_id), {"actualWeight": w, "actualReps": reps}, token)

    # completed session, complete all set records
    sid = start(out["schedules"]["completed"], (today - timedelta(days=4)).isoformat())
    out["sessions"]["completed"] = sid
    d = detail(sid)
    for action in d.get("actions", []):
        for st in action.get("sets", []):
            s, r = complete(sid, st["id"], st.get("plannedWeight") or 20, st.get("plannedReps") or 10)
            if not ok((s, r)): raise RuntimeError("complete set failed %s" % r)
    call("POST", "/training-sessions/%d/finish" % sid, {"durationSeconds": 1800, "endReason": "自动测试完成"}, token)

    # partial session: complete one, skip one, abandon one, add extra, correct one
    sid = start(out["schedules"]["partial"], (today - timedelta(days=3)).isoformat())
    out["sessions"]["partial"] = sid
    d = detail(sid)
    sets = [(a, st) for a in d.get("actions", []) for st in a.get("sets", [])]
    complete(sid, sets[0][1]["id"], 30, 10)
    call("POST", "/training-sessions/%d/sets/%d/skip" % (sid, sets[1][1]["id"]), token=token)
    call("POST", "/training-sessions/%d/sets/%d/abandon" % (sid, sets[2][1]["id"]),
token=token)
    # correction on completed set
    call("PATCH", "/training-sessions/%d/sets/%d/actual" % (sid, sets[0][1]["id"]), {"actualWeight": 32, "actualReps": 9}, token)
    extra = call("POST", "/training-sessions/%d/sets" % sid, {"sessionActionId": sets[0][0]["id"], "actionId": sets[0][0]["actionId"], "setIndex": 9, "plannedWeight": 20, "plannedReps": 10, "actualWeight": 20, "actualReps": 10, "completed": 1}, token)
    if ok((extra[0], extra[1])): out["sessions"]["extraSetId"] = extra[1]["data"].get("id") if isinstance(extra[1].get("data"), dict) else None
    call("POST", "/training-sessions/%d/finish" % sid, {"durationSeconds": 1200, "endReason": "自动测试部分完成"}, token)

    sid = start(out["schedules"]["interrupted"], (today - timedelta(days=2)).isoformat())
    out["sessions"]["interrupted"] = sid
    call("POST", "/training-sessions/%d/interrupt" % sid, {"durationSeconds": 300, "endReason": "自动测试中断"}, token)

    sid = start(out["schedules"]["paused"], today.isoformat())
    out["sessions"]["paused"] = sid
    call("POST", "/training-sessions/%d/pause" % sid, token=token)

    for i, w in enumerate([72.5, 72.0, 71.6, 71.2, 70.8]):
        d = (today - timedelta(days=(4 - i) * 3)).isoformat()
        s, r = call("POST", "/body-weights", {"weight": w, "recordDate": d, "dateKnown": 1}, token)
        if ok((s, r)): out["weights"].append({"id": r["data"].get("id") if isinstance(r["data"], dict) else None, "date": d, "weight": w})
    goals = [
        ("[AUTO_TEST] 体重目标", 0, None, None, 68.0, 72.5, None),
        ("[AUTO_TEST] 力量目标", 1, A["[AUTO_TEST] 杠铃卧推"], None, 50, None, None),
        ("[AUTO_TEST] 频率目标", 2, None, 3, None, None, 3),
    ]
    for title, gtype, aid, sessions, target, startv, weekly in goals:
        s, r = call("POST", "/goal/create", {"title": title, "goalType": gtype, "actionId": aid,
            "targetSessions": weekly, "targetValue": target, "startValue": startv,
            "deadline": (today + timedelta(days=30)).isoformat()}, token)
        if ok((s, r)): out["goals"][title] = r["data"]["id"]
    rem = [
        ("[AUTO_TEST] 训练前提醒", (today + timedelta(days=1)).isoformat() + " 19:00:00", 1),
        ("[AUTO_TEST] 已完成提醒", (today - timedelta(days=1)).isoformat() + " 19:00:00", 0),
        ("[AUTO_TEST] 已关闭提醒", (today - timedelta(days=2)).isoformat() + " 19:00:00", 0),
    ]
    for title, t, pri in rem:
        s, r = call("POST", "/reminders", {"title": title, "remindTime": t, "priority": pri}, token)
        if ok((s, r)): out["reminders"][title] = r["data"]["id"]
    if out["reminders"].get("[AUTO_TEST] 已完成提醒"):
        call("POST", "/reminders/%d/complete" % out["reminders"]["[AUTO_TEST] 已完成提醒"], token=token)
    if out["reminders"].get("[AUTO_TEST] 已关闭提醒"):
        call("POST", "/reminders/%d/close" % out["reminders"]["[AUTO_TEST] 已关闭提醒"], token=token)
    rec = call("GET", "/training-templates/recommendations?goal=%E5%A2%9E%E8%82%8C&experience=1", token=token)
    out["recommendationsCode"] = rec[1].get("code")
    out["runAt"] = time.strftime("%Y-%m-%d %H:%M:%S")
    with open("scripts/fulltest_seed_result.json", "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=2)
    print(json.dumps({k: (v if k != "token" else "<hidden>") for k, v in out.items()}, ensure_ascii=False, indent=2))
if __name__ == "__main__": main()
