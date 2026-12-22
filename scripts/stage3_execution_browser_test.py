# -*- coding: utf-8 -*-
"""Execution page real-browser smoke: complete/correct/skip."""
import json, os, shutil, subprocess, tempfile, time, urllib.request
from stage3_browser_test import Page, json_get, EDGE, PORT, API

def api(method, path, data=None, token=None):
    body=json.dumps(data,ensure_ascii=False).encode() if data is not None else None
    h={"Content-Type":"application/json"}
    if token:h["Authorization"]=token
    r=urllib.request.Request(API+path,data=body,headers=h,method=method)
    with urllib.request.urlopen(r,timeout=15) as x:return json.loads(x.read().decode())

def main():
    login=api("POST","/user/login",{"username":"qa_accept","password":os.environ["QA_ACCEPT_PASSWORD"]})
    t=login["data"]["token"]
    active=api("GET","/training-sessions/active",token=t).get("data")
    if active:
        sid=(active.get("session") or {}).get("id")
        if sid: api("POST","/training-sessions/%d/interrupt"%sid,{"endReason":"browser cleanup"},t)
    acts=api("GET","/action/list",token=t)["data"]; a=[x for x in acts if x.get("isPublic")==1][0]
    sch=api("POST","/training-schedules",{"scheduleName":"浏览器执行-"+str(int(time.time())),"scheduleDate":"2026-11-20","items":[{"actionId":a["id"],"plannedSets":2,"plannedReps":10,"plannedWeight":25}]},t)["data"]
    sess=api("POST","/training-sessions",{"scheduleId":sch["id"]},t)["data"]["session"]
    prof=tempfile.mkdtemp(prefix="fitlife-s3-exec-"); proc=None; page=None
    try:
        proc=subprocess.Popen([EDGE,"--headless=new","--disable-gpu","--no-first-run","--remote-allow-origins=*",
            "--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        for _ in range(50):
            try: json_get("http://127.0.0.1:%d/json/version"%PORT); break
            except Exception: time.sleep(.3)
        target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT")
        page=Page(target["webSocketDebuggerUrl"])
        page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/training-execution/%d'"%(json.dumps(t),sess["id"]))
        time.sleep(2.5)
        def check(n,ok,d=""): print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
        body=page.eval("document.body.innerText") or ""
        check("执行页加载", "训练执行" in body and a["name"] in body, body[:80])
        # click first completion checkbox
        clicked=page.eval("""(()=>{const cb=document.querySelector('.sets-table .el-checkbox__input'); if(!cb)return false;cb.click();return true;})()""")
        time.sleep(2)
        body=page.eval("document.body.innerText") or ""
        check("逐组完成操作", clicked and ("已完成" in body), body[:100])
        # correction button visible
        has=page.eval("(()=>[...document.querySelectorAll('button')].some(b=>b.innerText.includes('纠错')))()")
        check("纠错入口显示", bool(has))
        if has:
            page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('纠错'));if(b)b.click();return true})()""")
            time.sleep(.8)
            body=page.eval("document.body.innerText") or ""
            check("纠错弹窗打开", "纠错有效完成数据" in body)
            page.eval("""(()=>{const b=[...document.querySelectorAll('.el-dialog__footer button')].find(x=>x.innerText.includes('取消'));if(b)b.click();return true})()""")
        # skip second
        skip=page.eval("""(()=>{const b=[...document.querySelectorAll('.sets-table button')].find(x=>x.innerText.includes('跳过'));if(b){b.click();return true}return false})()""")
        time.sleep(.6)
        body=page.eval("document.body.innerText") or ""
        check("本次跳过确认弹窗", "本次仅跳过当前组" in body, body[:100])
        page.eval("""(()=>{const b=document.querySelector('.el-message-box__btns .el-button--primary');if(b)b.click();return true})()""")
        time.sleep(1.5)
        body=page.eval("document.body.innerText") or ""
        check("本次跳过操作", bool(skip) and ("本次跳过" in body), body[:100])
        errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown"]
        check("执行页无JS异常", len(errs)==0, str(errs[:1]))
    finally:
        if page: page.close()
        if proc:
            try: proc.terminate(); proc.wait(timeout=5)
            except Exception: proc.kill()
        shutil.rmtree(prof,ignore_errors=True)
        api("DELETE","/training-schedules/%d"%sch["id"],token=t)

if __name__=="__main__": main()
