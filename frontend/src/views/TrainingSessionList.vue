<template>
  <div class="session-list-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><Timer /></el-icon>
          <span>训练会话</span>
        </div>
        <div class="page-subtitle">查看历史训练会话、完成度与训练时长</div>
      </div>
      <div class="header-actions">
        <el-button @click="router.push('/training-execution')">自由训练</el-button>
        <el-button type="primary" @click="router.push('/training-schedule')">训练安排</el-button>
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

    <el-card class="filter-card" shadow="never">
      <el-row :gutter="16" align="middle">
        <el-col :xs="24" :sm="10" :md="8">
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            :shortcuts="shortcuts"
            style="width: 100%"
          />
        </el-col>
        <el-col :xs="24" :sm="6" :md="5">
          <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width: 100%">
            <el-option label="进行中" :value="0" />
            <el-option label="已完成" :value="1" />
            <el-option label="已中断" :value="2" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="8" :md="7">
          <el-button type="primary" @click="loadSessions">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-col>
      </el-row>
    </el-card>

    <div class="summary-row">
      <div class="summary-chip">
        <span class="chip-value">{{ sessions.length }}</span>
        <span class="chip-label">总会话</span>
      </div>
      <div class="summary-chip">
        <span class="chip-value">{{ completedCount }}</span>
        <span class="chip-label">已完成</span>
      </div>
      <div class="summary-chip">
        <span class="chip-value">{{ formatDuration(totalDuration) }}</span>
        <span class="chip-label">累计时长</span>
      </div>
    </div>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-16">
      <template #default>
        <el-button size="small" @click="loadSessions">重新加载</el-button>
      </template>
    </el-alert>

    <el-card v-loading="loading" shadow="never" class="list-card">
      <template #header>
        <div class="card-header">
          <span>会话历史</span>
          <span v-if="augmenting" class="count-text">正在加载完成度…</span>
        </div>
      </template>

      <el-empty v-if="!loading && sessions.length === 0" description="暂无训练会话">
        <el-button type="primary" @click="router.push('/training-execution')">开始自由训练</el-button>
        <el-button @click="router.push('/training-schedule')">从训练安排开始</el-button>
      </el-empty>

      <el-table v-else :data="sessions" style="width: 100%" @row-click="viewSession">
        <el-table-column label="日期" width="120">
          <template #default="{ row }">{{ formatDate(row.sessionDate) }}</template>
        </el-table-column>
        <el-table-column label="训练安排" min-width="180">
          <template #default="{ row }">
            <span>{{ row.scheduleName || '自由训练' }}</span>
            <div class="sub-text">{{ row.note || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="sessionStatusMeta(row.status).type" :effect="sessionStatusMeta(row.status).effect" size="small">
              {{ row.statusLabel || sessionStatusMeta(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时长" width="120">
          <template #default="{ row }">
            {{ row.durationSeconds ? formatDuration(row.durationSeconds) : row.status === 0 ? '进行中' : '-' }}
          </template>
        </el-table-column>
        <el-table-column label="完成度" width="180">
          <template #default="{ row }">
            <div v-if="row.totalSets !== undefined" class="progress-cell">
              <el-progress
                :percentage="row.progress || 0"
                :stroke-width="6"
                :show-text="false"
                class="row-progress"
              />
              <span class="progress-text">{{ row.completedSets || 0 }}/{{ row.totalSets }} 组</span>
            </div>
            <span v-else class="sub-text">—</span>
          </template>
        </el-table-column>
        <el-table-column label="开始时间" width="150">
          <template #default="{ row }">{{ formatDateTime(row.startTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click.stop="viewSession(row)">
              {{ row.status === 0 ? '继续' : '查看' }}
            </el-button>
            <el-button
              v-if="row.scheduleId"
              size="small"
              text
              type="primary"
              @click.stop="router.push(`/training-schedule/${row.scheduleId}`)"
            >
              安排
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import request from '@/api/index'
import {
  addDaysStr,
  formatDate,
  formatDateTime,
  formatDuration,
  sessionStatusMeta,
  todayStr,
} from '@/utils/training'

const router = useRouter()

const sessions = ref([])
const loading = ref(false)
const augmenting = ref(false)
const error = ref('')
const activeSession = ref(null)
const dateRange = ref([addDaysStr(todayStr(), -29), todayStr()])
const statusFilter = ref('')

const shortcuts = [
  {
    text: '最近 7 天',
    value: () => [new Date(Date.now() - 6 * 24 * 3600 * 1000), new Date()],
  },
  {
    text: '最近 30 天',
    value: () => [new Date(Date.now() - 29 * 24 * 3600 * 1000), new Date()],
  },
  {
    text: '本月',
    value: () => {
      const now = new Date()
      return [new Date(now.getFullYear(), now.getMonth(), 1), now]
    },
  },
]

const completedCount = computed(() => sessions.value.filter((item) => item.status === 1).length)
const totalDuration = computed(() =>
  sessions.value.reduce((sum, item) => sum + Number(item.durationSeconds || 0), 0)
)

function viewSession(row) {
  if (row?.id) router.push(`/training-execution/${row.id}`)
}

async function loadSessions() {
  loading.value = true
  error.value = ''
  try {
    const params = {}
    if (dateRange.value && dateRange.value[0] && dateRange.value[1]) {
      params.startDate = dateRange.value[0]
      params.endDate = dateRange.value[1]
    }
    if (statusFilter.value !== '' && statusFilter.value !== null) params.status = statusFilter.value
    const res = await request.get('/training-sessions', { params })
    if (res.code === 200) {
      sessions.value = res.data || []
      augmentProgress()
    } else {
      error.value = res.message || '训练会话加载失败'
    }
  } catch (e) {
    error.value = e.response?.data?.message || '训练会话加载失败'
  } finally {
    loading.value = false
  }
}

/**
 * 列表接口只返回会话摘要，完成度需要读取会话详情。
 * 为控制请求量，仅补充最近 30 条，更早的记录显示为“—”。
 */
async function augmentProgress() {
  const targets = sessions.value.slice(0, 30)
  if (!targets.length) return
  augmenting.value = true
  try {
    await Promise.allSettled(
      targets.map(async (row) => {
        const res = await request.get(`/training-sessions/${row.id}`)
        if (res.code === 200 && res.data) {
          row.progress = res.data.progress
          row.totalSets = res.data.totalSets
          row.completedSets = res.data.completedSets
          row.actionCount = (res.data.actions || []).length
        }
      })
    )
  } finally {
    augmenting.value = false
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

function handleReset() {
  dateRange.value = [addDaysStr(todayStr(), -29), todayStr()]
  statusFilter.value = ''
  loadSessions()
}

onMounted(() => {
  loadSessions()
  loadActiveSession()
})
</script>

<style scoped>
.session-list-page {
  max-width: 1180px;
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
.filter-card {
  margin-bottom: 16px;
}
.summary-row {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}
.summary-chip {
  background: #faf9f6;
  border-radius: 14px;
  padding: 12px 22px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 120px;
}
.chip-value {
  font-size: 20px;
  font-weight: 800;
  color: var(--text-main);
}
.chip-label {
  font-size: 12px;
  color: var(--text-secondary);
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.count-text {
  font-size: 12px;
  color: var(--text-secondary);
}
.sub-text {
  font-size: 12px;
  color: var(--text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 260px;
}
.progress-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.row-progress {
  flex: 1;
}
.progress-text {
  font-size: 12px;
  color: var(--text-secondary);
  white-space: nowrap;
}
.mb-16 {
  margin-bottom: 16px;
}
:deep(.el-table__row) {
  cursor: pointer;
}
</style>
