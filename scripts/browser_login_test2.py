# -*- coding: utf-8 -*-
"""Real-browser (Edge headless CDP) login regression test for FitLife - v2."""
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
PORT = 9336
APP = "http://localhost:3000/"
QA_USER = "qa_accept"
QA_PASS = os.environ.get("QA_ACCEPT_PASSWORD", "")
results = []


def check(name, ok, detail=""):
    results.append((name, ok, detail))
    print(("[PASS] " if ok else "[FAIL] ") + name + ((" :: " + str(detail)) if detail else ""))
    return ok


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
        self.send("Runtime.enable")
        self.send("Page.enable")
        self.send("Network.enable")
        self.send("Log.enable")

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
            time.sleep(0.3)
        return False

    def close(self):
        try:
            self.ws.close()
        except Exception:
            pass


def fill_login(p, user, password):
    js = """
    (() => {
      const setVal = (el, val) => {
        const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
        setter.call(el, val);
        el.dispatchEvent(new Event('input', { bubbles: true }));
        el.dispatchEvent(new Event('change', { bubbles: true }));
      };
      const u = document.querySelector('input[placeholder="请输入账号"]');
      const pw = document.querySelector('input[placeholder="请输入密码"]');
      if (!u || !pw) return 'no-inputs';
      setVal(u, %s); setVal(pw, %s);
      const btn = document.querySelector('.login-btn');
      if (!btn) return 'no-button';
      btn.click();
      return 'clicked';
    })()
    """ % (json.dumps(user), json.dumps(password))
    return p.eval(js)


def main():
    if not QA_PASS:
        print("请通过环境变量 QA_ACCEPT_PASSWORD 提供 QA 验收账号密码")
        return 1
    profile = tempfile.mkdtemp(prefix="fitlife-edge-")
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
        if not check("Edge 调试端口启动", ok):
            return 1
        target = json_get("http://127.0.0.1:%d/json/new?%s" % (PORT, urllib.parse.quote(APP, safe="")), "PUT")
        page = Page(target["webSocketDebuggerUrl"])
        check("CDP 连接成功", True)

        if not page.wait("document.readyState==='complete' && !!document.querySelector('input[placeholder=\"请输入账号\"]')", 20):
            check("登录页加载", False, page.eval("document.body.innerText.slice(0,150)"))
            return 1
        check("登录页加载", True, page.eval("location.href"))

        page.eval("localStorage.clear(); location.href='http://localhost:3000/login'")
        time.sleep(1.5)
        page.wait("!!document.querySelector('.login-btn')", 10)

        fill_login(page, QA_USER, "wrong-pass-123")
        time.sleep(1.5)
        check("错误密码：不保存 token", page.eval("localStorage.getItem('token')") is None)
        check("错误密码：停留在登录页", page.eval("location.pathname") == "/login", page.eval("location.pathname"))
        err = page.eval("document.querySelector('.global-error') ? document.querySelector('.global-error').innerText : ''")
        check("错误密码：显示错误提示", bool(err) and "用户名或密码错误" in err, err)

        fill_login(page, QA_USER, QA_PASS)
        time.sleep(2.5)
        path = page.eval("location.pathname")
        check("正确密码：生成并保存 token", bool(page.eval("localStorage.getItem('token')")))
        check("正确密码：跳转成功", path in ("/onboarding", "/dashboard", "/"), path)

        page.eval("localStorage.setItem('fitlife_onboarding_completed','true'); location.href='http://localhost:3000/templates'")
        time.sleep(2.5)
        text = page.eval("document.body.innerText") or ""
        check("模板页加载", page.eval("location.pathname") == "/templates", page.eval("location.pathname"))
        check("模板页显示系统模板", "训练模板" in text and "一周三练" in text, text[:120])

        page.send("Page.reload", {"ignoreCache": True})
        time.sleep(2.5)
        text2 = page.eval("document.body.innerText") or ""
        check("刷新后仍保持登录", page.eval("location.pathname") == "/templates" and bool(page.eval("localStorage.getItem('token')")))
        check("刷新后模板页正常", "一周三练" in text2, text2[:100])

        # 退出：下拉 -> 退出登录 -> 确认
        page.eval("(() => { const d=document.querySelector('.el-dropdown'); if(d) d.dispatchEvent(new MouseEvent('click',{bubbles:true})); return true; })()")
        time.sleep(0.8)
        clicked = page.eval("(() => { const i=[...document.querySelectorAll('.el-dropdown-menu__item')].find(e=>e.innerText.includes('退出登录')); if(i){i.click();return true;} return false; })()")
        time.sleep(0.8)
        if clicked:
            page.eval("(() => { const b=[...document.querySelectorAll('.el-dialog__footer .el-button')].find(e=>e.innerText.includes('退出登录')); if(b){b.click();return true;} return false; })()")
            time.sleep(1.5)
        check("退出登录：清除 token", page.eval("localStorage.getItem('token')") is None)
        check("退出登录：回到登录页", page.eval("location.pathname") == "/login", page.eval("location.pathname"))

        statuses = [e["params"]["response"].get("status") for e in page.events
                    if e.get("method") == "Network.responseReceived"
                    and "/api/user/login" in e["params"]["response"].get("url", "")]
        check("登录请求均为 HTTP 200（业务错误由 Result.code 表达）", bool(statuses) and all(s == 200 for s in statuses), str(statuses))

        errs = []
        for e in page.events:
            if e.get("method") == "Runtime.exceptionThrown":
                d = e["params"].get("exceptionDetails", {})
                desc = (d.get("exception") or {}).get("description") or d.get("text", "")
                errs.append("%s @%s:%s" % (desc[:300], d.get("url", ""), d.get("lineNumber")))
            if e.get("method") == "Log.entryAdded":
                en = e["params"].get("entry", {})
                if en.get("level") == "error":
                    errs.append((en.get("text", "") + " @ " + en.get("url", ""))[:300])
        check("无明显页面 JavaScript 异常", len(errs) == 0, str(errs[:3]))

    finally:
        if page:
            page.close()
        try:
            proc.terminate(); proc.wait(timeout=5)
        except Exception:
            try: proc.kill()
            except Exception: pass
        shutil.rmtree(profile, ignore_errors=True)

    failed = [r for r in results if not r[1]]
    print("\n=== BROWSER SUMMARY: %d passed, %d failed ===" % (len(results) - len(failed), len(failed)))
    for name, _, detail in failed:
        print("FAILED:", name, detail)
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
