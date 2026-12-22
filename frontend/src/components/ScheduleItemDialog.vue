<template>
  <el-dialog
    :model-value="modelValue"
    :title="isEdit ? '编辑训练动作' : '添加训练动作'"
    width="640px"
    destroy-on-close
    @update:model-value="(val) => emit('update:modelValue', val)"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item label="训练日" prop="trainingDay">
        <el-select v-model="form.trainingDay" style="width: 100%">
          <el-option v-for="day in WEEKDAYS" :key="day.value" :label="day.label" :value="day.value" />
        </el-select>
      </el-form-item>

      <el-form-item label="训练动作" prop="actionId">
        <el-select v-model="form.actionId" filterable placeholder="从动作库中选择" style="width: 100%">
          <el-option
            v-for="action in actions"
            :key="action.id"
            :label="actionOptionLabel(action)"
            :value="action.id"
          />
        </el-select>
        <div v-if="selectedAction" class="action-meta">
          {{ selectedAction.muscleGroup || '未标注部位' }}
          <span v-if="selectedAction.equipment">· {{ selectedAction.equipment }}</span>
          <span v-if="selectedAction.weightType === 1">· 自重</span>
        </div>
      </el-form-item>

      <el-row :gutter="14">
        <el-col :span="8">
          <el-form-item label="计划组数" prop="plannedSets">
            <el-input-number v-model="form.plannedSets" :min="1" :max="20" style="width: 100%" />
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="每组次数" prop="plannedReps">
            <el-input-number v-model="form.plannedReps" :min="1" :max="200" style="width: 100%" />
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="计划重量(kg)" prop="plannedWeight">
            <el-input-number
              v-model="form.plannedWeight"
              :min="0"
              :max="1000"
              :precision="2"
              :step="2.5"
              style="width: 100%"
            />
          </el-form-item>
        </el-col>
      </el-row>

      <el-row :gutter="14">
        <el-col :span="8">
          <el-form-item label="组间休息(秒)">
            <el-input-number v-model="form.restSeconds" :min="0" :max="600" :step="15" style="width: 100%" />
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="排序">
            <el-input-number v-model="form.sortOrder" :min="0" :max="999" style="width: 100%" />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="saving" @click="handleConfirm">
        {{ isEdit ? '保存修改' : '添加动作' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { WEEKDAYS } from '@/utils/training'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  item: { type: Object, default: null },
  actions: { type: Array, default: () => [] },
  defaultDay: { type: Number, default: 1 },
  saving: { type: Boolean, default: false },
})

const emit = defineEmits(['update:modelValue', 'confirm'])

const formRef = ref(null)
const form = reactive({
  actionId: null,
  trainingDay: 1,
  plannedSets: 3,
  plannedReps: 10,
  plannedWeight: 0,
  sortOrder: 0,
  restSeconds: 60,
})

const isEdit = computed(() => !!props.item)

const rules = {
  actionId: [{ required: true, message: '请选择训练动作', trigger: 'change' }],
  trainingDay: [{ required: true, message: '请选择训练日', trigger: 'change' }],
  plannedSets: [{ required: true, message: '请输入计划组数', trigger: 'blur' }],
  plannedReps: [{ required: true, message: '请输入每组次数', trigger: 'blur' }],
}

const selectedAction = computed(() => props.actions.find((action) => action.id === form.actionId) || null)

function actionOptionLabel(action) {
  const group = action.muscleGroup ? ` · ${action.muscleGroup}` : ''
  return `${action.name}${group}`
}

function resetForm() {
  const source = props.item || {}
  form.actionId = source.actionId ?? null
  form.trainingDay = source.trainingDay ?? props.defaultDay ?? 1
  form.plannedSets = source.plannedSets ?? 3
  form.plannedReps = source.plannedReps ?? 10
  form.plannedWeight = Number(source.plannedWeight ?? 0)
  form.sortOrder = source.sortOrder ?? 0
  form.restSeconds = source.restSeconds ?? 60
  if (formRef.value) formRef.value.clearValidate()
}

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) resetForm()
  }
)

async function handleConfirm() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  if (form.plannedSets < 1 || form.plannedReps < 1) {
    ElMessage.error('组数与次数必须大于 0')
    return
  }
  emit('confirm', {
    actionId: form.actionId,
    trainingDay: form.trainingDay,
    plannedSets: form.plannedSets,
    plannedReps: form.plannedReps,
    plannedWeight: form.plannedWeight ?? 0,
    sortOrder: form.sortOrder ?? 0,
    restSeconds: form.restSeconds ?? 0,
  })
}
</script>

<style scoped>
.action-meta {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
}
</style>
