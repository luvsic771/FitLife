import json,os,shutil,subprocess,tempfile,time,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 body=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=body,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=30) as x:return json.loads(x.read().decode())
def main():
 t=api("POST","/user/login",{"username":"qa_fulltest","password":os.environ["QA_FULLTEST_PASSWORD"]})["data"]["token"]
 prof=tempfile.mkdtemp(prefix="fitlife-ca-");proc=None;page=None
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT");page=Page(target["webSocketDebuggerUrl"])
  page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/plan/schedules/create'"%json.dumps(t));time.sleep(2)
  name="[AUTO_TEST] 浏览器创建-"+str(int(time.time()))
  page.eval("""(()=>{const i=document.querySelector('input[placeholder="例如：4 周增肌计划"]');const set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;set.call(i,%s);i.dispatchEvent(new Event('input',{bubbles:true}));i.dispatchEvent(new Event('change',{bubbles:true}));return true})()"""%json.dumps(name))
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='添加动作');if(b)b.click();return true})()""");time.sleep(.7)
  body=page.eval("document.body.innerText") or "";print("dialog", "添加训练动作" in body)
  # click action select in dialog
  page.eval("""(()=>{const ds=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0);const d=ds[ds.length-1];const s=[...d.querySelectorAll('.el-select')].find(x=>x.innerText.includes('从动作库中选择'));if(s)s.querySelector('.el-select__wrapper').click();return true})()""");time.sleep(.5)
  page.eval("""(()=>{const i=[...document.querySelectorAll('.el-select-dropdown__item')].find(x=>x.innerText.includes('[AUTO_TEST] 杠铃卧推'));if(i)i.click();return true})()""");time.sleep(.4)
  page.eval("""(()=>{const ds=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0);const d=ds[ds.length-1];const b=[...d.querySelectorAll('button')].find(x=>x.innerText.trim()==='添加动作');if(b)b.click();return true})()""");time.sleep(.7)
  body=page.eval("document.body.innerText") or "";print("item_in_form", "杠铃卧推" in body)
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('创建安排'));if(b)b.click();return true})()""");time.sleep(2.5)
  body=page.eval("document.body.innerText") or "";path=page.eval("location.pathname") or ""
  print("created_path",path,"has_action","杠铃卧推" in body,"success","创建成功" in body)
  if path.startswith('/plan/schedules/'):
   sid=path.rstrip('/').split('/')[-1]
   d=api("GET","/training-schedules/%s"%sid,t=t)["data"]
   print("api_items",len(d.get("items") or []),"name",d.get("scheduleName"))
   api("DELETE","/training-schedules/%s"%sid,t=t)
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
if __name__=="__main__":main()
