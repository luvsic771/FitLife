<template>
  <div class="settings-page">
    <el-card shadow="never">
      <template #header><span>训练档案</span></template>
      <el-form label-width="140px">
        <el-form-item label="训练目标"><el-input v-model="profile.trainingGoal" placeholder="如：增肌" /></el-form-item>
        <el-form-item label="经验等级">
          <el-select v-model="profile.experienceLevel" style="width:100%">
            <el-option label="新手" value="beginner"/><el-option label="进阶" value="intermediate"/><el-option label="高级" value="advanced"/>
          </el-select>
        </el-form-item>
        <el-form-item label="可用器械"><el-input v-model="profile.availableEquipment" placeholder="如：杠铃、哑铃" /></el-form-item>
        <el-form-item label="每周训练频率"><el-input-number v-model="profile.weeklyFrequency" :min="1" :max="14" /></el-form-item>
        <el-form-item><el-button type="primary" @click="save">保存训练档案</el-button></el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <template #header><span>外观设置</span></template>
      <div class="theme-row">
        <div><b>深色模式</b><div class="hint">点击后以圆形扩散切换主题</div></div>
        <el-switch v-model="dark" class="ripple-switch" @click="captureOrigin" @change="toggleTheme" />
      </div>
    </el-card>

    <el-card shadow="never">
      <template #header><div class="rem-head"><span>训练提醒</span><el-button size="small" type="primary" @click="addReminder">新增提醒</el-button></div></template>
      <div class="rem-row">
        <el-input v-model="newReminder.title" placeholder="提醒标题" style="width:180px" />
        <el-date-picker v-model="newReminder.time" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" placeholder="提醒时间" />
        <el-select v-model="newReminder.priority" style="width:130px"><el-option label="普通提醒" :value="0"/><el-option label="重要提醒" :value="1"/></el-select>
        <el-button @click="createReminder">保存</el-button>
      </div>
      <el-table :data="reminders" size="small">
        <el-table-column prop="title" label="标题"/>
        <el-table-column prop="remindTime" label="提醒时间" width="180"/>
        <el-table-column label="状态" width="100"><template #default="{row}"><el-tag size="small" :type="row.status===0?'warning':'success'">{{ row.status===0?'待处理':row.status===1?'已完成':'已关闭' }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="200"><template #default="{row}">
          <el-button v-if="row.status===0" link type="primary" @click="handle(row,'complete')">完成</el-button>
          <el-button v-if="row.status===0" link @click="handle(row,'close')">关闭</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template></el-table-column>
      </el-table>
    </el-card>
  </div>
</template>
<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api'
const profile = reactive({ trainingGoal:'', experienceLevel:'', availableEquipment:'', weeklyFrequency:3 })
const reminders = ref([]); const newReminder = reactive({ title:'', time:'', priority:0 }); const dark = ref(localStorage.getItem('fitlife_theme')==='dark')
async function load(){ const r=await request.get('/user/training-profile'); if(r.code===200) Object.assign(profile,r.data||{}); await loadReminders() }
async function loadReminders(){ const r=await request.get('/reminders'); if(r.code===200) reminders.value=r.data||[] }
async function save(){ const r=await request.put('/user/training-profile',profile); if(r.code===200){ElMessage.success('已保存');load()}else ElMessage.error(r.message) }
async function addReminder(){ newReminder.title=''; newReminder.time=''; newReminder.priority=0 }
async function createReminder(){ if(!newReminder.title||!newReminder.time){ElMessage.warning('请填写标题和时间');return} const r=await request.post('/reminders',{title:newReminder.title,remindTime:newReminder.time,priority:newReminder.priority}); if(r.code===200){ElMessage.success('已创建');newReminder.title='';newReminder.time='';loadReminders()}else ElMessage.error(r.message) }
async function handle(row,action){ const r=await request.post('/reminders/'+row.id+'/'+action); if(r.code===200){ElMessage.success('已处理');loadReminders()}else ElMessage.error(r.message) }
async function remove(row){ try{ await ElMessageBox.confirm('删除提醒？','确认',{type:'warning'}); await request.delete('/reminders/'+row.id); loadReminders() }catch(e){} }
function captureOrigin(e) {
  const x = e.clientX || window.innerWidth / 2
  const y = e.clientY || window.innerHeight / 2
  const r = Math.hypot(Math.max(x, window.innerWidth - x), Math.max(y, window.innerHeight - y))
  document.documentElement.style.setProperty('--theme-x', x + 'px')
  document.documentElement.style.setProperty('--theme-y', y + 'px')
  document.documentElement.style.setProperty('--theme-radius', r + 'px')
}
function toggleTheme(val) {
  const apply = () => document.documentElement.classList.toggle('fit-dark', val)
  if (document.startViewTransition) {
    const t = document.startViewTransition(apply)
    t.ready.catch(() => apply())
  } else { apply() }
  localStorage.setItem('fitlife_theme', val ? 'dark' : 'light')
}
onMounted(() => { if (dark.value) document.documentElement.classList.add('fit-dark'); load() })
</script>
<style scoped>
.settings-page{display:flex;flex-direction:column;gap:14px}.rem-head{display:flex;justify-content:space-between;align-items:center}.rem-row{display:flex;gap:8px;margin-bottom:12px;flex-wrap:wrap}

.theme-row{display:flex;justify-content:space-between;align-items:center}.hint{color:#9CA3AF;font-size:12px;margin-top:4px}.ripple-switch{position:relative}.ripple-switch::after{content:'';position:absolute;inset:-8px;border-radius:50%;background:rgba(255,140,0,.16);opacity:0;transition:transform .25s,opacity .25s;transform:scale(.4)}.ripple-switch:active::after{opacity:1;transform:scale(1)}
</style>
