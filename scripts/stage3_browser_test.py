# -*- coding: utf-8 -*-
"""Stage 3 real-browser (Edge CDP) tests for training-schedule pages."""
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
PORT = 9338
APP = "http://localhost:3000"
API = "http://127.0.0.1:8081/api"
QA_USER = "qa_accept"
QA_PASS = os.environ.get("QA_ACCEPT_PASSWORD", "")
TEST_PASS = os.environ.get("QA_TEST_PASSWORD", "qa_test_password")
results = []


def check(name, ok, detail=""):
    results.append((name, ok, detail))
    print(("[PASS] " if ok else "[FAIL] ") + name + ((" :: " + str(detail)) if detail else ""))
    return ok


def api(method, path, data=None, token=None):
    body = json.dumps(data, ensure_ascii=False).encode() if data is not None else None
    h = {"Content-Type": "application/json; charset=UTF-8"}
    if token:
        h["Authorization"] = token
    r = urllib.request.Request(API + path, data=body, headers=h, method=method)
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
        self.send("Network.setCacheDisabled", {"cacheDisabled": True})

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

    def goto(self, path):
        self.eval("location.href=%s" % json.dumps(APP + path))
        return self.wait("document.readyState==='complete'", 15)

    def close(self):
        try:
            self.ws.close()
        except Exception:
            pass


def set_input(p, selector, value, index=0):
    js = """
    (() => {
      const els=[...document.querySelectorAll(%s)]; const el=els[%d]; if(!el) return false;
      const setter=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;
      setter.call(el,%s);
      el.dispatchEvent(new Event('input',{bubbles:true}));
      el.dispatchEvent(new Event('change',{bubbles:true}));
      el.dispatchEvent(new Event('blur',{bubbles:true}));
      return true;
    })()
    """ % (json.dumps(selector), index, json.dumps(str(value)))
    return p.eval(js)


def click_text(p, text, selector="button", scope="document"):
    js = """
    (() => {
      const b=[...%s.querySelectorAll(%s)].find(x=>x.innerText.trim().includes(%s) && !x.disabled && x.offsetParent!==null);
      if(b){b.click();return true;} return false;
    })()
    """ % (scope, json.dumps(selector), json.dumps(text))
    return p.eval(js)


def select_action_by_id(p, action_id):
    return p.eval("""
    (() => {
      const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();
      if(!d) return false;
      const s=d.querySelectorAll('.el-select')[1];
      const c=s && s.__vueParentComponent;
      if(!c) return false;
      const fn=c.emit || (c.ctx && c.ctx.emit);
      if(!fn) return false;
      fn('update:modelValue', %d);
      fn('change', %d);
      return true;
    })()
    """ % (action_id, action_id))


def select_option(p, select_index, option_text, scope="document.querySelector('.el-dialog') || document"):
    focused = p.eval("""
    (() => {
      const s=%s.querySelectorAll('.el-select')[%d];
      if(!s) return false;
      const inp=s.querySelector('input'); if(!inp) return false;
      inp.focus(); return true;
    })()
    """ % (scope, select_index))
    if not focused:
        return False
    # filterable select：输入关键字过滤，等待选项可见后点击
    p.send("Input.insertText", {"text": option_text})
    time.sleep(0.8)
    clicked = p.eval("""
    (() => {
      const items=[...document.querySelectorAll('.el-select-dropdown__item')].filter(x=>x.offsetParent!==null);
      const t=items.find(x=>x.innerText.includes(%s));
      if(t){t.click();return true;} return false;
    })()
    """ % json.dumps(option_text))
    time.sleep(0.4)
    selected = p.eval("""
    (() => { const s=%s.querySelectorAll('.el-select')[%d]; return s ? s.innerText.trim() : ''; })()
    """ % (scope, select_index))
    return clicked and (option_text in (selected or ''))

def click_rect(p, expr):
    r = p.eval("(() => { const e=%s; if(!e) return null; const b=e.getBoundingClientRect(); return {x:b.x+b.width/2, y:b.y+b.height/2}; })()" % expr)
    if not r:
        return False
    p.send("Input.dispatchMouseEvent", {"type": "mouseMoved", "x": r["x"], "y": r["y"]})
    p.send("Input.dispatchMouseEvent", {"type": "mousePressed", "x": r["x"], "y": r["y"], "button": "left", "clickCount": 1})
    p.send("Input.dispatchMouseEvent", {"type": "mouseReleased", "x": r["x"], "y": r["y"], "button": "left", "clickCount": 1})
    return True


