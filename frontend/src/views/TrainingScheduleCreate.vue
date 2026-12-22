<template>
  <div class="schedule-create-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><DocumentAdd /></el-icon>
          <span>{{ fromTemplateId ? '从模板创建训练安排' : '新建训练安排' }}</span>
        </div>
        <div class="page-subtitle">
          填写基础信息并可选添加动作明细；创建成功后将进入安排详情。
        </div>
      </div>
      <el-button @click="goBack">返回</el-button>
    </div>

    <el-alert
      v-if="templateError"
      :title="templateError"
      type="warning"
      show-icon
      :closable="false"
      class="mb-16"
    >
      <template #default>
        <span>模板信息加载失败，你仍可手动填写安排信息。</span>
      </template>
    </el-alert>

    <el-card v-loading="loading" shadow="never">
      <ScheduleForm
        :form="form"
        :actions="actions"
        :submitting="submitting"
        :show-status="true"
        :disabled="loading"
        submit-text="创建安排"
        @submit="handleSubmit"
        @cancel="goBack"
      />
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/api/index'
import ScheduleForm from '@/components/ScheduleForm.vue'
import { createEmptyScheduleForm } from '@/utils/training'

const route = useRoute()
const router = useRouter()

const form = reactive(createEmptyScheduleForm())
const actions = ref([])
const loading = ref(false)
const submitting = ref(false)
const templateError = ref('')
const fromTemplateId = ref(route.query.template || '')

function goBack() {
  router.push('/training-schedule')
}

async function loadActions() {
  try {
    const res = await request.get('/action/list')
    if (res.code === 200) actions.value = res.data || []
  } catch (e) {
    // 请求拦截器已提示
  }
}

async function loadTemplate(templateId) {
  loading.value = true
  templateError.value = ''
  try {
    const res = await request.get(`/training-templates/${templateId}`)
    if (res.code === 200 && res.data && res.data.template) {
      const template = res.data.template
      form.scheduleName = template.name || ''
      form.description = template.description || ''
      form.trainingGoal = template.trainingGoal || ''
      form.weeklyFrequency = template.weeklyFrequency || form.weeklyFrequency
      form.periodWeeks = 4
      if (template.periodWeeks) form.periodWeeks = Math.min(4, Math.max(1, template.periodWeeks))
      const items = res.data.items || []
      form.items = items.map((item, index) => ({
        actionId: item.actionId,
        actionName: item.actionName || item.actionNameSnapshot,
        trainingDay: item.trainingDay || 1,
        plannedSets: item.plannedSets || 3,
        plannedReps: item.plannedReps || 10,
        plannedWeight: Number(item.plannedWeight || 0),
        sortOrder: item.sortOrder || index + 1,
        restSeconds: item.restSeconds ?? 60,
        localKey: `tpl-${item.id || index}`,
      }))
    } else {
      templateError.value = res.message || '模板不存在或无权访问'
    }
  } catch (e) {
    templateError.value = e.response?.data?.message || '模板信息加载失败'
  } finally {
    loading.value = false
  }
}

async function handleSubmit(payload) {
  if (submitting.value) return
  submitting.value = true
  try {
    const res = await request.post('/training-schedules', payload)
    if (res.code === 200 && res.data?.id) {
      ElMessage.success('训练安排创建成功')
      router.push(`/training-schedule/${res.data.id}`)
    } else {
      ElMessage.error(res.message || '创建失败')
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await loadActions()
  if (fromTemplateId.value) {
    await loadTemplate(fromTemplateId.value)
  }
})
</script>

<style scoped>
.schedule-create-page {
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
.mb-16 {
  margin-bottom: 16px;
}
</style>
