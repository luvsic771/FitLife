<template>
  <div class="execution-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><Stopwatch /></el-icon>
          <span>{{ readonly ? '训练详情' : '训练执行' }}</span>
        </div>
        <div class="page-subtitle">
          <template v-if="session">
            {{ formatDate(session.sessionDate) }} · {{ session.scheduleName || '自由训练' }}
            <el-tag :type="sessionMeta.type" :effect="sessionMeta.effect" size="small" class="ml-6">
              {{ sessionMeta.label }}
            </el-tag>
            <el-tag v-if="session.paused === 1 && !readonly" type="warning" size="small" class="ml-6">已暂停</el-tag>
          </template>
          <template v-else>记录每一组训练数据，系统会自动保存</template>
        </div>
      </div>
      <div class="header-actions">
        <el-button @click="router.push('/training-sessions')">会话历史</el-button>
        <el-button v-if="session?.scheduleId" @click="router.push(`/training-schedule/${session.scheduleId}`)">
          查看安排
        </el-button>
      </div>
    </div>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-16">
      <template #default>
        <el-button size="small" @click="retryLoad">重新加载</el-button>
      </template>
    </el-alert>

    <!-- 无会话：自由训练 / 继续进行中会话 -->
    <template v-if="!sessionId">
      <el-alert v-if="activeSession" type="warning" show-icon :closable="false" class="mb-16">
        <template #title>
          检测到进行中的训练会话（{{ formatDate(activeSession.session.sessionDate) }} · {{ activeSession.session.scheduleName || '自由训练' }}）
          <el-button link type="primary" @click="goActiveSession">继续训练</el-button>
        </template>
      </el-alert>

      <el-card v-loading="startingFree" class="free-card" shadow="never">
        <template #header>
          <div class="card-header">
            <span>自由训练</span>
            <span class="hint">不关联训练安排，选择动作后立即开始</span>
          </div>
        </template>
        <el-form :model="freeForm" label-position="top">
          <el-row :gutter="20">
            <el-col :xs="24" :sm="8">
              <el-form-item label="训练日期">
                <el-date-picker
                  v-model="freeForm.sessionDate"
                  type="date"
                  value-format="YYYY-MM-DD"
                  style="width: 100%"
                />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="16">
              <el-form-item label="训练动作（可多选）">
                <el-select
                  v-model="freeForm.actionIds"
                  multiple
                  filterable
                  collapse-tags
                  collapse-tags-tooltip
                  placeholder="从动作库中选择训练动作"
                  style="width: 100%"
                >
                  <el-option
                    v-for="action in actionOptions"
                    :key="action.id"
                    :label="actionOptionLabel(action)"
                    :value="action.id"
                  />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="备注（可选）">
            <el-input v-model="freeForm.note" type="textarea" :rows="2" maxlength="255" placeholder="本次训练目标或状态" />
          </el-form-item>
          <div class="free-actions">
            <el-button type="primary" :loading="startingFree" @click="startFreeTraining">开始自由训练</el-button>
          </div>
        </el-form>
      </el-card>
    </template>

    <!-- 会话详情 -->
    <div v-else v-loading="loadingSession">
      <template v-if="session">
        <!-- 已结束：汇总 -->
        <el-card v-if="readonly" class="result-card" shadow="never">
          <el-result
            :icon="session.status === 1 ? 'success' : 'warning'"
            :title="session.status === 1 ? '训练完成' : '训练已中断'"
            :sub-title="`${formatDate(session.sessionDate)} · ${session.scheduleName || '自由训练'}`"
          />
          <div class="result-stats">
            <div class="stat-block">
              <span class="stat-value">{{ formatClock(session.durationSeconds) }}</span>
              <span class="stat-label">训练时长</span>
            </div>
            <div class="stat-block">
              <span class="stat-value">{{ completedSets }} / {{ totalSets }}</span>
              <span class="stat-label">完成组数</span>
            </div>
            <div class="stat-block">
              <span class="stat-value">{{ sessionActions.length }}</span>
              <span class="stat-label">训练动作</span>
            </div>
            <div class="stat-block">
              <span class="stat-value">{{ finishedRecordCount === null ? '—' : finishedRecordCount }}</span>
              <span class="stat-label">生成记录</span>
            </div>
          </div>
          <div class="result-actions">
            <el-button @click="router.push('/training-sessions')">查看会话历史</el-button>
            <el-button type="primary" @click="router.push('/records')">查看训练记录</el-button>
            <el-button v-if="session.scheduleId" @click="router.push(`/training-schedule/${session.scheduleId}`)">
              返回训练安排
            </el-button>
          </div>
        </el-card>

        <!-- 进行中：计时与操作 -->
        <el-card v-else class="timer-card" shadow="never">
          <div class="timer-row">
            <div class="timer-block">
              <span class="timer-label">训练计时</span>
              <span class="timer-value">{{ formattedElapsed }}</span>
              <span class="timer-hint">{{ session.paused === 1 ? '已暂停，计时已冻结' : '训练进行中' }}</span>
            </div>
            <div class="progress-block">
              <div class="progress-label">
                完成进度 <strong>{{ completedSets }}</strong> / {{ totalSets }} 组
                <span class="progress-percent">{{ progress }}%</span>
              </div>
              <el-progress :percentage="progress" :stroke-width="10" :show-text="false" />
            </div>
            <div class="timer-actions">
              <el-button v-if="session.paused !== 1" :loading="pausing" @click="pauseSession">暂停</el-button>
              <el-button v-else type="success" :loading="pausing" @click="resumeSession">恢复</el-button>
              <el-button type="primary" :loading="finishing" @click="finishSession">结束训练</el-button>
              <el-button type="danger" plain @click="interruptSession">中断训练</el-button>
            </div>
          </div>
          <div v-if="session.note" class="session-note">备注：{{ session.note }}</div>
        </el-card>

        <!-- 动作卡片 -->
        <el-card
          v-for="action in sessionActions"
          :key="action.id"
          class="action-card"
          shadow="never"
        >
          <template #header>
            <div class="action-head">
              <div class="action-title">
                <span class="action-name">{{ action.actionName || '未命名动作' }}</span>
                <el-tag v-if="action.muscleGroup" size="small" effect="plain" type="info">{{ action.muscleGroup }}</el-tag>
                <el-tag v-if="action.equipment" size="small" effect="plain">{{ action.equipment }}</el-tag>
              </div>
              <div class="action-progress">
                <el-button v-if="!readonly" size="small" plain @click="openReplace(action)">替换动作</el-button>
                <span class="action-count">{{ actionDone(action) }} / {{ action.sets.length }} 组</span>
                <el-progress
                  :percentage="actionPercent(action)"
                  :stroke-width="6"
                  :show-text="false"
                  class="action-progress-bar"
                />
              </div>
            </div>
          </template>

          <div class="plan-line">
            计划：{{ action.plannedSets }} 组 × {{ action.plannedReps }} 次
            <span v-if="Number(action.plannedWeight) > 0"> · 计划重量 {{ Number(action.plannedWeight) }} kg</span>
            <span v-if="Number(action.restSeconds) > 0"> · 组间休息 {{ action.restSeconds }} 秒</span>
          </div>

          <el-table :data="action.sets" size="small" row-key="id" class="sets-table">
            <el-table-column label="组" width="60">
              <template #default="{ row }">#{{ row.setIndex }}</template>
            </el-table-column>
            <el-table-column label="计划参数" width="130">
              <template #default="{ row }">
                {{ Number(row.plannedWeight || 0) }} kg × {{ row.plannedReps || 0 }} 次
              </template>
            </el-table-column>
            <el-table-column label="实际重量(kg)" width="150">
              <template #default="{ row }">
                <el-input-number
                  v-model="row.actualWeight"
                  :min="0"
                  :max="1000"
                  :precision="2"
                  :step="2.5"
                  size="small"
                  controls-position="right"
                  :disabled="readonly"
                  @change="queueSave(action, row)"
                  @blur="saveNow(action, row)"
                />
              </template>
            </el-table-column>
            <el-table-column label="实际次数" width="140">
              <template #default="{ row }">
                <el-input-number
                  v-model="row.actualReps"
                  :min="0"
                  :max="500"
                  size="small"
                  controls-position="right"
                  :disabled="readonly"
                  @change="queueSave(action, row)"
                  @blur="saveNow(action, row)"
                />
              </template>
            </el-table-column>
            <el-table-column label="完成" width="80" align="center">
              <template #default="{ row }">
                <el-checkbox
                  :model-value="row.completed === 1"
                  :disabled="readonly"
                  @change="(val) => onCompleteChange(action, row, val)"
                />
              </template>
            </el-table-column>
            <el-table-column label="状态" width="190">
              <template #default="{ row }">
                <el-tag v-if="row.completed === 1" type="success" size="small" effect="plain">已完成</el-tag>
                <el-tag v-else-if="row.skipped === 1" type="warning" size="small" effect="plain">本次跳过</el-tag>
                <el-tag v-else type="info" size="small" effect="plain">未完成</el-tag>
                <div v-if="!readonly && row.completed !== 1" class="set-actions">
                  <el-button link type="warning" size="small" style="background:transparent!important;color:#B45309!important;border:0!important;padding:0 4px!important" @click="skipSet(row)">跳过</el-button>
                  <el-button link type="danger" size="small" style="background:transparent!important;color:#DC2626!important;border:0!important;padding:0 4px!important" @click="abandonSet(row)">永久放弃</el-button>
                </div>
                <div v-if="row.completed === 1 && row.completedTime" class="completed-time">
                  {{ formatTimeOnly(row.completedTime) }}
                </div>
                <el-button v-if="row.completed === 1" link type="primary" size="small" @click="openCorrect(row)">纠错</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div v-if="!readonly" class="action-footer">
            <el-button size="small" plain @click="addSet(action)">+ 添加一组</el-button>
            <span class="auto-save-hint">修改重量/次数后自动保存</span>
          </div>
        </el-card>

        <el-empty
          v-if="!loadingSession && sessionActions.length === 0"
          description="本次会话没有训练动作"
        />

        <!-- 组间休息 -->
        <div v-if="restVisible" class="rest-bar">
          <div class="rest-info">
            <el-icon><AlarmClock /></el-icon>
            <span>组间休息</span>
            <strong>{{ restRemaining }}s</strong>
            <span class="rest-label">{{ restLabel }}</span>
          </div>
          <el-progress
            :percentage="restPercent"
            :show-text="false"
            :stroke-width="6"
            class="rest-progress"
          />
          <el-button size="small" @click="skipRest">跳过休息</el-button>
        </div>
      </template>

      <el-empty v-else-if="!loadingSession && !error" description="未找到该训练会话">
        <el-button type="primary" @click="router.push('/training-sessions')">返回会话历史</el-button>
      </el-empty>
    </div>

    <el-dialog v-model="pauseDialogVisible" title="训练已暂停" width="460px" align-center :close-on-click-modal="false">
      <div class="pause-dialog">
        <div class="pause-hero">训练计时已冻结</div>
        <div class="pause-grid">
          <div><span>已用时</span><b>{{ formatClock(pausedElapsed) }}</b></div>
          <div><span>完成组数</span><b>{{ completedSets }} / {{ totalSets }}</b></div>
          <div><span>剩余组数</span><b>{{ Math.max(0, totalSets - completedSets) }}</b></div>
        </div>
        <div class="pause-note">暂停时间不会计入有效训练时长；刷新页面后仍从服务端恢复暂停状态。</div>
      </div>
      <template #footer>
        <el-button type="danger" plain :loading="finishing" @click="interruptFromPause">中断训练</el-button>
        <el-button type="primary" :loading="pausing" @click="resumeFromDialog">继续训练</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="finishDialogVisible" title="训练完成总结" width="560px" align-center>
      <div v-if="finishSummary" class="finish-summary">
        <div class="finish-hero">训练完成</div>
        <div class="finish-grid">
          <div><span>训练日期</span><b>{{ session?.sessionDate }}</b></div>
          <div><span>有效时长</span><b>{{ formatClock(finishSummary.durationSeconds || 0) }}</b></div>
          <div><span>完成组数</span><b>{{ finishSummary.summary?.completedSets ?? 0 }} / {{ finishSummary.summary?.plannedSets ?? 0 }}</b></div>
          <div><span>实际训练量</span><b>{{ finishSummary.summary?.totalVolume ?? 0 }} kg</b></div>
          <div><span>跳过组</span><b>{{ skippedSets }}</b></div>
          <div><span>永久放弃组</span><b>{{ detail?.planSummary?.abandonedPlanSets ?? 0 }}</b></div>
        </div>
        <div class="finish-note">仅统计真实完成组；未完成/跳过/放弃不计训练量。</div>
      </div>
      <template #footer><el-button type="primary" @click="finishDialogVisible=false; router.push('/data/history')">查看训练历史</el-button></template>
    </el-dialog>

    <el-dialog v-model="correctVisible" title="纠错有效完成数据" width="420px">
      <el-form label-width="90px">
        <el-form-item label="实际重量"><el-input-number v-model="correctForm.actualWeight" :min="0" :precision="2" style="width:100%"/></el-form-item>
        <el-form-item label="实际次数"><el-input-number v-model="correctForm.actualReps" :min="1" style="width:100%"/></el-form-item>
      </el-form>
      <template #footer><el-button @click="correctVisible=false">取消</el-button><el-button type="primary" @click="submitCorrect">确认纠错</el-button></template>
    </el-dialog>

    <el-dialog v-model="replaceVisible" title="替换未执行动作" width="520px">
      <div v-if="replaceCandidates.length===0" class="empty-hint">暂无推荐替换动作</div>
      <div v-for="c in replaceCandidates" :key="c.actionId" class="replace-row">
        <div><b>{{ c.actionName }}</b><div class="sub">{{ (c.reasons||[]).join(' · ') }}</div></div>
        <el-button size="small" type="primary" @click="submitReplace(c)">替换</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/index'
