<template>
  <div class="goals-page">
    <div class="head">
      <h2>健身目标</h2>
      <el-button type="primary" @click="openCreate">新增目标</el-button>
    </div>
    <div v-if="goals.length === 0" class="empty">暂无目标，创建一个体重/力量/频率目标吧</div>
    <div class="grid">
      <el-card v-for="g in goals" :key="g.id" shadow="hover" class="goal-card">
        <div class="g-head">
          <span class="g-title">{{ g.title }}</span>
          <el-tag size="small" :type="typeMeta(g.goalType).type">{{ typeMeta(g.goalType).label }}</el-tag>
        </div>
        <div v-if="g.goalType === null" class="pending">
          旧目标待分类，请选择类型后计算进度
          <el-button size="small" type="primary" plain @click="openClassify(g)">立即分类</el-button>
        </div>
        <template v-else>
          <div class="g-row"><span>当前</span><b>{{ currentText(g) }}</b></div>
          <div class="g-row"><span>目标</span><b>{{ targetText(g) }}</b></div>
          <el-progress :percentage="progress(g)" :stroke-width="10" :color="progressColor(g)" />
          <div class="g-actions">
            <el-button size="small" @click="openEdit(g)">编辑</el-button>
            <el-button v-if="g.status !== 1" size="small" @click="setStatus(g, 1)">完成</el-button>
            <el-button size="small" type="danger" plain @click="remove(g)">删除</el-button>
          </div>
        </template>
      </el-card>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑目标' : '新增目标'" width="520px">
      <el-form label-width="110px">
        <el-form-item label="标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="目标类型">
          <el-select v-model="form.goalType" style="width:100%" @change="onType">
            <el-option label="体重目标" :value="0"/><el-option label="力量目标" :value="1"/><el-option label="训练频率目标" :value="2"/>
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.goalType === 1" label="目标动作">
          <el-select v-model="form.actionId" filterable style="width:100%">
            <el-option v-for="a in actions" :key="a.id" :label="a.name" :value="a.id"/>
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.goalType === 2" label="每周次数"><el-input-number v-model="form.targetSessions" :min="1" :max="14"/></el-form-item>
        <el-form-item v-if="form.goalType === 0" label="初始体重"><el-input-number v-model="form.startValue" :min="30" :max="300" :precision="1"/></el-form-item>
        <el-form-item v-if="form.goalType !== 2" label="目标值"><el-input-number v-model="form.targetValue" :min="0" :precision="1"/></el-form-item>
        <el-form-item label="截止日期"><el-date-picker v-model="form.deadline" value-format="YYYY-MM-DD" type="date"/></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api'
