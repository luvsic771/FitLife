import json,os,shutil,subprocess,tempfile,time
from stage3_browser_test import Page,json_get,EDGE,PORT
prof=tempfile.mkdtemp();proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
for _ in range(50):
 try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
 except:time.sleep(.3)
tg=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000/login"),"PUT");p=Page(tg["webSocketDebuggerUrl"])
p.eval("localStorage.clear();location.href='http://localhost:3000/login'");time.sleep(2)
p.eval("""(()=>{const set=(el,v)=>{const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));};const ins=[...document.querySelectorAll('input')];set(ins[0],'qa_fulltest');set(ins[1],os.environ["QA_FULLTEST_PASSWORD"]);const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('登录'));if(b)b.click();return true})()""");time.sleep(3)
print("URL",p.eval("location.pathname"))
print("BODY",(p.eval("document.body.innerText") or "")[:300])
errs=[e for e in p.events if e.get("method")=="Runtime.exceptionThrown"]
print("JS_ERRORS",len(errs))
p.close();proc.terminate();shutil.rmtree(prof,ignore_errors=True)