import {
  formatClock,
  formatDate,
  isoWeekday,
  parseDate,
  sessionStatusMeta,
  todayStr,
} from '@/utils/training'

const route = useRoute()
const router = useRouter()

const sessionId = computed(() => (route.params.sessionId ? Number(route.params.sessionId) : null))
const detail = ref(null)
const loadingSession = ref(false)
const error = ref('')
const finishedRecordCount = ref(null)

const actionOptions = ref([])
const activeSession = ref(null)
const startingFree = ref(false)
const freeForm = reactive({
  sessionDate: todayStr(),
  actionIds: [],
  note: '',
})

const pausing = ref(false)
const finishing = ref(false)
const correctVisible = ref(false)
const pauseDialogVisible = ref(false)
const finishDialogVisible = ref(false)
const finishSummary = ref(null)
const correctForm = reactive({ id: null, actualWeight: 0, actualReps: 0, version: 0 })
const replaceVisible = ref(false)
const replaceActionTarget = ref(null)
const replaceCandidates = ref([])
const skippedSets = computed(() => sessionActions.value.reduce((n,a)=>n+(a.sets||[]).filter(x=>x.skipped===1).length,0))

const now = ref(Date.now())
const localPauseMs = ref(0)
const pauseStartedAt = ref(null)
const pausedElapsed = ref(0)

