# -*- coding: utf-8 -*-
"""UI/UX browser verification: selectors, dialog center, finish warning, goal result."""
import json, os, shutil, subprocess, tempfile, time, urllib.request
from stage3_browser_test import Page, json_get, EDGE, PORT, API

def api(method, path, data=None, token=None):
    body=json.dumps(data,ensure_ascii=False).encode() if data is not None else None
    h={"Content-Type":"application/json"}
    if token:h["Authorization"]=token
    r=urllib.request.Request(API+path,data=body,headers=h,method=method)
    with urllib.request.urlopen(r,timeout=20) as x:return json.loads(x.read().decode())

def main():
    login=api("POST","/user/login",{"username":"qa_accept","password":os.environ["QA_ACCEPT_PASSWORD"]})
    t=login["data"]["token"]
    active=api("GET","/training-sessions/active",token=t).get("data")
    if active:
        sid=(active.get("session") or {}).get("id")
        if sid: api("POST","/training-sessions/%d/interrupt"%sid,{"endReason":"ui cleanup"},t)
    acts=api("GET","/action/list",token=t)["data"]; a=[x for x in acts if x.get("isPublic")==1][0]
    sch=api("POST","/training-schedules",{"scheduleName":"UI验收-"+str(int(time.time())),"scheduleDate":"2026-11-22","items":[{"actionId":a["id"],"plannedSets":2,"plannedReps":10,"plannedWeight":20}]},t)["data"]
    sess=api("POST","/training-sessions",{"scheduleId":sch["id"]},t)["data"]["session"]
    goal=api("POST","/goal/create",{"title":"UI验收体重目标","goalType":0,"startValue":70,"targetValue":65},t).get("data") or {}
    prof=tempfile.mkdtemp(prefix="fitlife-uiux-"); proc=None; page=None
    try:
        proc=subprocess.Popen([EDGE,"--headless=new","--disable-gpu","--no-first-run","--remote-allow-origins=*",
            "--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        for _ in range(50):
            try: json_get("http://127.0.0.1:%d/json/version"%PORT); break
            except Exception: time.sleep(.3)
        target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT")
        page=Page(target["webSocketDebuggerUrl"])
        page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/data/goals'"%json.dumps(t))
        time.sleep(2)
        def check(n,ok,d=""): print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
        # open goal dialog
        page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('新增目标'));if(b)b.click();return true})()""")
        time.sleep(.7)
        check("新增目标弹窗", "新增目标" in (page.eval("document.body.innerText") or ""))
        # select goal type
        page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const s=d.querySelectorAll('.el-select')[0];s.querySelector('.el-select__wrapper').click();return true})()""")
        time.sleep(.4)
        page.eval("""(()=>{const i=[...document.querySelectorAll('.el-select-dropdown__item')].find(x=>x.innerText.includes('力量目标'));if(i)i.click();return true})()""")
        time.sleep(.4)
        selected=page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();return d.querySelectorAll('.el-select')[0].innerText.trim()})()""")
        check("目标类型选中显示", "力量" in (selected or ""), selected)
        # action select
        page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const s=d.querySelectorAll('.el-select')[1];s.querySelector('.el-select__wrapper').click();return true})()""")
        time.sleep(.5)
        page.eval("""(()=>{const i=[...document.querySelectorAll('.el-select-dropdown__item')].find(x=>x.innerText.includes(%s));if(i)i.click();return true})()"""%json.dumps(a["name"]))
        time.sleep(.4)
        selected2=page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();return d.querySelectorAll('.el-select')[1].innerText.trim()})()""")
        check("目标动作选中显示", a["name"] in (selected2 or ""), selected2)
        border=page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const s=d.querySelector('.el-select');const w=s.querySelector('.el-select__wrapper');const i=s.querySelector('input');return {wb:getComputedStyle(w).borderTopWidth,ws:getComputedStyle(w).boxShadow,ib:getComputedStyle(i).borderTopWidth,iw:i.getBoundingClientRect().width,ih:i.getBoundingClientRect().height,op:getComputedStyle(i).opacity,bc:getComputedStyle(i).borderTopColor,bs:getComputedStyle(i).borderTopStyle}})()""")
        check("选择器单层边框", border and "inset" in str(border.get("ws","")) and (border.get("ib") in ("0px","0") or border.get("iw",1)<2 or border.get("op")=="0" or border.get("bs")=="none" or border.get("bc")=="rgba(0, 0, 0, 0)"), str(border))
        rect=page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const r=d.getBoundingClientRect();const ov=d.closest('.el-overlay-dialog')||d.parentElement;const o=ov.getBoundingClientRect();return {cx:r.x+r.width/2,cy:r.y+r.height/2,ox:o.x+ov.clientWidth/2,oy:o.y+ov.clientHeight/2,vw:innerWidth,vh:innerHeight}})()""")
        check("弹窗水平垂直居中", rect and abs(rect["cx"]-rect["ox"])<2 and abs(rect["cy"]-rect["oy"])<2, str(rect))
        page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const b=[...d.querySelectorAll('button')].find(x=>x.innerText.includes('取消'));if(b)b.click();return true})()""")
        # finish warning
        page.eval("location.href='http://localhost:3000/training-execution/%d'"%sess["id"])
        time.sleep(2)
        page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='结束训练');if(b)b.click();return true})()""")
        time.sleep(1)
        body=page.eval("document.body.innerText") or ""
        check("结束训练缺失提醒", "训练记录尚未填写完整" in body, body[:120])
        page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('返回补充'));if(b)b.click();return true})()""")
        # goal complete
        page.eval("location.href='http://localhost:3000/data/goals'")
        time.sleep(2)
        page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='完成');if(b)b.click();return true})()""")
        time.sleep(.6)
        page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('确认完成'));if(b)b.click();return true})()""")
        time.sleep(1.2)
        body=page.eval("document.body.innerText") or ""
        check("目标完成成果弹窗", "目标已完成" in body or "完成成果" in body, body[:150])
        errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown" and "chrome-extension" not in str(e) and "NotAllowedError" not in str(e)]
        check("无JS异常", len(errs)==0, str(errs[:1]))
    finally:
        if page: page.close()
        if proc:
            try: proc.terminate(); proc.wait(timeout=5)
            except Exception: proc.kill()
        shutil.rmtree(prof,ignore_errors=True)
        if goal.get("id"): api("DELETE","/goal/delete/%d"%goal["id"],token=t)
        api("DELETE","/training-schedules/%d"%sch["id"],token=t)

if __name__=="__main__": main()
