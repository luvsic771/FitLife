<template>
  <div class="today-page">
    <div class="hero">
      <div>
        <h2>你好，{{ userName }}！</h2>
        <p>{{ todayLabel }} · 今天也要坚持训练</p>
      </div>
      <div class="hero-actions">
        <el-button type="primary" :loading="starting" @click="startFree">开始自由训练</el-button>
        <el-button @click="$router.push('/plan/schedules/create')">创建安排</el-button>
        <el-button @click="$router.push('/calendar')">训练日历</el-button>
      </div>
    </div>

    <el-card v-if="active" shadow="never" class="active-card">
      <div class="active-row">
        <div>
          <div class="label">正在进行的训练</div>
          <div class="active-name">{{ active.scheduleName || '自由训练' }} · {{ active.statusLabel }}</div>
        </div>
        <el-button type="primary" @click="$router.push('/training-execution/' + active.id)">继续训练</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <template #header><span>今日训练安排</span></template>
      <div v-if="loading" class="empty">加载中...</div>
      <div v-else-if="schedules.length === 0" class="empty">
        <p>今天还没有训练安排</p>
        <el-button type="primary" @click="$router.push('/plan/schedules/create')">创建第一个安排</el-button>
      </div>
      <div v-else class="schedule-list">
        <div v-for="s in schedules" :key="s.id" class="schedule-item">
          <div>
            <div class="s-name">{{ s.scheduleName }}</div>
            <div class="s-meta">完成 {{ s.completedPlanSets }} / 共 {{ s.totalPlanSets }} 组 · 剩余 {{ s.remainingPlanSets }} 组</div>
          </div>
          <div class="s-actions">
            <el-button size="small" @click="$router.push('/plan/schedules/' + s.id)">详情</el-button>
            <el-button size="small" type="primary" :loading="starting" @click="startSchedule(s)">开始训练</el-button>
          </div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never">
      <template #header><span>近期训练</span></template>
      <div v-if="recent.length === 0" class="empty">暂无训练记录</div>
      <div v-for="r in recent" :key="r.id" class="recent-row">
        <span>{{ r.date }}</span>
        <span>{{ r.status === 1 ? '已完成' : '已中断' }}</span>
        <el-button link type="primary" @click="$router.push('/training-execution/' + r.id)">查看</el-button>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, onMounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/api'
import { getUser } from '@/utils/auth'

const router = useRouter()
const userName = ref(getUser()?.nickname || getUser()?.username || 'FitLife 用户')
const loading = ref(false)
const starting = ref(false)
const schedules = ref([])
const active = ref(null)
const recent = ref([])
const todayLabel = computed(() => new Date().toLocaleDateString('zh-CN', { weekday: 'long', month: 'long', day: 'numeric' }))

async function load() {
  loading.value = true
  try {
    const res = await request.get('/today/overview')
    if (res.code === 200 && res.data) {
      schedules.value = res.data.schedules || []
      active.value = res.data.activeSession || null
      recent.value = res.data.recentSessions || []
    }
  } catch (e) { ElMessage.error('今日数据加载失败') } finally { loading.value = false }
}
async function startSchedule(s) {
  starting.value = true
  try {
    const res = await request.post('/training-sessions', { scheduleId: s.id })
    if (res.code === 200) router.push('/training-execution/' + res.data.session.id)
    else ElMessage.error(res.message || '开始训练失败')
  } catch (e) { ElMessage.error('开始训练失败') } finally { starting.value = false }
}
async function startFree() {
  starting.value = true
  try {
    const res = await request.post('/training-sessions', { actionIds: [] })
    if (res.code === 200) router.push('/training-execution/' + res.data.session.id)
    else ElMessage.warning(res.message || '请到执行页选择动作')
  } catch (e) { router.push('/training-execution') } finally { starting.value = false }
}
onMounted(load)
</script>

<style scoped>
.today-page { display: flex; flex-direction: column; gap: 16px; }
.hero { display: flex; justify-content: space-between; align-items: center; background: linear-gradient(135deg,#ecfdf5,#f0fdf4); padding: 24px; border-radius: 16px; border:1px solid #bbf7d0; }
.hero h2 { margin: 0 0 6px; color:#14532d; }
.hero p { margin:0; color:#4b5563; }
.hero-actions { display:flex; gap:8px; }
.active-card { border-color:#86efac; background:#f0fdf4; }
.active-row { display:flex; justify-content:space-between; align-items:center; }
.label { color:#6b7280; font-size:13px; }
.active-name { font-size:18px; font-weight:600; margin-top:4px; }
.schedule-list { display:flex; flex-direction:column; gap:10px; }
.schedule-item { display:flex; justify-content:space-between; align-items:center; padding:12px; border:1px solid #e5e7eb; border-radius:10px; }
.s-name { font-weight:600; }
.s-meta { color:#6b7280; font-size:13px; margin-top:4px; }
.recent-row { display:flex; justify-content:space-between; padding:8px 0; border-bottom:1px solid #f3f4f6; }
.empty { text-align:center; color:#6b7280; padding:24px; }
</style>
