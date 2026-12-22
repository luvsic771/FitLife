<template>
  <div class="schedule-detail-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><Calendar /></el-icon>
          <span>训练安排详情</span>
        </div>
        <div class="page-subtitle">查看周计划、调整动作并开始一次训练</div>
      </div>
      <div class="header-actions">
        <el-button @click="router.push('/training-schedule')">返回列表</el-button>
        <el-button v-if="canStart" type="primary" :loading="starting" @click="openStartDialog">
          开始训练
        </el-button>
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
      v-if="activeSession"
      type="warning"
      show-icon
      :closable="false"
      class="mb-16"
    >
      <template #title>
        检测到进行中的训练会话（{{ formatDate(activeSession.session.sessionDate) }}）
        <el-button link type="primary" @click="continueActiveSession">继续训练</el-button>
      </template>
    </el-alert>

    <div v-loading="loading">
      <template v-if="schedule">
        <!-- 基本信息 -->
        <el-card class="summary-card" shadow="never">
          <template #header>
            <div class="card-header">
              <div class="title-line">
                <span class="schedule-name">{{ schedule.scheduleName }}</span>
                <el-tag v-if="schedule.isPrimary === 1" type="warning" effect="plain" size="small">
                  <el-icon><StarFilled /></el-icon> 主安排
                </el-tag>
                <el-tag :type="statusMeta.type" :effect="statusMeta.effect" size="small">{{ statusMeta.label }}</el-tag>
                <el-tag v-if="schedule.earlyEnd === 1" type="warning" effect="plain" size="small">提前结束</el-tag>
              </div>
              <div class="header-ops">
                <el-button v-if="canStart" size="small" type="primary" @click="openStartDialog">开始训练</el-button>
                <el-button v-if="schedule.status !== 4" size="small" @click="goEdit">编辑</el-button>
                <el-button size="small" @click="copySchedule">复制</el-button>
                <el-dropdown trigger="click" @command="handleCommand">
                  <el-button size="small">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item v-if="schedule.status === 1" command="pause">暂停安排</el-dropdown-item>
                      <el-dropdown-item v-if="schedule.status === 2" command="resume">恢复安排</el-dropdown-item>
                      <el-dropdown-item v-if="schedule.status === 1 || schedule.status === 2" command="complete">
                        标记完成
                      </el-dropdown-item>
                      <el-dropdown-item v-if="schedule.status === 1 || schedule.status === 2" command="early-end">
                        提前结束
                      </el-dropdown-item>
                      <el-dropdown-item
                        v-if="schedule.status === 1 || schedule.status === 2 || schedule.status === 3"
                        command="archive"
                      >
                        归档
                      </el-dropdown-item>
                      <el-dropdown-item divided command="delete">删除安排</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </div>
          </template>

          <p class="description">{{ schedule.description || '暂无安排描述' }}</p>
          <el-descriptions :column="3" border size="small">
            <el-descriptions-item label="训练目标">{{ schedule.trainingGoal || '-' }}</el-descriptions-item>
            <el-descriptions-item label="周期">
              {{ formatDate(schedule.startDate) }} ~ {{ formatDate(schedule.endDate) }}
            </el-descriptions-item>
            <el-descriptions-item label="训练周期">{{ schedule.periodWeeks || '-' }} 周</el-descriptions-item>
            <el-descriptions-item label="每周频率">{{ schedule.weeklyFrequency || '-' }} 天</el-descriptions-item>
            <el-descriptions-item label="动作数量">{{ schedule.itemCount || 0 }} 个</el-descriptions-item>
            <el-descriptions-item label="训练日">
              {{ (schedule.trainingDays || []).map(weekdayLabel).join('、') || '-' }}
            </el-descriptions-item>
          </el-descriptions>
        </el-card>

        <!-- 周计划 -->
        <el-card class="week-card" shadow="never">
          <template #header>
            <div class="card-header">
              <span>每周训练计划</span>
              <el-button v-if="!isArchived" size="small" type="primary" plain @click="openAddItem(1)">添加动作</el-button>
            </div>
          </template>
          <el-alert
            v-if="isArchived"
            title="该安排已归档，仅可查看，不能继续编辑动作"
            type="info"
            show-icon
            :closable="false"
            class="mb-16"
          />
          <div class="week-grid">
            <div
              v-for="day in weeklyPlan"
              :key="day.day"
              class="day-column"
              :class="{ today: day.day === todayWeekday, active: day.items.length > 0 }"
            >
              <div class="day-head">
                <span class="day-name">{{ day.label }}</span>
                <span class="day-date">{{ dayDateMap[day.day] || '' }}</span>
              </div>
              <div class="day-body">
                <div
                  v-for="item in day.items"
                  :key="item.id"
                  class="day-item"
                  @click="openEditItem(item)"
                >
                  <div class="item-name">{{ item.actionName || item.actionNameSnapshot }}</div>
                  <div class="item-meta">
                    {{ item.plannedSets }}组 × {{ item.plannedReps }}次
                    <span v-if="Number(item.plannedWeight) > 0"> · {{ Number(item.plannedWeight) }}kg</span>
                  </div>
                </div>
                <div v-if="day.items.length === 0" class="rest-day">休息日</div>
              </div>
              <el-button v-if="!isArchived" text size="small" class="add-day-btn" @click="openAddItem(day.day)">
                + 添加动作
              </el-button>
            </div>
          </div>
        </el-card>

        <!-- 动作明细 -->
        <el-card class="items-card" shadow="never">
          <template #header>
            <div class="card-header">
              <span>动作明细</span>
              <div v-if="!isArchived">
                <el-button size="small" @click="openQuickEdit">快速编辑参数</el-button>
                <el-button size="small" type="primary" plain @click="openAddItem(1)">添加动作</el-button>
              </div>
            </div>
          </template>
          <el-empty v-if="items.length === 0" :image-size="60" description="尚未添加动作，点击“添加动作”开始配置" />
          <el-table v-else :data="items" size="small" row-key="id">
            <el-table-column label="训练日" width="85">
              <template #default="{ row }">{{ weekdayLabel(row.trainingDay) }}</template>
            </el-table-column>
            <el-table-column label="动作" min-width="150">
              <template #default="{ row }">
                <span>{{ row.actionName || row.actionNameSnapshot }}</span>
                <el-tag v-if="row.missing" type="danger" size="small" effect="plain" class="ml-6">动作已删除</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="部位" width="90">
              <template #default="{ row }">{{ row.muscleGroup || '-' }}</template>
            </el-table-column>
            <el-table-column label="组数" width="70" prop="plannedSets" />
            <el-table-column label="次数" width="70" prop="plannedReps" />
            <el-table-column label="计划重量" width="95">
              <template #default="{ row }">{{ Number(row.plannedWeight || 0) }} kg</template>
            </el-table-column>
            <el-table-column label="组间休息" width="90">
              <template #default="{ row }">{{ row.restSeconds || 0 }} 秒</template>
            </el-table-column>
            <el-table-column label="排序" width="65" prop="sortOrder" />
            <el-table-column v-if="!isArchived" label="操作" width="130" fixed="right">
              <template #default="{ row }">
                <el-button size="small" text type="primary" @click="openEditItem(row)">编辑</el-button>
                <el-button size="small" text type="danger" @click="deleteItem(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <!-- 本周预览 -->
        <el-card class="preview-card" shadow="never">
          <template #header>
            <div class="card-header">
              <span>本周日历预览</span>
              <el-button size="small" text type="primary" @click="router.push('/training-calendar')">
                打开训练日历
              </el-button>
            </div>
          </template>
          <div class="preview-grid">
            <div
              v-for="day in currentWeek"
              :key="day.date"
              class="preview-day"
              :class="{ today: day.isToday }"
            >
              <div class="preview-day-head">
                <span>{{ day.label }}</span>
                <span class="preview-date">{{ day.dateLabel }}</span>
                <el-tag v-if="day.isToday" size="small" type="warning" effect="plain">今天</el-tag>
              </div>
              <template v-if="itemsOfDay(day.value).length">
                <div v-for="item in itemsOfDay(day.value)" :key="item.id" class="preview-item">
                  <span class="preview-item-name">{{ item.actionName || item.actionNameSnapshot }}</span>
                  <span class="preview-item-meta">{{ item.plannedSets }}×{{ item.plannedReps }}</span>
                </div>
              </template>
              <div v-else class="preview-rest">无安排</div>
            </div>
          </div>
        </el-card>
      </template>

      <el-empty v-else-if="!loading && !error" description="未找到该训练安排">
        <el-button type="primary" @click="router.push('/training-schedule')">返回列表</el-button>
      </el-empty>
    </div>

    <!-- 添加 / 编辑动作 -->
    <ScheduleItemDialog
      v-model="itemDialogVisible"
      :item="editingItem"
      :actions="actions"
      :default-day="defaultDay"
      :saving="itemSaving"
      @confirm="handleItemConfirm"
    />

    <el-card shadow="never" class="plan-set-card">
      <template #header><div class="ps-head"><span>计划组（稳定 ID / 有效完成 / 剩余）</span><el-button size="small" type="primary" plain @click="openAddGroup">新增一组</el-button></div></template>
      <div v-if="pendingPlanSets.length > 1" class="plan-sort-list">
        <div class="sort-hint">拖拽未执行计划组调整顺序（已完成组不参与）</div>
        <div v-for="(ps,index) in pendingPlanSets" :key="ps.id" class="plan-sort-item"
             draggable="true" @dragstart="planDragStart(index)" @dragover.prevent @drop="planDropAt(index)">
          <span class="drag-handle">⋮⋮</span>
          <span>#{{ ps.setNo }}</span>
          <span class="sort-name">{{ ps.actionName || '计划组' }}</span>
          <span class="sort-meta">{{ ps.plannedWeight || 0 }}kg × {{ ps.plannedReps || 0 }}</span>
          <span class="sort-btns">
            <el-button link size="small" :disabled="index===0" @click="movePlanSet(index,-1)">上移</el-button>
            <el-button link size="small" :disabled="index===pendingPlanSets.length-1" @click="movePlanSet(index,1)">下移</el-button>
          </span>
        </div>
      </div>
      <div v-if="planSets.length === 0" class="empty">暂无计划组</div>
      <el-table v-else :data="planSets" size="small">
        <el-table-column prop="id" label="计划组ID" width="100"/>
        <el-table-column prop="setNo" label="组号" width="70"/>
        <el-table-column label="状态" width="120"><template #default="{row}">
          <el-tag size="small" :type="row.status===1?'success':row.status===2?'danger':'info'">{{ row.status===1?'有效完成':row.status===2?'永久放弃':'待执行' }}</el-tag>
        </template></el-table-column>
        <el-table-column prop="plannedWeight" label="计划重量" width="100"/>
        <el-table-column prop="plannedReps" label="计划次数" width="90"/>
        <el-table-column label="操作" width="180"><template #default="{row}">
          <el-button v-if="row.status===0 && !row.isRemoved" link type="primary" size="small" @click="openEditGroup(row)">编辑</el-button>
          <el-button v-if="row.status===0 && !row.isRemoved" link type="warning" size="small" @click="abandonPlanSet(row)">永久放弃</el-button>
          <el-button v-if="!row.isRemoved" link type="danger" size="small" @click="removePlanSet(row)">移除</el-button>
          <span v-if="row.isRemoved" class="removed">已移除</span>
        </template></el-table-column>
      </el-table>
    </el-card>

    <el-card shadow="never" class="sort-card">
      <template #header><span>动作顺序（拖拽或上下移动，保存后刷新仍生效）</span></template>
      <div class="sort-list">
        <div v-for="(item,index) in actionItems" :key="item.id" class="sort-item" draggable="true"
             @dragstart="dragStart(index)" @dragover.prevent @drop="dropAt(index)">
          <span class="drag-handle">⋮⋮</span>
          <span class="sort-name">{{ item.actionName || item.actionNameSnapshot }}</span>
          <span class="sort-meta">{{ item.plannedSets }} 组 × {{ item.plannedReps }} 次</span>
          <span class="sort-btns">
            <el-button link size="small" :disabled="index===0" @click="moveItem(index,-1)">上移</el-button>
            <el-button link size="small" :disabled="index===actionItems.length-1" @click="moveItem(index,1)">下移</el-button>
          </span>
        </div>
      </div>
    </el-card>

    <el-dialog v-model="editGroupVisible" title="编辑计划组" width="420px" align-center>
      <el-form label-width="90px">
        <el-form-item label="计划重量"><el-input-number v-model="editGroupForm.plannedWeight" :min="0" :precision="2" style="width:100%"/></el-form-item>
        <el-form-item label="计划次数"><el-input-number v-model="editGroupForm.plannedReps" :min="1" style="width:100%"/></el-form-item>
      </el-form>
      <template #footer><el-button @click="editGroupVisible=false">取消</el-button><el-button type="primary" @click="saveEditGroup">保存修改</el-button></template>
    </el-dialog>

    <el-dialog v-model="addGroupVisible" title="新增计划组" width="420px" align-center>
      <el-form label-width="90px">
        <el-form-item label="动作">
          <el-select v-model="groupForm.scheduleItemId" style="width:100%">
            <el-option v-for="item in actionItems" :key="item.id" :label="item.actionName || item.actionNameSnapshot" :value="item.id"/>
          </el-select>
        </el-form-item>
        <el-form-item label="计划重量"><el-input-number v-model="groupForm.plannedWeight" :min="0" :precision="2" style="width:100%"/></el-form-item>
        <el-form-item label="计划次数"><el-input-number v-model="groupForm.plannedReps" :min="1" style="width:100%"/></el-form-item>
      </el-form>
      <template #footer><el-button @click="addGroupVisible=false">取消</el-button><el-button type="primary" @click="addGroup">保存计划组</el-button></template>
    </el-dialog>

    <!-- 快速编辑参数 -->
    <el-dialog v-model="quickDialogVisible" title="快速编辑计划参数" width="820px">
      <el-table :data="quickItems" size="small">
        <el-table-column label="训练日" width="110">
          <template #default="{ row }">
            <el-select v-model="row.trainingDay" size="small">
              <el-option v-for="d in WEEKDAYS" :key="d.value" :label="d.label" :value="d.value" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="动作" min-width="130">
          <template #default="{ row }">{{ row.actionName || row.actionNameSnapshot }}</template>
        </el-table-column>
        <el-table-column label="组数" width="105">
          <template #default="{ row }">
            <el-input-number v-model="row.plannedSets" :min="1" :max="20" size="small" controls-position="right" />
          </template>
        </el-table-column>
        <el-table-column label="次数" width="105">
          <template #default="{ row }">
            <el-input-number v-model="row.plannedReps" :min="1" :max="200" size="small" controls-position="right" />
          </template>
        </el-table-column>
        <el-table-column label="重量(kg)" width="120">
          <template #default="{ row }">
            <el-input-number
              v-model="row.plannedWeight"
              :min="0"
              :max="1000"
              :precision="2"
              :step="2.5"
              size="small"
              controls-position="right"
            />
          </template>
        </el-table-column>
        <el-table-column label="休息(秒)" width="110">
          <template #default="{ row }">
            <el-input-number v-model="row.restSeconds" :min="0" :max="600" :step="15" size="small" controls-position="right" />
          </template>
        </el-table-column>
        <el-table-column label="排序" width="95">
          <template #default="{ row }">
            <el-input-number v-model="row.sortOrder" :min="0" :max="999" size="small" controls-position="right" />
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="quickDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="quickSaving" @click="saveQuickEdit">保存全部</el-button>
      </template>
    </el-dialog>

    <!-- 开始训练 -->
    <el-dialog v-model="startDialogVisible" title="开始训练" width="520px">
      <el-form :model="startForm" label-position="top">
        <el-form-item label="训练日期">
          <el-date-picker
            v-model="startForm.sessionDate"
            type="date"
            value-format="YYYY-MM-DD"
            style="width: 100%"
            @change="onStartDateChange"
          />
        </el-form-item>
        <el-form-item label="训练日">
          <el-select v-model="startForm.trainingDay" style="width: 100%">
            <el-option
              v-for="day in WEEKDAYS"
              :key="day.value"
              :label="`${day.label}（${itemsByDay(day.value).length} 个动作）`"
              :value="day.value"
              :disabled="itemsByDay(day.value).length === 0"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注（可选）">
          <el-input v-model="startForm.note" type="textarea" :rows="2" maxlength="255" placeholder="本次训练的状态、目标等" />
        </el-form-item>
        <el-alert
          v-if="itemsByDay(startForm.trainingDay).length === 0"
          type="warning"
          :closable="false"
          show-icon
          title="该训练日没有安排动作，无法开始训练"
        />
      </el-form>
      <template #footer>
        <el-button @click="startDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="starting"
          :disabled="itemsByDay(startForm.trainingDay).length === 0"
          @click="startTraining"
        >
          开始训练
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/index'
import ScheduleItemDialog from '@/components/ScheduleItemDialog.vue'
import {
  WEEKDAYS,
  formatDate,
  isoWeekday,
  scheduleStatusMeta,
  todayStr,
  weekDates,
  weekdayLabel,
} from '@/utils/training'