const goals = ref([]); const actions = ref([]); const dialog = ref(false)
const form = reactive({ id:null,title:'',goalType:0,actionId:null,targetSessions:3,startValue:null,targetValue:null,deadline:null })
const typeMeta = (t) => t === 0 ? {label:'体重',type:'success'} : t === 1 ? {label:'力量',type:'warning'} : t === 2 ? {label:'频率',type:'primary'} : {label:'待分类',type:'info'}
const currentText = (g) => g.goalType === 2 ? `${g.currentValue || 0} 次/周` : g.goalType === 1 ? `${g.currentValue || 0} kg` : `${g.currentValue ?? '-'} kg`
const targetText = (g) => g.goalType === 2 ? `${g.targetSessions || 0} 次/周` : `${g.targetValue || 0} kg`
function progress(g) {
  if (g.goalType === 2) return Math.min(100, Math.round((g.currentValue || 0) * 100 / (g.targetSessions || 1)))
  if (g.goalType === 0 && g.startValue && g.targetValue) {
    const start = g.startValue, cur = g.currentValue, target = g.targetValue
    if (target === start) return cur === target ? 100 : 0
    return Math.max(0, Math.min(100, Math.round((cur - start) * 100 / (target - start))))
  }
  if (g.goalType === 1 && g.targetValue) return Math.min(100, Math.round((g.currentValue || 0) * 100 / g.targetValue))
  return 0
}
function progressColor(g){ const p=progress(g); return p>=100?'#16a34a':p>=50?'#22c55e':'#f59e0b' }
async function load(){ const r=await request.get('/goal/list'); if(r.code===200) goals.value=r.data||[] }
async function loadActions(){ const r=await request.get('/action/list'); if(r.code===200) actions.value=(r.data||[]).filter(a=>a.isPublic===1||a.userId) }
function openCreate(){ Object.assign(form,{id:null,title:'',goalType:0,actionId:null,targetSessions:3,startValue:null,targetValue:null,deadline:null}); dialog.value=true }
function openEdit(g){ Object.assign(form,{id:g.id,title:g.title,goalType:g.goalType,actionId:g.actionId,targetSessions:g.targetSessions||3,startValue:g.startValue,targetValue:g.targetValue,deadline:g.deadline?String(g.deadline).slice(0,10):null}); dialog.value=true }
function openClassify(g){ Object.assign(form,{id:g.id,title:g.title,goalType:0,actionId:null,targetSessions:g.targetSessions||3,startValue:null,targetValue:g.targetValue,deadline:null}); dialog.value=true }
function onType(){ if(form.goalType===2) form.targetValue=null }
async function save(){
  if(!form.title){ ElMessage.warning('请填写标题'); return }
  let r
  if(form.id){
    r=await request.put('/goal/update',{...form})
    if(r.code===200 && form.goalType!==null) await request.put('/goal/classify/'+form.id,{...form})
  } else {
    r=await request.post('/goal/create',{...form})
  }
  if(r.code===200){ ElMessage.success('已保存'); dialog.value=false; load() } else ElMessage.error(r.message||'保存失败')
}
async function setStatus(g, status) {
  if (!g.goalType && g.goalType !== 0) { ElMessage.warning('请先完成目标分类'); return }
  try {
    await ElMessageBox.confirm('确认完成该目标？完成状态将根据真实数据记录。', '完成目标', { type: 'success', confirmButtonText: '确认完成', cancelButtonText: '取消' })
    const r = await request.put('/goal/update', { id: g.id, status })
    if (r.code !== 200) { ElMessage.error(r.message || '操作失败'); return }
    await load()
    const value = g.goalType === 2 ? `${g.currentValue || 0} 次/周` : `${g.currentValue || 0} kg`
    const target = g.goalType === 2 ? `${g.targetSessions || 0} 次/周` : `${g.targetValue || 0} kg`
    await ElMessageBox.alert(
      `<div style="line-height:1.9"><div style="font-size:18px;font-weight:700;color:#166534">目标已完成</div>
       <div>目标：${g.title}</div><div>目标值：${target}</div><div>实际结果：${value}</div>
       <div>完成日期：${new Date().toLocaleDateString('zh-CN')}</div>
       <div style="color:#6b7280;font-size:12px;margin-top:6px">成果来自真实体重/训练记录，未虚构数据。</div></div>`,
      '完成成果', { dangerouslyUseHTMLString: true, confirmButtonText: '返回目标列表' })
  } catch (e) {}
}
async function remove(g){ try{ await ElMessageBox.confirm('删除目标？','确认',{type:'warning'}); const r=await request.delete('/goal/delete/'+g.id); if(r.code===200){load()} }catch(e){} }
onMounted(async()=>{await load();await loadActions()})
</script>
<style scoped>
.goals-page{display:flex;flex-direction:column;gap:14px}.head{display:flex;justify-content:space-between;align-items:center}.head h2{margin:0;color:#14532d}.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(300px,1fr));gap:14px}.goal-card{min-height:190px}.g-head{display:flex;justify-content:space-between;align-items:center;margin-bottom:12px}.g-title{font-weight:700;color:#111827}.g-row{display:flex;justify-content:space-between;margin:6px 0;color:#4b5563}.g-actions{display:flex;gap:8px;margin-top:12px}.pending{color:#92400e;background:#fffbeb;padding:10px;border-radius:8px}.empty{text-align:center;color:#6b7280;padding:40px}
</style>
