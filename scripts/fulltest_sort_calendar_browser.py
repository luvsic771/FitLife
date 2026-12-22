import json,os,shutil,subprocess,tempfile,time,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 body=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=body,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=30) as x:return json.loads(x.read().decode())
def main():
 t=api("POST","/user/login",{"username":"qa_fulltest","password":os.environ["QA_FULLTEST_PASSWORD"]})["data"]["token"]
 seed=json.load(open("scripts/fulltest_seed_result.json",encoding="utf-8"));sid=seed["schedules"]["future"]
 ps=api("GET",f"/training-schedules/{sid}/plan-sets",t=t)["data"]["planSets"];before=[(p["id"],p["setNo"]) for p in ps]
 prof=tempfile.mkdtemp(prefix="fitlife-sort-");proc=None;page=None
 def check(n,ok,d=""):print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT");page=Page(target["webSocketDebuggerUrl"])
  page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/plan/schedules/%d'"%(json.dumps(t),sid));time.sleep(2)
  drag=page.eval("""(()=>{const items=[...document.querySelectorAll('.plan-sort-item')];if(items.length<2)return false;const dt=new DataTransfer();items[0].dispatchEvent(new DragEvent('dragstart',{bubbles:true,dataTransfer:dt}));items[1].dispatchEvent(new DragEvent('dragover',{bubbles:true,cancelable:true,dataTransfer:dt}));items[1].dispatchEvent(new DragEvent('drop',{bubbles:true,cancelable:true,dataTransfer:dt}));return true})()""");time.sleep(1.2)
  ps2=api("GET",f"/training-schedules/{sid}/plan-sets",t=t)["data"]["planSets"];after=[(p["id"],p["setNo"]) for p in ps2]
  check("计划组拖拽排序",bool(drag) and before!=after,str(before)+" -> "+str(after))
  # refresh and confirm same order
  page.eval("location.reload()");time.sleep(1.5)
  ps3=api("GET",f"/training-schedules/{sid}/plan-sets",t=t)["data"]["planSets"]
  check("排序刷新保持",[(p["id"],p["setNo"]) for p in ps3]==after,str([(p["id"],p["setNo"]) for p in ps3]))
  # calendar drag future schedule from 25 to 23
  page.eval("location.href='http://localhost:3000/calendar'");time.sleep(1.6)
  d0=api("GET",f"/training-schedules/{sid}",t=t)["data"]["schedule"].get("scheduleDate")
  drag2=page.eval("""(()=>{const chips=[...document.querySelectorAll('.task-chip')];const chip=chips.find(x=>x.innerText.includes('未来安排-胸'));if(!chip)return false;const cells=[...document.querySelectorAll('.day-cell')];const target=cells.find(c=>!c.classList.contains('muted')&&c.querySelector('.day-num')&&c.querySelector('.day-num').innerText.trim()==='23');if(!target)return false;const dt=new DataTransfer();chip.dispatchEvent(new DragEvent('dragstart',{bubbles:true,dataTransfer:dt}));target.dispatchEvent(new DragEvent('dragover',{bubbles:true,cancelable:true,dataTransfer:dt}));target.dispatchEvent(new DragEvent('drop',{bubbles:true,cancelable:true,dataTransfer:dt}));return true})()""");time.sleep(1.5)
  d1=api("GET",f"/training-schedules/{sid}",t=t)["data"]["schedule"].get("scheduleDate")
  check("日历拖拽改期",bool(drag2) and d1=="2026-11-23",f"{d0} -> {d1}")
  # restore
  api("POST",f"/training-schedules/{sid}/reschedule",{"scheduleDate":"2026-11-25"},t)
  d2=api("GET",f"/training-schedules/{sid}",t=t)["data"]["schedule"].get("scheduleDate")
  check("改期恢复",d2=="2026-11-25",d2)
  errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown" and "chrome-extension" not in str(e)]
  check("无JS异常",len(errs)==0,str(errs[:1]))
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
if __name__=="__main__":main()