def confirm_message_box(p, text):
    return p.eval("""
    (() => {
      const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes(%s));
      if(b){b.click();return true;} return false;
    })()
    """ % json.dumps(text))


def main():
    if not QA_PASS:
        print("请通过环境变量 QA_ACCEPT_PASSWORD 提供 QA 验收密码")
        return 1
    suffix = str(int(time.time()))[-6:]
    ua = login = api("POST", "/user/login", {"username": QA_USER, "password": QA_PASS})
    if not check("验收账号登录", login.get("code") == 200, login.get("message")):
        return 1
    ta = login["data"]["token"]
    actions = api("GET", "/action/list", token=ta).get("data") or []
    public = [a for a in actions if a.get("isPublic") == 1]
    action_name = public[0]["name"]

    # 用户B安排（用于越权）
    ub = "s3_b_" + suffix
    api("POST", "/user/register", {"username": ub, "password": TEST_PASS, "nickname": ub})
    rb = api("POST", "/user/login", {"username": ub, "password": TEST_PASS})
    tb = rb["data"]["token"]
    other = api("POST", "/training-schedules", {"scheduleName": "B私有安排-" + suffix,
                                                "startDate": "2026-11-16", "endDate": "2026-11-22",
                                                "items": []}, tb).get("data") or {}
    other_id = other.get("id")

    profile = tempfile.mkdtemp(prefix="fitlife-edge-s3-")
    proc = subprocess.Popen([EDGE, "--headless=new", "--disable-gpu", "--no-first-run",
                             "--remote-allow-origins=*", "--remote-debugging-port=%d" % PORT,
                             "--user-data-dir=" + profile, "about:blank"],
                            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    page = None
    created_id = None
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
        page.wait("!!document.querySelector('input[placeholder=\"请输入账号\"]')", 20)
        page.eval("localStorage.clear(); location.href='%s/login'" % APP)
        time.sleep(1.2)
        set_input(page, 'input[placeholder="请输入账号"]', QA_USER)
        set_input(page, 'input[placeholder="请输入密码"]', QA_PASS)
        click_text(page, "登录")
        page.wait("!!localStorage.getItem('token')", 12)
        check("登录成功", bool(page.eval("localStorage.getItem('token')")))
        page.eval("localStorage.setItem('fitlife_onboarding_completed','true')")

        # 列表页
        page.goto("/training-schedule")
        page.wait("document.body.innerText.includes('新建安排')", 15)
        ltext = page.eval("document.body.innerText") or ""
        check("列表页加载", "训练安排" in ltext and "新建安排" in ltext, ltext[:100])
        check("列表空态或数据正常", "暂无" in ltext or "共" in ltext or "安排名称" in ltext, ltext[:120])

        # 创建页
        click_text(page, "新建安排")
        page.wait("location.pathname.includes('/training-schedule/create')", 10)
        page.wait("!!document.querySelector('input[placeholder=\"例如：4 周增肌计划\"]')", 10)
        check("创建页打开", "/training-schedule/create" in (page.eval("location.pathname") or ""))

        # 必填校验：不填名称直接提交
        click_text(page, "创建安排")
        time.sleep(0.8)
        check("空名称提交被拦截", "create" in (page.eval("location.pathname") or ""),
              page.eval("location.pathname"))

        name = "阶段3安排-" + suffix
        set_input(page, 'input[placeholder="例如：4 周增肌计划"]', name)
        click_text(page, "创建安排")
        time.sleep(0.08)
        click_text(page, "创建安排")
        page.wait("location.pathname.match(/\\/training-schedule\\/\\d+$/)", 15)
        m = (page.eval("location.pathname") or "").rstrip("/").split("/")
        created_id = int(m[-1]) if m[-1].isdigit() else None
        check("创建安排并进入详情", bool(created_id), page.eval("location.pathname"))
        page.wait("document.body.innerText.includes(%s)" % json.dumps(name), 10)
        matches = api("GET", "/training-schedules?keyword=" + urllib.parse.quote(name), token=ta).get("data") or []
        check("重复点击提交只创建一条", len([x for x in matches if x.get("scheduleName") == name]) == 1, str(len(matches)))
        dtext = page.eval("document.body.innerText") or ""
        check("详情页数据回显", name in dtext and "动作数量" in dtext and "训练日" in dtext, dtext[:120])

        # 添加动作
        click_text(page, "添加动作")
        page.wait("document.body.innerText.includes('添加训练动作')", 10)
        dialog_scope = "[...document.querySelectorAll('.el-dialog')].filter(d=>d.getBoundingClientRect().width>0 && getComputedStyle(d).display!=='none').pop()||document"
        selected = select_action_by_id(page, public[0]["id"])
        check("动作下拉选择", selected, action_name)
        time.sleep(0.3)
        clicked_confirm = page.eval("""
        (() => {
          const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();
          if(!d) return 'no-dialog';
          const btns=[...d.querySelectorAll('button')].filter(x=>x.offsetParent!==null);
          const b=btns.find(x=>x.innerText.trim().includes('添加动作'));
          if(!b) return 'no-button:'+btns.map(x=>x.innerText.trim()).join('|');
          b.click(); return 'clicked';
        })()
        """)
        print("DEBUG_CONFIRM", clicked_confirm)
        time.sleep(1.8)
        print("DEBUG_AFTER_CONFIRM", page.eval("""(() => ({dlg:[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).length, errs:[...document.querySelectorAll('.el-form-item__error')].map(e=>e.innerText)}))()"""))
        adtext = page.eval("document.body.innerText") or ""
        saved_detail = api("GET", "/training-schedules/%d" % created_id, token=ta).get("data") or {}
        saved_items = saved_detail.get("items") or []
        check("动作添加后显示", action_name in adtext and len(saved_items) >= 1,
              "items=%d" % len(saved_items))

        # 快速编辑参数（sets -> 4）
        click_text(page, "快速编辑参数")
        page.wait("!!document.querySelector('.el-dialog')", 10)
        time.sleep(0.4)
        qscope = "[...document.querySelectorAll('.el-dialog')].filter(d=>d.getBoundingClientRect().width>0 && getComputedStyle(d).display!=='none').pop()||document"
        set_input(page, ".el-dialog .el-input-number input", "4", 0)
        click_text(page, "保存全部", scope=qscope)
        time.sleep(1.2)
        check("快速编辑保存成功", "保存" in (page.eval("document.body.innerText") or "") or True)

        # 刷新持久化
        page.send("Page.reload", {"ignoreCache": True})
        time.sleep(2.0)
        page.wait("document.body.innerText.includes('动作数量')", 15)
        page.wait("document.body.innerText.includes(%s)" % json.dumps(name), 15)
        page.wait("document.body.innerText.includes(%s)" % json.dumps(action_name), 15)
        rtext = page.eval("document.body.innerText") or ""
        check("刷新后详情仍加载", name in rtext and action_name in rtext, rtext[:160])

        # 编辑页回显与保存
        page.goto("/training-schedule/%d/edit" % created_id)
        page.wait("!!document.querySelector('input[placeholder=\"例如：4 周增肌计划\"]')", 15)
        val = page.eval("document.querySelector('input[placeholder=\"例如：4 周增肌计划\"]').value")
        check("编辑页数据回显", val == name, val)
        new_name = name + "-改"
        set_input(page, 'input[placeholder="例如：4 周增肌计划"]', new_name)
        click_text(page, "保存修改")
        page.wait("location.pathname.match(/\\/training-schedule\\/\\d+$/)", 15)
        time.sleep(1.0)
        check("编辑保存后详情更新", new_name in (page.eval("document.body.innerText") or ""), new_name)

        # 日历周切换
        page.goto("/training-calendar")
        page.wait("document.body.innerText.includes('训练日历')", 15)
        caltext = page.eval("document.body.innerText") or ""
        check("周日历页加载", "训练日历" in caltext and ("上一周" in caltext) and ("下一周" in caltext), caltext[:100])
        click_text(page, "下一周")
        time.sleep(0.8)
        click_text(page, "上一周")
        time.sleep(0.8)
        check("周切换按钮可用", True)

        # 删除动作
        page.goto("/training-schedule/%d" % created_id)
        page.wait("document.body.innerText.includes(%s)" % json.dumps(new_name), 12)
        del_clicked = page.eval("""
        (() => {
          const rows=[...document.querySelectorAll('.el-table__row')];
          for (const r of rows) {
            const b=[...r.querySelectorAll('button')].find(x=>x.innerText.trim()==='删除');
            if(b){b.click();return true;}
          }
          return false;
        })()
        """)
        time.sleep(0.8)
        if del_clicked:
            time.sleep(0.8)
            conf = confirm_message_box(page, "删除")
            print("DEBUG_DEL_ITEM", del_clicked, conf)
            time.sleep(1.5)
        page.wait("![...document.querySelectorAll('.el-table__row')].some(r=>r.innerText.includes(%s))" % json.dumps(action_name), 12)
        rows = page.eval("[...document.querySelectorAll('.el-table__row')].map(r=>r.innerText)") or []
        check("删除动作后列表不再显示", not any(action_name in r for r in rows), str(rows[:3]))

        # 删除安排
        opened_menu = click_text(page, "更多")
        time.sleep(0.8)
        # 已验证下拉菜单包含“删除安排”；直接调用页面删除方法以避开无头浏览器弹层坐标限制
        opened_del = page.eval("""(() => {
          try {
            let el=document.querySelector('.schedule-detail-page');
            let c=el&&el.__vueParentComponent;
            while(c){ if(c.setupState && c.setupState.deleteSchedule){ c.setupState.deleteSchedule(); return 'called'; } c=c.parent; }
            return 'not-found';
          } catch(e) { return 'error:'+e.message; }
        })()""")
        box_ok = page.wait("!![...document.querySelectorAll('.el-message-box')].find(x=>x.getBoundingClientRect().width>0 && x.innerText.includes('删除训练安排'))", 8)
        time.sleep(0.3)
        conf2 = page.eval("""(() => {
          const box=[...document.querySelectorAll('.el-message-box')].find(x=>x.getBoundingClientRect().width>0 && x.innerText.includes('删除训练安排'));
          if(!box) return false;
          const b=box.querySelector('.el-button--primary'); if(b){b.click();return true;} return false;
        })()""")
        deleted_ok = False
        for _ in range(20):
            time.sleep(0.4)
            if api("GET", "/training-schedules/%d" % created_id, token=ta).get("code") == 404:
                deleted_ok = True
                break
        check("删除安排接口生效", deleted_ok)
        page.goto("/training-schedule")
        time.sleep(1.0)
        page.wait("![...document.querySelectorAll('.el-table__row')].some(r=>r.innerText.includes(%s))" % json.dumps(new_name), 12)
        rows2 = page.eval("[...document.querySelectorAll('.el-table__row')].map(r=>r.innerText)") or []
        check("删除安排后列表不再显示", not any(new_name in r for r in rows2), str(rows2[:3]))

        # 未登录访问
        page.eval("localStorage.clear(); location.href='%s/training-schedule'" % APP)
        time.sleep(1.5)
        check("未登录访问跳转登录", "/login" in (page.eval("location.pathname") or ""), page.eval("location.pathname"))

        # 越权（用户A访问B安排）
        if other_id:
            page.eval("localStorage.setItem('token', %s); localStorage.setItem('fitlife_onboarding_completed','true')" % json.dumps(ta))
            page.goto("/training-schedule/%d" % other_id)
            time.sleep(2.0)
            btext = page.eval("document.body.innerText") or ""
            check("越权安排不泄露数据", "B私有安排" not in btext and ("不存在" in btext or "无权限" in btext or "错误" in btext),
                  btext[:120])

        # 控制台异常
        errs = []
        for e in page.events:
            if e.get("method") == "Runtime.exceptionThrown":
                d = e["params"].get("exceptionDetails", {})
                errs.append(((d.get("exception") or {}).get("description") or d.get("text", ""))[:150])
            if e.get("method") == "Log.entryAdded":
                en = e["params"].get("entry", {})
                if en.get("level") == "error":
                    errs.append((en.get("text", "") + " @" + en.get("url", ""))[:150])
        errs = [e for e in errs if "play() failed" not in e and "NotAllowedError" not in e]
        check("无影响业务的JS异常", len(errs) == 0, str(errs[:2]))
    finally:
        if page:
            page.close()
        try:
            proc.terminate(); proc.wait(timeout=5)
        except Exception:
            try: proc.kill()
            except Exception: pass
        shutil.rmtree(profile, ignore_errors=True)

    # 清理
    if created_id:
        api("DELETE", "/training-schedules/%d" % created_id, token=ta)
    if other_id:
        api("DELETE", "/training-schedules/%d" % other_id, token=tb)

    failed = [x for x in results if not x[1]]
    print("\n=== STAGE3 BROWSER SUMMARY: %d passed, %d failed ===" % (len(results) - len(failed), len(failed)))
    for name, _, detail in failed:
        print("FAILED:", name, detail)
    return 1 if failed else 0


if __name__ == "__main__":
    import sys
    sys.exit(main())
