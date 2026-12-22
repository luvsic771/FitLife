<template>
  <div class="register-page">
    <div class="register-card">
      <!-- 顶部导航：返回登录 -->
      <div class="nav-bar">
        <el-button text @click="goToLogin" class="back-btn">
          <el-icon size="16"><ArrowLeft /></el-icon>
          返回登录
        </el-button>
      </div>

      <div class="form-header">
        <div class="form-logo">
          <el-icon size="24"><Histogram /></el-icon>
          <span class="brand-name-sm">FitLife</span>
        </div>
        <h2 class="form-title">创建账号</h2>
        <p class="form-subtitle">加入 FitLife，开始你的健身之旅</p>
      </div>

      <el-form
        :model="form"
        :rules="rules"
        ref="formRef"
        label-position="top"
        class="register-form"
        @submit.native.prevent="handleRegister"
      >
        <el-form-item prop="username" class="input-item">
          <label class="field-label">账号</label>
          <el-input
            v-model="form.username"
            placeholder="请输入账号（4-20 个字符）"
            prefix-icon="User"
            clearable
            @keyup.enter.native="handleRegister"
          />
          <div v-if="formErrors.username" class="field-error">{{ formErrors.username }}</div>
        </el-form-item>

        <el-form-item prop="password" class="input-item">
          <label class="field-label">密码</label>
          <el-input
            v-model="form.password"
            :type="passwordVisible ? 'text' : 'password'"
            placeholder="请输入密码（6-20 个字符）"
            prefix-icon="Lock"
            @keyup.enter="handleRegister"
          >
            <template #suffix>
              <span class="password-eye" @click.stop="togglePasswordVisibility">
                <el-icon :size="16" :name="passwordVisible ? 'View' : 'EyeOpen'" />
              </span>
            </template>
          </el-input>
          <div v-if="formErrors.password" class="field-error">{{ formErrors.password }}</div>
        </el-form-item>

        <el-form-item prop="confirmPassword" class="input-item">
          <label class="field-label">确认密码</label>
          <el-input
            v-model="form.confirmPassword"
            :type="confirmPasswordVisible ? 'text' : 'password'"
            placeholder="请再次输入密码"
            prefix-icon="Lock"
            @keyup.enter="handleRegister"
          >
            <template #suffix>
              <span class="password-eye" @click.stop="toggleConfirmPasswordVisibility">
                <el-icon :size="16" :name="confirmPasswordVisible ? 'View' : 'EyeOpen'" />
              </span>
            </template>
          </el-input>
          <div v-if="formErrors.confirmPassword" class="field-error">{{ formErrors.confirmPassword }}</div>
        </el-form-item>

        <el-form-item prop="nickname" class="input-item">
          <label class="field-label">昵称（可选）</label>
          <el-input
            v-model="form.nickname"
            placeholder="设置你的昵称"
            prefix-icon="User"
            clearable
            @keyup.enter.native="handleRegister"
          />
          <div v-if="formErrors.nickname" class="field-error">{{ formErrors.nickname }}</div>
        </el-form-item>

        <div class="form-actions">
          <el-button
            type="primary"
            :loading="registerLoading"
            @click="handleRegister"
            style="width: 100%"
            class="register-btn"
          >
            {{ registerLoading ? '注册中...' : '创建账号' }}
          </el-button>
        </div>

        <div class="global-error" v-if="globalError" role="alert">{{ globalError }}</div>
      </el-form>

      <div class="login-footer">
        <span class="footer-text">已有账号？</span>
        <el-button text @click="goToLogin" class="login-link">直接登录</el-button>
      </div>
    </div>
  </div>
</template>

