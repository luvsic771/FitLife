<template>
  <div class="templates-page">
    <div class="page-header">
      <div>
        <div class="page-title">
          <el-icon><Collection /></el-icon>
          <span>训练模板</span>
        </div>
        <div class="page-subtitle">系统模板可直接使用，个人模板可自由编辑；使用模板将真实生成训练安排</div>
      </div>
      <el-button type="primary" @click="openEditor()">新建个人模板</el-button>
    </div>

    <!-- 推荐 -->
    <el-card class="recommend-card" shadow="never">
      <template #header>
        <div class="card-header">
          <span>模板推荐</span>
          <el-button text type="primary" @click="recommendVisible = !recommendVisible">
            {{ recommendVisible ? '收起' : '展开' }}
          </el-button>
        </div>
      </template>
      <div v-show="recommendVisible">
        <el-row :gutter="12">
          <el-col :span="5">
            <el-select v-model="recommendForm.goal" placeholder="训练目标" clearable style="width: 100%">
              <el-option v-for="g in goalOptions" :key="g" :label="g" :value="g" />
            </el-select>
          </el-col>
          <el-col :span="4">
            <el-select v-model="recommendForm.experience" placeholder="经验" clearable style="width: 100%">
              <el-option label="初学者" :value="1" />
              <el-option label="中级" :value="2" />
              <el-option label="高级" :value="3" />
            </el-select>
          </el-col>
          <el-col :span="5">
            <el-input v-model="recommendForm.equipment" placeholder="可用器械，如：哑铃,杠铃" clearable />
          </el-col>
          <el-col :span="4">
            <el-input-number v-model="recommendForm.weeklyFrequency" :min="1" :max="7" style="width: 100%" />
          </el-col>
          <el-col :span="6">
            <el-button type="primary" :loading="recommendLoading" @click="loadRecommendations">获取推荐</el-button>
            <span class="hint">未填写项按默认条件匹配</span>
          </el-col>
        </el-row>
        <div v-if="recommendations.length" class="recommend-list">
          <div v-for="r in recommendations" :key="r.id" class="recommend-item">
            <div class="recommend-main">
              <span class="rec-name">{{ r.name }}</span>
              <el-tag size="small" type="warning">匹配分 {{ r.score }}</el-tag>
              <el-tag size="small">{{ r.trainingGoal || '未标注目标' }}</el-tag>
              <el-tag size="small" type="info">{{ r.experienceLabel }}</el-tag>
              <el-tag size="small" type="success">{{ r.weeklyFrequency }}天/周</el-tag>
            </div>
            <div class="rec-reasons">
              <span v-for="(reason, idx) in r.reasons" :key="idx" class="reason">{{ reason }}</span>
            </div>
            <div class="rec-actions">
              <el-button size="small" @click="openPreview(r.id)">预览</el-button>
              <el-button size="small" type="primary" @click="openGenerate(r)">使用模板</el-button>
            </div>
          </div>
        </div>
        <el-empty v-else description="尚未获取推荐" :image-size="60" />
      </div>
    </el-card>

    <!-- 模板列表 -->
    <el-tabs v-model="activeTab" @tab-change="loadTemplates">
      <el-tab-pane label="系统模板" name="system" />
      <el-tab-pane label="我的模板" name="personal" />
    </el-tabs>
    <div class="toolbar">
      <el-input v-model="keyword" placeholder="搜索模板名称/描述" clearable style="max-width: 280px" @keyup.enter="loadTemplates" />
      <el-button @click="loadTemplates">搜索</el-button>
      <el-button text @click="keyword = ''; loadTemplates()">重置</el-button>
    </div>

    <div v-loading="loading" class="templates-grid">
      <el-card v-for="tpl in templates" :key="tpl.id" class="template-card" shadow="hover">
        <template #header>
          <div class="card-header">
            <span class="template-name">{{ tpl.name }}</span>
            <el-tag :type="tpl.isSystem === 1 ? 'warning' : 'success'">
              {{ tpl.isSystem === 1 ? '系统' : '个人' }}
            </el-tag>
          </div>
        </template>
        <div class="template-info">
          <p><strong>目标：</strong>{{ tpl.trainingGoal || '未标注' }}</p>
          <p><strong>经验：</strong>{{ tpl.experienceLabel }}　<strong>难度：</strong>{{ tpl.difficultyLabel }}</p>
          <p><strong>频率：</strong>{{ tpl.weeklyFrequency || '-' }}天/周　<strong>动作：</strong>{{ tpl.itemCount }}个</p>
          <p><strong>部位：</strong>{{ (tpl.muscleGroups || []).join('、') || '-' }}</p>
          <p class="template-desc">{{ tpl.description }}</p>
        </div>
        <div class="card-actions">
          <el-button size="small" @click="openPreview(tpl.id)">预览</el-button>
          <el-button size="small" type="primary" @click="openGenerate(tpl)">使用模板</el-button>
          <el-dropdown trigger="click" @command="(cmd) => handleCommand(cmd, tpl)">
            <el-button size="small">更多<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="copy">复制为个人模板</el-dropdown-item>
                <el-dropdown-item v-if="tpl.isSystem !== 1" command="edit">编辑</el-dropdown-item>
                <el-dropdown-item v-if="tpl.isSystem !== 1" command="delete" divided>删除</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-card>
    </div>
    <el-empty v-if="!loading && templates.length === 0" description="暂无模板" />

    <!-- 预览 -->
    <el-dialog v-model="previewVisible" :title="previewData?.template?.name || '模板预览'" width="760px">
      <div v-if="previewData">
        <p class="preview-desc">{{ previewData.template.description }}</p>
        <el-descriptions :column="3" border size="small" class="preview-desc">
          <el-descriptions-item label="目标">{{ previewData.template.trainingGoal || '-' }}</el-descriptions-item>
          <el-descriptions-item label="经验">{{ previewData.template.experienceLabel }}</el-descriptions-item>
          <el-descriptions-item label="难度">{{ previewData.template.difficultyLabel }}</el-descriptions-item>
          <el-descriptions-item label="频率">{{ previewData.template.weeklyFrequency || '-' }}天/周</el-descriptions-item>
          <el-descriptions-item label="器械">{{ previewData.template.equipment || '-' }}</el-descriptions-item>
          <el-descriptions-item label="动作数">{{ previewData.template.itemCount }}</el-descriptions-item>
        </el-descriptions>
        <el-divider>训练安排</el-divider>
        <div v-for="day in previewDays" :key="day.day" class="day-block">
          <div class="day-title">周{{ dayLabel(day.day) }}</div>
          <el-table :data="day.items" size="small">
            <el-table-column prop="actionName" label="动作" />
            <el-table-column prop="muscleGroup" label="部位" width="90" />
            <el-table-column prop="plannedSets" label="组数" width="70" />
            <el-table-column prop="plannedReps" label="次数" width="70" />
            <el-table-column prop="plannedWeight" label="建议重量" width="100" />
          </el-table>
        </div>
      </div>
      <template #footer>
        <el-button @click="previewVisible = false">关闭</el-button>
        <el-button v-if="previewData" @click="copyFromPreview">复制为个人模板</el-button>
        <el-button v-if="previewData" type="primary" @click="generateFromPreview">使用模板</el-button>
      </template>
    </el-dialog>

    <!-- 编辑个人模板 -->
    <el-dialog v-model="editorVisible" :title="editorForm.id ? '编辑个人模板' : '新建个人模板'" width="980px" top="6vh">
      <el-form :model="editorForm" label-position="top">
        <el-row :gutter="16">
          <el-col :span="10">
            <el-form-item label="模板名称" required>
              <el-input v-model="editorForm.name" maxlength="100" show-word-limit />
            </el-form-item>
          </el-col>
          <el-col :span="7">
            <el-form-item label="训练目标">
              <el-select v-model="editorForm.trainingGoal" clearable style="width: 100%">
                <el-option v-for="g in goalOptions" :key="g" :label="g" :value="g" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="7">
            <el-form-item label="经验等级">
              <el-select v-model="editorForm.experienceLevel" clearable style="width: 100%">
                <el-option label="初学者" :value="1" />
                <el-option label="中级" :value="2" />
                <el-option label="高级" :value="3" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="10">
            <el-form-item label="所需器械">
              <el-input v-model="editorForm.equipment" placeholder="如：哑铃,杠铃,自重" />
            </el-form-item>
          </el-col>
          <el-col :span="7">
            <el-form-item label="每周频率（天）">
              <el-input-number v-model="editorForm.weeklyFrequency" :min="1" :max="7" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="7">
            <el-form-item label="难度">
              <el-select v-model="editorForm.difficulty" clearable style="width: 100%">
                <el-option label="轻松" :value="1" />
                <el-option label="适中" :value="2" />
                <el-option label="较高" :value="3" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="模板描述">
          <el-input v-model="editorForm.description" type="textarea" :rows="2" maxlength="500" show-word-limit />
        </el-form-item>
        <el-form-item label="难度原因">
          <el-input v-model="editorForm.difficultyReason" maxlength="255" />
        </el-form-item>

        <div class="items-header">
          <span>动作明细（{{ editorForm.items.length }} 个）</span>
          <el-button size="small" type="primary" plain @click="addItem">添加动作</el-button>
        </div>
        <el-table :data="editorForm.items" size="small" border class="items-table">
          <el-table-column label="训练日" width="120">
            <template #default="{ row }">
              <el-select v-model="row.trainingDay" size="small">
                <el-option v-for="d in 7" :key="d" :label="'周' + dayLabel(d)" :value="d" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="动作" min-width="200">
            <template #default="{ row }">
              <el-select v-model="row.actionId" filterable placeholder="选择动作" size="small" style="width: 100%">
                <el-option v-for="a in actions" :key="a.id" :label="a.name + '（' + (a.muscleGroup || '-') + '）'" :value="a.id" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="组数" width="100">
            <template #default="{ row }">
              <el-input-number v-model="row.plannedSets" :min="0" size="small" controls-position="right" style="width: 100%" />
            </template>
          </el-table-column>
          <el-table-column label="次数" width="100">
            <template #default="{ row }">
              <el-input-number v-model="row.plannedReps" :min="0" size="small" controls-position="right" style="width: 100%" />
            </template>
          </el-table-column>
          <el-table-column label="建议重量" width="120">
            <template #default="{ row }">
              <el-input-number v-model="row.plannedWeight" :min="0" :step="0.5" size="small" controls-position="right" style="width: 100%" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150">
            <template #default="{ $index, row }">
              <el-button size="small" text :disabled="$index === 0" @click="moveItem($index, -1)">↑</el-button>
              <el-button size="small" text :disabled="$index === editorForm.items.length - 1" @click="moveItem($index, 1)">↓</el-button>
              <el-button size="small" text type="warning" @click="openReplace(row)">替换</el-button>
              <el-button size="small" text type="danger" @click="removeItem($index)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-form>
      <template #footer>
        <el-button @click="editorVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveTemplate">保存模板</el-button>
      </template>
    </el-dialog>

    <!-- 使用模板生成安排 -->
    <el-dialog v-model="generateVisible" title="使用模板生成训练安排" width="620px">
      <el-alert type="info" :closable="false" show-icon
                :title="'模板：' + (generateSource?.name || '') + '（' + (generateSource?.itemCount || 0) + ' 个动作）'" />
      <el-form :model="generateForm" label-position="top" class="generate-form">
        <el-form-item label="安排名称" required>
          <el-input v-model="generateForm.name" maxlength="100" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="开始日期" required>
              <el-date-picker v-model="generateForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="训练周期（周）">
              <el-select v-model="generateForm.periodWeeks" style="width: 100%">
                <el-option v-for="w in [1, 2, 3, 4]" :key="w" :label="w + ' 周'" :value="w" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="结束日期">
              <el-input :model-value="computedEndDate" disabled />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="安排描述">
          <el-input v-model="generateForm.description" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
        <el-alert type="warning" :closable="false" show-icon
                  title="生成后将创建真实的训练安排与动作明细，模板与安排互相独立。" />
      </el-form>
      <template #footer>
        <el-button @click="generateVisible = false">取消</el-button>
        <el-button type="primary" :loading="generating" @click="submitGenerate">确认生成</el-button>
      </template>
    </el-dialog>

    <!-- 动作替换 -->
    <el-dialog v-model="replaceVisible" title="智能动作替换" width="680px">
      <div v-if="replaceData">
        <p>当前动作：<strong>{{ replaceData.currentAction?.name }}</strong>
          （{{ replaceData.currentAction?.muscleGroup }} / {{ replaceData.currentAction?.equipment }}）</p>
        <el-table :data="replaceData.candidates" size="small" @row-click="(row) => replaceSelected = row.id">
          <el-table-column width="40">
            <template #default="{ row }">
              <el-radio v-model="replaceSelected" :label="row.id"><span></span></el-radio>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="候选动作" />
          <el-table-column prop="muscleGroup" label="部位" width="90" />
          <el-table-column prop="equipment" label="器械" width="90" />
          <el-table-column label="替换理由">
            <template #default="{ row }">{{ (row.reasons || []).join('；') }}</template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!replaceData.candidates?.length" :description="replaceData.hint || '暂无候选动作'" :image-size="60" />
      </div>
      <template #footer>
        <el-button @click="replaceVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!replaceSelected" :loading="replacing" @click="submitReplace">确认替换</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/index'

