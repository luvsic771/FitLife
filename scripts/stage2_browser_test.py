# -*- coding: utf-8 -*-
"""Stage 2 real-browser (Edge CDP) business-flow test."""
import json
import os
import shutil
import subprocess
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

EDGE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
PORT = 9337
APP = "http://localhost:3000"
QA_USER = "qa_accept"
QA_PASS = os.environ.get("QA_ACCEPT_PASSWORD", "")
API = "http://127.0.0.1:8081/api"
results = []


def check(name, ok, detail=""):
    results.append((name, ok, detail))
    print(("[PASS] " if ok else "[FAIL] ") + name + ((" :: " + str(detail)) if detail else ""))
    return ok


def api(method, path, data=None, token=None):
    url = API + path
    body = json.dumps(data, ensure_ascii=False).encode() if data is not None else None
    h = {"Content-Type": "application/json; charset=UTF-8"}
    if token:
        h["Authorization"] = token
    r = urllib.request.Request(url, data=body, headers=h, method=method)
    try:
        with urllib.request.urlopen(r, timeout=20) as resp:
            return json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        try:
            return json.loads(e.read().decode())
        except Exception:
            return {"code": e.code}


def json_get(url, method="GET"):
    req = urllib.request.Request(url, method=method)
    with urllib.request.urlopen(req, timeout=10) as r:
        return json.loads(r.read().decode())


class Page:
    def __init__(self, ws_url):
        import websocket
        self.ws = websocket.create_connection(ws_url, timeout=30, origin="http://localhost")
        self.nid = 0
        self.events = []
        for m in ("Runtime.enable", "Page.enable", "Network.enable", "Log.enable"):
            self.send(m)

    def send(self, method, params=None):
        self.nid += 1
        self.ws.send(json.dumps({"id": self.nid, "method": method, "params": params or {}}))
        while True:
            m = json.loads(self.ws.recv())
            if m.get("id") == self.nid:
                return m.get("result", {})
            if "method" in m:
                self.events.append(m)

    def eval(self, expr):
        r = self.send("Runtime.evaluate", {"expression": expr, "returnByValue": True})
        return r.get("result", {}).get("value")

    def wait(self, expr, timeout=15):
        end = time.time() + timeout
        while time.time() < end:
            try:
                if self.eval(expr):
                    return True
            except Exception:
                pass
            time.sleep(0.25)
        return False

    def goto(self, path, timeout=15):
        self.eval("location.href=%s" % json.dumps(APP + path))
        return self.wait("document.readyState==='complete'", timeout)

    def close(self):
        try:
            self.ws.close()
        except Exception:
            pass


def set_input(p, selector, value, index=0):
    js = """
    (() => {
      const els = [...document.querySelectorAll(%s)];
      const el = els[%d];
      if (!el) return false;
      const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
      setter.call(el, %s);
      el.dispatchEvent(new Event('input', { bubbles: true }));
      el.dispatchEvent(new Event('change', { bubbles: true }));
      el.dispatchEvent(new Event('blur', { bubbles: true }));
      return true;
    })()
    """ % (json.dumps(selector), index, json.dumps(str(value)))
    return p.eval(js)


def click_button_by_text(p, text, scope="document"):
    js = """
    (() => {
      const root = %s;
      const btns = [...root.querySelectorAll('button')];
      const b = btns.find(x => x.innerText.trim().includes(%s) && !x.disabled && x.offsetParent !== null);
      if (b) { b.click(); return true; }
      return false;
    })()
    """ % (scope, json.dumps(text))
    return p.eval(js)


