<template>
  <div class="actions-page">
    <div class="page-header">
      <div class="page-title">
        <el-icon><List/></el-icon>
        <span>训练动作库</span>
      </div>
      <el-button type="primary" @click="openCreateDialog">
        新增动作
      </el-button>
    </div>

    <!-- 搜索筛选 -->
    <el-card class="search-card">
      <el-row :gutter="20">
        <el-col :span="10">
          <el-input
            v-model="searchForm.keyword"
            placeholder="搜索动作名称、训练部位或器械，例如：哑铃卧推、胸部、哑铃"
            prefix-icon="Search"
            class="search-input"
            @keyup.enter="loadActions"
            clearable
            @clear="loadActions"
          />
        </el-col>
        <el-col :span="5">
          <el-select v-model="searchForm.muscleGroup" placeholder="训练部位" clearable @change="loadActions">
            <el-option v-for="m in muscleOptions" :key="m" :label="m" :value="m" />
          </el-select>
        </el-col>
        <el-col :span="5">
          <el-select v-model="searchForm.equipment" placeholder="器械" clearable @change="loadActions">
            <el-option v-for="e in equipmentOptions" :key="e" :label="e" :value="e" />
          </el-select>
        </el-col>
        <el-col :span="4">
          <el-button type="primary" @click="loadActions" style="width: 100%">搜索</el-button>
        </el-col>
      </el-row>
      <div class="filter-row">
        <el-radio-group v-model="searchForm.source" size="small" @change="loadActions">
          <el-radio-button label="all">全部动作</el-radio-button>
          <el-radio-button label="public">系统公共动作</el-radio-button>
          <el-radio-button label="mine">我的动作</el-radio-button>
        </el-radio-group>
        <el-button size="small" @click="resetFilters">重置筛选</el-button>
      </div>
    </el-card>

    <!-- 动作列表 -->
    <el-card shadow="hover">
      <template #header>
        <span>动作列表</span>
      </template>
      <div v-if="actions.length === 0" class="empty-state">
        <p>暂无动作数据</p>
        <el-button type="primary" @click="dialogVisible = true">新增第一个动作</el-button>
      </div>
      <el-table v-else :data="actions" style="width: 100%">
        <el-table-column prop="name" label="动作名称" />
        <el-table-column prop="muscleGroup" label="训练部位" />
        <el-table-column prop="equipment" label="器械" />
        <el-table-column prop="category" label="动作分类" />
        <el-table-column label="来源" width="100">
          <template #default="scope">
            <el-tag :type="scope.row.isPublic === 1 ? 'success' : 'info'">{{ scope.row.isPublic === 1 ? '公共' : '我的' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="280">
          <template #default="scope">
            <el-button size="small" type="primary" @click="$router.push('/plans/create?addAction=' + scope.row.id)">加入训练计划</el-button>
            <el-button size="small" @click="$router.push('/records?addAction=' + scope.row.id)">用于训练</el-button>
            <el-button size="small" @click="handleEdit(scope.row)">编辑</el-button>
            <el-button size="small" type="danger" @click="handleDelete(scope.row.id)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="editMode ? '编辑动作' : '新增动作'" width="520px">
      <el-form :model="form" label-position="top" class="actions-form">
        <el-form-item prop="name" class="input-item">
          <label class="field-label">动作名称</label>
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item prop="category" class="input-item">
          <label class="field-label">分类</label>
          <el-select v-model="form.category">
            <el-option label="力量训练" value="力量训练" />
            <el-option label="有氧训练" value="有氧训练" />
            <el-option label="柔韧性" value="柔韧性" />
          </el-select>
        </el-form-item>
        <el-form-item prop="muscleGroup" class="input-item">
          <label class="field-label">目标肌群</label>
          <el-input v-model="form.muscleGroup" />
        </el-form-item>
        <el-form-item prop="equipment" class="input-item">
          <label class="field-label">所需器械</label>
          <el-input v-model="form.equipment" />
        </el-form-item>
        <el-form-item prop="description" class="input-item">
          <label class="field-label">动作描述</label>
          <el-input v-model="form.description" type="textarea" />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="handleSubmit">确定</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/index'

export default {
  setup() {
    const actions = ref([])
    const dialogVisible = ref(false)
    const editMode = ref(false)
    const searchForm = ref({ keyword: '', muscleGroup: '', equipment: '', source: 'all' })
    const muscleOptions = ref(['胸部', '背部', '肩部', '手臂', '腿部', '核心'])
    const equipmentOptions = ref(['哑铃', '杠铃', '徒手', '拉力器', '器械', '绳索'])
    const form = ref({
      name: '',
      category: '',
      muscleGroup: '',
      equipment: '',
      description: '',
    })

    const loadActions = async () => {
      try {
        const params = {}
        if (searchForm.value.keyword) params.keyword = searchForm.value.keyword
        if (searchForm.value.muscleGroup) params.muscleGroup = searchForm.value.muscleGroup
        if (searchForm.value.equipment) params.equipment = searchForm.value.equipment
        if (searchForm.value.source === 'public') params.isPublic = 1
        if (searchForm.value.source === 'mine') params.mine = 1
        const res = await request.get('/action/list', { params })
        if (res.code === 200) actions.value = res.data
      } catch {}
    }

    const resetFilters = () => {
      searchForm.value = { keyword: '', muscleGroup: '', equipment: '', source: 'all' }
      loadActions()
    }

    const openCreateDialog = () => {
      editMode.value = false
      form.value = { name: '', category: '', muscleGroup: '', equipment: '', description: '' }
      dialogVisible.value = true
    }

    const handleSubmit = async () => {
      try {
        const res = editMode.value
          ? (form.value.id
              ? await request.put(`/action/update/${form.value.id}`, form.value)
              : await request.put('/action/update', form.value))
          : await request.post('/action/create', form.value)
        if (res.code === 200) {
          ElMessage.success(editMode.value ? '编辑成功' : '新增成功')
          dialogVisible.value = false
          form.value = { name: '', category: '', muscleGroup: '', equipment: '', description: '' }
          editMode.value = false
          loadActions()
        } else {
          ElMessage.error(res.message || (editMode.value ? '编辑失败' : '新增失败'))
        }
      } catch (e) {
        console.error('保存动作失败:', e)
      }
    }

    const handleEdit = (row) => {
      editMode.value = true
      form.value = { ...row }
      dialogVisible.value = true
    }

    const handleDelete = async (id) => {
      try {
        await ElMessageBox.confirm('确定要删除该动作吗？', '提示', { type: 'warning' })
        const res = await request.delete(`/action/delete/${id}`)
        if (res.code === 200) {
          ElMessage.success('删除成功')
          loadActions()
        }
      } catch (e) {
        if (e !== 'cancel') ElMessage.error('删除失败')
      }
    }

    onMounted(loadActions)

    return { actions, dialogVisible, editMode, searchForm, form, loadActions, handleSubmit, handleEdit, handleDelete, openCreateDialog, muscleOptions, equipmentOptions, resetFilters }
  },
}
</script>

<style scoped>
.actions-page {
  max-width: 1200px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
}

.page-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 18px;
  font-weight: 700;
  color: var(--text-main);
}

.search-card {
  margin-bottom: 24px;
  padding: 24px;
  background: var(--card-bg);
}

.filter-row { display: flex; justify-content: space-between; align-items: center; margin-top: 12px; }

.empty-state {
  text-align: center;
  padding: 60px 20px;
  color: var(--text-muted);
}

.actions-form .input-item {
  margin-bottom: 20px !important;
}

.field-label {
  display: block;
  font-size: 14px;
  font-weight: 500;
  color: var(--text-main);
  margin-bottom: 8px;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 8px;
}
</style>
