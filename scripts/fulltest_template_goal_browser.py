import json,os,shutil,subprocess,tempfile,time,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 b=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=b,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=30) as x:return json.loads(x.read().decode())
def main():
 t=api("POST","/user/login",{"username":"qa_fulltest","password":os.environ["QA_FULLTEST_PASSWORD"]})["data"]["token"]
 prof=tempfile.mkdtemp(prefix="fitlife-tg-");proc=None;page=None;created=None
 def check(n,ok,d=""):print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT");page=Page(target["webSocketDebuggerUrl"])
  page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/plan/templates'"%json.dumps(t));time.sleep(2)
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('新建个人模板'));if(b)b.click();return true})()""");time.sleep(.8)
  body=page.eval("document.body.innerText") or "";check("模板新建弹窗打开", "新建个人模板" in body, body[:80])
  page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const b=[...d.querySelectorAll('button')].find(x=>x.innerText.includes('取消'));if(b)b.click();return true})()""");time.sleep(.3)
  # goals page create
  page.eval("location.href='http://localhost:3000/data/goals'");time.sleep(1.5)
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('新增目标'));if(b)b.click();return true})()""");time.sleep(.6)
  title="[AUTO_TEST] UI目标-"+str(int(time.time()))
  page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const i=d.querySelector('input');const set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;set.call(i,%s);i.dispatchEvent(new Event('input',{bubbles:true}));i.dispatchEvent(new Event('change',{bubbles:true}));return true})()"""%json.dumps(title));time.sleep(.3)
  page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const b=[...d.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(b)b.click();return true})()""");time.sleep(1.2)
  goals=api("GET","/goal/list",t=t)["data"] or []; created=next((g for g in goals if g.get("title")==title),None)
  check("目标UI创建保存",bool(created),title+" id="+str(created.get("id") if created else None))
  body=page.eval("document.body.innerText") or "";check("目标列表刷新",title in body,title)
  if created:
   # edit via first edit on matching card: use JS find card by text
   page.eval("""(()=>{const card=[...document.querySelectorAll('.goal-card')].find(c=>c.innerText.includes(%s));if(!card)return false;const b=[...card.querySelectorAll('button')].find(x=>x.innerText.trim()==='编辑');if(b)b.click();return true})()"""%json.dumps(title));time.sleep(.7)
   newtitle=title+"改"
   page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const i=d.querySelector('input');const set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;set.call(i,%s);i.dispatchEvent(new Event('input',{bubbles:true}));i.dispatchEvent(new Event('change',{bubbles:true}));const b=[...d.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(b)b.click();return true})()"""%json.dumps(newtitle));time.sleep(1.2)
   goals=api("GET","/goal/list",t=t)["data"] or []; check("目标UI编辑保存",any(g.get("title")==newtitle for g in goals),newtitle)
   # complete via card
   page.eval("""(()=>{const card=[...document.querySelectorAll('.goal-card')].find(c=>c.innerText.includes(%s));if(!card)return false;const b=[...card.querySelectorAll('button')].find(x=>x.innerText.trim()==='完成');if(b)b.click();return true})()"""%json.dumps(newtitle));time.sleep(.6)
   page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('确认完成'));if(b)b.click();return true})()""");time.sleep(1.2)
   body=page.eval("document.body.innerText") or "";check("目标完成成果", "目标已完成" in body or "完成成果" in body,body[:120])
   # delete
   page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('返回目标列表'));if(b)b.click();return true})()""");time.sleep(.4)
   page.eval("""(()=>{const card=[...document.querySelectorAll('.goal-card')].find(c=>c.innerText.includes(%s));if(!card)return false;const b=[...card.querySelectorAll('button')].find(x=>x.innerText.trim()==='删除');if(b)b.click();return true})()"""%json.dumps(newtitle));time.sleep(.4)
   page.eval("""(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.innerText.includes('确定'));if(b)b.click();return true})()""");time.sleep(1)
   goals=api("GET","/goal/list",t=t)["data"] or [];check("目标UI删除",not any(g.get("title")==newtitle for g in goals),newtitle)
  errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown" and "chrome-extension" not in str(e)]
  check("模板/目标无JS异常",len(errs)==0,str(errs[:1]))
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
  if created:
   try:api("DELETE","/goal/delete/%d"%created["id"],t=t)
   except Exception:pass
if __name__=="__main__":main()
