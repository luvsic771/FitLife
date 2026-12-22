<template>
  <div class="calendar-page">
    <div class="cal-head">
      <div class="cal-title">{{ title }}</div>
      <div class="cal-actions">
        <el-button @click="shift(-1)">上一{{ view === 'month' ? '月' : '周' }}</el-button>
        <el-button @click="goToday">今天</el-button>
        <el-button @click="shift(1)">下一{{ view === 'month' ? '月' : '周' }}</el-button>
        <el-radio-group v-model="view" size="small" @change="load">
          <el-radio-button label="month">月</el-radio-button>
          <el-radio-button label="week">周</el-radio-button>
        </el-radio-group>
      </div>
    </div>

    <div class="week-head">
      <div v-for="d in weekLabels" :key="d" class="week-label">{{ d }}</div>
    </div>
    <div class="cal-grid" v-loading="loading">
      <div v-for="day in cells" :key="day.date" class="day-cell"
           :class="{ muted: !day.inMonth, today: day.date === todayStr, selected: selected === day.date, dragging: dragOverDate === day.date }"
           @click="selectDay(day)" @dragover.prevent="dragOverDate = day.date" @dragleave="dragOverDate = ''" @drop="dropOnDay(day)">
        <div class="day-num">{{ day.day }}</div>
        <div class="day-tasks">
          <div v-for="t in day.tasks" :key="t.scheduleId" class="task-chip" :class="statusClass(t.status)"
               draggable="true" @dragstart.stop="dragTask = t" @dragend="dragTask = null; dragOverDate = ''">
            {{ t.scheduleName }}
          </div>
          <div v-if="day.tasks.length === 0" class="rest">休息</div>
        </div>
      </div>
    </div>

    <el-card v-if="selected" shadow="never" class="day-panel">
      <template #header>
        <div class="panel-head">
          <span>{{ selected }} 训练详情</span>
          <el-button size="small" type="primary" plain @click="goCreate">创建当天安排</el-button>
        </div>
      </template>
      <div v-if="selectedDay && selectedDay.tasks && selectedDay.tasks.length">
        <div v-for="t in selectedDay.tasks" :key="t.scheduleId" class="panel-task">
          <div>
            <div class="p-name">{{ t.scheduleName }}</div>
            <div class="p-meta">
              <el-tag size="small" :type="statusType(t.status)">{{ t.displayStatus || t.statusLabel }}</el-tag>
              <span>{{ t.itemCount }} 个动作</span>
            </div>
            <div class="p-actions" v-if="t.actionNames">{{ (t.actionNames || []).join('、') }}</div>
          </div>
          <div class="p-btns">
            <el-button size="small" @click="$router.push('/plan/schedules/' + t.scheduleId)">详情</el-button>
            <el-button size="small" @click="$router.push('/plan/schedules/' + t.scheduleId + '/edit')">编辑</el-button>
            <el-button size="small" type="primary" :disabled="t.status === 4" @click="start(t)">开始训练</el-button>
          </div>
        </div>
      </div>
      <div v-else class="empty">当天没有训练安排，可创建安排或休息。</div>
      <div v-if="selectedDay && selectedDay.session" class="session-note">
        当天会话：{{ selectedDay.session.statusLabel }}
        <el-button link type="primary" @click="$router.push('/training-execution/' + selectedDay.session.id)">查看</el-button>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/api'

const router = useRouter()
const view = ref('month')
const anchor = ref(new Date())
const days = ref([])
const loading = ref(false)
const selected = ref('')
const dragTask = ref(null)
const dragOverDate = ref('')
const todayStr = new Date().toLocaleDateString('sv-SE')
const weekLabels = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

function fmt(d) { return d.toLocaleDateString('sv-SE') }
function startOfWeek(d) { const x = new Date(d); const day = (x.getDay() + 6) % 7; x.setDate(x.getDate() - day); x.setHours(0,0,0,0); return x }
const range = computed(() => {
  const a = new Date(anchor.value)
  if (view.value === 'month') {
    const first = new Date(a.getFullYear(), a.getMonth(), 1)
    const start = startOfWeek(first)
    const end = new Date(start); end.setDate(start.getDate() + 41)
    return { start, end }
  }
  const start = startOfWeek(a); const end = new Date(start); end.setDate(start.getDate() + 6)
  return { start, end }
})
const title = computed(() => view.value === 'month'
  ? `${anchor.value.getFullYear()} 年 ${anchor.value.getMonth() + 1} 月`
  : `${fmt(range.value.start)} ~ ${fmt(range.value.end)}`)
