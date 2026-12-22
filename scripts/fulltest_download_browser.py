import json,os,tempfile,subprocess,time,shutil,urllib.request,glob
from stage3_browser_test import Page,json_get,EDGE,PORT,API
def api(m,p,d=None,t=None):
 b=json.dumps(d).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=b,headers=h,method=m)
 with urllib.request.urlopen(r) as x:return json.loads(x.read().decode())
def main():
 t=api("POST","/user/login",{"username":"qa_fulltest","password":os.environ["QA_FULLTEST_PASSWORD"]})["data"]["token"]
 prof=tempfile.mkdtemp(prefix="fitlife-dl-");proc=None;page=None
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  tg=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT");page=Page(tg["webSocketDebuggerUrl"])
  page.send("Browser.setDownloadBehavior",{"behavior":"allow","downloadPath":os.path.abspath("docs/downloads_test")})
  page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true');location.href='http://localhost:3000/data/statistics'"%json.dumps(t));time.sleep(2.5)
  # CSV history
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('导出历史'));if(b)b.click();return true})()""");time.sleep(2)
  # Excel dropdown -> history
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('导出 Excel'));if(b)b.click();return true})()""");time.sleep(.5)
  page.eval("""(()=>{const i=[...document.querySelectorAll('.el-dropdown-menu__item')].find(x=>x.innerText.includes('训练历史'));if(i)i.click();return true})()""");time.sleep(3)
  files=glob.glob("docs/downloads_test/*")
  print("FILES",[(os.path.basename(f),os.path.getsize(f)) for f in files])
  for f in files:
   if f.endswith('.csv'):
    txt=open(f,encoding='utf-8-sig').read(); print("CSV_HEADER",txt.splitlines()[0][:80],"LINES",len(txt.splitlines()))
   if f.endswith('.xlsx'):
    import zipfile; print("XLSX_ZIP",zipfile.is_zipfile(f))
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
if __name__=="__main__":main()
