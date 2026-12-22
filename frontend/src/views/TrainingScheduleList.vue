<template>
  <div class="schedule-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><Calendar /></el-icon>
          <span>训练安排</span>
        </div>
        <div class="page-subtitle">管理你的训练计划，进入详情可查看周计划并开始训练</div>
      </div>
      <div class="header-actions">
        <el-button @click="router.push('/templates')">
          <el-icon><Collection /></el-icon>
          <span>从模板创建</span>
        </el-button>
        <el-button type="primary" @click="router.push('/training-schedule/create')">
          <el-icon><Plus /></el-icon>
          <span>新建安排</span>
        </el-button>
      </div>
    </div>

    <el-card class="filter-card" shadow="never">
      <el-row :gutter="16" align="middle">
        <el-col :xs="24" :sm="8" :md="6">
          <el-select v-model="filters.status" placeholder="全部状态" clearable style="width: 100%">
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="10" :md="8">
          <el-input
            v-model="filters.keyword"
            placeholder="搜索安排名称"
            clearable
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          />
        </el-col>
        <el-col :xs="24" :sm="6" :md="6">
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-col>
      </el-row>
    </el-card>

    <el-alert
      v-if="error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
      class="mb-16"
    >
      <template #default>
        <el-button size="small" @click="loadSchedules">重新加载</el-button>
      </template>
    </el-alert>

    <el-card v-loading="loading" shadow="never" class="list-card">
      <template #header>
        <div class="card-header">
          <span>我的训练安排</span>
          <span class="count-text">共 {{ schedules.length }} 个</span>
        </div>
      </template>

      <el-empty
        v-if="!loading && schedules.length === 0"
        :description="hasFilters ? '没有符合条件的训练安排' : '还没有训练安排，创建第一个计划吧'"
      >
        <template #image>
          <el-icon :size="60" color="#FF8A00"><Calendar /></el-icon>
        </template>
        <div class="empty-actions">
          <el-button v-if="hasFilters" @click="handleReset">清空筛选</el-button>
          <el-button type="primary" @click="router.push('/training-schedule/create')">新建安排</el-button>
          <el-button @click="router.push('/templates')">从模板创建</el-button>
        </div>
      </el-empty>

      <el-table v-else v-loading="loading" :data="schedules" style="width: 100%">
        <el-table-column label="安排名称" min-width="200">
          <template #default="{ row }">
            <div class="name-cell">
              <span class="name-line">
                <el-icon v-if="row.isPrimary === 1" class="primary-icon" title="主安排"><StarFilled /></el-icon>
                <span class="name-text">{{ row.scheduleName }}</span>
                <el-tag v-if="row.isPrimary === 1" size="small" type="warning" effect="plain">主安排</el-tag>
              </span>
              <span class="name-desc">{{ row.trainingGoal || row.description || '未设置目标' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="周期" min-width="160">
          <template #default="{ row }">
            <div class="period-cell">
              <span>{{ formatDate(row.startDate) }} ~ {{ formatDate(row.endDate) }}</span>
              <span class="sub-text">{{ row.periodWeeks || '-' }} 周 · 每周 {{ row.weeklyFrequency || '-' }} 天</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="动作" width="90">
          <template #default="{ row }">
            <span>{{ row.itemCount || 0 }} 个</span>
            <span v-if="row.trainingDays && row.trainingDays.length" class="sub-text">
              {{ row.trainingDays.map(weekdayLabel).join('、') }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="scheduleStatusMeta(row.status).type" :effect="scheduleStatusMeta(row.status).effect" size="small">
              {{ row.isArchived === 1 ? '已归档' : (row.displayStatus || row.statusLabel || scheduleStatusMeta(row.status).label) }}
            </el-tag>
            <el-tag v-if="row.earlyEnd === 1" type="warning" effect="plain" size="small" class="extra-tag">提前结束</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="330" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="goDetail(row)">详情</el-button>
            <el-button
              v-if="row.status !== 4"
              size="small"
              :disabled="row.status === 4"
              @click="goEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="canStart(row)"
              size="small"
              type="primary"
              plain
              @click="router.push(`/training-schedule/${row.id}?start=1`)"
            >
              开始训练
            </el-button>
            <el-dropdown trigger="click" class="more-dropdown" @command="(cmd) => handleCommand(cmd, row)">
              <el-button size="small">
                更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="copy">复制安排</el-dropdown-item>
                  <el-dropdown-item v-if="row.isArchived !== 1 && row.status !== 2 && row.status !== 4" command="skip">标记跳过</el-dropdown-item>
                  <el-dropdown-item v-if="row.isArchived !== 1" command="archive">归档</el-dropdown-item>
                  <el-dropdown-item v-else command="unarchive">取消归档</el-dropdown-item>
                  <el-dropdown-item divided command="delete">删除</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/index'
import { formatDate, scheduleStatusMeta, weekdayLabel } from '@/utils/training'

const router = useRouter()

const schedules = ref([])
const loading = ref(false)
const error = ref('')
const filters = reactive({ status: '', keyword: '' })

const statusOptions = [
  { label: '未开始', value: 0 },
  { label: '进行中', value: 1 },
  { label: '已完成', value: 2 },
  { label: '部分完成', value: 3 },
  { label: '已跳过', value: 4 },
]

const hasFilters = computed(() => filters.status !== '' || !!filters.keyword.trim())

const statusActionText = {
  skip: '跳过',
  archive: '归档',
  unarchive: '取消归档',
}

function goDetail(row) {
  router.push(`/training-schedule/${row.id}`)
}

function goEdit(row) {
  if (row.status === 4) {
    ElMessage.warning('已归档安排不可编辑')
    return
  }
  router.push(`/training-schedule/${row.id}/edit`)
}

function canStart(row) {
  return row.status !== 3 && row.status !== 4 && (row.itemCount || 0) > 0
}

async function loadSchedules() {
  loading.value = true
  error.value = ''
  try {
    const params = {}
    if (filters.status !== '' && filters.status !== null) params.status = filters.status
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    const res = await request.get('/training-schedules', { params })
    if (res.code === 200) {
      schedules.value = res.data || []
    } else {
      error.value = res.message || '训练安排加载失败'
    }
  } catch (e) {
    error.value = e.response?.data?.message || e.message || '训练安排加载失败'
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  loadSchedules()
}

function handleReset() {
  filters.status = ''
  filters.keyword = ''
  loadSchedules()
}

async function copySchedule(row) {
  try {
    const { value } = await ElMessageBox.prompt('请输入副本名称', '复制训练安排', {
      inputValue: `${row.scheduleName}（副本）`,
      inputValidator: (val) => (val && val.trim() ? true : '名称不能为空'),
      confirmButtonText: '复制',
      cancelButtonText: '取消',
    })
    const res = await request.post(`/training-schedules/${row.id}/copy`, { name: value.trim() })
    if (res.code === 200 && res.data?.id) {
      ElMessage.success('复制成功')
      router.push(`/training-schedule/${res.data.id}`)
    } else {
      ElMessage.error(res.message || '复制失败')
    }
  } catch (e) {
    // 取消
  }
}

async function changeStatus(row, action) {
  const label = statusActionText[action] || action
  if (['archive', 'unarchive'].includes(action)) {
    try {
      await ElMessageBox.confirm(`确定要${label}「${row.scheduleName}」吗？`, '提示', {
        type: 'warning',
        confirmButtonText: label,
        cancelButtonText: '取消',
      })
    } catch (e) {
      return
    }
  }
  try {
    const res = await request.post(`/training-schedules/${row.id}/${action}`)
    if (res.code === 200) {
      ElMessage.success(`${label}成功`)
      loadSchedules()
    } else {
      ElMessage.error(res.message || `${label}失败`)
    }
  } catch (e) {
    // 拦截器已提示
  }
}

async function deleteSchedule(row) {
  try {
    await ElMessageBox.confirm(
      `删除后「${row.scheduleName}」及其动作明细将不可见，已产生的训练记录会保留。确定删除吗？`,
      '删除训练安排',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await request.delete(`/training-schedules/${row.id}`)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      loadSchedules()
    } else {
      ElMessage.error(res.message || '删除失败')
    }
  } catch (e) {
    // 拦截器已提示
  }
}

function handleCommand(command, row) {
  if (['skip', 'archive', 'unarchive'].includes(command)) {
    changeStatus(row, command)
  } else if (command === 'copy') {
    copySchedule(row)
  } else if (command === 'delete') {
    deleteSchedule(row)
  }
}

onMounted(loadSchedules)
</script>

<style scoped>
.schedule-page {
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
.list-card {
  min-height: 240px;
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.count-text {
  font-size: 13px;
  color: var(--text-secondary);
}
.name-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.name-line {
  display: flex;
  align-items: center;
  gap: 6px;
}
.primary-icon {
  color: var(--primary);
}
.name-text {
  font-weight: 600;
  color: var(--text-main);
}
.name-desc {
  font-size: 12px;
  color: var(--text-secondary);
}
.period-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.sub-text {
  display: block;
  font-size: 12px;
  color: var(--text-secondary);
}
.extra-tag {
  margin-top: 4px;
}
.more-dropdown {
  margin-left: 10px;
  vertical-align: middle;
}
.mb-16 {
  margin-bottom: 16px;
}
.empty-actions {
  display: flex;
  gap: 10px;
  justify-content: center;
}
:deep(.el-table__cell) {
  vertical-align: middle;
}
</style>
