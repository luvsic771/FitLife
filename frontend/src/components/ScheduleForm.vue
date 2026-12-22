<template>
  <el-form ref="formRef" :model="form" :rules="rules" label-position="top" class="schedule-form">
    <el-row :gutter="20">
      <el-col :span="14">
        <el-form-item label="安排名称" prop="scheduleName">
          <el-input
            v-model="form.scheduleName"
            :disabled="disabled"
            maxlength="100"
            show-word-limit
            placeholder="例如：4 周增肌计划"
          />
        </el-form-item>
      </el-col>
      <el-col :span="10">
        <el-form-item label="训练目标">
          <el-select
            v-model="form.trainingGoal"
            :disabled="disabled"
            filterable
            allow-create
            default-first-option
            clearable
            placeholder="选择或输入训练目标"
            style="width: 100%"
          >
            <el-option v-for="goal in goalOptions" :key="goal" :label="goal" :value="goal" />
          </el-select>
        </el-form-item>
      </el-col>
    </el-row>

    <el-row :gutter="20">
      <el-col :span="8">
        <el-form-item label="训练日期（具体日期）" prop="startDate">
          <el-date-picker
            v-model="form.startDate"
            type="date"
            value-format="YYYY-MM-DD"
            :disabled="disabled"
            style="width: 100%"
            @change="syncEndDate"
          />
        </el-form-item>
      </el-col>
      <el-col :span="8" v-if="false">
        <el-form-item label="结束日期" prop="endDate">
          <el-date-picker
            v-model="form.endDate"
            type="date"
            value-format="YYYY-MM-DD"
            :disabled="disabled"
            style="width: 100%"
            @change="endDateManuallyChanged"
          />
        </el-form-item>
      </el-col>
      <el-col :span="4" v-if="false">
        <el-form-item label="周期(周)" prop="periodWeeks">
          <el-select v-model="form.periodWeeks" :disabled="disabled" style="width: 100%" @change="syncEndDate">
            <el-option v-for="week in [1, 2, 3, 4]" :key="week" :label="`${week} 周`" :value="week" />
          </el-select>
        </el-form-item>
      </el-col>
      <el-col :span="4" v-if="false">
        <el-form-item label="每周频率(天)" prop="weeklyFrequency">
          <el-input-number
            v-model="form.weeklyFrequency"
            :min="1"
            :max="7"
            :disabled="disabled"
            style="width: 100%"
          />
        </el-form-item>
      </el-col>
    </el-row>

    <el-row :gutter="20">
      <el-col :span="8">
        <el-form-item label="主安排">
          <div class="switch-row">
            <el-switch
              v-model="form.isPrimary"
              :active-value="1"
              :inactive-value="0"
              :disabled="disabled"
            />
            <span class="switch-hint">设为当前主训练安排（会取消其他主安排）</span>
          </div>
        </el-form-item>
      </el-col>
      <el-col v-if="showStatus" :span="16">
        <el-form-item label="初始状态">
          <el-radio-group v-model="form.status" :disabled="disabled">
            <el-radio :value="1">进行中</el-radio>
            <el-radio :value="0">草稿</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-col>
    </el-row>

    <el-form-item label="安排描述" prop="description">
      <el-input
        v-model="form.description"
        type="textarea"
        :rows="3"
        :disabled="disabled"
        maxlength="500"
        show-word-limit
        placeholder="训练重点、注意事项等（可选）"
      />
    </el-form-item>

    <el-form-item label="备注">
      <el-input v-model="form.remark" :disabled="disabled" maxlength="255" placeholder="可选" />
    </el-form-item>

    <el-divider content-position="left">动作明细（可选）</el-divider>

    <div class="items-toolbar">
      <span class="items-hint">
        已添加 {{ form.items.length }} 个动作
        <span v-if="form.items.length === 0">，也可先保存安排，稍后在详情页添加</span>
      </span>
      <el-button size="small" type="primary" plain :disabled="disabled" @click="openAddItem">添加动作</el-button>
    </div>

    <el-table v-if="form.items.length" :data="form.items" size="small" class="items-table" row-key="localKey">
      <el-table-column label="训练日" width="90">
        <template #default="{ row }">{{ weekdayLabel(row.trainingDay) }}</template>
      </el-table-column>
      <el-table-column label="动作" min-width="150">
        <template #default="{ row }">{{ itemActionName(row) }}</template>
      </el-table-column>
      <el-table-column label="组数" width="70" prop="plannedSets" />
      <el-table-column label="次数" width="70" prop="plannedReps" />
      <el-table-column label="重量(kg)" width="90">
        <template #default="{ row }">{{ Number(row.plannedWeight || 0) }}</template>
      </el-table-column>
      <el-table-column label="休息(秒)" width="90" prop="restSeconds" />
      <el-table-column label="排序" width="70" prop="sortOrder" />
      <el-table-column label="操作" width="130">
        <template #default="{ $index }">
          <el-button size="small" text type="primary" :disabled="disabled" @click="openEditItem($index)">编辑</el-button>
          <el-button size="small" text type="danger" :disabled="disabled" @click="removeItem($index)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-empty v-else :image-size="56" description="尚未添加动作，保存后可继续配置" />

    <div class="form-footer">
      <el-button :disabled="submitting" @click="emit('cancel')">取消</el-button>
      <el-button type="primary" :loading="submitting" :disabled="disabled || submitting" @click="handleSubmit">
        {{ submitText }}
      </el-button>
    </div>

    <ScheduleItemDialog
      v-model="itemDialogVisible"
      :item="editingItem"
      :actions="actions"
      :default-day="defaultDay"
      :saving="false"
      @confirm="handleItemConfirm"
    />
  </el-form>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import ScheduleItemDialog from '@/components/ScheduleItemDialog.vue'
