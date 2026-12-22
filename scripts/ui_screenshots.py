import json,os,shutil,subprocess,tempfile,time,base64,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 body=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=body,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=20) as x:return json.loads(x.read().decode())
def main():
 t=api("POST","/user/login",{"username":"qa_accept","password":os.environ["QA_ACCEPT_PASSWORD"]})["data"]["token"]
 active=api("GET","/training-sessions/active",t=t).get("data")
 if active:
  _sid=(active.get("session") or {}).get("id")
  if _sid: api("POST","/training-sessions/%d/interrupt"%_sid,{"endReason":"screenshot cleanup"},t)
 acts=api("GET","/action/list",t=t)["data"]; pub=[x for x in acts if x.get("isPublic")==1][0]
 sch=api("POST","/training-schedules",{"scheduleName":"UI截图-"+str(int(time.time())),"scheduleDate":"2026-11-24","items":[{"actionId":pub["id"],"plannedSets":2,"plannedReps":10,"plannedWeight":20}]},t)["data"]
 sess=api("POST","/training-sessions",{"scheduleId":sch["id"]},t)["data"]["session"]
 prof=tempfile.mkdtemp(prefix="fitlife-shots-");proc=None;page=None
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT")
  page=Page(target["webSocketDebuggerUrl"]);page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true')"%json.dumps(t))
  pages=[('today','/today'),('plan','/plan/schedules'),('templates','/plan/templates'),('calendar','/calendar'),('statistics','/data/statistics'),('goals','/data/goals'),('execution','/training-execution/%d'%sess['id']),('settings','/settings')]
  for w,h in [(1280,800),(1366,768),(1440,900),(1920,1080)]:
   page.send("Emulation.setDeviceMetricsOverride",{"width":w,"height":h,"deviceScaleFactor":1,"mobile":False})
   for name,path in pages:
    page.eval("location.href='http://localhost:3000%s'"%path);time.sleep(1.3)
    shot=page.send("Page.captureScreenshot",{"format":"png","captureBeyondViewport":False})
    open("docs/screenshots/uiux/%s_%dx%d.png"%(name,w,h),"wb").write(base64.b64decode(shot["data"]))
  print("screenshots",len(pages)*4)
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
  api("DELETE","/training-schedules/%d"%sch['id'],t=t)
if __name__=="__main__":main()
