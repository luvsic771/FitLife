<template>
  <div class="profile-page">
    <div class="page-header">
      <div class="page-title">
        <el-icon><User/></el-icon>
        <span>个人中心</span>
      </div>
    </div>

    <el-card shadow="hover" class="profile-card">
      <template #header>
        <span>个人资料</span>
      </template>
      <el-form :model="form" label-position="top" class="profile-form">
        <el-form-item prop="username" class="input-item">
          <label class="field-label">用户名</label>
          <el-input v-model="form.username" disabled />
          <div class="field-hint">登录账号，不可修改</div>
        </el-form-item>
        <el-form-item prop="nickname" class="input-item">
          <label class="field-label">昵称</label>
          <el-input v-model="form.nickname" />
        </el-form-item>
        <el-form-item prop="gender" class="input-item">
          <label class="field-label">性别</label>
          <el-radio-group v-model="form.gender">
            <el-radio :label="0">男</el-radio>
            <el-radio :label="1">女</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item prop="height" class="input-item">
          <label class="field-label">身高(cm)</label>
          <el-input-number v-model="form.height" :min="100" :max="250" :step="0.5" />
        </el-form-item>
        <el-form-item prop="weight" class="input-item">
          <label class="field-label">体重(kg)</label>
          <el-input-number v-model="form.weight" :min="30" :max="200" :step="0.5" />
        </el-form-item>
        <el-form-item prop="age" class="input-item">
          <label class="field-label">年龄</label>
          <el-input-number v-model="form.age" :min="10" :max="100" />
        </el-form-item>
        <el-form-item prop="phone" class="input-item">
          <label class="field-label">电话</label>
          <el-input v-model="form.phone" />
        </el-form-item>
        <el-form-item prop="email" class="input-item">
          <label class="field-label">邮箱</label>
          <el-input v-model="form.email" />
        </el-form-item>
        <div class="form-actions">
          <el-button type="primary" @click="saveProfile">保存修改</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>

<script>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/api/index'

export default {
  setup() {
    const form = ref({})

    const loadProfile = async () => {
      try {
        const res = await request.get('/user/info')
        if (res.code === 200) form.value = res.data
      } catch {}
    }

    const saveProfile = async () => {
      try {
        const res = await request.put('/user/profile', form.value)
        if (res.code === 200) {
          ElMessage.success('保存成功')
          form.value = res.data
        }
      } catch {}
    }

    onMounted(loadProfile)

    return { form, saveProfile }
  },
}
</script>

<style scoped>
.profile-page {
  max-width: 700px;
  margin: 0 auto;
}

.page-header {
  margin-bottom: 24px;
}

.profile-card {
  padding: 32px;
}

.profile-form .input-item {
  margin-bottom: 20px !important;
}

.field-label {
  display: block;
  font-size: 14px;
  font-weight: 500;
  color: var(--text-main);
  margin-bottom: 8px;
}

.field-hint {
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 4px;
}

.form-actions {
  margin-top: 8px;
}
</style>
