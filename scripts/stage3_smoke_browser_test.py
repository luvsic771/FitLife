# -*- coding: utf-8 -*-
"""Stage3 route/browser smoke (Edge CDP)."""
import json, os, shutil, subprocess, tempfile, time, urllib.request
from stage3_browser_test import Page, json_get, EDGE, PORT, APP, API
# use local http helper to avoid importing test main
def api_login():
    body=json.dumps({"username":"qa_accept","password":os.environ["QA_ACCEPT_PASSWORD"]}).encode()
    r=urllib.request.Request(API+"/user/login",data=body,headers={"Content-Type":"application/json"},method="POST")
    with urllib.request.urlopen(r,timeout=10) as x:return json.loads(x.read().decode())["data"]["token"]
def check(name,ok,detail=""):
    print(("[PASS] " if ok else "[FAIL] ")+name+(" :: "+str(detail) if detail else ""));return ok
def main():
    token=api_login()
    prof=tempfile.mkdtemp(prefix="fitlife-s3-smoke-")
    proc=subprocess.Popen([EDGE,"--headless=new","--disable-gpu","--no-first-run","--remote-allow-origins=*",
        "--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    page=None
    try:
        ok=False
        for _ in range(50):
            try: json_get("http://127.0.0.1:%d/json/version"%PORT); ok=True; break
            except Exception: time.sleep(.3)
        check("Edge启动",ok)
        target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT")
        page=Page(target["webSocketDebuggerUrl"])
        page.wait("document.readyState==='complete'",15)
        page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/today'"%json.dumps(token))
        time.sleep(2)
        checks=[("/today","今日训练"),("/plan/schedules","我的训练安排"),("/plan/templates","训练模板"),("/calendar","训练日历"),("/data/history","训练历史"),("/data/body","身体数据"),("/data/goals","健身目标"),("/data/statistics","数据统计"),("/settings","系统设置"),("/profile","个人资料")]
        for path,text in checks:
            page.goto(path); time.sleep(1.5)
            body=page.eval("document.body.innerText") or ""
            check(path+" 页面", text in body, body[:80])
        # four nav present
        page.goto("/today"); time.sleep(1.2)
        body=page.eval("document.body.innerText") or ""
        check("四大一级导航", all(x in body for x in ["今日训练","训练计划","训练日历","训练数据"]), body[:120])
        errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown"]
        check("无JS异常",len(errs)==0,str(errs[:1]))
    finally:
        if page: page.close()
        try: proc.terminate(); proc.wait(timeout=5)
        except Exception: proc.kill()
        shutil.rmtree(prof,ignore_errors=True)
if __name__=="__main__":
    main()
