# -*- coding: utf-8 -*-
import json, urllib.request, urllib.error, os, time
API="http://127.0.0.1:8081/api"
SEED=json.load(open("scripts/fulltest_seed_result.json",encoding="utf-8"))
BASE_TOKEN=None
results=[]
def call(m,p,d=None,t=None,raw=False):
 body=json.dumps(d,ensure_ascii=False).encode() if d is not None else None
 h={"Content-Type":"application/json"}
 if t: h["Authorization"]=t
 req=urllib.request.Request(API+p,data=body,headers=h,method=m)
 try:
  with urllib.request.urlopen(req,timeout=30) as r:
   b=r.read()
   if raw: return r.status, b, dict(r.headers)
   return r.status,json.loads(b.decode())
 except urllib.error.HTTPError as e:
  b=e.read().decode('utf-8','replace')
  if raw: return e.code,b,{}
  try:return e.code,json.loads(b)
  except:return e.code,{"raw":b[:200]}
def check(name, cond, detail=""):
 results.append((name,bool(cond),detail)); print(("[PASS] " if cond else "[FAIL] ")+name+(" :: "+str(detail) if detail else ""))
def code(p,d=None,t=BASE_TOKEN,m="GET"):
 return call(m,p,d,t)[1].get("code")
# login fresh
s,r=call("POST","/user/login",{"username":"qa_fulltest","password":os.environ["QA_FULLTEST_PASSWORD"]})
check("登录",r.get("code")==200 and r.get("data",{}).get("token"),r.get("message"))
T=r["data"]["token"]
# actions
s,r=call("GET","/action/list",t=T); actions=r.get("data") or []
check("动作库加载",r.get("code")==200 and len(actions)>=10,len(actions))
check("动作肌群/器械字段",all(a.get("muscleGroup") and a.get("equipment") for a in actions),actions[0].get("muscleGroup"))
# templates
s,r=call("GET","/training-templates",t=T); tpls=r.get("data") or []
check("模板列表",r.get("code")==200 and len(tpls)>=2,len(tpls))
tpl=tpls[0]
s,r=call("GET","/training-templates/%d"%tpl["id"],t=T); detail=r.get("data") or {}
check("模板详情含动作",r.get("code")==200 and len(detail.get("items",[]))>0,len(detail.get("items",[])))
s,r=call("GET","/training-templates/recommendations?goal=%E5%A2%9E%E8%82%8C&experience=1",t=T)
check("模板推荐",r.get("code")==200,len(r.get("data") or []))
# schedules
s,r=call("GET","/training-schedules",t=T); schedules=r.get("data") or []
statuses={x.get("status") for x in schedules}
check("安排列表状态覆盖",r.get("code")==200 and {0,1,2,3,4}.issubset(statuses),sorted(statuses))
for key in ["completed","partial","skipped","paused","future"]:
 sid=SEED["schedules"][key]
 s,r=call("GET","/training-schedules/%d"%sid,t=T)
 check("安排详情-"+key,r.get("code")==200 and r.get("data",{}).get("items"),r.get("message"))
 if r.get("code")==200:
  check("计划组-"+key,len(r["data"].get("planSets") or [])>0,len(r["data"].get("planSets") or []))
# calendar
s,r=call("GET","/training-schedules/calendar?startDate=2026-11-01&endDate=2026-11-30",t=T)
days=r.get("data") or []
check("月历数据",r.get("code")==200 and any(d.get("tasks") for d in days),sum(1 for d in days if d.get("tasks")))
# today
s,r=call("GET","/today/overview",t=T); check("今日训练聚合",r.get("code")==200 and "schedules" in (r.get("data") or {}),r.get("code"))
# sessions
s,r=call("GET","/training-sessions",t=T); sessions=r.get("data") or []
sess_status={x.get("status") for x in sessions}
check("训练历史加载",r.get("code")==200 and len(sessions)>=4,len(sessions))
check("会话状态覆盖",{1,2,3}.issubset(sess_status),sorted(sess_status))
for key in ["completed","partial","interrupted","paused"]:
 sid=SEED["sessions"][key]
 s,r=call("GET","/training-sessions/%d"%sid,t=T); data=r.get("data") or {}
 check("会话详情-"+key,r.get("code")==200 and data.get("session") and data.get("actions"),r.get("message"))
 if key in ("completed","partial"):
  check("逐组数据-"+key,sum(len(a.get("sets",[])) for a in data.get("actions",[]))>0,"")
# active paused
s,r=call("GET","/training-sessions/active",t=T); active=r.get("data") or {}
check("暂停会话活跃查询",r.get("code")==200 and active.get("session") and active["session"].get("status")==3,active.get("session",{}).get("status"))
# stats
s,r=call("GET","/data/statistics/overview",t=T); ov=r.get("data") or {}
check("统计概览",r.get("code")==200 and ov.get("trainingCount",0)>=2 and ov.get("totalVolume",0)>0,ov)
for p in ["/data/statistics/trend?days=30","/data/statistics/volume","/data/statistics/strength","/data/statistics/sources"]:
 s,r=call("GET",p,t=T); check("统计接口"+p.split("?")[0],r.get("code")==200,type(r.get("data")).__name__)
