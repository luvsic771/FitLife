<template>
  <div class="records-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><Notebook /></el-icon>
          <span>训练记录</span>
        </div>
        <div class="page-subtitle">查看每次训练的动作、组数、次数与重量</div>
      </div>
      <el-button type="primary" @click="openCreateDialog">添加记录</el-button>
    </div>

    <el-card class="search-card" shadow="never">
      <el-row :gutter="16" align="middle">
        <el-col :xs="24" :sm="8" :md="7">
          <div class="field">
            <label class="field-label">开始日期</label>
            <el-date-picker v-model="searchForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          </div>
        </el-col>
        <el-col :xs="24" :sm="8" :md="7">
          <div class="field">
            <label class="field-label">结束日期</label>
            <el-date-picker v-model="searchForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          </div>
        </el-col>
        <el-col :xs="24" :sm="8" :md="10">
          <el-button type="primary" @click="loadRecords">查询</el-button>
          <el-button @click="setRange(7)">近 7 天</el-button>
          <el-button @click="setRange(30)">近 30 天</el-button>
          <el-button @click="setCurrentMonth">本月</el-button>
        </el-col>
      </el-row>
    </el-card>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-16">
      <template #default>
        <el-button size="small" @click="loadRecords">重新加载</el-button>
      </template>
    </el-alert>

    <el-card v-loading="loading" shadow="never">
      <template #header>
        <div class="card-header">
          <span>记录列表</span>
          <span class="count-text">共 {{ records.length }} 条</span>
        </div>
      </template>

      <el-empty v-if="!loading && records.length === 0" description="当前日期范围内暂无训练记录">
        <el-button type="primary" @click="openCreateDialog">添加第一条记录</el-button>
      </el-empty>

      <el-table v-else :data="records" style="width: 100%">
        <el-table-column label="训练日期" width="120">
          <template #default="{ row }">{{ formatDate(row.recordDate) }}</template>
        </el-table-column>
        <el-table-column label="动作" min-width="160">
          <template #default="{ row }">
            {{ recordActionName(row) }}
            <el-tag v-if="row.weightType === 1" size="small" effect="plain" type="info">自重</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="训练安排" min-width="160">
          <template #default="{ row }">
            <span v-if="row.scheduleNameSnapshot">{{ row.scheduleNameSnapshot }}</span>
            <span v-else-if="row.scheduleId" class="muted">安排 #{{ row.scheduleId }}</span>
            <span v-else class="muted">自由训练</span>
          </template>
        </el-table-column>
        <el-table-column label="组数" width="75" prop="sets" />
        <el-table-column label="次数" width="75" prop="reps" />
        <el-table-column label="重量(kg)" width="95">
          <template #default="{ row }">{{ Number(row.weight || 0) }}</template>
        </el-table-column>
        <el-table-column label="来源" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.sourceType === 1 ? 'success' : 'info'" effect="plain">
              {{ row.sourceType === 1 ? '训练会话' : '手动记录' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="150">
          <template #default="{ row }">
            <span class="note-text">{{ row.note || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="danger" plain @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 添加记录 -->
    <el-dialog v-model="dialogVisible" title="添加训练记录" width="640px">
      <el-form :model="form" label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="训练日期">
              <el-date-picker v-model="form.recordDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="关联训练安排（可选）">
              <el-select
                v-model="form.scheduleId"
                placeholder="不选则为自由训练"
                filterable
                clearable
                style="width: 100%"
                @change="onScheduleChange"
              >
                <el-option v-for="schedule in schedules" :key="schedule.id" :label="schedule.scheduleName" :value="schedule.id" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-row v-if="form.scheduleId" :gutter="16">
          <el-col :span="12">
            <el-form-item label="训练日">
              <el-select v-model="form.trainingDay" placeholder="选择训练日" clearable style="width: 100%" @change="handleDayChange">
                <el-option v-for="day in WEEKDAYS" :key="day.value" :label="day.label" :value="day.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="从安排动作带入">
              <el-select
                v-model="selectedScheduleItemId"
                placeholder="可选，自动带入计划参数"
                clearable
                style="width: 100%"
                :disabled="scheduleItems.length === 0"
                @change="applyScheduleItem"
              >
                <el-option
                  v-for="item in scheduleItems"
                  :key="item.id"
                  :label="`${item.actionName || item.actionNameSnapshot}（${item.plannedSets}组×${item.plannedReps}次）`"
                  :value="item.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="训练动作">
          <el-select v-model="form.actionId" filterable placeholder="从动作库中选择" style="width: 100%" @change="onActionChange">
            <el-option
              v-for="action in actions"
              :key="action.id"
              :label="`${action.name}${action.muscleGroup ? ' · ' + action.muscleGroup : ''}`"
              :value="action.id"
            />
          </el-select>
        </el-form-item>

        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="组数">
              <el-input-number v-model="form.sets" :min="1" :max="50" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="次数">
              <el-input-number v-model="form.reps" :min="1" :max="1000" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="重量(kg)">
              <el-input-number v-model="form.weight" :min="0" :max="1000" :step="2.5" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="备注">
          <el-input v-model="form.note" type="textarea" :rows="2" maxlength="255" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/index'
import { WEEKDAYS, addDaysStr, dateToStr, formatDate, todayStr } from '@/utils/training'

const records = ref([])
const loading = ref(false)
const error = ref('')
const saving = ref(false)
const dialogVisible = ref(false)

const searchForm = reactive({
  startDate: dateToStr(new Date(new Date().getFullYear(), new Date().getMonth(), 1)),
  endDate: todayStr(),
})

const form = reactive({
  scheduleId: null,
  scheduleItemId: null,
  trainingDay: null,
  actionId: null,
  sets: 3,
  reps: 10,
  weight: 0,
  recordDate: todayStr(),
  note: '',
})

const schedules = ref([])
const actions = ref([])
const scheduleItems = ref([])
const selectedScheduleItemId = ref(null)

function recordActionName(row) {
  return row.actionNameSnapshot || row.actionName || `动作 #${row.actionId}`
}

async function loadRecords() {
  if (!searchForm.startDate || !searchForm.endDate) {
    ElMessage.warning('请选择开始日期和结束日期')
    return
  }
  if (searchForm.endDate < searchForm.startDate) {
    ElMessage.warning('结束日期不能早于开始日期')
    return
  }
  loading.value = true
  error.value = ''
  try {
    const res = await request.get('/record/range', {
      params: { startDate: searchForm.startDate, endDate: searchForm.endDate },
    })
    if (res.code === 200) {
      records.value = res.data || []
    } else {
      error.value = res.message || '训练记录加载失败'
    }
  } catch (e) {
    error.value = e.response?.data?.message || '训练记录加载失败'
  } finally {
    loading.value = false
  }
}

function setRange(days) {
  searchForm.startDate = addDaysStr(todayStr(), -(days - 1))
  searchForm.endDate = todayStr()
  loadRecords()
}

function setCurrentMonth() {
  const now = new Date()
  searchForm.startDate = dateToStr(new Date(now.getFullYear(), now.getMonth(), 1))
  searchForm.endDate = todayStr()
  loadRecords()
}

async function loadSchedules() {
  try {
    const res = await request.get('/training-schedules')
    if (res.code === 200) schedules.value = res.data || []
  } catch (e) {
    // 拦截器已提示
  }
}

async function loadActions() {
  try {
    const res = await request.get('/action/list')
    if (res.code === 200) actions.value = res.data || []
  } catch (e) {
    // 拦截器已提示
  }
}

function resetForm() {
  form.scheduleId = null
  form.scheduleItemId = null
  form.trainingDay = null
  form.actionId = null
  form.sets = 3
  form.reps = 10
  form.weight = 0
  form.recordDate = todayStr()
  form.note = ''
  scheduleItems.value = []
  selectedScheduleItemId.value = null
}

function openCreateDialog() {
  resetForm()
  dialogVisible.value = true
}

function onScheduleChange() {
  form.scheduleItemId = null
  form.trainingDay = null
  form.actionId = null
  scheduleItems.value = []
  selectedScheduleItemId.value = null
}

async function handleDayChange() {
  form.scheduleItemId = null
  selectedScheduleItemId.value = null
  if (!form.scheduleId || !form.trainingDay) {
    scheduleItems.value = []
    return
  }
  try {
    const res = await request.get(`/training-schedules/${form.scheduleId}/items-by-day`, {
      params: { trainingDay: form.trainingDay },
    })
    if (res.code === 200) scheduleItems.value = res.data || []
  } catch (e) {
    scheduleItems.value = []
  }
}

function applyScheduleItem(itemId) {
  const item = scheduleItems.value.find((it) => it.id === itemId)
  if (!item) return
  form.actionId = item.actionId
  form.scheduleItemId = item.id
  form.sets = item.plannedSets || 3
  form.reps = item.plannedReps || 10
  form.weight = Number(item.plannedWeight || 0)
}

function onActionChange() {
  if (!selectedScheduleItemId.value) return
  const item = scheduleItems.value.find((it) => it.id === selectedScheduleItemId.value)
  if (!item || item.actionId !== form.actionId) {
    selectedScheduleItemId.value = null
    form.scheduleItemId = null
  }
}

async function handleSubmit() {
  if (!form.actionId) {
    ElMessage.error('请选择训练动作')
    return
  }
  if (!form.recordDate) {
    ElMessage.error('请选择训练日期')
    return
  }
  saving.value = true
  try {
    const payload = {
      actionId: form.actionId,
      sets: form.sets,
      reps: form.reps,
      weight: form.weight,
      recordDate: form.recordDate,
      note: form.note || undefined,
      scheduleId: form.scheduleId || undefined,
      scheduleItemId: form.scheduleItemId || undefined,
    }
    const res = await request.post('/record/create', payload)
    if (res.code === 200) {
      ElMessage.success('记录已添加')
      dialogVisible.value = false
      await loadRecords()
    } else {
      ElMessage.error(res.message || '添加失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除「${recordActionName(row)}」在 ${formatDate(row.recordDate)} 的训练记录吗？`,
      '删除记录',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await request.delete(`/record/delete/${row.id}`)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      await loadRecords()
    } else {
      ElMessage.error(res.message || '删除失败')
    }
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(() => {
  loadRecords()
  loadSchedules()
  loadActions()
})
</script>

<style scoped>
.records-page {
  max-width: 1200px;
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
.search-card {
  margin-bottom: 16px;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.field-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-main);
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
.muted {
  color: var(--text-secondary);
  font-size: 12px;
}
.note-text {
  color: var(--text-secondary);
  font-size: 13px;
}
.mb-16 {
  margin-bottom: 16px;
}
</style>