export default {
  name: 'TrainingTemplates',
  setup() {
    const router = useRouter()
    const activeTab = ref('system')
    const keyword = ref('')
    const templates = ref([])
    const actions = ref([])
    const loading = ref(false)
    const saving = ref(false)
    const generating = ref(false)
    const replacing = ref(false)

    const goalOptions = ['增肌', '减脂', '力量提升', '综合体能', '基础训练']

    const recommendVisible = ref(false)
    const recommendLoading = ref(false)
    const recommendations = ref([])
    const recommendForm = reactive({
      goal: '增肌',
      experience: 1,
      equipment: '',
      weeklyFrequency: 3
    })

    const previewVisible = ref(false)
    const previewData = ref(null)

    const editorVisible = ref(false)
    const editorForm = reactive({
      id: null,
      name: '',
      description: '',
      trainingGoal: '增肌',
      experienceLevel: 1,
      equipment: '',
      weeklyFrequency: 3,
      difficulty: 1,
      difficultyReason: '',
      items: []
    })

    const generateVisible = ref(false)
    const generateSource = ref(null)
    const generateForm = reactive({
      name: '',
      description: '',
      startDate: today(),
      periodWeeks: 4
    })

    const replaceVisible = ref(false)
    const replaceData = ref(null)
    const replaceSelected = ref(null)
    const replaceTarget = reactive({ templateId: null, itemIndex: null })

    const previewDays = computed(() => {
      const items = previewData.value?.items || []
      const map = new Map()
      for (const item of items) {
        const day = item.trainingDay || 1
        if (!map.has(day)) map.set(day, [])
        map.get(day).push(item)
      }
      return [...map.entries()].sort((a, b) => a[0] - b[0]).map(([day, list]) => ({ day, items: list }))
    })

    const computedEndDate = computed(() => {
      if (!generateForm.startDate) return '-'
      const start = new Date(generateForm.startDate + 'T00:00:00')
      if (Number.isNaN(start.getTime())) return '-'
      const end = new Date(start)
      end.setDate(end.getDate() + (generateForm.periodWeeks || 1) * 7 - 1)
      return end.toISOString().slice(0, 10)
    })

    function today() {
      const d = new Date()
      const m = String(d.getMonth() + 1).padStart(2, '0')
      const day = String(d.getDate()).padStart(2, '0')
      return `${d.getFullYear()}-${m}-${day}`
    }

    function dayLabel(day) {
      return ['一', '二', '三', '四', '五', '六', '日'][(day || 1) - 1]
    }

    const loadTemplates = async () => {
      loading.value = true
      try {
        const res = await request.get('/training-templates', {
          params: { type: activeTab.value, keyword: keyword.value || undefined }
        })
        if (res.code === 200) {
          templates.value = res.data || []
        } else {
          ElMessage.error(res.message || '加载模板失败')
        }
      } catch (e) {
        // 拦截器已提示
      } finally {
        loading.value = false
      }
    }

    const loadActions = async () => {
      try {
        const res = await request.get('/action/list')
        if (res.code === 200) actions.value = res.data || []
      } catch (e) {
        // ignore
      }
    }

    const openPreview = async (id) => {
      try {
        const res = await request.get(`/training-templates/${id}`)
        if (res.code === 200) {
          previewData.value = res.data
          previewVisible.value = true
        } else {
          ElMessage.error(res.message || '加载模板详情失败')
        }
      } catch (e) {
        // ignore
      }
    }

    const loadRecommendations = async () => {
      recommendLoading.value = true
      try {
        const res = await request.get('/training-templates/recommendations', {
          params: {
            goal: recommendForm.goal || undefined,
            experience: recommendForm.experience || undefined,
            equipment: recommendForm.equipment || undefined,
            weeklyFrequency: recommendForm.weeklyFrequency || undefined
          }
        })
        if (res.code === 200) {
          recommendations.value = res.data || []
          if (!recommendations.value.length) ElMessage.info('暂无匹配模板')
        } else {
          ElMessage.error(res.message || '推荐失败')
        }
      } catch (e) {
        // ignore
      } finally {
        recommendLoading.value = false
      }
    }

    const handleCommand = async (cmd, tpl) => {
      if (cmd === 'copy') await copyTemplate(tpl)
      if (cmd === 'edit') await openEditor(tpl)
      if (cmd === 'delete') await deleteTemplate(tpl)
    }

    const copyTemplate = async (tpl) => {
      try {
        const { value } = await ElMessageBox.prompt('请输入新模板名称（留空使用默认副本名）', '复制模板', {
          confirmButtonText: '复制',
          cancelButtonText: '取消',
          inputPlaceholder: tpl.name + '（副本）'
        })
        const res = await request.post(`/training-templates/${tpl.id}/copy`, { name: value || undefined })
        if (res.code === 200) {
          ElMessage.success('复制成功')
          activeTab.value = 'personal'
          await loadTemplates()
        } else {
          ElMessage.error(res.message || '复制失败')
        }
      } catch (e) {
        if (e !== 'cancel') {
          // 拦截器已提示
        }
      }
    }

    const deleteTemplate = async (tpl) => {
      try {
        await ElMessageBox.confirm(
          `确定删除模板「${tpl.name}」吗？删除后不可恢复，但不会影响已生成的训练安排和历史训练记录。`,
          '删除确认',
          { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
        )
        const res = await request.delete(`/training-templates/${tpl.id}`)
        if (res.code === 200) {
          ElMessage.success('删除成功')
          await loadTemplates()
        } else {
          ElMessage.error(res.message || '删除失败')
        }
      } catch (e) {
        if (e !== 'cancel') {
          // 拦截器已提示
        }
      }
    }

    const openEditor = async (tpl) => {
      resetEditor()
      if (tpl && tpl.id) {
        try {
          const res = await request.get(`/training-templates/${tpl.id}`)
          if (res.code !== 200) {
            ElMessage.error(res.message || '加载模板失败')
            return
          }
          const data = res.data
          const t = data.template
          editorForm.id = t.id
          editorForm.name = t.name
          editorForm.description = t.description
          editorForm.trainingGoal = t.trainingGoal
          editorForm.experienceLevel = t.experienceLevel
          editorForm.equipment = t.equipment
          editorForm.weeklyFrequency = t.weeklyFrequency
          editorForm.difficulty = t.difficulty
          editorForm.difficultyReason = t.difficultyReason
          editorForm.items = (data.items || []).map((item) => ({
            id: item.id,
            actionId: item.actionId,
            trainingDay: item.trainingDay || 1,
            plannedSets: item.plannedSets ?? 3,
            plannedReps: item.plannedReps ?? 10,
            plannedWeight: Number(item.plannedWeight ?? 0)
          }))
        } catch (e) {
          return
        }
      }
      editorVisible.value = true
    }

    const resetEditor = () => {
      editorForm.id = null
      editorForm.name = ''
      editorForm.description = ''
      editorForm.trainingGoal = '增肌'
      editorForm.experienceLevel = 1
      editorForm.equipment = ''
      editorForm.weeklyFrequency = 3
      editorForm.difficulty = 1
      editorForm.difficultyReason = ''
      editorForm.items = []
    }

    const addItem = () => {
      editorForm.items.push({
        actionId: null,
        trainingDay: editorForm.items.length ? editorForm.items[editorForm.items.length - 1].trainingDay : 1,
        plannedSets: 3,
        plannedReps: 10,
        plannedWeight: 0
      })
    }

    const removeItem = (index) => {
      editorForm.items.splice(index, 1)
    }

    const moveItem = (index, delta) => {
      const target = index + delta
      if (target < 0 || target >= editorForm.items.length) return
      const arr = editorForm.items
      const tmp = arr[index]
      arr[index] = arr[target]
      arr[target] = tmp
    }

    const saveTemplate = async () => {
      if (!editorForm.name || !editorForm.name.trim()) {
        ElMessage.error('请输入模板名称')
        return
      }
      if (!editorForm.items.length) {
        ElMessage.error('请至少添加一个动作')
        return
      }
      for (let i = 0; i < editorForm.items.length; i++) {
        if (!editorForm.items[i].actionId) {
          ElMessage.error(`第 ${i + 1} 个动作未选择`)
          return
        }
      }
      const payload = {
        name: editorForm.name.trim(),
        description: editorForm.description,
        trainingGoal: editorForm.trainingGoal,
        experienceLevel: editorForm.experienceLevel,
        equipment: editorForm.equipment,
        weeklyFrequency: editorForm.weeklyFrequency,
        difficulty: editorForm.difficulty,
        difficultyReason: editorForm.difficultyReason,
        items: editorForm.items.map((item, index) => ({
          actionId: item.actionId,
          trainingDay: item.trainingDay,
          plannedSets: item.plannedSets,
          plannedReps: item.plannedReps,
          plannedWeight: item.plannedWeight,
          sortOrder: index + 1
        }))
      }
      saving.value = true
      try {
        const res = editorForm.id
          ? await request.put(`/training-templates/${editorForm.id}`, payload)
          : await request.post('/training-templates', payload)
        if (res.code === 200) {
          ElMessage.success(editorForm.id ? '模板已保存' : '模板已创建')
          editorVisible.value = false
          activeTab.value = 'personal'
          await loadTemplates()
        } else {
          ElMessage.error(res.message || '保存失败')
        }
      } catch (e) {
        // ignore
      } finally {
        saving.value = false
      }
    }

    const openGenerate = (tpl) => {
      generateSource.value = {
        id: tpl.id,
        name: tpl.name,
        itemCount: tpl.itemCount,
        description: tpl.description
      }
      generateForm.name = tpl.name
      generateForm.description = tpl.description || ''
      generateForm.startDate = today()
      generateForm.periodWeeks = tpl.weeklyFrequency && tpl.weeklyFrequency <= 4 ? 4 : 4
      generateVisible.value = true
    }

    const generateFromPreview = () => {
      if (!previewData.value) return
      previewVisible.value = false
      openGenerate(previewData.value.template)
    }

    const copyFromPreview = async () => {
      if (!previewData.value) return
      previewVisible.value = false
      await copyTemplate(previewData.value.template)
    }

    const submitGenerate = async () => {
      if (!generateSource.value) return
      if (!generateForm.name || !generateForm.name.trim()) {
        ElMessage.error('请输入安排名称')
        return
      }
      if (!generateForm.startDate) {
        ElMessage.error('请选择开始日期')
        return
      }
      generating.value = true
      try {
        const res = await request.post(`/training-templates/${generateSource.value.id}/generate-schedule`, {
          name: generateForm.name.trim(),
          description: generateForm.description,
          startDate: generateForm.startDate,
          endDate: computedEndDate.value,
          periodWeeks: generateForm.periodWeeks
        })
        if (res.code === 200) {
          ElMessage.success('训练安排已生成')
          generateVisible.value = false
          router.push(`/training-schedule/${res.data.scheduleId}`)
        } else {
          ElMessage.error(res.message || '生成失败')
        }
      } catch (e) {
        // ignore
      } finally {
        generating.value = false
      }
    }

    const openReplace = async (row) => {
      if (!editorForm.id) {
        ElMessage.warning('请先保存模板，再使用动作替换')
        return
      }
      if (!row.id) {
        ElMessage.warning('新增动作请先保存模板，再使用智能替换')
        return
      }
      try {
        const res = await request.get(`/training-templates/${editorForm.id}/items/${row.id}/replace-candidates`)
        if (res.code === 200) {
          replaceData.value = res.data
          replaceSelected.value = null
          replaceTarget.templateId = editorForm.id
          replaceTarget.itemIndex = editorForm.items.indexOf(row)
          replaceVisible.value = true
        } else {
          ElMessage.error(res.message || '获取候选动作失败')
        }
      } catch (e) {
        // ignore
      }
    }

    const submitReplace = async () => {
      if (!replaceTarget.templateId || !replaceSelected.value) return
      const row = editorForm.items[replaceTarget.itemIndex]
      if (!row) return
      replacing.value = true
      try {
        const res = await request.post(
          `/training-templates/${replaceTarget.templateId}/items/${row.id}/replace`,
          { actionId: replaceSelected.value }
        )
        if (res.code === 200) {
          const chosen = replaceData.value.candidates.find((c) => c.id === replaceSelected.value)
          row.actionId = res.data.actionId
          if (chosen) {
            ElMessage.success('已替换为「' + chosen.name + '」，请保存模板')
          } else {
            ElMessage.success('替换成功，请保存模板')
          }
          replaceVisible.value = false
        } else {
          ElMessage.error(res.message || '替换失败')
        }
      } catch (e) {
        // ignore
      } finally {
        replacing.value = false
      }
    }

    onMounted(() => {
      loadTemplates()
      loadActions()
    })

    return {
      activeTab, keyword, templates, actions, loading, saving, generating, replacing,
      goalOptions, recommendVisible, recommendLoading, recommendations, recommendForm,
      previewVisible, previewData, previewDays,
      editorVisible, editorForm,
      generateVisible, generateSource, generateForm, computedEndDate,
      replaceVisible, replaceData, replaceSelected,
      dayLabel, loadTemplates, loadRecommendations, openPreview, handleCommand,
      copyTemplate, deleteTemplate, openEditor, addItem, removeItem, moveItem,
      saveTemplate, openGenerate, generateFromPreview, copyFromPreview, submitGenerate,
      openReplace, submitReplace
    }
  }
}
</script>

<style scoped>
.templates-page { max-width: 1180px; margin: 0 auto; }
.page-header { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 18px; }
.page-title { display: flex; align-items: center; gap: 10px; font-size: 20px; font-weight: 700; color: var(--text-main); }
.page-subtitle { margin-top: 6px; color: var(--text-secondary); font-size: 13px; }
.recommend-card { margin-bottom: 18px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.recommend-list { margin-top: 14px; }
.recommend-item { padding: 12px; border: 1px solid var(--el-border-color-lighter); border-radius: 8px; margin-bottom: 10px; }
.recommend-main { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.rec-name { font-weight: 600; }
.rec-reasons { margin-top: 6px; display: flex; flex-wrap: wrap; gap: 10px; }
.reason { font-size: 12px; color: var(--text-secondary); }
.rec-actions { margin-top: 8px; display: flex; gap: 8px; }
.toolbar { display: flex; gap: 10px; margin-bottom: 14px; }
.templates-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; }
.template-card { border-radius: 12px; }
.template-name { font-weight: 600; color: var(--text-main); }
.template-info p { margin: 6px 0; color: var(--text-secondary); font-size: 13px; }
.template-desc { margin-top: 10px !important; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.card-actions { display: flex; gap: 8px; margin-top: 14px; flex-wrap: wrap; }
.preview-desc { color: var(--text-secondary); margin-bottom: 10px; }
.day-block { margin-bottom: 16px; }
.day-title { font-weight: 600; margin-bottom: 8px; color: var(--text-main); }
.items-header { display: flex; justify-content: space-between; align-items: center; margin: 8px 0; font-weight: 600; }
.items-table { width: 100%; }
.generate-form { margin-top: 14px; }
.hint { font-size: 12px; color: var(--text-secondary); margin-left: 8px; }
@media (max-width: 900px) { .templates-grid { grid-template-columns: 1fr; } }
</style>
