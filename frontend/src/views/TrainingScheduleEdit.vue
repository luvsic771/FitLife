<template>
  <div class="schedule-edit-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><EditPen /></el-icon>
          <span>编辑训练安排</span>
        </div>
        <div class="page-subtitle">
          {{ form.scheduleName ? `正在编辑「${form.scheduleName}」` : '加载中…' }}
        </div>
      </div>
      <div class="header-actions">
        <el-button @click="goDetail">返回详情</el-button>
        <el-button @click="router.push('/training-schedule')">返回列表</el-button>
      </div>
    </div>

    <el-alert
      v-if="error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
      class="mb-16"
    >
      <template #default>
        <el-button size="small" @click="loadDetail">重新加载</el-button>
      </template>
    </el-alert>

    <el-alert
      v-if="archived"
      title="该训练安排已归档，无法继续编辑"
      type="warning"
      show-icon
      :closable="false"
      class="mb-16"
    />

    <el-card v-loading="loading" shadow="never">
      <ScheduleForm
        v-if="!loading && !error"
        :form="form"
        :actions="actions"
        :submitting="submitting"
        :disabled="archived"
        submit-text="保存修改"
        @submit="handleSubmit"
        @cancel="goDetail"
      />
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/api/index'
import ScheduleForm from '@/components/ScheduleForm.vue'
import { createEmptyScheduleForm } from '@/utils/training'

const route = useRoute()
const router = useRouter()

const form = reactive(createEmptyScheduleForm())
const actions = ref([])
const loading = ref(true)
const submitting = ref(false)
const error = ref('')
const archived = ref(false)

const scheduleId = computed(() => route.params.id)

function goDetail() {
  if (scheduleId.value) router.push(`/training-schedule/${scheduleId.value}`)
  else router.push('/training-schedule')
}

async function loadActions() {
  try {
    const res = await request.get('/action/list')
    if (res.code === 200) actions.value = res.data || []
  } catch (e) {
    // 拦截器已提示
  }
}

async function loadDetail() {
  loading.value = true
  error.value = ''
  try {
    const res = await request.get(`/training-schedules/${scheduleId.value}`)
    if (res.code !== 200 || !res.data?.schedule) {
      error.value = res.message || '训练安排加载失败'
      return
    }
    const schedule = res.data.schedule
    Object.assign(form, {
      scheduleName: schedule.scheduleName || '',
      description: schedule.description || '',
      trainingGoal: schedule.trainingGoal || '',
      startDate: schedule.startDate ? String(schedule.startDate).slice(0, 10) : '',
      endDate: schedule.endDate ? String(schedule.endDate).slice(0, 10) : '',
      periodWeeks: schedule.periodWeeks || 1,
      weeklyFrequency: schedule.weeklyFrequency || 1,
      status: schedule.status ?? 1,
      isPrimary: schedule.isPrimary ?? 0,
      remark: schedule.remark || '',
      items: (res.data.items || []).map((item, index) => ({
        id: item.id,
        actionId: item.actionId,
        actionName: item.actionName || item.actionNameSnapshot,
        trainingDay: item.trainingDay || 1,
        plannedSets: item.plannedSets || 3,
        plannedReps: item.plannedReps || 10,
        plannedWeight: Number(item.plannedWeight || 0),
        sortOrder: item.sortOrder ?? index + 1,
        restSeconds: item.restSeconds ?? 0,
        localKey: `saved-${item.id || index}`,
      })),
    })
    archived.value = schedule.status === 4
  } catch (e) {
    error.value = e.response?.data?.message || '训练安排加载失败'
  } finally {
    loading.value = false
  }
}

async function handleSubmit(payload) {
  if (submitting.value) return
  if (archived.value) {
    ElMessage.warning('已归档安排不可编辑')
    return
  }
  submitting.value = true
  try {
    const res = await request.put(`/training-schedules/${scheduleId.value}`, payload)
    if (res.code === 200) {
      ElMessage.success('训练安排已保存')
      router.push(`/training-schedule/${scheduleId.value}`)
    } else {
      ElMessage.error(res.message || '保存失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadActions(), loadDetail()])
})
</script>

<style scoped>
.schedule-edit-page {
  max-width: 1080px;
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
.mb-16 {
  margin-bottom: 16px;
}
</style>
