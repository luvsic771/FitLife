<template>
  <div class="calendar-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><Calendar /></el-icon>
          <span>训练日历</span>
        </div>
        <div class="page-subtitle">按周查看训练安排与训练完成情况</div>
      </div>
      <div class="header-actions">
        <el-button @click="router.push('/training-schedule')">训练安排</el-button>
        <el-button type="primary" @click="router.push('/training-execution')">自由训练</el-button>
      </div>
    </div>

    <el-alert v-if="activeSession" type="warning" show-icon :closable="false" class="mb-16">
      <template #title>
        有进行中的训练会话（{{ formatDate(activeSession.session.sessionDate) }} · {{ activeSession.session.scheduleName || '自由训练' }}）
        <el-button link type="primary" @click="router.push(`/training-execution/${activeSession.session.id}`)">
          继续训练
        </el-button>
      </template>
    </el-alert>

    <el-card class="toolbar-card" shadow="never">
      <div class="toolbar">
        <div class="week-nav">
          <el-button @click="shiftWeek(-1)">
            <el-icon><ArrowLeft /></el-icon>
            上一周
          </el-button>
          <el-button @click="goThisWeek">本周</el-button>
          <el-button @click="shiftWeek(1)">
            下一周
            <el-icon><ArrowRight /></el-icon>
          </el-button>
          <span class="week-range">{{ weekRangeLabel }}</span>
        </div>
        <div class="week-stats">
          <span class="stat-item">训练日 <strong>{{ plannedDayCount }}</strong></span>
          <span class="stat-item">动作 <strong>{{ weekActionCount }}</strong></span>
          <span class="stat-item">会话 <strong>{{ weekSessionCount }}</strong></span>
        </div>
      </div>
    </el-card>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-16">
      <template #default>
        <el-button size="small" @click="loadWeek">重新加载</el-button>
      </template>
    </el-alert>

    <div v-loading="loading" class="week-board">
      <div
        v-for="day in week"
        :key="day.date"
        class="day-cell"
        :class="{ today: day.isToday, 'has-plan': dayData(day.date).hasPlan }"
      >
        <div class="day-head">
          <div class="day-head-main">
            <span class="day-name">{{ day.label }}</span>
            <span class="day-date">{{ day.dateLabel }}</span>
          </div>
          <el-tag v-if="day.isToday" size="small" type="warning" effect="plain">今天</el-tag>
          <el-tag v-else-if="dayData(day.date).hasSession" size="small" effect="plain" type="info">
            已训练
          </el-tag>
        </div>

        <div class="day-tasks">
          <div
            v-for="task in dayData(day.date).tasks"
            :key="task.scheduleId"
            class="task-card"
            @click="goSchedule(task.scheduleId)"
          >
            <div class="task-title">
              <span class="task-name">{{ task.scheduleName }}</span>
              <el-tag :type="scheduleStatusMeta(task.status).type" size="small" effect="plain">
                {{ task.statusLabel || scheduleStatusMeta(task.status).label }}
              </el-tag>
            </div>
            <div class="task-meta">{{ task.itemCount }} 个动作</div>
            <div class="task-actions">{{ (task.actionNames || []).join('、') }}</div>
          </div>

          <div v-if="!dayData(day.date).hasPlan" class="rest-placeholder">
            {{ dayData(day.date).hasSession ? '无训练安排' : '休息日' }}
          </div>
        </div>

        <div v-if="dayData(day.date).session" class="session-row">
          <el-tag :type="sessionStatusMeta(dayData(day.date).session.status).type" size="small">
            {{ dayData(day.date).session.statusLabel }}
          </el-tag>
          <el-button
            size="small"
            text
            type="primary"
            @click="viewSession(dayData(day.date).session)"
          >
            {{ dayData(day.date).session.status === 0 ? '继续训练' : '查看会话' }}
          </el-button>
        </div>

        <div v-else-if="dayData(day.date).hasPlan" class="day-footer">
          <el-button
            size="small"
            type="primary"
            plain
            :loading="starting && startingDate === day.date"
            @click="startDay(day)"
          >
            开始训练
          </el-button>
        </div>
      </div>
    </div>

    <!-- 多安排选择 -->
    <el-dialog v-model="choiceVisible" title="选择要开始的训练安排" width="520px">
      <p class="choice-date">{{ choiceDateLabel }}</p>
      <el-radio-group v-model="choiceTaskId" class="choice-list">
        <el-radio v-for="task in choiceTasks" :key="task.scheduleId" :value="task.scheduleId" border class="choice-item">
          <span class="choice-name">{{ task.scheduleName }}</span>
          <span class="choice-meta">{{ task.itemCount }} 个动作</span>
        </el-radio>
      </el-radio-group>
      <template #footer>
        <el-button @click="choiceVisible = false">取消</el-button>
        <el-button type="primary" :loading="starting" :disabled="!choiceTaskId" @click="confirmChoice">开始训练</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/index'
