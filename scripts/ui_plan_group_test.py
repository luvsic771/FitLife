import json,os,shutil,subprocess,tempfile,time,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 body=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=body,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=20) as x:return json.loads(x.read().decode())
def main():
 login=api("POST","/user/login",{"username":"qa_accept","password":os.environ["QA_ACCEPT_PASSWORD"]});t=login["data"]["token"]
 active=api("GET","/training-sessions/active",t=t).get("data")
 if active:
  sid=(active.get("session") or {}).get("id")
  if sid:api("POST","/training-sessions/%d/interrupt"%sid,{"endReason":"cleanup"},t)
 acts=api("GET","/action/list",t=t)["data"];pub=[x for x in acts if x.get("isPublic")==1][:2]
 sch=api("POST","/training-schedules",{"scheduleName":"计划组UI-"+str(int(time.time())),"scheduleDate":"2026-11-23","items":[{"actionId":pub[0]["id"],"plannedSets":1,"plannedReps":10,"plannedWeight":20},{"actionId":pub[1]["id"],"plannedSets":1,"plannedReps":8,"plannedWeight":15}]},t)["data"]
 sid=sch["id"];prof=tempfile.mkdtemp(prefix="fitlife-groups-");proc=None;page=None
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT")
  page=Page(target["webSocketDebuggerUrl"]);page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/plan/schedules/%d'"%(json.dumps(t),sid));time.sleep(2.2)
  def check(n,ok,d=""):print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
  before=api("GET","/training-schedules/%d/plan-sets"%sid,t=t)["data"]["planSets"];check("详情加载计划组",len(before)==2,str(len(before)))
  # add group
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('新增一组'));if(b)b.click();return true})()""");time.sleep(.5)
  page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const s=d.querySelector('.el-select');if(s)s.querySelector('.el-select__wrapper').click();return true})()""");time.sleep(.3)
  page.eval("""(()=>{const i=document.querySelector('.el-select-dropdown__item');if(i)i.click();return true})()""");time.sleep(.2)
  page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const b=[...d.querySelectorAll('button')].find(x=>x.innerText.includes('保存计划组'));if(b)b.click();return true})()""");time.sleep(1.2)
  after=api("GET","/training-schedules/%d/plan-sets"%sid,t=t)["data"]["planSets"];check("新增计划组",len(after)==3,str(len(after)))
  # drag reorder action items
  order_before=[x["id"] for x in api("GET","/training-schedules/%d"%sid,t=t)["data"]["items"]]
  dragged=page.eval("""(()=>{const items=[...document.querySelectorAll('.sort-item')];if(items.length<2)return false;const dt=new DataTransfer();items[0].dispatchEvent(new DragEvent('dragstart',{bubbles:true,dataTransfer:dt}));items[1].dispatchEvent(new DragEvent('dragover',{bubbles:true,cancelable:true,dataTransfer:dt}));items[1].dispatchEvent(new DragEvent('drop',{bubbles:true,cancelable:true,dataTransfer:dt}));return true})()""")
  time.sleep(1.2)
  order_after=[x["id"] for x in api("GET","/training-schedules/%d"%sid,t=t)["data"]["items"]]
  check("拖拽排序保存",bool(dragged) and order_before!=order_after,str(order_before)+" -> "+str(order_after))
  # remove last pending group
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='移除');if(b)b.click();return true})()""");time.sleep(.4)
  page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('确定')||x.innerText.includes('移除'));if(b)b.click();return true})()""");time.sleep(1)
  final=api("GET","/training-schedules/%d/plan-sets"%sid,t=t)["data"]["planSets"]
  check("移除未执行计划组",any(x.get("isRemoved")==1 for x in final),str([(x["id"],x.get("isRemoved")) for x in final]))
  errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown"];check("无JS异常",len(errs)==0,str(errs[:1]))
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
  api("DELETE","/training-schedules/%d"%sid,t=t)
if __name__=="__main__":main()