const cells = computed(() => {
  const map = new Map((days.value || []).map(d => [d.date, d]))
  const out = []
  for (let i = 0; i < (view.value === 'month' ? 42 : 7); i++) {
    const d = new Date(range.value.start); d.setDate(d.getDate() + i)
    const key = fmt(d)
    const data = map.get(key) || { date: key, tasks: [], hasPlan: false }
    out.push({ ...data, day: d.getDate(), inMonth: d.getMonth() === anchor.value.getMonth(), key })
  }
  return out
})
const selectedDay = computed(() => cells.value.find(c => c.date === selected.value) || null)
async function load() {
  loading.value = true
  try {
    const res = await request.get('/training-schedules/calendar', { params: { startDate: fmt(range.value.start), endDate: fmt(range.value.end) } })
    if (res.code === 200) days.value = res.data || []
  } catch (e) { ElMessage.error('日历加载失败') } finally { loading.value = false }
}
function shift(n) {
  const d = new Date(anchor.value)
  if (view.value === 'month') d.setMonth(d.getMonth() + n); else d.setDate(d.getDate() + n * 7)
  anchor.value = d; load()
}
function goToday() { anchor.value = new Date(); load() }
function selectDay(day) { selected.value = day.date }
function statusClass(s) { return s === 2 ? 'done' : s === 1 ? 'doing' : s === 3 ? 'partial' : s === 4 ? 'skipped' : 'pending' }
function statusType(s) { return s === 2 ? 'success' : s === 1 ? 'primary' : s === 3 ? 'warning' : s === 4 ? 'danger' : 'info' }
function goCreate() { router.push('/plan/schedules/create?date=' + selected.value) }
async function start(t) {
  try {
    const res = await request.post('/training-sessions', { scheduleId: t.scheduleId })
    if (res.code === 200) router.push('/training-execution/' + res.data.session.id)
    else ElMessage.error(res.message || '开始训练失败')
  } catch (e) { ElMessage.error('开始训练失败') }
}
onMounted(load)

async function dropOnDay(day) {
  const task = dragTask.value
  dragTask.value = null
  dragOverDate.value = ''
  if (!task) return
  try {
    const res = await request.post(`/training-schedules/${task.scheduleId}/reschedule`, { scheduleDate: day.date })
    if (res.code === 200) {
      ElMessage.success('安排已改期到 ' + day.date)
      selected.value = day.date
      await load()
    } else {
      ElMessage.error(res.message || '改期失败，已恢复原日期')
    }
  } catch (e) {
    ElMessage.error('改期失败，已恢复原日期')
  }
}
</script>

<style scoped>
.calendar-page { display: flex; flex-direction: column; gap: 12px; }
.cal-head { display: flex; justify-content: space-between; align-items: center; }
.cal-title { font-size: 20px; font-weight: 700; color: #14532d; }
.cal-actions { display: flex; gap: 8px; align-items: center; }
.week-head { display: grid; grid-template-columns: repeat(7, 1fr); background: #fff; border-radius: 10px 10px 0 0; padding: 8px 0; }
.week-label { text-align: center; color: #6b7280; font-size: 13px; }
.cal-grid { display: grid; grid-template-columns: repeat(7, 1fr); background: #e5e7eb; gap: 1px; border: 1px solid #e5e7eb; border-radius: 0 0 10px 10px; overflow: hidden; }
.day-cell { background: #fff; min-height: 100px; padding: 8px; cursor: pointer; transition: background .2s; }
.day-cell:hover { background: #f0fdf4; }
.day-cell.muted { opacity: .45; }
.day-cell.today { box-shadow: inset 0 0 0 2px #22c55e; }
.day-cell.selected { background: #ecfdf5; }
.day-num { font-weight: 600; color: #374151; font-size: 13px; }
.day-tasks { margin-top: 6px; display: flex; flex-direction: column; gap: 3px; }
.task-chip { font-size: 11px; border-radius: 4px; padding: 2px 4px; background: #f3f4f6; color: #374151; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.task-chip.done { background: #dcfce7; color: #166534; }
.task-chip.doing { background: #dbeafe; color: #1d4ed8; }
.task-chip.partial { background: #fef3c7; color: #92400e; }
.task-chip.skipped { background: #fee2e2; color: #991b1b; }
.rest { color: #9ca3af; font-size: 11px; }
.day-panel { margin-top: 4px; }
.panel-head { display: flex; justify-content: space-between; align-items: center; }
.panel-task { display: flex; justify-content: space-between; align-items: center; padding: 10px 0; border-bottom: 1px solid #f3f4f6; }
.p-name { font-weight: 600; }
.p-meta { display: flex; gap: 8px; align-items: center; color: #6b7280; font-size: 13px; margin-top: 4px; }
.p-actions { color: #9ca3af; font-size: 12px; margin-top: 4px; }
.p-btns { display: flex; gap: 8px; }
.session-note { margin-top: 10px; color: #4b5563; }
.empty { color: #6b7280; padding: 20px; text-align: center; }

.day-cell.dragging{background:#FFF3E8;box-shadow:inset 0 0 0 2px #FF8C00}
.task-chip{cursor:grab}
</style>