import {
  formatDate,
  scheduleStatusMeta,
  sessionStatusMeta,
  weekDates,
} from '@/utils/training'

const router = useRouter()

const anchorDate = ref(new Date())
const week = computed(() => weekDates(anchorDate.value))
const calendarMap = ref({})
const loading = ref(false)
const error = ref('')
const starting = ref(false)
const startingDate = ref('')
const activeSession = ref(null)

const choiceVisible = ref(false)
const choiceTaskId = ref(null)
const choiceTasks = ref([])
const choiceDay = ref(null)

const weekRangeLabel = computed(() => {
  const days = week.value
  return days.length ? `${days[0].date} ~ ${days[6].date}` : ''
})

const plannedDayCount = computed(() => week.value.filter((day) => dayData(day.date).hasPlan).length)
const weekSessionCount = computed(() => week.value.filter((day) => dayData(day.date).hasSession).length)
const weekActionCount = computed(() =>
  week.value.reduce(
    (sum, day) => sum + dayData(day.date).tasks.reduce((count, task) => count + Number(task.itemCount || 0), 0),
    0
  )
)
const choiceDateLabel = computed(() => (choiceDay.value ? `${choiceDay.value.date}（${choiceDay.value.label}）` : ''))

function emptyDay() {
  return { tasks: [], hasPlan: false, hasSession: false, session: null }
}

function dayData(date) {
  return calendarMap.value[date] || emptyDay()
}

async function loadWeek() {
  const days = week.value
  if (!days.length) return
  loading.value = true
  error.value = ''
  try {
    const res = await request.get('/training-schedules/calendar', {
      params: { startDate: days[0].date, endDate: days[6].date },
    })
    if (res.code === 200) {
      const map = {}
      ;(res.data || []).forEach((item) => {
        map[item.date] = item
      })
      calendarMap.value = map
    } else {
      error.value = res.message || '训练日历加载失败'
    }
  } catch (e) {
    error.value = e.response?.data?.message || '训练日历加载失败'
  } finally {
    loading.value = false
  }
}

function shiftWeek(offset) {
  const base = anchorDate.value
  anchorDate.value = new Date(base.getFullYear(), base.getMonth(), base.getDate() + offset * 7)
  loadWeek()
}

function goThisWeek() {
  anchorDate.value = new Date()
  loadWeek()
}

function goSchedule(scheduleId) {
  if (scheduleId) router.push(`/training-schedule/${scheduleId}`)
}

function viewSession(session) {
  if (session?.id) router.push(`/training-execution/${session.id}`)
}

async function startDay(day) {
  const data = dayData(day.date)
  if (data.session && data.session.status === 0) {
    viewSession(data.session)
    return
  }
  if (!data.tasks.length) {
    ElMessage.info('当天没有训练安排')
    return
  }
  if (data.tasks.length === 1) {
    await doStart(data.tasks[0], day)
    return
  }
  choiceDay.value = day
  choiceTasks.value = data.tasks
  choiceTaskId.value = data.tasks[0].scheduleId
  choiceVisible.value = true
}

async function confirmChoice() {
  const task = choiceTasks.value.find((item) => item.scheduleId === choiceTaskId.value)
  if (!task || !choiceDay.value) return
  await doStart(task, choiceDay.value)
}

