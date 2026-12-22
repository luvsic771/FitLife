# -*- coding: utf-8 -*-
import json,os,shutil,subprocess,tempfile,time,base64,urllib.request,urllib.error
from stage3_browser_test import Page,json_get,EDGE,PORT,API
SEED=json.load(open("scripts/fulltest_seed_result.json",encoding="utf-8"))
def api(m,p,d=None,t=None):
 body=json.dumps(d,ensure_ascii=False).encode() if d is not None else None;h={"Content-Type":"application/json"}
 if t:h["Authorization"]=t
 r=urllib.request.Request(API+p,data=body,headers=h,method=m)
 with urllib.request.urlopen(r,timeout=30) as x:return json.loads(x.read().decode())
def main():
 token=api("POST","/user/login",{"username":"qa_fulltest","password":os.environ["QA_FULLTEST_PASSWORD"]})["data"]["token"]
 prof=tempfile.mkdtemp(prefix="fitlife-full-");proc=None;page=None;checks=[]
 def check(n,ok,d=""):checks.append((n,bool(ok),d));print(("[PASS] " if ok else "[FAIL] ")+n+(" :: "+str(d) if d else ""))
 try:
  proc=subprocess.Popen([EDGE,"--headless=new","--disable-extensions","--disable-gpu","--no-first-run","--remote-allow-origins=*","--remote-debugging-port=%d"%PORT,"--user-data-dir="+prof,"about:blank"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  for _ in range(50):
   try:json_get("http://127.0.0.1:%d/json/version"%PORT);break
   except:time.sleep(.3)
  target=json_get("http://127.0.0.1:%d/json/new?%s"%(PORT,"http://localhost:3000"),"PUT")
  page=Page(target["webSocketDebuggerUrl"])
  page.eval("localStorage.setItem('token',%s);localStorage.setItem('fitlife_onboarding_completed','true')"%json.dumps(token))
  pages=[("今日训练","/today",["今日训练"]),("训练计划","/plan/schedules",["训练安排"]),("训练模板","/plan/templates",["模板"]),("训练日历","/calendar",["2026"]),("训练历史","/data/history",["训练历史"]),("数据统计","/data/statistics",["数据统计"]),("健身目标","/data/goals",["健身目标"]),("身体数据","/data/body",["身体数据"]),("系统设置","/settings",["系统设置"])]
  for name,path,expect in pages:
   page.eval("location.href='http://localhost:3000%s'"%path);time.sleep(1.8)
   body=page.eval("document.body.innerText") or ""
   check(name+"页面加载",all(x in body for x in expect),path+" len="+str(len(body)))
   errs=[e for e in page.events if e.get("method")=="Runtime.exceptionThrown" and "chrome-extension" not in str(e)]
   check(name+"无JS异常",len(errs)==0,str(errs[:1]))
  # schedules statuses
  page.eval("location.href='http://localhost:3000/plan/schedules'");time.sleep(1.5)
  body=page.eval("document.body.innerText") or ""
  check("安排状态标签覆盖",all(x in body for x in ["部分完成","已完成","已跳过"]),[x for x in ["部分完成","已完成","已跳过"] if x in body])
  # today paused active
  page.eval("location.href='http://localhost:3000/today'");time.sleep(1.5)
  body=page.eval("document.body.innerText") or ""
  check("今日含暂停/进行中会话",("暂停" in body or "进行中" in body),body[:100])
  # execution paused
  pid=SEED["sessions"]["paused"]
  page.eval("location.href='http://localhost:3000/training-execution/%d'"%pid);time.sleep(2)
  body=page.eval("document.body.innerText") or ""
  check("暂停会话执行页", "训练执行" in body and ("已暂停" in body or "继续" in body),body[:160])
  # resume via UI
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('继续'));if(b)b.click();return true})()""");time.sleep(1.5)
  body=page.eval("document.body.innerText") or "";check("继续训练按钮", "训练中" in body or "继续" not in body,body[:120])
  # pause back via API to keep seed stable
  api("POST","/training-sessions/%d/pause"%pid,t=token)
  # calendar month/week
  page.eval("location.href='http://localhost:3000/calendar'");time.sleep(1.5)
  body=page.eval("document.body.innerText") or ""
  check("月历含自动数据", "AUTO_TEST" in body,body[:100])
  page.eval("""(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='周');if(b)b.click();return true})()""");time.sleep(1)
  body=page.eval("document.body.innerText") or "";check("周视图切换", "周一" in body and "周日" in body,body[:100])
  # statistics data
  page.eval("location.href='http://localhost:3000/data/statistics'");time.sleep(2)
  body=page.eval("document.body.innerText") or ""
  check("统计显示真实数据", "训练量趋势" in body and "体重变化趋势" in body,body[:120])
  canv=page.eval("document.querySelectorAll('canvas').length") or 0;check("统计图表canvas",canv>=2,canv)
  # goals
  page.eval("location.href='http://localhost:3000/data/goals'");time.sleep(1.5)
  body=page.eval("document.body.innerText") or ""
  check("目标三类展示",all(x in body for x in ["体重","力量","频率"]),body[:120])
  # body trend
  page.eval("location.href='http://localhost:3000/data/body'");time.sleep(1.5)
  body=page.eval("document.body.innerText") or "";check("体重记录展示", "70.8" in body,body[:100])
  # screenshots
  page.send("Emulation.setDeviceMetricsOverride",{"width":1440,"height":900,"deviceScaleFactor":1,"mobile":False})
  page.eval("location.href='http://localhost:3000/data/statistics'");time.sleep(1.5)
  shot=page.send("Page.captureScreenshot",{"format":"png"});open("docs/screenshots/fulltest_statistics_1440.png","wb").write(base64.b64decode(shot["data"]))
  page.eval("location.href='http://localhost:3000/plan/schedules'");time.sleep(1.5)
  shot=page.send("Page.captureScreenshot",{"format":"png"});open("docs/screenshots/fulltest_plan_1440.png","wb").write(base64.b64decode(shot["data"]))
 finally:
  if page:page.close()
  if proc:
   try:proc.terminate();proc.wait(timeout=5)
   except:proc.kill()
  shutil.rmtree(prof,ignore_errors=True)
 passed=sum(1 for _,ok,_ in checks if ok);print("\n=== FULLTEST BROWSER SUMMARY: %d passed, %d failed ==="%(passed,len(checks)-passed))
 for n,ok,d in checks:
  if not ok:print("FAILED:",n,d)
if __name__=="__main__":main()
