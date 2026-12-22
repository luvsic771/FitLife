import json,os,shutil,subprocess,tempfile,time,base64,urllib.request
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def login():
 d=json.dumps({"username":"qa_accept","password":os.environ["QA_ACCEPT_PASSWORD"]}).encode()
 r=urllib.request.Request(API+"/user/login",data=d,headers={"Content-Type":"application/json"},method="POST")
 return json.loads(urllib.request.urlopen(r).read())["data"]["token"]
def main():
 t=login(); prof=tempfile.mkdtemp(prefix="fitlife-probe-");proc=None;page=None
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try: json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except: time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT")
  page=Page(target["webSocketDebuggerUrl"])
  page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/data/goals'"%json.dumps(t));time.sleep(2)
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('新增目标'));if(b)b.click();return true})()""");time.sleep(.8)
  info=page.eval("""(()=>{const d=[...document.querySelectorAll('.el-dialog')].filter(x=>x.getBoundingClientRect().width>0).pop();const sels=[...d.querySelectorAll('.el-select')].map(s=>{const w=s.querySelector('.el-select__wrapper')||s;const ins=[...s.querySelectorAll('input')].map(i=>({cls:i.className,b:getComputedStyle(i).borderTopWidth,bs:getComputedStyle(i).boxShadow}));const cs=getComputedStyle(w);return {wrapperBorder:cs.borderTopWidth,wrapperShadow:cs.boxShadow,inner:ins}});const r=d.getBoundingClientRect();const vv=window.visualViewport;return {sels,rect:{x:r.x,y:r.y,w:r.width,h:r.height},innerWidth:innerWidth,clientWidth:document.documentElement.clientWidth,visual:{w:vv&&vv.width,h:vv&&vv.height,ox:vv&&vv.offsetLeft,oy:vv&&vv.offsetTop}}})()""")
  print(json.dumps(info,ensure_ascii=False,indent=2))
  shot=page.send("Page.captureScreenshot",{"format":"png"})
  open("docs/screenshots/uiux/goal-dialog.png","wb").write(base64.b64decode(shot["data"]))
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
if __name__=="__main__":main()
