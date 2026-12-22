# -*- coding: utf-8 -*-
"""Stage 1 API test script (QA database only)."""
import json
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "http://127.0.0.1:8081/api"
MYSQL = r"D:\database\mysql-5.6.21-winx64\bin\mysql.exe"

results = []


def req(method, path, data=None, token=None):
    # 对含中文的查询串做 URL 编码（保留路径与分隔符）
    url = urllib.parse.quote(BASE + path, safe=":/?=&")
    body = None
    headers = {"Content-Type": "application/json; charset=UTF-8"}
    if data is not None:
        body = json.dumps(data, ensure_ascii=False).encode("utf-8")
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


def ensure_user(username, password, nickname):
    r = req("POST", "/user/register", {"username": username, "password": password, "nickname": nickname})
    # 注册成功只返回用户信息，需要再登录获取 token；注册失败（已存在）也走登录
    return req("POST", "/user/login", {"username": username, "password": password})


def main():
    suffix = str(int(time.time()))[-6:]
    user_a = "qa_a_" + suffix
    user_b = "qa_b_" + suffix
    passwd = os.environ.get("QA_TEST_PASSWORD", "qa_test_password")

    ra = ensure_user(user_a, passwd, "QA用户A")
    rb = ensure_user(user_b, passwd, "QA用户B")
    if not check("用户A登录", ra.get("code") == 200, ra.get("message")):
        return 1
    if not check("用户B登录", rb.get("code") == 200, rb.get("message")):
        return 1
    token_a = ra["data"]["token"]
    token_b = rb["data"]["token"]

    # T-01 系统模板
    r = req("GET", "/training-templates?type=system", token=token_a)
    tpls = r.get("data") or []
    check("T-01 系统模板数量=3", r.get("code") == 200 and len(tpls) == 3, str(len(tpls)))
    counts = {t["name"]: t["itemCount"] for t in tpls}
    check("T-01 系统模板动作数正确",
          set(counts.values()) == {12, 15, 16}, str(counts))
    system_tpl = tpls[0]

    # 动作库
    r = req("GET", "/action/list", token=token_a)
    actions = r.get("data") or []
    system_actions = [a for a in actions if a.get("isPublic") == 1 and a.get("userId") == 0]
    expected = ["杠铃卧推", "哑铃卧推", "俯卧撑", "引体向上", "高位下拉", "坐姿划船", "单臂哑铃划船",
                "杠铃深蹲", "高脚杯深蹲", "罗马尼亚硬拉", "哑铃弓步蹲", "哑铃肩推", "哑铃侧平举",
                "哑铃弯举", "哑铃锤式弯举", "哑铃过顶臂屈伸", "平板支撑"]
    names = {a["name"] for a in system_actions}
    check("17个系统动作入库", len(system_actions) == 17 and all(n in names for n in expected),
          "count=%d missing=%s" % (len(system_actions), [n for n in expected if n not in names]))
    legacy = [a for a in actions if a.get("userId") != 0 and a.get("name") in ("1", "2", "3", "4")]
    check("QA库无历史1-4动作（正式库保留，另行只读核查）", len(legacy) == 0, "legacy_found=%d" % len(legacy))

    # 系统模板详情 & 越权
    r = req("GET", "/training-templates/%d" % system_tpl["id"], token=token_a)
    detail = r.get("data") or {}
    items = detail.get("items") or []
    check("系统模板详情动作完整", r.get("code") == 200 and len(items) == system_tpl["itemCount"],
          str(len(items)))
    check("系统模板动作均映射真实ID", all(i.get("actionId") for i in items))
    r = req("PUT", "/training-templates/%d" % system_tpl["id"], {"name": "篡改系统模板", "items": []}, token_a)
    check("系统模板禁止修改(403)", r.get("code") == 403, r.get("message"))
    r = req("DELETE", "/training-templates/%d" % system_tpl["id"], token=token_a)
    check("系统模板禁止删除(403)", r.get("code") == 403, r.get("message"))

    # T-02 创建个人模板
    act = [a for a in actions if a.get("isPublic") == 1][:3]
    payload = {
        "name": "QA个人模板-" + suffix,
        "description": "中文描述：用于阶段1接口测试",
        "trainingGoal": "增肌",
        "experienceLevel": 1,
        "equipment": "哑铃,杠铃",
        "weeklyFrequency": 3,
        "difficulty": 1,
        "difficultyReason": "动作基础",
        "items": [
            {"actionId": act[0]["id"], "trainingDay": 1, "plannedSets": 3, "plannedReps": 10,
             "plannedWeight": 10.5, "sortOrder": 1},
            {"actionId": act[1]["id"], "trainingDay": 2, "plannedSets": 4, "plannedReps": 8,
             "plannedWeight": 20, "sortOrder": 2},
            {"actionId": act[2]["id"], "trainingDay": 3, "plannedSets": 3, "plannedReps": 12,
             "plannedWeight": 0, "sortOrder": 3},
        ],
    }
    r = req("POST", "/training-templates", payload, token_a)
    personal = r.get("data") or {}
    check("T-02 创建个人模板", r.get("code") == 200 and personal.get("id"), r.get("message"))
    pid = personal.get("id")
    check("T-02 模板中文名称回读", personal.get("name") == payload["name"], personal.get("name"))
    r = req("GET", "/training-templates/%d" % pid, token=token_a)
    d = r.get("data") or {}
    check("T-02 模板明细回读", len(d.get("items") or []) == 3 and
          str((d.get("items") or [{}])[0].get("plannedWeight")) in ("10.50", "10.5"),
          str(d.get("items")))

    # 更新
    payload2 = dict(payload)
    payload2["name"] = payload["name"] + "-已编辑"
    payload2["items"] = payload["items"][:2]
    r = req("PUT", "/training-templates/%d" % pid, payload2, token_a)
    check("个人模板编辑", r.get("code") == 200 and r["data"].get("name", "").endswith("已编辑"), r.get("message"))
    r = req("GET", "/training-templates/%d" % pid, token=token_a)
    check("编辑后明细替换为2条", len((r.get("data") or {}).get("items") or []) == 2)
    current_items = (r.get("data") or {}).get("items") or []

    # 复制独立性
    r = req("POST", "/training-templates/%d/copy" % pid, {"name": "QA副本-" + suffix}, token_a)
    copy_tpl = r.get("data") or {}
    check("个人模板复制", r.get("code") == 200 and copy_tpl.get("id") not in (None, pid), r.get("message"))
    cid = copy_tpl.get("id")
    r = req("GET", "/training-templates/%d" % cid, token=token_a)
    copy_items = (r.get("data") or {}).get("items") or []
    check("副本动作独立复制", len(copy_items) == 2)
    # 修改副本不应影响原模板
    cp = {"name": "QA副本改-" + suffix, "items": payload["items"][:1]}
    req("PUT", "/training-templates/%d" % cid, cp, token_a)
    r = req("GET", "/training-templates/%d" % pid, token=token_a)
    check("修改副本不影响原模板", len((r.get("data") or {}).get("items") or []) == 2)

    # 复制系统模板
    r = req("POST", "/training-templates/%d/copy" % system_tpl["id"], {}, token_a)
    scopy = r.get("data") or {}
    check("系统模板复制为个人模板", r.get("code") == 200 and scopy.get("itemCount") == system_tpl["itemCount"],
          str(scopy.get("itemCount")))

    # 推荐
    r = req("GET", "/training-templates/recommendations?goal=增肌&experience=1&equipment=哑铃,杠铃&weeklyFrequency=3", token=token_a)
    recs = r.get("data") or []
    check("模板推荐返回结果", r.get("code") == 200 and len(recs) >= 3, str(len(recs)))
    check("推荐含可解释理由", bool(recs) and isinstance(recs[0].get("reasons"), list) and len(recs[0]["reasons"]) > 0)
    check("推荐按分数降序", all(recs[i]["score"] >= recs[i + 1]["score"] for i in range(len(recs) - 1)))

    # 动作替换
    item0 = current_items[0]
    r = req("GET", "/training-templates/%d/items/%d/replace-candidates" % (pid, item0["id"]), token=token_a)
    rep = r.get("data") or {}
    cands = rep.get("candidates") or []
    check("动作替换候选返回", r.get("code") == 200 and len(cands) > 0, str(len(cands)))
    if cands:
        target = cands[0]["id"]
        r = req("POST", "/training-templates/%d/items/%d/replace" % (pid, item0["id"]),
                {"actionId": target}, token_a)
        check("动作替换应用", r.get("code") == 200 and r.get("data", {}).get("actionId") == target, r.get("message"))

    # 非法动作
    bad = {"name": "非法动作模板-" + suffix, "items": [{"actionId": 999999, "trainingDay": 1}]}
    r = req("POST", "/training-templates", bad, token_a)
    check("动作ID不存在被拒绝", r.get("code") == 400, r.get("message"))

    # 生成安排
    gen = {"name": "QA安排-" + suffix, "description": "中文安排描述", "startDate": "2026-11-11", "periodWeeks": 4}
    r = req("POST", "/training-templates/%d/generate-schedule" % system_tpl["id"], gen, token_a)
    g = r.get("data") or {}
    check("模板生成训练安排", r.get("code") == 200 and g.get("scheduleId"), r.get("message"))
    sid = g.get("scheduleId")
    check("生成动作数一致", g.get("itemCount") == system_tpl["itemCount"], str(g.get("itemCount")))
    check("生成结束日期正确", g.get("endDate") == "2026-12-08", str(g.get("endDate")))
    r = req("GET", "/training-schedules/%d" % sid, token=token_a)
    sd = r.get("data") or {}
    sitems = sd.get("items") or []
    check("安排详情动作明细落库", r.get("code") == 200 and len(sitems) == system_tpl["itemCount"],
          str(len(sitems)))
    check("安排中文名称回读", (sd.get("schedule") or {}).get("scheduleName") == gen["name"],
          str((sd.get("schedule") or {}).get("scheduleName")))
    if sitems:
        check("安排明细参数与模板一致", all(i.get("plannedSets") is not None and i.get("trainingDay") for i in sitems))

    # 重复提交
    r = req("POST", "/training-templates/%d/generate-schedule" % system_tpl["id"], gen, token_a)
    check("重复生成被拒绝(409)", r.get("code") == 409, r.get("message"))

    # T-03 删除模板不影响已生成安排
    r = req("DELETE", "/training-templates/%d" % scopy.get("id"), token=token_a)
    check("个人模板删除", r.get("code") == 200, r.get("message"))
    r = req("GET", "/training-templates/%d" % scopy.get("id"), token=token_a)
    check("已删除模板不可见(404)", r.get("code") == 404, r.get("message"))
    r = req("GET", "/training-schedules/%d" % sid, token=token_a)
    check("删除模板后安排仍存在", r.get("code") == 200, r.get("message"))

    # 用户隔离
    r = req("GET", "/training-templates/%d" % pid, token=token_b)
    check("用户B不能查看A模板(403)", r.get("code") == 403, r.get("message"))
    r = req("PUT", "/training-templates/%d" % pid, {"name": "越权", "items": []}, token_b)
    check("用户B不能修改A模板(403)", r.get("code") == 403, r.get("message"))
    r = req("DELETE", "/training-templates/%d" % pid, token=token_b)
    check("用户B不能删除A模板(403)", r.get("code") == 403, r.get("message"))
    r = req("POST", "/training-templates/%d/copy" % pid, {}, token_b)
    check("用户B不能复制A模板(403)", r.get("code") == 403, r.get("message"))
    r = req("POST", "/training-templates/%d/generate-schedule" % pid,
            {"name": "越权安排", "startDate": "2026-11-11", "periodWeeks": 1}, token_b)
    check("用户B不能用A模板生成安排(403)", r.get("code") == 403, r.get("message"))

    # T-24 事务回滚：直接破坏一条明细的 action_id 后生成
    subprocess.run([MYSQL, "-h", "127.0.0.1", "-P", "3306", "-u", "root", "-p" + os.environ.get("DB_PASSWORD", ""),
                    "-D", "fitness_management_qa", "-e",
                    "UPDATE t_training_template_item SET action_id=999999 WHERE template_id=%d AND deleted=0 ORDER BY id LIMIT 1;" % pid],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    before = len((req("GET", "/training-schedules", token=token_a).get("data") or []))
    r = req("POST", "/training-templates/%d/generate-schedule" % pid,
            {"name": "回滚测试-" + suffix, "startDate": "2026-11-11", "periodWeeks": 1}, token_a)
    after = len((req("GET", "/training-schedules", token=token_a).get("data") or []))
    check("T-24 动作映射失败返回409", r.get("code") == 409, r.get("message"))
    check("T-24 失败不产生残缺安排", before == after, "before=%d after=%d" % (before, after))

    # 清理：删除个人模板（软删除）
    r = req("DELETE", "/training-templates/%d" % pid, token=token_a)
    check("清理个人模板", r.get("code") == 200, r.get("message"))

    failed = [x for x in results if not x[1]]
    print("\n=== SUMMARY: %d passed, %d failed ===" % (len(results) - len(failed), len(failed)))
    if failed:
        for name, _, detail in failed:
            print("FAILED:", name, detail)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
