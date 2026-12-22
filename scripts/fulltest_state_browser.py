# -*- coding: utf-8 -*-
import json,os,shutil,subprocess,tempfile,time,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 body=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=body,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=30) as x:return json.loads(x.read().decode())
def main():
 t=api("POST","/user/login",{"username":"qa_fulltest","password":os.environ["QA_FULLTEST_PASSWORD"]})["data"]["token"]
 active=api("GET","/training-sessions/active",t=t).get("data")
 if active:
  _a=active.get("session") or active
  if _a.get("id"):
   api("POST","/training-sessions/%d/interrupt"%_a["id"],{"endReason":"state test cleanup"},t)
 acts=api("GET","/action/list",t=t)["data"]; aid=[a for a in acts if a["name"]=="[AUTO_TEST] 杠铃卧推"][0]["id"]
 sch=api("POST","/training-schedules",{"scheduleName":"[AUTO_TEST] 状态弹窗测试","scheduleDate":"2026-11-21","startDate":"2026-11-21","endDate":"2026-11-21","periodWeeks":1,"weeklyFrequency":1,"items":[{"actionId":aid,"trainingDay":1,"plannedSets":2,"plannedReps":10,"plannedWeight":30}]},t)["data"]
 sid=sch["id"]; sess=api("POST","/training-sessions",{"scheduleId":sid},t)["data"]; sess=sess.get("session",sess); session_id=sess["id"]
 sch2=api("POST","/training-schedules",{"scheduleName":"[AUTO_TEST] 正常结束测试","scheduleDate":"2026-11-21","startDate":"2026-11-21","endDate":"2026-11-21","periodWeeks":1,"weeklyFrequency":1,"items":[{"actionId":aid,"trainingDay":1,"plannedSets":1,"plannedReps":10,"plannedWeight":30}]},t)["data"]
 sid2=sch2["id"]
 session2=None
 prof=tempfile.mkdtemp(prefix="fitlife-state-");proc=None;page=None
 def check(n,ok,d=""):print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT");page=Page(target["webSocketDebuggerUrl"])
  page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/training-execution/%d'"%(json.dumps(t),session_id));time.sleep(2)
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='暂停');if(b)b.click();return true})()""");time.sleep(1.2)
  body=page.eval("document.body.innerText") or ""; check("暂停弹窗显示", "训练已暂停" in body and "剩余组数" in body, body[:100])
  geom=page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();if(!d)return null;const r=d.getBoundingClientRect();const o=d.closest('.el-overlay-dialog').getBoundingClientRect();return {cx:r.x+r.width/2,cy:r.y+r.height/2,ox:o.x+o.width/2,oy:o.y+o.height/2}})()""")
  check("暂停弹窗居中", geom and abs(geom['cx']-geom['ox'])<2 and abs(geom['cy']-geom['oy'])<2, geom)
  page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const b=[...d.querySelectorAll('button')].find(x=>x.innerText.includes('继续训练'));if(b)b.click();return true})()""");time.sleep(1)
  body=page.eval("document.body.innerText") or ""; st=api("GET","/training-sessions/%d"%session_id,t=t)["data"]["session"];check("继续训练恢复计时", st.get("paused")==0 and "训练进行中" in body, body[:100])
  # pause again and interrupt via dialog
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='暂停');if(b)b.click();return true})()""");time.sleep(1)
  page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const b=[...d.querySelectorAll('button')].find(x=>x.innerText.includes('中断训练'));if(b)b.click();return true})()""");time.sleep(.7)
  body=page.eval("document.body.innerText") or "";check("中断二次确认", "中断后不会生成本次训练记录" in body, body[:100])
  # cancel then confirm
  page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('取消'));if(b)b.click();return true})()""");time.sleep(.3)
  body=page.eval("document.body.innerText") or "";check("取消中断保留会话", "训练已暂停" in body or "训练执行" in body, body[:80])
  # cancel path returns to paused session; use top interrupt button then confirm
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='中断训练');if(b)b.click();return true})()""");time.sleep(.5)
  page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('中断训练'));if(b)b.click();return true})()""");time.sleep(1.5)
  body=page.eval("document.body.innerText") or "";check("确认中断完成", "训练已中断" in body, body[:120])
  # normal finish second session
  r2=api("POST","/training-sessions",{"scheduleId":sid2},t); session2=r2.get("data",{}).get("session",{}).get("id")
  check("创建正常结束测试会话", bool(session2), session2)
  page.eval("location.href='http://localhost:3000/training-execution/%d'"%session2);time.sleep(2)
  # complete the first set checkbox
  page.eval("""(()=>{const cb=document.querySelector('.sets-table .el-checkbox__input');if(cb)cb.click();return true})()""");time.sleep(1)
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='结束训练');if(b)b.click();return true})()""");time.sleep(.8)
  body=page.eval("document.body.innerText") or ""
  if "训练记录尚未填写完整" in body:
   page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('确认结束'));if(b)b.click();return true})()""");time.sleep(1.5)
  else:
   page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.trim()==='结束训练');if(b)b.click();return true})()""");time.sleep(1.5)
  body=page.eval("document.body.innerText") or "";check("正常结束总结弹窗", "训练完成总结" in body and "训练完成" in body, body[:120])
  errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown" and "chrome-extension" not in str(e)]
  check("状态流程无JS异常",len(errs)==0,str(errs[:1]))
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
  # cleanup: interrupt active, delete schedules
  try:
   a=api("GET","/training-sessions/active",t=t).get("data")
   if a:
    # active shape may session
    ss=a.get("session") or a
    if ss.get("id"):call=api("POST","/training-sessions/%d/interrupt"%ss["id"],{"endReason":"cleanup"},t)
  except Exception: pass
  for x in (sid,sid2):
   try: api("DELETE","/training-schedules/%d"%x,t=t)
   except Exception: pass
if __name__=="__main__":main()