import { WEEKDAYS, weekdayLabel } from '@/utils/training'

const props = defineProps({
  form: { type: Object, required: true },
  actions: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  submitText: { type: String, default: '保存' },
  disabled: { type: Boolean, default: false },
  showStatus: { type: Boolean, default: false },
})

const emit = defineEmits(['submit', 'cancel'])

const goalOptions = ['增肌', '减脂', '塑形', '力量提升', '耐力提升', '体态改善', '康复训练']

const formRef = ref(null)
const itemDialogVisible = ref(false)
const editingIndex = ref(-1)
const editingItem = ref(null)
const defaultDay = ref(1)

const rules = {
  scheduleName: [
    { required: true, message: '请输入安排名称', trigger: 'blur' },
    { min: 1, max: 100, message: '名称长度需在 1-100 个字符之间', trigger: 'blur' },
  ],
  startDate: [{ required: true, message: '请选择开始日期', trigger: 'change' }],
  endDate: [
    { required: true, message: '请选择结束日期', trigger: 'change' },
    {
      validator: (rule, value, callback) => {
        if (value && props.form.startDate && value < props.form.startDate) {
          callback(new Error('结束日期不能早于开始日期'))
        } else {
          callback()
        }
      },
      trigger: 'change',
    },
  ],
  periodWeeks: [{ required: true, message: '请选择训练周期', trigger: 'change' }],
  weeklyFrequency: [{ required: true, message: '请输入每周训练频率', trigger: 'blur' }],
}

const sortedItems = computed(() =>
  [...props.form.items].sort((a, b) => Number(a.sortOrder || 0) - Number(b.sortOrder || 0))
)

function nextSortOrder() {
  return props.form.items.reduce((max, item) => Math.max(max, Number(item.sortOrder || 0)), 0) + 1
}

function itemActionName(item) {
  if (item.actionName) return item.actionName
  const action = props.actions.find((a) => a.id === item.actionId)
  return action ? action.name : `动作 #${item.actionId}`
}

function syncEndDate() {
  if (!props.form.startDate || !props.form.periodWeeks || props.disabled) return
  const start = new Date(`${props.form.startDate}T00:00:00`)
  if (Number.isNaN(start.getTime())) return
  const end = new Date(start.getFullYear(), start.getMonth(), start.getDate() + props.form.periodWeeks * 7 - 1)
  props.form.endDate = `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, '0')}-${String(
    end.getDate()
  ).padStart(2, '0')}`
}

function endDateManuallyChanged() {
  if (formRef.value) formRef.value.validateField('endDate').catch(() => {})
}

function openAddItem() {
  editingIndex.value = -1
  editingItem.value = null
  defaultDay.value = WEEKDAYS[0].value
  itemDialogVisible.value = true
}

function openEditItem(index) {
  editingIndex.value = index
  editingItem.value = { ...props.form.items[index] }
  defaultDay.value = props.form.items[index].trainingDay || 1
  itemDialogVisible.value = true
}

function createLocalKey() {
  return `item-${Date.now()}-${Math.floor(Math.random() * 10000)}`
}

function handleItemConfirm(payload) {
  if (editingIndex.value >= 0) {
    const original = props.form.items[editingIndex.value]
    props.form.items.splice(editingIndex.value, 1, {
      ...original,
      ...payload,
      actionName: itemActionName(payload),
      localKey: original.localKey || createLocalKey(),
    })
  } else {
    props.form.items.push({
      ...payload,
      actionName: itemActionName(payload),
      sortOrder: payload.sortOrder || nextSortOrder(),
      localKey: createLocalKey(),
    })
  }
  itemDialogVisible.value = false
  if (formRef.value) formRef.value.clearValidate('items')
}

async function removeItem(index) {
  try {
    await ElMessageBox.confirm('确定移除该训练动作吗？保存后才会同步到服务器。', '提示', {
      type: 'warning',
      confirmButtonText: '移除',
      cancelButtonText: '取消',
    })
    props.form.items.splice(index, 1)
  } catch (e) {
    // 取消
  }
}

async function handleSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  for (let i = 0; i < props.form.items.length; i += 1) {
    if (!props.form.items[i].actionId) {
      ElMessage.error(`第 ${i + 1} 个动作未选择，请先编辑`)
      return
    }
  }
  const items = sortedItems.value.map((item, index) => ({
    actionId: item.actionId,
    trainingDay: item.trainingDay,
    plannedSets: item.plannedSets,
    plannedReps: item.plannedReps,
    plannedWeight: item.plannedWeight ?? 0,
    sortOrder: item.sortOrder ?? index + 1,
    restSeconds: item.restSeconds ?? 0,
  }))
  emit('submit', {
    scheduleName: props.form.scheduleName.trim(),
    description: props.form.description || '',
    trainingGoal: props.form.trainingGoal || '',
    scheduleDate: props.form.startDate,
    startDate: props.form.startDate,
    endDate: props.form.startDate,
    periodWeeks: props.form.periodWeeks,
    weeklyFrequency: props.form.weeklyFrequency,
    status: props.form.status,
    isPrimary: props.form.isPrimary,
    remark: props.form.remark || '',
    items,
  })
}
</script>

<style scoped>
.schedule-form {
  max-width: 100%;
}
.switch-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.switch-hint {
  font-size: 12px;
  color: var(--text-secondary);
}
.items-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}
.items-hint {
  font-size: 13px;
  color: var(--text-secondary);
}
.items-table {
  margin-bottom: 12px;
}
.form-footer {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 22px;
}
</style>
