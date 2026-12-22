import json,os,shutil,subprocess,tempfile,time,base64,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 b=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=b,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=30) as x:return json.loads(x.read().decode())
def main():
 t=api("POST","/user/login",{"username":"qa_fulltest","password":os.environ["QA_FULLTEST_PASSWORD"]})["data"]["token"]
 # clean active
 a=api("GET","/training-sessions/active",t=t).get("data")
 if a:
  ss=a.get("session") or a
  if ss.get("id"):api("POST","/training-sessions/%d/interrupt"%ss["id"],{"endReason":"confirm test cleanup"},t)
 goals=api("GET","/goal/list",t=t)["data"] or []
 g=api("POST","/goal/create",{"title":"[AUTO_TEST] 弹窗删除目标","goalType":0,"startValue":70,"targetValue":65},t)["data"]
 acts=api("GET","/action/list",t=t)["data"];aid=[x for x in acts if x["name"]=="[AUTO_TEST] 杠铃卧推"][0]["id"]
 sch=api("POST","/training-schedules",{"scheduleName":"[AUTO_TEST] 弹窗放弃安排","scheduleDate":"2026-11-21","startDate":"2026-11-21","endDate":"2026-11-21","periodWeeks":1,"weeklyFrequency":1,"items":[{"actionId":aid,"trainingDay":1,"plannedSets":1,"plannedReps":10,"plannedWeight":20}]},t)["data"]
 sess=api("POST","/training-sessions",{"scheduleId":sch["id"]},t)["data"]["session"]
 ps=api("GET",f"/training-schedules/{sch['id']}/plan-sets",t=t)["data"]["planSets"];psid=ps[0]["id"]
 prof=tempfile.mkdtemp(prefix="fitlife-confirm-");proc=None;page=None
 def check(n,ok,d=""):print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
 def open_delete_goal():
  page.eval("""(()=>{const card=[...document.querySelectorAll('.goal-card')].find(c=>c.innerText.includes('[AUTO_TEST] 弹窗删除目标'));if(!card)return false;const b=[...card.querySelectorAll('button')].find(x=>x.innerText.trim()==='删除');if(b)b.click();return true})()""")
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  tg=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT");page=Page(tg["webSocketDebuggerUrl"])
  page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/data/goals'"%json.dumps(t));time.sleep(2)
  open_delete_goal();time.sleep(.8)
  body=page.eval("document.body.innerText") or ""
  check("目标删除确认弹窗", "删除目标" in body, body[:80])
  geom=page.eval("""(()=>{const b=document.querySelector('.el-message-box');if(!b)return null;const r=b.getBoundingClientRect();const o=b.closest('.el-overlay-message-box').getBoundingClientRect();const cs=getComputedStyle(b);return {cx:r.x+r.width/2,cy:r.y+r.height/2,ox:o.x+o.width/2,oy:o.y+o.height/2,w:r.width,r:cs.borderRadius,bg:cs.backgroundColor}})()""")
  check("确认弹窗居中",geom and abs(geom['cx']-geom['ox'])<2 and abs(geom['cy']-geom['oy'])<2,geom)
  check("确认弹窗统一样式",geom and abs(geom['w']-460)<2 and geom['r'].startswith('20px'),geom)
  shot=page.send("Page.captureScreenshot",{"format":"png"});open("docs/screenshots/confirm_delete_goal.png","wb").write(base64.b64decode(shot["data"]))
  # cancel and verify data unchanged
  page.eval("""(()=>{const b=document.querySelector('.el-message-box__btns .el-button--default');if(b)b.click();return true})()""");time.sleep(.6)
  g2=[x for x in api("GET","/goal/list",t=t)["data"] if x["id"]==g["id"]]
  check("取消删除不改数据",bool(g2),len(g2))
  # confirm delete
  open_delete_goal();time.sleep(.5)
  page.eval("""(()=>{const b=document.querySelector('.el-message-box__btns .el-button--primary');if(b)b.click();return true})()""");time.sleep(1)
  g3=[x for x in api("GET","/goal/list",t=t)["data"] if x["id"]==g["id"]]
  check("确认删除生效",not g3,len(g3))
  # permanent abandon scenario
  page.eval("location.href='http://localhost:3000/training-execution/%d'"%sess["id"]);time.sleep(2)
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('永久放弃'));if(b)b.click();return true})()""");time.sleep(.6)
  body=page.eval("document.body.innerText") or "";check("永久放弃确认弹窗", "永久放弃后" in body, body[:100])
  geo2=page.eval("""(()=>{const b=document.querySelector('.el-message-box');if(!b)return null;const r=b.getBoundingClientRect();const o=b.closest('.el-overlay-message-box').getBoundingClientRect();return {cx:r.x+r.width/2,cy:r.y+r.height/2,ox:o.x+o.width/2,oy:o.y+o.height/2}})()""")
  check("永久放弃弹窗居中",geo2 and abs(geo2['cx']-geo2['ox'])<2 and abs(geo2['cy']-geo2['oy'])<2,geo2)
  page.eval("""(()=>{const b=document.querySelector('.el-message-box__btns .el-button--default');if(b)b.click();return true})()""");time.sleep(.5)
  ps2=api("GET",f"/training-schedules/{sch['id']}/plan-sets",t=t)["data"]["planSets"];st=[x for x in ps2 if x["id"]==psid][0]["status"]
  check("取消永久放弃不改状态",st==0,st)
  # click abandon again confirm
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('永久放弃'));if(b)b.click();return true})()""");time.sleep(.5)
  page.eval("""(()=>{const b=document.querySelector('.el-message-box__btns .el-button--primary');if(b)b.click();return true})()""");time.sleep(1)
  ps3=api("GET",f"/training-schedules/{sch['id']}/plan-sets",t=t)["data"]["planSets"];st3=[x for x in ps3 if x["id"]==psid][0]["status"]
  check("确认永久放弃生效且与跳过不同",st3==2,st3)
  errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown" and "chrome-extension" not in str(e)]
  check("无JS异常",len(errs)==0,str(errs[:1]))
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
  try: api("DELETE","/goal/delete/%d"%g["id"],t=t)
  except: pass
  try:
   a=api("GET","/training-sessions/active",t=t).get("data")
   ss=a.get("session") or a
   if ss.get("id"):api("POST","/training-sessions/%d/interrupt"%ss["id"],{"endReason":"cleanup"},t)
  except: pass
  try: api("DELETE","/training-schedules/%d"%sch["id"],t=t)
  except: pass
if __name__=="__main__":main()