const route = useRoute()
const router = useRouter()

const scheduleId = computed(() => route.params.id)
const detail = ref(null)
const planSets = computed(() => detail.value?.planSets || [])
const actionItems = computed(() => detail.value?.items || [])
const pendingPlanSets = computed(() => planSets.value.filter(x => x.status === 0 && !x.isRemoved))
let planDragIndex = null
const addGroupVisible = ref(false)
const editGroupVisible = ref(false)
const editGroupForm = reactive({ id: null, plannedWeight: 0, plannedReps: 10 })
const groupForm = reactive({ scheduleItemId: null, plannedWeight: null, plannedReps: 10 })
let dragIndex = null
const actions = ref([])
const activeSession = ref(null)
const loading = ref(false)
const error = ref('')
const itemSaving = ref(false)
const starting = ref(false)
const quickSaving = ref(false)

const itemDialogVisible = ref(false)
const editingItem = ref(null)
const defaultDay = ref(1)
const quickDialogVisible = ref(false)
const quickItems = ref([])
const startDialogVisible = ref(false)

const startForm = reactive({
  sessionDate: todayStr(),
  trainingDay: isoWeekday(todayStr()),
  note: '',
})

const schedule = computed(() => detail.value?.schedule || null)
const items = computed(() => detail.value?.items || [])
const weeklyPlan = computed(() => detail.value?.weeklyPlan || [])
const statusMeta = computed(() => scheduleStatusMeta(schedule.value?.status))
const isArchived = computed(() => schedule.value?.status === 4)
const todayWeekday = isoWeekday(todayStr())
const currentWeek = computed(() => weekDates(new Date()))
const canStart = computed(() => {
  if (!schedule.value) return false
  return schedule.value.status !== 3 && schedule.value.status !== 4 && items.value.length > 0
})