<script>
import { ref, reactive, watch, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/api/index'
import { useRouter } from 'vue-router'

export default {
  setup() {
    const router = useRouter()
    const formRef = ref()
    const form = reactive({
      username: '',
      password: '',
      confirmPassword: '',
      nickname: '',
    })
    const passwordVisible = ref(false)
    const confirmPasswordVisible = ref(false)
    const registerLoading = ref(false)
    const globalError = ref('')
    const formErrors = reactive({
      username: '',
      password: '',
      confirmPassword: '',
      nickname: '',
    })

    const togglePasswordVisibility = () => {
      passwordVisible.value = !passwordVisible.value
    }

    const toggleConfirmPasswordVisibility = () => {
      confirmPasswordVisible.value = !confirmPasswordVisible.value
    }

    const clearErrors = () => {
      globalError.value = ''
      formErrors.username = ''
      formErrors.password = ''
      formErrors.confirmPassword = ''
      formErrors.nickname = ''
    }

    const rules = {
      username: [
        { required: true, message: '请输入账号', trigger: 'blur' },
        { min: 4, max: 20, message: '账号长度为 4-20 个字符', trigger: 'blur' },
      ],
      password: [
        { required: true, message: '请输入密码', trigger: 'blur' },
        { min: 6, max: 20, message: '密码长度为 6-20 个字符', trigger: 'blur' },
      ],
      confirmPassword: [
        { required: true, message: '请输入确认密码', trigger: 'blur' },
      ],
      nickname: [],
    }

    // 确认密码与密码一致性校验
    watch(() => form.confirmPassword, () => {
      if (form.confirmPassword && form.confirmPassword !== form.password) {
        formErrors.confirmPassword = '两次输入的密码不一致'
      } else {
        formErrors.confirmPassword = ''
      }
    })

    const validateForm = () => {
      return new Promise((resolve, reject) => {
        formRef.value.validate((valid) => {
          if (!valid) {
            reject(new Error('validation failed'))
            return
          }
          if (form.password !== form.confirmPassword) {
            formErrors.confirmPassword = '两次输入的密码不一致'
            reject(new Error('password mismatch'))
            return
          }
          resolve()
        })
      })
    }

    const handleRegister = async () => {
      clearErrors()
      try {
        await validateForm()
      } catch {
        return
      }

      registerLoading.value = true
      try {
        const res = await request.post('/user/register', {
          username: form.username,
          password: form.password,
          nickname: form.nickname || form.username,
        })
        if (res.code === 200) {
          // 注册成功：显示成功反馈，返回登录页并预填账号
          localStorage.setItem('fitlife_prefill_username', form.username)
          ElMessage.success('注册成功！现在可以登录 FitLife 了。')
          router.push('/login')
        } else {
          // 后端业务失败以 HTTP 200 + Result.code 返回，必须显式提示
          const message = res.message || '注册失败，请稍后重试'
          globalError.value = message
          ElMessage.error(message)
        }
      } catch (error) {
        if (error.response) {
          const msg = error.response.data?.message || ''
          // 账号已被注册的友好提示
          if (/已被注册|已存在|duplicate|already/i.test(msg)) {
            globalError.value = '该账号已被注册，请更换账号或直接登录。'
          } else {
            globalError.value = msg || '注册失败，请稍后重试'
          }
        } else {
          globalError.value = '网络连接异常，请稍后重试'
        }
      } finally {
        registerLoading.value = false
      }
    }

    const goToLogin = () => {
      router.push('/login')
    }

    return {
      form,
      formRef,
      rules,
      passwordVisible,
      confirmPasswordVisible,
      registerLoading,
      globalError,
      formErrors,
      togglePasswordVisibility,
      toggleConfirmPasswordVisibility,
      handleRegister,
      goToLogin,
    }
  },
}
</script>

<style scoped>
.register-page {
  min-height: 100vh;
  background: var(--bg-color);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  position: relative;
  overflow: hidden;
}

.register-page::before {
  content: '';
  position: absolute;
  top: -10%;
  left: -10%;
  width: 600px;
  height: 600px;
  background: rgba(255, 138, 0, 0.06);
  border-radius: 50%;
  filter: blur(80px);
  z-index: 0;
}

.register-card {
  position: relative;
  z-index: 1;
  width: 100%;
  max-width: 420px;
  padding: 40px 24px;
  box-sizing: border-box;
}

.nav-bar {
  margin-bottom: 24px;
}

.back-btn {
  color: var(--text-secondary) !important;
  font-size: 14px !important;
  padding: 0 !important;
  height: auto !important;
}

.back-btn:hover {
  color: var(--primary) !important;
}

.form-header {
  text-align: center;
  margin-bottom: 32px;
}

.form-logo {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  margin-bottom: 16px;
}

.brand-name-sm {
  font-size: 20px;
  font-weight: 800;
  color: var(--primary);
}

.form-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-main);
  margin: 0 0 8px 0;
}

.form-subtitle {
  font-size: 14px;
  color: var(--text-secondary);
  margin: 0;
}

.register-form {
  margin-bottom: 24px;
}

.field-label {
  display: block;
  font-size: 14px;
  font-weight: 500;
  color: var(--text-main);
  margin-bottom: 8px;
}

.password-eye {
  color: var(--text-secondary);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}

.password-eye:hover {
  color: var(--primary);
}

.field-error {
  color: var(--error);
  font-size: 12px;
  margin-top: 6px;
  padding-left: 2px;
}

.form-actions {
  margin-bottom: 20px;
}

.register-btn {
  border-radius: 12px !important;
  background: var(--primary) !important;
  border-color: var(--primary) !important;
  font-weight: 600 !important;
  font-size: 16px !important;
  height: 48px !important;
  color: #fff !important;
}

.register-btn:hover {
  background: var(--primary-hover) !important;
}

.global-error {
  background: #FDECE0;
  border: 1px solid #F5C99A;
  color: #C07B5D;
  border-radius: 10px;
  padding: 10px 14px;
  font-size: 13px;
  margin-bottom: 20px;
  text-align: center;
}

.login-footer {
  margin-top: 20px;
  text-align: center;
  color: var(--text-secondary);
  font-size: 14px;
}

.footer-text {
  color: var(--text-secondary);
}

.login-link {
  color: var(--primary) !important;
  font-weight: 600 !important;
  padding: 0 !important;
  font-size: 14px !important;
}

.login-link:hover {
  color: var(--primary-hover) !important;
}

/* 响应式 */
@media (max-width: 500px) {
  .register-card {
    padding: 32px 16px;
  }
}
</style>