def main():
    if not QA_PASS:
        print("请通过环境变量 QA_ACCEPT_PASSWORD 提供 QA 验收密码")
        return 1
    login = api("POST", "/user/login", {"username": QA_USER, "password": QA_PASS})
    if not check("QA账号API登录", login.get("code") == 200, login.get("message")):
        return 1
    token = login["data"]["token"]
    actions = api("GET", "/action/list", token=token).get("data") or []
    public = [a for a in actions if a.get("isPublic") == 1]
    today = time.strftime("%Y-%m-%d")
    weekday = {"Mon": 1, "Tue": 2, "Wed": 3, "Thu": 4, "Fri": 5, "Sat": 6, "Sun": 7}[time.strftime("%a")]
    suffix = str(int(time.time()))[-6:]
    name = "UI阶段2-" + suffix
    r = api("POST", "/training-schedules", {
        "scheduleName": name, "description": "浏览器自动化测试安排", "trainingGoal": "增肌",
        "startDate": today, "periodWeeks": 1, "weeklyFrequency": 1,
        "items": [
            {"actionId": public[0]["id"], "trainingDay": weekday, "plannedSets": 2,
             "plannedReps": 10, "plannedWeight": 20, "sortOrder": 1},
            {"actionId": public[1]["id"], "trainingDay": weekday, "plannedSets": 2,
             "plannedReps": 8, "plannedWeight": 10, "sortOrder": 2},
        ],
    }, token)
    if not check("API准备测试安排", r.get("code") == 200, r.get("message")):
        return 1
    sid = r["data"]["id"]

    profile = tempfile.mkdtemp(prefix="fitlife-edge-s2-")
    proc = subprocess.Popen([EDGE, "--headless=new", "--disable-gpu", "--no-first-run",
                             "--remote-allow-origins=*", "--remote-debugging-port=%d" % PORT,
                             "--user-data-dir=" + profile, "about:blank"],
                            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    page = None
    try:
        ok = False
        for _ in range(50):
            try:
                json_get("http://127.0.0.1:%d/json/version" % PORT)
                ok = True
                break
            except Exception:
                time.sleep(0.3)
        if not check("Edge调试端口启动", ok):
            return 1
        target = json_get("http://127.0.0.1:%d/json/new?%s" % (PORT, urllib.parse.quote(APP, safe="")), "PUT")
        page = Page(target["webSocketDebuggerUrl"])
        check("浏览器CDP连接", True)

        page.wait("!!document.querySelector('input[placeholder=\"请输入账号\"]')", 20)
        page.eval("localStorage.clear(); location.href='%s/login'" % APP)
        time.sleep(1.3)
        set_input(page, 'input[placeholder="请输入账号"]', QA_USER)
        set_input(page, 'input[placeholder="请输入密码"]', QA_PASS)
        click_button_by_text(page, "登录")
        time.sleep(2.2)
        check("登录成功并保存token", bool(page.eval("localStorage.getItem('token')")), page.eval("location.pathname"))
        page.eval("localStorage.setItem('fitlife_onboarding_completed','true')")

        page.goto("/training-schedule")
        page.wait("document.body.innerText.includes('训练安排')", 15)
        text = page.eval("document.body.innerText") or ""
        check("训练安排列表页", "新建安排" in text or "训练安排" in text, page.eval("location.pathname"))
        check("列表显示测试安排", name in text, name)

        page.goto("/training-schedule/%d" % sid)
        page.wait("document.body.innerText.includes(%s)" % json.dumps(name), 15)
        dtext = page.eval("document.body.innerText") or ""
        check("安排详情页", name in dtext and "开始训练" in dtext, page.eval("location.pathname"))
        check("详情显示周计划/动作", "杠铃卧推" in dtext and "周" in dtext)

        clicked = click_button_by_text(page, "开始训练")
        check("点击开始训练", clicked)
        time.sleep(0.8)
        started = click_button_by_text(page, "开始训练", "document.querySelector('.el-dialog') || document")
        check("弹窗确认开始训练", started)
        time.sleep(2.0)
        check("进入训练执行页", "/training-execution/" in (page.eval("location.pathname") or ""),
              page.eval("location.pathname"))
        page.wait("document.body.innerText.includes('结束训练')", 15)
        etext = page.eval("document.body.innerText") or ""
        check("执行页显示动作与计划参数", "杠铃卧推" in etext and "计划参数" in etext)

        # 填写第一组实际重量/次数，勾选完成
        inputs = page.eval("""(() => [...document.querySelectorAll('.sets-table .el-input-number input')].map(e => e.value))()""")
        check("执行页存在逐组输入", isinstance(inputs, list) and len(inputs) >= 2, str(inputs))
        if isinstance(inputs, list) and len(inputs) >= 2:
            set_input(page, ".sets-table .el-input-number input", "22.5", 0)
            set_input(page, ".sets-table .el-input-number input", "10", 1)
        page.eval("(() => { const c=document.querySelector('.sets-table .el-checkbox'); if(c) c.click(); return true; })()")
        time.sleep(1.8)
        estext = page.eval("document.body.innerText") or ""
        check("逐组数据保存/完成标记", "已完成" in estext, "")

        # 结束训练并确认
        click_button_by_text(page, "结束训练")
        time.sleep(0.8)
        page.eval("""(() => { const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('结束训练')); if(b) b.click(); return true; })()""")
        time.sleep(2.2)
        ftext = page.eval("document.body.innerText") or ""
        check("训练完成并显示汇总", ("训练完成" in ftext) or ("已完成" in ftext) or ("训练已中断" in ftext), ftext[:120])

        page.goto("/training-sessions")
        page.wait("document.body.innerText.includes('训练会话')", 15)
        stext = page.eval("document.body.innerText") or ""
        check("会话历史页", "训练会话" in stext and ("已完成" in stext), stext[:120])

        page.goto("/records")
        page.wait("document.body.innerText.includes('训练记录')", 15)
        page.wait("document.body.innerText.includes('杠铃卧推')", 15)
        rtext = page.eval("document.body.innerText") or ""
        check("训练记录页显示动作名称", "杠铃卧推" in rtext, rtext[:200])

        page.goto("/training-calendar")
        page.wait("document.body.innerText.includes('训练日历')", 15)
        ctext = page.eval("document.body.innerText") or ""
        check("训练日历页", "训练日历" in ctext and "本周" in ctext, ctext[:100])

        page.goto("/templates")
        page.wait("document.body.innerText.includes('训练模板')", 15)
        page.wait("document.body.innerText.includes('一周三练')", 15)
        ttext = page.eval("document.body.innerText") or ""
        check("阶段1模板页未受影响", "训练模板" in ttext and "一周三练" in ttext, ttext[:200])

        # 刷新保持登录
        page.send("Page.reload", {"ignoreCache": True})
        time.sleep(2.0)
        check("刷新后保持登录", bool(page.eval("localStorage.getItem('token')")) and "/login" not in (page.eval("location.pathname") or ""))

        statuses = [e["params"]["response"].get("status") for e in page.events
                    if e.get("method") == "Network.responseReceived"
                    and "/api/training-sessions" in e["params"]["response"].get("url", "")]
        check("会话接口请求成功(2xx)", bool(statuses) and all(200 <= s < 300 for s in statuses), str(statuses[:8]))

        errs = []
        for e in page.events:
            if e.get("method") == "Runtime.exceptionThrown":
                d = e["params"].get("exceptionDetails", {})
                errs.append(((d.get("exception") or {}).get("description") or d.get("text", ""))[:200])
            if e.get("method") == "Log.entryAdded":
                en = e["params"].get("entry", {})
                if en.get("level") == "error":
                    errs.append((en.get("text", "") + " @" + en.get("url", ""))[:200])
        check("无明显页面JavaScript异常", len(errs) == 0, str(errs[:2]))
    finally:
        if page:
            page.close()
        try:
            proc.terminate(); proc.wait(timeout=5)
        except Exception:
            try: proc.kill()
            except Exception: pass
        shutil.rmtree(profile, ignore_errors=True)

    failed = [x for x in results if not x[1]]
    print("\n=== BROWSER SUMMARY: %d passed, %d failed ===" % (len(results) - len(failed), len(failed)))
    for name, _, detail in failed:
        print("FAILED:", name, detail)
    return 1 if failed else 0


if __name__ == "__main__":
    import sys
    sys.exit(main())