const dayDateMap = computed(() => {
  const map = {}
  weeklyPlan.value.forEach((day) => {
    map[day.day] = todayWeekday === day.day ? '今天' : ''
  })
  currentWeek.value.forEach((day) => {
    map[day.value] = day.dateLabel
  })
  return map
})

function itemsByDay(day) {
  return items.value.filter((item) => Number(item.trainingDay) === Number(day))
}

function itemsOfDay(day) {
  return itemsByDay(day)
}

function goEdit() {
  if (schedule.value?.status === 4) {
    ElMessage.warning('已归档安排不可编辑')
    return
  }
  router.push(`/training-schedule/${scheduleId.value}/edit`)
}

async function loadDetail() {
  loading.value = true
  error.value = ''
  try {
    const res = await request.get(`/training-schedules/${scheduleId.value}`)
    if (res.code === 200 && res.data) {
      detail.value = res.data
      if (route.query.start === '1' && canStart.value) {
        openStartDialog()
        router.replace({ path: route.path, query: {} })
      }
    } else {
      error.value = res.message || '训练安排加载失败'
    }
  } catch (e) {
    error.value = e.response?.data?.message || '训练安排加载失败'
  } finally {
    loading.value = false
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

function continueActiveSession() {
  if (activeSession.value?.session?.id) {
    router.push(`/training-execution/${activeSession.value.session.id}`)
  }
}

function openAddItem(day) {
  if (isArchived.value) {
    ElMessage.warning('已归档安排不可编辑')
    return
  }
  editingItem.value = null
  defaultDay.value = day || 1
  itemDialogVisible.value = true
}

function openEditItem(item) {
  if (isArchived.value) {
    ElMessage.warning('已归档安排不可编辑')
    return
  }
  editingItem.value = { ...item }
  defaultDay.value = item.trainingDay || 1
  itemDialogVisible.value = true
}

async function handleItemConfirm(payload) {
  if (!schedule.value || itemSaving.value) return
  itemSaving.value = true
  try {
    const body = editingItem.value?.id
      ? payload
      : { ...payload, sortOrder: payload.sortOrder || items.value.length + 1 }
    const res = editingItem.value?.id
      ? await request.put(`/training-schedules/${scheduleId.value}/items/${editingItem.value.id}`, body)
      : await request.post(`/training-schedules/${scheduleId.value}/items`, body)
    if (res.code === 200) {
      ElMessage.success(editingItem.value?.id ? '动作已更新' : '动作已添加')
      itemDialogVisible.value = false
      await loadDetail()
    } else {
      ElMessage.error(res.message || '保存失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    itemSaving.value = false
  }
}

async function deleteItem(item) {
  try {
    await ElMessageBox.confirm(
      `确定删除「${item.actionName || item.actionNameSnapshot}」这个训练动作吗？`,
      '删除动作',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await request.delete(`/training-schedules/${scheduleId.value}/items/${item.id}`)
    if (res.code === 200) {
      ElMessage.success('动作已删除')
      await loadDetail()
    } else {
      ElMessage.error(res.message || '删除失败')
    }
  } catch (e) {
    // 拦截器已提示
  }
}

function openQuickEdit() {
  if (isArchived.value) {
    ElMessage.warning('已归档安排不可编辑')
    return
  }
  if (items.value.length === 0) {
    ElMessage.info('暂无可编辑的动作')
    return
  }
  quickItems.value = items.value.map((item) => ({
    id: item.id,
    actionName: item.actionName || item.actionNameSnapshot,
    trainingDay: item.trainingDay,
    plannedSets: item.plannedSets,
    plannedReps: item.plannedReps,
    plannedWeight: Number(item.plannedWeight || 0),
    restSeconds: item.restSeconds || 0,
    sortOrder: item.sortOrder || 0,
  }))
  quickDialogVisible.value = true
}

function scheduleDate(value) {
  return value ? String(value).slice(0, 10) : ''
}

function buildSchedulePayload(extraItems) {
  return {
    scheduleName: schedule.value.scheduleName,
    description: schedule.value.description || '',
    trainingGoal: schedule.value.trainingGoal || '',
    startDate: scheduleDate(schedule.value.startDate),
    endDate: scheduleDate(schedule.value.endDate),
    periodWeeks: schedule.value.periodWeeks,
    weeklyFrequency: schedule.value.weeklyFrequency,
    status: schedule.value.status,
    isPrimary: schedule.value.isPrimary,
    remark: schedule.value.remark || '',
    items: extraItems,
  }
}

async function saveQuickEdit() {
  quickSaving.value = true
  try {
    const payload = buildSchedulePayload(
      quickItems.value.map((item, index) => ({
        actionId: items.value.find((it) => it.id === item.id)?.actionId,
        trainingDay: item.trainingDay,
        plannedSets: item.plannedSets,
        plannedReps: item.plannedReps,
        plannedWeight: item.plannedWeight ?? 0,
        sortOrder: item.sortOrder ?? index + 1,
        restSeconds: item.restSeconds ?? 0,
      }))
    )
    if (payload.items.some((item) => !item.actionId)) {
      ElMessage.error('动作信息不完整，请刷新后重试')
      return
    }
    const res = await request.put(`/training-schedules/${scheduleId.value}`, payload)
    if (res.code === 200) {
      ElMessage.success('计划参数已保存')
      quickDialogVisible.value = false
      await loadDetail()
    } else {
      ElMessage.error(res.message || '保存失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    quickSaving.value = false
  }
}

function onStartDateChange(value) {
  if (!value) return
  const day = isoWeekday(value)
  if (itemsByDay(day).length > 0) startForm.trainingDay = day
}

function openStartDialog() {
  if (!canStart.value) {
    ElMessage.warning('当前安排没有可执行的动作，或状态不允许开始训练')
    return
  }
  startForm.sessionDate = todayStr()
  const today = isoWeekday(startForm.sessionDate)
  if (itemsByDay(today).length > 0) {
    startForm.trainingDay = today
  } else {
    const firstDay = WEEKDAYS.find((day) => itemsByDay(day.value).length > 0)
    startForm.trainingDay = firstDay ? firstDay.value : 1
  }
  startForm.note = ''
  startDialogVisible.value = true
}

async function startTraining() {
  if (!startForm.sessionDate) {
    ElMessage.error('请选择训练日期')
    return
  }
  if (itemsByDay(startForm.trainingDay).length === 0) {
    ElMessage.error('该训练日没有安排动作')
    return
  }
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
  try {
    const res = await request.post('/training-sessions', {
      scheduleId: Number(scheduleId.value),
      sessionDate: startForm.sessionDate,
      trainingDay: startForm.trainingDay,
      note: startForm.note || undefined,
    })
    if (res.code === 200 && res.data?.session?.id) {
      startDialogVisible.value = false
      ElMessage.success('训练已开始')
      router.push(`/training-execution/${res.data.session.id}`)
    } else {
      ElMessage.error(res.message || '开始训练失败')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    starting.value = false
  }
}

async function copySchedule() {
  try {
    const { value } = await ElMessageBox.prompt('请输入副本名称', '复制训练安排', {
      inputValue: `${schedule.value.scheduleName}（副本）`,
      inputValidator: (val) => (val && val.trim() ? true : '名称不能为空'),
      confirmButtonText: '复制',
      cancelButtonText: '取消',
    })
    const res = await request.post(`/training-schedules/${scheduleId.value}/copy`, { name: value.trim() })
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

const statusActionText = {
  pause: '暂停',
  resume: '恢复',
  complete: '完成',
  archive: '归档',
  'early-end': '提前结束',
}

async function changeStatus(action) {
  const label = statusActionText[action] || action
  if (['complete', 'archive', 'early-end'].includes(action)) {
    try {
      await ElMessageBox.confirm(`确定要${label}「${schedule.value.scheduleName}」吗？`, '提示', {
        type: 'warning',
        confirmButtonText: label,
        cancelButtonText: '取消',
      })
    } catch (e) {
      return
    }
  }
  try {
    const res = await request.post(`/training-schedules/${scheduleId.value}/${action}`)
    if (res.code === 200) {
      ElMessage.success(`${label}成功`)
      await loadDetail()
    } else {
      ElMessage.error(res.message || `${label}失败`)
    }
  } catch (e) {
    // 拦截器已提示
  }
}

async function deleteSchedule() {
  try {
    await ElMessageBox.confirm(
      `删除后「${schedule.value.scheduleName}」及其动作明细将不可见，已产生的训练记录会保留。确定删除吗？`,
      '删除训练安排',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await request.delete(`/training-schedules/${scheduleId.value}`)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      router.push('/training-schedule')
    } else {
      ElMessage.error(res.message || '删除失败')
    }
  } catch (e) {
    // 拦截器已提示
  }
}

function handleCommand(command) {
  if (command === 'delete') {
    deleteSchedule()
  } else if (statusActionText[command]) {
    changeStatus(command)
  }
}

watch(
  () => startForm.sessionDate,
  (value) => {
    if (!value) return
    const day = isoWeekday(value)
    if (itemsByDay(day).length > 0) startForm.trainingDay = day
  }
)

onMounted(async () => {
  await Promise.all([loadDetail(), loadActions(), loadActiveSession()])
})

async function abandonPlanSet(row) {
  try {
    await ElMessageBox.confirm('永久放弃该计划组后不可恢复，确认？', '永久放弃', { type: 'warning' })
    const res = await request.post(`/training-schedules/${scheduleId.value}/plan-sets/${row.id}/abandon`)
    if (res.code === 200) { ElMessage.success('已放弃'); loadDetail() } else ElMessage.error(res.message || '操作失败')
  } catch (e) {}
}
async function removePlanSet(row) {
  try {
    await ElMessageBox.confirm('移除该计划组？已执行历史会保留。', '移除计划组', { type: 'warning' })
    const res = await request.post(`/training-schedules/${scheduleId.value}/plan-sets/${row.id}/remove`)
    if (res.code === 200) { ElMessage.success('已移除'); loadDetail() } else ElMessage.error(res.message || '操作失败')
  } catch (e) {}
}

function openAddGroup() {
  groupForm.scheduleItemId = actionItems.value[0]?.id || null
  groupForm.plannedWeight = actionItems.value[0]?.plannedWeight || 0
  groupForm.plannedReps = actionItems.value[0]?.plannedReps || 10
  addGroupVisible.value = true
}
async function addGroup() {
  if (!groupForm.scheduleItemId) { ElMessage.warning('请选择动作'); return }
  const res = await request.post(`/training-schedules/${scheduleId.value}/plan-sets`, groupForm)
  if (res.code === 200) { ElMessage.success('计划组已新增'); addGroupVisible.value = false; loadDetail() }
  else ElMessage.error(res.message || '新增失败')
}
function dragStart(index) { dragIndex = index }
async function dropAt(index) {
  if (dragIndex === null || dragIndex === index) return
  const list = [...actionItems.value]
  const [moved] = list.splice(dragIndex, 1)
  list.splice(index, 0, moved)
  dragIndex = null
  await saveOrder(list)
}
async function moveItem(index, delta) {
  const target = index + delta
  if (target < 0 || target >= actionItems.value.length) return
  const list = [...actionItems.value]
  const [moved] = list.splice(index, 1)
  list.splice(target, 0, moved)
  await saveOrder(list)
}
async function saveOrder(list) {
  const res = await request.put(`/training-schedules/${scheduleId.value}/items/order`, { itemIds: list.map(x => x.id) })
  if (res.code === 200) { ElMessage.success('顺序已保存'); loadDetail() }
  else ElMessage.error(res.message || '排序保存失败')
}

function openEditGroup(row) {
  editGroupForm.id = row.id
  editGroupForm.plannedWeight = row.plannedWeight || 0
  editGroupForm.plannedReps = row.plannedReps || 10
  editGroupVisible.value = true
}
async function saveEditGroup() {
  const res = await request.put(`/training-schedules/${scheduleId.value}/plan-sets/${editGroupForm.id}`, {
    plannedWeight: editGroupForm.plannedWeight, plannedReps: editGroupForm.plannedReps
  })
  if (res.code === 200) { ElMessage.success('计划组已修改'); editGroupVisible.value = false; loadDetail() }
  else ElMessage.error(res.message || '修改失败')
}

function planDragStart(index) { planDragIndex = index }
async function planDropAt(index) {
  if (planDragIndex === null || planDragIndex === index) return
  const list = [...pendingPlanSets.value]
  const [moved] = list.splice(planDragIndex, 1)
  list.splice(index, 0, moved)
  planDragIndex = null
  await savePlanOrder(list)
}
async function movePlanSet(index, delta) {
  const target = index + delta
  if (target < 0 || target >= pendingPlanSets.value.length) return
  const list = [...pendingPlanSets.value]
  const [moved] = list.splice(index, 1)
  list.splice(target, 0, moved)
  await savePlanOrder(list)
}
async function savePlanOrder(list) {
  const res = await request.put(`/training-schedules/${scheduleId.value}/plan-sets/order`, { planSetIds: list.map(x => x.id) })
  if (res.code === 200) { ElMessage.success('计划组顺序已保存'); loadDetail() }
  else ElMessage.error(res.message || '计划组排序保存失败')
}
</script>

<style scoped>
.schedule-detail-page {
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
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.title-line {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.schedule-name {
  font-size: 18px;
  font-weight: 700;
  color: var(--text-main);
}
.header-ops {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.summary-card {
  margin-bottom: 16px;
}
.description {
  margin: 4px 0 16px;
  color: var(--text-secondary);
  font-size: 14px;
  line-height: 1.6;
}
.week-card,
.items-card,
.preview-card {
  margin-bottom: 16px;
}
.week-grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 10px;
}
.day-column {
  border: 1px solid var(--border);
  border-radius: 14px;
  padding: 12px;
  background: #FAF9F6;
  display: flex;
  flex-direction: column;
  min-height: 170px;
}
.day-column.active {
  background: #FFFFFF;
}
.day-column.today {
  border-color: var(--primary);
  box-shadow: 0 0 0 2px rgba(255, 138, 0, 0.12);
}
.day-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}
.day-name {
  font-weight: 700;
  color: var(--text-main);
}
.day-date {
  font-size: 12px;
  color: var(--text-secondary);
}
.day-body {
  flex: 1;
}
.day-item {
  background: var(--primary-light);
  border-radius: 10px;
  padding: 8px;
  margin-bottom: 8px;
  cursor: pointer;
  transition: transform 0.15s ease;
}
.day-item:hover {
  transform: translateY(-1px);
}
.item-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-main);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.item-meta {
  font-size: 11px;
  color: var(--text-secondary);
  margin-top: 3px;
}
.rest-day {
  font-size: 12px;
  color: var(--text-light);
  padding: 12px 0;
  text-align: center;
}
.add-day-btn {
  margin-top: 6px;
  padding: 0;
}
.preview-grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 10px;
}
.preview-day {
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 10px;
  min-height: 100px;
  background: #FAF9F6;
}
.preview-day.today {
  border-color: var(--primary);
  background: var(--primary-light);
}
.preview-day-head {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}
.preview-date {
  font-size: 11px;
  color: var(--text-secondary);
  font-weight: 400;
}
.preview-item {
  display: flex;
  justify-content: space-between;
  gap: 4px;
  font-size: 12px;
  margin-bottom: 5px;
}
.preview-item-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.preview-item-meta {
  color: var(--text-secondary);
  flex-shrink: 0;
}
.preview-rest {
  font-size: 12px;
  color: var(--text-light);
  text-align: center;
  padding: 12px 0;
}
.mb-16 {
  margin-bottom: 16px;
}
.ml-6 {
  margin-left: 6px;
}
@media (max-width: 1100px) {
  .week-grid,
  .preview-grid {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}
@media (max-width: 760px) {
  .week-grid,
  .preview-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.ps-head{display:flex;justify-content:space-between;align-items:center}.sort-list{display:flex;flex-direction:column;gap:8px}.sort-item{display:flex;align-items:center;gap:12px;padding:10px 12px;border:1px solid #eee;border-radius:10px;background:#fff;cursor:grab}.sort-item:hover{background:#fff8f3}.drag-handle{color:#c4b8ae;letter-spacing:-2px}.sort-name{font-weight:600;flex:1}.sort-meta{color:#6b7280;font-size:12px}.sort-btns{display:flex;gap:4px}

.plan-sort-list{background:#FFFBF7;border:1px dashed #FED7AA;border-radius:12px;padding:10px;margin-bottom:12px}.sort-hint{font-size:12px;color:#9A3412;margin-bottom:8px}.plan-sort-item{display:flex;align-items:center;gap:10px;padding:7px 8px;background:#fff;border:1px solid #F1ECE6;border-radius:8px;margin-bottom:6px;cursor:grab}.plan-sort-item:last-child{margin-bottom:0}.plan-sort-item:hover{background:#FFF8F3}
</style>