const restVisible = ref(false)
const restRemaining = ref(0)
const restTotal = ref(0)
const restLabel = ref('')
const restEndAt = ref(0)

let clockTimer = null
let restTimer = null
const saveTimers = new Map()
const pendingSaves = new Map()

const session = computed(() => detail.value?.session || null)
const sessionActions = computed(() => detail.value?.actions || [])
const readonly = computed(() => !!session.value && session.value.status !== 0)

function targetSessionId() {
  return session.value?.id || sessionId.value
}
const sessionMeta = computed(() => sessionStatusMeta(session.value?.status))

const totalSets = computed(() =>
  sessionActions.value.reduce((sum, action) => sum + (action.sets ? action.sets.length : 0), 0)
)
const completedSets = computed(() =>
  sessionActions.value.reduce(
    (sum, action) => sum + (action.sets || []).filter((set) => set.completed === 1).length,
    0
  )
)
const progress = computed(() => (totalSets.value === 0 ? 0 : Math.round((completedSets.value * 100) / totalSets.value)))

function rawElapsed() {
  const current = session.value
  if (!current) return 0
  const start = parseDate(current.startTime)
  if (!start) return 0
  const pausedSeconds = Number(current.pausedSeconds || 0) * 1000
  return Math.max(0, Math.floor((now.value - start.getTime() - pausedSeconds - localPauseMs.value) / 1000))
}

