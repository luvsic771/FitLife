import json,os,shutil,subprocess,tempfile,time,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 body=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=body,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=20) as x:return json.loads(x.read().decode())
def main():
 login=api("POST","/user/login",{"username":"qa_accept","password":os.environ["QA_ACCEPT_PASSWORD"]});t=login["data"]["token"]
 prof=tempfile.mkdtemp(prefix="fitlife-create-");proc=None;page=None
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try: json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT")
  page=Page(target["webSocketDebuggerUrl"]);page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/plan/schedules/create'"%json.dumps(t));time.sleep(2)
  def check(n,ok,d=""):print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
  name="UI创建-"+str(int(time.time()))
  page.eval("""(()=>{const i=document.querySelector('input[placeholder="例如：4 周增肌计划"]');const set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;set.call(i,%s);i.dispatchEvent(new Event('input',{bubbles:true}));i.dispatchEvent(new Event('change',{bubbles:true}));return true})()"""%json.dumps(name))
  # select training goal
  page.eval("""(()=>{const s=document.querySelector('.el-select');s.querySelector('.el-select__wrapper').click();return true})()""");time.sleep(.4)
  page.eval("""(()=>{const i=[...document.querySelectorAll('.el-select-dropdown__item')].find(x=>x.innerText.includes('增肌'));if(i)i.click();return true})()""");time.sleep(.3)
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('创建安排'));if(b)b.click();return true})()""")
  time.sleep(2.5)
  body=page.eval("document.body.innerText") or ""
  path=page.eval("location.pathname") or ""
  check("创建安排跳转/成功提示", path.startswith('/plan/schedules/') and '创建成功' in body, path+' '+body[:100])
  check("创建安排名称显示", name in body, name)
  # list refresh
  page.eval("location.href='http://localhost:3000/plan/schedules'");time.sleep(1.8)
  body=page.eval("document.body.innerText") or ""
  check("列表刷新包含新安排", name in body, body[:120])
  # cleanup by API find name
  lst=api("GET","/training-schedules",t=t)["data"] or []
  for s in lst:
   if s.get("scheduleName")==name: api("DELETE","/training-schedules/%d"%s["id"],t=t)
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
if __name__=="__main__":main()