# goals
s,r=call("GET","/goal/list",t=T); goals=r.get("data") or []
check("目标列表",r.get("code")==200 and len(goals)>=3,[(g.get("title"),g.get("goalType"),g.get("currentValue")) for g in goals])
# complete weight goal and verify
wg=[g for g in goals if g.get("goalType")==0]
if wg:
 g=wg[0]; s,r=call("PUT","/goal/update",{"id":g["id"],"status":1},T)
 s2,r2=call("GET","/goal/list",t=T); g2=[x for x in r2.get("data",[]) if x["id"]==g["id"]]
 check("目标完成",r.get("code")==200 and g2 and g2[0].get("status")==1,g2[0].get("status") if g2 else None)
# weights
s,r=call("GET","/body-weights/trend?days=3650",t=T); ws=r.get("data") or []
check("体重趋势",r.get("code")==200 and len(ws)>=5 and ws[-1].get("weight")==70.8,(len(ws),ws[-1] if ws else None))
# reminders
s,r=call("GET","/reminders",t=T); rem=r.get("data") or []
check("提醒列表及状态",r.get("code")==200 and len(rem)>=3 and {0,1,2}.issubset({x.get("status") for x in rem}),[(x.get("title"),x.get("status")) for x in rem])
# export
s,b,h=call("GET","/export/training-history",t=T,raw=True)
check("训练历史CSV导出",s==200 and "text/csv" in h.get("Content-Type","") and len(b)>10,len(b))
for p in ["/export/training-statistics","/export/body-weights"]:
 s,b,h=call("GET",p,t=T,raw=True); check("导出"+p,s==200 and len(b)>0,len(b))
# resume paused then pause to test state persistence
pid=SEED["sessions"]["paused"]
s,r=call("POST","/training-sessions/%d/resume"%pid,t=T); check("暂停恢复",r.get("code")==200,r.get("message"))
s,r=call("POST","/training-sessions/%d/pause"%pid,t=T); check("再次暂停",r.get("code")==200,r.get("message"))
# temp action CRUD
s,r=call("POST","/action/create",{"name":"[AUTO_TEST] 临时动作","category":"测试","muscleGroup":"测试","equipment":"自重","actionType":1,"weightType":1,"isActive":1},T)
tmpaid=r.get("data",{}).get("id") if r.get("code")==200 else None
check("动作新增",r.get("code")==200,tmpaid)
if tmpaid:
 s,r=call("PUT","/action/update/%d"%tmpaid,{"name":"[AUTO_TEST] 临时动作改"},T); check("动作编辑",r.get("code")==200,r.get("message"))
 s,r=call("DELETE","/action/delete/%d"%tmpaid,t=T); check("动作删除",r.get("code")==200,r.get("message"))
# temp template create/update/delete
tpl_payload={"name":"[AUTO_TEST] 临时模板","description":"临时","trainingGoal":"增肌","experienceLevel":1,"equipment":"哑铃","weeklyFrequency":2,"difficulty":1,"items":[{"actionId":SEED["actions"]["[AUTO_TEST] 杠铃卧推"],"trainingDay":1,"plannedSets":2,"plannedReps":10,"plannedWeight":20,"sortOrder":1}]}
s,r=call("POST","/training-templates",tpl_payload,T); ttid=r.get("data",{}).get("id") if r.get("code")==200 else (r.get("data") if isinstance(r.get("data"),int) else None)
check("模板新增",r.get("code")==200,ttid)
if ttid:
 s,r=call("PUT","/training-templates/%d"%ttid,{"name":"[AUTO_TEST] 临时模板改","description":"临时","trainingGoal":"增肌","experienceLevel":1,"equipment":"哑铃","weeklyFrequency":2,"difficulty":1,"items":tpl_payload["items"]},T); check("模板编辑",r.get("code")==200,r.get("message"))
 s,r=call("DELETE","/training-templates/%d"%ttid,t=T); check("模板删除",r.get("code")==200,r.get("message"))
# schedule edit, copy, delete temp
s,r=call("POST","/training-schedules",{"scheduleName":"[AUTO_TEST] 临时安排","scheduleDate":"2026-12-10","startDate":"2026-12-10","endDate":"2026-12-10","periodWeeks":1,"weeklyFrequency":1,"items":[{"actionId":SEED["actions"]["[AUTO_TEST] 杠铃深蹲"],"trainingDay":1,"plannedSets":2,"plannedReps":8,"plannedWeight":30}]},T)
tsid=r.get("data",{}).get("id") if r.get("code")==200 else None
check("安排新增",r.get("code")==200,tsid)
if tsid:
 s,r=call("PUT","/training-schedules/%d"%tsid,{"scheduleName":"[AUTO_TEST] 临时安排改","scheduleDate":"2026-12-10","startDate":"2026-12-10","endDate":"2026-12-10","periodWeeks":1,"weeklyFrequency":1},T)
 check("安排编辑",r.get("code")==200,r.get("message"))
 s,r=call("POST","/training-schedules/%d/copy"%tsid,{},T); cid=r.get("data",{}).get("id") if r.get("code")==200 else None; check("安排复制",r.get("code")==200,cid)
 s,r=call("DELETE","/training-schedules/%d"%tsid,t=T); check("安排删除",r.get("code")==200,r.get("message"))
 if cid: call("DELETE","/training-schedules/%d"%cid,t=T)
passed=sum(1 for _,ok,_ in results if ok); failed=len(results)-passed
print("")
print("=== FULLTEST API SUMMARY: %d passed, %d failed ==="%(passed,failed))
for n,ok,d in results:
 if not ok: print("FAILED:",n,d)