const formattedElapsed = computed(() => {
  const current = session.value
  if (!current) return '00:00'
  if (current.status !== 0) return formatClock(current.durationSeconds || 0)
  if (current.paused === 1) return formatClock(pausedElapsed.value)
  return formatClock(rawElapsed())
})

const restPercent = computed(() => {
  if (!restTotal.value) return 0
  return Math.round((restRemaining.value / restTotal.value) * 100)
})

function actionDone(action) {
  return (action.sets || []).filter((set) => set.completed === 1).length
}

function actionPercent(action) {
  if (!action.sets || action.sets.length === 0) return 0
  return Math.round((actionDone(action) * 100) / action.sets.length)
}

function actionOptionLabel(action) {
  const group = action.muscleGroup ? ` · ${action.muscleGroup}` : ''
  return `${action.name}${group}`
}

function formatTimeOnly(value) {
  const date = parseDate(value)
  if (!date) return ''
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

function resetSessionState() {
  detail.value = null
  error.value = ''
  finishedRecordCount.value = null
  localPauseMs.value = 0
  pauseStartedAt.value = null
  pausedElapsed.value = 0
  stopRest()
  saveTimers.forEach((timer) => clearTimeout(timer))
  saveTimers.clear()
  pendingSaves.clear()
}

function initSession(data) {
  detail.value = data
  if (data?.session?.status === 0 && data.session.paused === 1) {
    now.value = Date.now()
    pausedElapsed.value = rawElapsed()
    pauseDialogVisible.value = true
  } else {
    pausedElapsed.value = 0
  }
}

async function loadSession(id) {
  loadingSession.value = true
  error.value = ''
  try {
    const res = await request.get(`/training-sessions/${id}`)
    if (res.code === 200 && res.data) {
      initSession(res.data)
    } else {
      error.value = res.message || '训练会话加载失败'
    }
  } catch (e) {
    error.value = e.response?.data?.message || '训练会话加载失败'
  } finally {
    loadingSession.value = false
  }
}

function retryLoad() {
  if (sessionId.value) {
    loadSession(sessionId.value)
  } else {
    loadActionOptions()
    loadActiveSession()
  }
}

async function loadActionOptions() {
  if (actionOptions.value.length) return
  try {
    const res = await request.get('/action/list')
    if (res.code === 200) actionOptions.value = res.data || []
  } catch (e) {
    // 拦截器已提示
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

function goActiveSession() {
  if (activeSession.value?.session?.id) {
    router.push(`/training-execution/${activeSession.value.session.id}`)
  }
}

async function startFreeTraining() {
  if (!freeForm.sessionDate) {
    ElMessage.error('请选择训练日期')
    return
  }
  if (!freeForm.actionIds.length) {
    ElMessage.error('请至少选择一个训练动作')
    return
  }
  if (activeSession.value) {
    try {
      await ElMessageBox.confirm(
        '当前已有进行中的训练会话，继续开始会新建一个会话。确定开始新的自由训练吗？',
        '提示',
        { type: 'warning', confirmButtonText: '开始新训练', cancelButtonText: '取消' }
      )
    } catch (e) {
      return
    }
  }
  startingFree.value = true
  try {
    const res = await request.post('/training-sessions', {
      sessionDate: freeForm.sessionDate,
      actionIds: freeForm.actionIds,
      note: freeForm.note || undefined,
    })
    if (res.code === 200 && res.data?.session?.id) {
      ElMessage.success('自由训练已开始')
      router.replace(`/training-execution/${res.data.session.id}`)
    } else {
      ElMessage.error(res.message || '开始训练失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    startingFree.value = false
  }
}

/* ---------------------------- 自动保存 ---------------------------- */

function queueSave(action, set) {
  if (readonly.value) return
  if (saveTimers.has(set.id)) clearTimeout(saveTimers.get(set.id))
  pendingSaves.set(set.id, { action, set })
  const timer = setTimeout(() => {
    saveTimers.delete(set.id)
    pendingSaves.delete(set.id)
    saveSet(action, set)
  }, 600)
  saveTimers.set(set.id, timer)
}

function saveNow(action, set) {
  if (saveTimers.has(set.id)) {
    clearTimeout(saveTimers.get(set.id))
    saveTimers.delete(set.id)
  }
  pendingSaves.delete(set.id)
  saveSet(action, set)
}

async function saveSet(action, set, silent = false) {
  if (readonly.value) return false
  if (set.completed === 1 && (!set.actualReps || Number(set.actualReps) <= 0)) {
    if (!silent) ElMessage.warning('标记完成的组，实际次数必须大于 0')
    return false
  }
  try {
    const res = await request.put(`/training-sessions/${targetSessionId()}/sets/${set.id}`, {
      sessionActionId: action.id,
      actualWeight: set.actualWeight ?? null,
      actualReps: set.actualReps ?? null,
      completed: set.completed === 1 ? 1 : 0,
      restSeconds: set.restSeconds ?? 0,
    })
    if (res.code === 200 && res.data) {
      Object.assign(set, res.data)
      return true
    }
    if (!silent) ElMessage.error(res.message || '保存失败')
    return false
  } catch (e) {
    return false
  }
}

async function skipSet(row) {
  try {
    await ElMessageBox.confirm(
      '本次仅跳过当前组，不会永久放弃计划组，后续会话仍可补做；已完成的其他组不受影响。',
      '本次跳过',
      { type: 'warning', confirmButtonText: '跳过本组', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await request.post(`/training-sessions/${targetSessionId()}/sets/${row.id}/skip`)
    if (res.code === 200) { ElMessage.success('本次已跳过，可在后续会话补做'); loadSession(targetSessionId()) }
    else ElMessage.error(res.message || '操作失败')
  } catch (e) { ElMessage.error('操作失败') }
}
async function abandonSet(row) {
  try {
    await ElMessageBox.confirm('永久放弃后该计划组不再执行且不可恢复，确认？', '永久放弃', { type: 'warning' })
    const res = await request.post(`/training-sessions/${targetSessionId()}/sets/${row.id}/abandon`)
    if (res.code === 200) { ElMessage.success('已永久放弃'); loadSession(targetSessionId()) }
    else ElMessage.error(res.message || '操作失败')
  } catch (e) {}
}

async function flushPendingSaves() {
  const entries = [...pendingSaves.values()]
  saveTimers.forEach((timer) => clearTimeout(timer))
  saveTimers.clear()
  pendingSaves.clear()
  if (!entries.length) return
  await Promise.all(entries.map(({ action, set }) => saveSet(action, set, true)))
}

function onCompleteChange(action, set, checked) {
  if (readonly.value) return
  if (checked) {
    if (!set.actualReps || Number(set.actualReps) <= 0) {
      set.actualReps = set.plannedReps || action.plannedReps || 10
    }
    if (set.actualWeight === null || set.actualWeight === undefined || set.actualWeight === '') {
      set.actualWeight = Number(set.plannedWeight ?? action.plannedWeight ?? 0)
    }
    set.completed = 1
    saveNow(action, set)
    startRest(action)
  } else {
    set.completed = 0
    saveNow(action, set)
  }
}

async function addSet(action) {
  if (readonly.value) return
  const lastSet = action.sets && action.sets.length ? action.sets[action.sets.length - 1] : null
  try {
    const res = await request.post(`/training-sessions/${targetSessionId()}/sets`, {
      sessionActionId: action.id,
      plannedWeight: lastSet?.plannedWeight ?? action.plannedWeight ?? 0,
      plannedReps: lastSet?.plannedReps ?? action.plannedReps ?? 10,
      setIndex: (lastSet?.setIndex || 0) + 1,
    })
    if (res.code === 200 && res.data) {
      if (!action.sets) action.sets = []
      action.sets.push(res.data)
      ElMessage.success('已添加一组')
    } else {
      ElMessage.error(res.message || '添加失败')
    }
  } catch (e) {
    // 拦截器已提示
  }
}

/* ---------------------------- 计时 / 状态 ---------------------------- */

async function pauseSession() {
  if (readonly.value) return
  pausing.value = true
  try {
    const res = await request.post(`/training-sessions/${targetSessionId()}/pause`)
    if (res.code === 200) {
      pausedElapsed.value = rawElapsed()
      session.value.paused = 1
      pauseStartedAt.value = Date.now()
      pauseDialogVisible.value = true
      ElMessage.success('训练已暂停')
    } else {
      ElMessage.error(res.message || '暂停失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    pausing.value = false
  }
}

async function resumeSession() {
  if (readonly.value) return false
  pausing.value = true
  try {
    const res = await request.post(`/training-sessions/${targetSessionId()}/resume`)
    if (res.code === 200) {
      if (pauseStartedAt.value) {
        localPauseMs.value += Date.now() - pauseStartedAt.value
        pauseStartedAt.value = null
      }
      session.value.paused = 0
      now.value = Date.now()
      pauseDialogVisible.value = false
      ElMessage.success('训练已恢复')
      return true
    }
    ElMessage.error(res.message || '恢复失败')
    return false
  } catch (e) {
    return false
  } finally {
    pausing.value = false
  }
}
async function resumeFromDialog() { await resumeSession() }
function interruptFromPause() {
  pauseDialogVisible.value = false
  interruptSession()
}

function currentDuration() {
  if (!session.value) return 0
  return session.value.paused === 1 ? pausedElapsed.value : rawElapsed()
}

async function finishSession() {
  if (readonly.value) return
  const duration = currentDuration()
  const missing = buildMissingList()
  try {
    if (missing.length) {
      await ElMessageBox.confirm(
        `<div style="max-height:300px;overflow:auto;line-height:1.8"><div style="font-weight:700;margin-bottom:6px">训练记录尚未填写完整</div>${missing.map(x => `<div>· ${x}</div>`).join('')}<div style="color:#6b7280;font-size:12px;margin-top:6px">可以返回补充，或确认结束并保留未完成组（不计训练量）。</div></div>`,
        '训练记录尚未填写完整',
        { dangerouslyUseHTMLString: true, type: 'warning', confirmButtonText: '确认结束', cancelButtonText: '返回补充' }
      )
    } else {
      await ElMessageBox.confirm(
        `本次已完成 ${completedSets.value} / ${totalSets.value} 组，结束后将生成训练记录且不可再修改逐组数据。`,
        '结束训练',
        { type: 'success', confirmButtonText: '结束训练', cancelButtonText: '继续训练' }
      )
    }
  } catch (e) {
    return
  }
  finishing.value = true
  try {
    await flushPendingSaves()
    const res = await request.post(`/training-sessions/${targetSessionId()}/finish`, {
      durationSeconds: duration,
      endReason: '正常完成',
      note: session.value.note || undefined,
    })
    if (res.code === 200) {
      finishedRecordCount.value = res.data?.recordCount ?? null
      finishSummary.value = res.data
      await loadSession(sessionId.value)
      finishDialogVisible.value = true
      ElMessage.success('训练完成，已生成训练记录')
    } else {
      ElMessage.error(res.message || '结束训练失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    finishing.value = false
  }
}

async function interruptSession() {
  if (readonly.value) return
  const duration = currentDuration()
  try {
    await ElMessageBox.confirm(
      '中断后不会生成本次训练记录，逐组数据会保留但不可再编辑。确定中断训练吗？',
      '中断训练',
      { type: 'warning', confirmButtonText: '中断训练', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  finishing.value = true
  try {
    const res = await request.post(`/training-sessions/${targetSessionId()}/interrupt`, {
      durationSeconds: duration,
      endReason: '用户中断',
      note: session.value.note || undefined,
    })
    if (res.code === 200) {
      await loadSession(sessionId.value)
      ElMessage.success('训练已中断')
    } else {
      ElMessage.error(res.message || '中断失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    finishing.value = false
  }
}

/* ---------------------------- 组间休息 ---------------------------- */

function startRest(action) {
  const seconds = Number(action.restSeconds) > 0 ? Number(action.restSeconds) : 60
  restTotal.value = seconds
  restRemaining.value = seconds
  restEndAt.value = Date.now() + seconds * 1000
  restLabel.value = action.actionName || '当前动作'
  restVisible.value = true
  if (restTimer) clearInterval(restTimer)
  restTimer = setInterval(() => {
    restRemaining.value = Math.max(0, Math.ceil((restEndAt.value - Date.now()) / 1000))
    if (restRemaining.value <= 0) stopRest()
  }, 250)
}

function stopRest() {
  if (restTimer) {
    clearInterval(restTimer)
    restTimer = null
  }
  restVisible.value = false
  restRemaining.value = 0
}

function skipRest() {
  stopRest()
}

function handleBeforeUnload(event) {
  if (session.value?.status === 0) {
    event.preventDefault()
    event.returnValue = ''
  }
}

watch(
  sessionId,
  (id) => {
    resetSessionState()
    if (id) {
      loadSession(id)
    } else {
      loadActionOptions()
      loadActiveSession()
    }
  },
  { immediate: true }
)

onBeforeRouteLeave(async () => {
  if (session.value?.status !== 0) return true
  try {
    await ElMessageBox.confirm(
      '训练仍在进行中，离开后可在「训练会话」中继续。确定离开吗？',
      '训练未结束',
      { type: 'warning', confirmButtonText: '离开', cancelButtonText: '继续训练' }
    )
    await flushPendingSaves()
    return true
  } catch (e) {
    return false
  }
})

onMounted(() => {
  clockTimer = setInterval(() => {
    now.value = Date.now()
  }, 1000)
  window.addEventListener('beforeunload', handleBeforeUnload)
})

onBeforeUnmount(() => {
  if (clockTimer) clearInterval(clockTimer)
  if (restTimer) clearInterval(restTimer)
  saveTimers.forEach((timer) => clearTimeout(timer))
  saveTimers.clear()
  if (pendingSaves.size) flushPendingSaves()
  window.removeEventListener('beforeunload', handleBeforeUnload)
})

function openCorrect(row) {
  correctForm.id = row.id
  correctForm.actualWeight = row.actualWeight
  correctForm.actualReps = row.actualReps
  correctForm.version = row.version || 0
  correctVisible.value = true
}
async function submitCorrect() {
  try {
    const res = await request.patch(`/training-sessions/${targetSessionId()}/sets/${correctForm.id}/actual`, {
      actualWeight: correctForm.actualWeight, actualReps: correctForm.actualReps, expectedVersion: correctForm.version
    })
    if (res.code === 200) { ElMessage.success('纠错已保存'); correctVisible.value = false; loadSession(targetSessionId()) }
    else if (res.code === 409) { ElMessage.warning('数据已更新，请重新加载'); correctVisible.value = false; loadSession(targetSessionId()) }
    else ElMessage.error(res.message || '纠错失败')
  } catch (e) { ElMessage.error('纠错失败') }
}
async function openReplace(action) {
  replaceActionTarget.value = action
  try {
    const res = await request.get(`/training-sessions/${targetSessionId()}/actions/${action.id}/replace-candidates`)
    replaceCandidates.value = res.code === 200 ? (res.data || []) : []
    replaceVisible.value = true
  } catch (e) { ElMessage.error('加载替换候选失败') }
}
async function submitReplace(c) {
  try {
    const res = await request.put(`/training-sessions/${targetSessionId()}/actions/${replaceActionTarget.value.id}/replace`, { newActionId: c.actionId })
    if (res.code === 200) { ElMessage.success('动作已替换'); replaceVisible.value = false; loadSession(targetSessionId()) }
    else ElMessage.error(res.message || '替换失败')
  } catch (e) { ElMessage.error('替换失败') }
}

function buildMissingList() {
  const missing = []
  for (const action of sessionActions.value) {
    for (const set of action.sets || []) {
      if (set.completed === 1) continue
      const prefix = `${action.actionName || '动作'} 第 ${set.setIndex} 组`
      if (set.actualWeight === null || set.actualWeight === undefined || set.actualWeight === '') missing.push(`${prefix}：实际重量未填写`)
      else if (set.actualReps === null || set.actualReps === undefined || Number(set.actualReps) <= 0) missing.push(`${prefix}：实际次数未填写`)
      else missing.push(`${prefix}：尚未标记完成`)
    }
  }
  return missing
}
</script>

<style scoped>
.execution-page {
  max-width: 1180px;
  margin: 0 auto;
  padding-bottom: 90px;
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
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}
.hint {
  font-size: 12px;
  color: var(--text-secondary);
}
.free-card {
  max-width: 900px;
}
.free-actions {
  display: flex;
  justify-content: flex-end;
}
.timer-card {
  margin-bottom: 16px;
  background: linear-gradient(135deg, #fff7ec 0%, #ffffff 60%) !important;
}
.timer-row {
  display: flex;
  align-items: center;
  gap: 28px;
  flex-wrap: wrap;
}
.timer-block {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 180px;
}
.timer-label {
  font-size: 13px;
  color: var(--text-secondary);
}
.timer-value {
  font-size: 34px;
  font-weight: 800;
  color: var(--primary);
  letter-spacing: 1px;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}
.timer-hint {
  font-size: 12px;
  color: var(--text-secondary);
}
.progress-block {
  flex: 1;
  min-width: 220px;
}
.progress-label {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 8px;
}
.progress-label strong {
  color: var(--text-main);
  font-size: 16px;
}
.progress-percent {
  margin-left: 8px;
  color: var(--primary);
  font-weight: 600;
}
.timer-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.session-note {
  margin-top: 14px;
  font-size: 13px;
  color: var(--text-secondary);
}
.action-card {
  margin-bottom: 16px;
}
.action-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.action-title {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.action-name {
  font-size: 17px;
  font-weight: 700;
  color: var(--text-main);
}
.action-progress {
  display: flex;
  align-items: center;
  gap: 10px;
}
.action-count {
  font-size: 13px;
  color: var(--text-secondary);
  white-space: nowrap;
}
.action-progress-bar {
  width: 120px;
}
.plan-line {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 10px;
}
.sets-table {
  margin-bottom: 10px;
}
.completed-time {
  font-size: 11px;
  color: var(--text-light);
  margin-top: 2px;
}
.action-footer {
  display: flex;
  align-items: center;
  gap: 12px;
}
.auto-save-hint {
  font-size: 12px;
  color: var(--text-light);
}
.result-card {
  margin-bottom: 16px;
}
.result-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin: 6px 0 18px;
}
.stat-block {
  background: #faf9f6;
  border-radius: 14px;
  padding: 16px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}
.stat-value {
  font-size: 24px;
  font-weight: 800;
  color: var(--text-main);
}
.stat-label {
  font-size: 12px;
  color: var(--text-secondary);
}
.result-actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  flex-wrap: wrap;
}
.rest-bar {
  position: fixed;
  right: 32px;
  bottom: 24px;
  left: 292px;
  z-index: 20;
  background: #17191d;
  color: #fff;
  border-radius: 16px;
  padding: 14px 20px;
  display: flex;
  align-items: center;
  gap: 18px;
  box-shadow: var(--shadow-lg);
}
.rest-info {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 14px;
  white-space: nowrap;
}
.rest-info strong {
  font-size: 22px;
  color: #ffb457;
  font-variant-numeric: tabular-nums;
}
.rest-label {
  font-size: 12px;
  color: #b3b3b3;
}
.rest-progress {
  flex: 1;
}
.mb-16 {
  margin-bottom: 16px;
}
.ml-6 {
  margin-left: 6px;
}
@media (max-width: 960px) {
  .rest-bar {
    left: 24px;
    right: 24px;
  }
  .result-stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.finish-hero{font-size:22px;font-weight:800;color:#166534;text-align:center;margin:4px 0 18px}.finish-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}.finish-grid div{display:flex;justify-content:space-between;background:#F8FAF9;padding:10px;border-radius:8px}.finish-grid span{color:#6b7280}.finish-grid b{color:#111827}.finish-note{color:#6b7280;font-size:12px;margin-top:14px;text-align:center}

.pause-dialog{padding:4px 4px 8px}.pause-hero{font-size:20px;font-weight:800;color:#9A3412;text-align:center;margin:6px 0 18px}.pause-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}.pause-grid div{background:#FFF7ED;border:1px solid #FED7AA;border-radius:10px;padding:10px;text-align:center}.pause-grid span{display:block;color:#9A3412;font-size:12px;margin-bottom:4px}.pause-grid b{font-size:20px;color:#7C2D12}.pause-note{color:#6b7280;font-size:12px;text-align:center;margin-top:14px;line-height:1.6}
</style>