async function doStart(task, day) {
  if (activeSession.value) {
    try {
      await ElMessageBox.confirm(
        '当前已有进行中的训练会话，继续开始会新建一个会话。确定开始新的训练吗？',
        '提示',
        { type: 'warning', confirmButtonText: '开始新训练', cancelButtonText: '取消' }
      )
    } catch (e) {
      return
    }
  }
  starting.value = true
  startingDate.value = day.date
  try {
    const res = await request.post('/training-sessions', {
      scheduleId: task.scheduleId,
      sessionDate: day.date,
      trainingDay: day.value,
      note: `${task.scheduleName} · ${day.date}`,
    })
    if (res.code === 200 && res.data?.session?.id) {
      choiceVisible.value = false
      ElMessage.success('训练已开始')
      router.push(`/training-execution/${res.data.session.id}`)
    } else {
      ElMessage.error(res.message || '开始训练失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    starting.value = false
    startingDate.value = ''
  }
}

async function loadActiveSession() {
  try {
    const res = await request.get('/training-sessions/active')
    if (res.code === 200 && res.data && res.data.session?.status === 0) {
      activeSession.value = res.data
    } else {
      activeSession.value = null
    }
  } catch (e) {
    activeSession.value = null
  }
}

onMounted(() => {
  loadWeek()
  loadActiveSession()
})
</script>

<style scoped>
.calendar-page {
  max-width: 1280px;
  margin: 0 auto;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 20px;
}
.page-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 20px;
  font-weight: 700;
  color: var(--text-main);
}
.page-subtitle {
  margin-top: 6px;
  font-size: 13px;
  color: var(--text-secondary);
}
.header-actions {
  display: flex;
  gap: 10px;
}
.toolbar-card {
  margin-bottom: 16px;
}
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}
.week-nav {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.week-range {
  margin-left: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
}
.week-stats {
  display: flex;
  gap: 18px;
  font-size: 13px;
  color: var(--text-secondary);
}
.stat-item strong {
  color: var(--primary);
  font-size: 16px;
}
.week-board {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 12px;
  min-height: 320px;
}
.day-cell {
  background: #faf9f6;
  border: 1px solid var(--border);
  border-radius: 16px;
  padding: 12px;
  display: flex;
  flex-direction: column;
  min-height: 300px;
}
.day-cell.has-plan {
  background: #ffffff;
}
.day-cell.today {
  border-color: var(--primary);
  box-shadow: 0 0 0 2px rgba(255, 138, 0, 0.12);
}
.day-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 6px;
  padding-bottom: 10px;
  border-bottom: 1px dashed var(--border);
  margin-bottom: 10px;
}
.day-head-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.day-name {
  font-weight: 700;
  color: var(--text-main);
}
.day-date {
  font-size: 12px;
  color: var(--text-secondary);
}
.day-tasks {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.task-card {
  background: var(--primary-light);
  border-radius: 12px;
  padding: 10px;
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.task-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-sm);
}
.task-title {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 6px;
}
.task-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-main);
  line-height: 1.35;
}
.task-meta {
  font-size: 11px;
  color: var(--text-secondary);
  margin-top: 4px;
}
.task-actions {
  font-size: 11px;
  color: var(--text-secondary);
  margin-top: 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
.rest-placeholder {
  color: var(--text-light);
  font-size: 12px;
  text-align: center;
  padding: 26px 0;
}
.session-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding-top: 8px;
  margin-top: 8px;
  border-top: 1px dashed var(--border);
}
.day-footer {
  padding-top: 8px;
  margin-top: 8px;
  border-top: 1px dashed var(--border);
  display: flex;
  justify-content: flex-end;
}
.choice-date {
  color: var(--text-secondary);
  margin-bottom: 12px;
}
.choice-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: 100%;
}
.choice-item {
  margin-right: 0 !important;
  width: 100%;
  height: auto;
  padding: 10px 14px;
}
.choice-name {
  font-weight: 600;
}
.choice-meta {
  margin-left: 8px;
  font-size: 12px;
  color: var(--text-secondary);
}
.mb-16 {
  margin-bottom: 16px;
}
@media (max-width: 1100px) {
  .week-board {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}
@media (max-width: 760px) {
  .week-board {
    grid-template-columns: 1fr;
  }
  .day-cell {
    min-height: auto;
  }
}
</style>
