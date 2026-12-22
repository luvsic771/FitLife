<template>
  <div class="login-page">
    <!-- 左侧品牌展示区 -->
    <div class="brand-panel">
      <div class="brand-content">
        <div class="brand-logo">
          <el-icon><Histogram /></el-icon>
          <span class="brand-name">FitLife</span>
        </div>
        <h2 class="brand-title">健康从每一次训练开始</h2>
        <p class="brand-desc">
          记录训练数据、制定健身计划、追踪目标进度。
          让FitLife陪伴你每一步成长。
        </p>
        <div class="brand-features">
          <div class="feature-item">
            <span class="feature-dot"></span>
            <span>训练记录智能记录</span>
          </div>
          <div class="feature-item">
            <span class="feature-dot"></span>
            <span>健身目标进度追踪</span>
          </div>
          <div class="feature-item">
            <span class="feature-dot"></span>
            <span>专业数据分析图表</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 右侧登录表单区 -->
    <div class="form-panel">
      <div class="form-wrapper">
        <div class="form-header">
          <div class="form-logo">
            <el-icon size="24"><Histogram /></el-icon>
            <span class="brand-name-sm">FitLife</span>
          </div>
          <h2 class="form-title">欢迎回来</h2>
          <p class="form-subtitle">请输入账号和密码登录</p>
        </div>

        <el-form
          :model="form"
          :rules="rules"
          ref="formRef"
          label-position="top"
          class="login-form"
          @submit.native.prevent="handleLogin"
        >
          <el-form-item prop="username" class="username-item">
            <label class="field-label">账号</label>
            <el-input
              v-model="form.username"
              placeholder="请输入账号"
              prefix-icon="User"
              clearable
              @keyup.enter.native="handleLogin"
            />
            <div v-if="formErrors.username" class="field-error">{{ formErrors.username }}</div>
          </el-form-item>

          <el-form-item prop="password" class="password-item">
            <label class="field-label">密码</label>
            <el-input
              v-model="form.password"
              :type="passwordVisible ? 'text' : 'password'"
              placeholder="请输入密码"
              prefix-icon="Lock"
              @keyup.enter="handleLogin"
            >
              <template #suffix>
                <span class="password-eye" @click.stop="togglePasswordVisibility">
                  <el-icon :size="16" :name="passwordVisible ? 'View' : 'EyeOpen'" />
                </span>
              </template>
            </el-input>
            <div v-if="formErrors.password" class="field-error">{{ formErrors.password }}</div>
          </el-form-item>

          <div class="form-actions">
            <el-checkbox v-model="form.rememberMe" class="remember-checkbox">
              记住账号
            </el-checkbox>
            <a href="javascript:void(0);" @click.prevent="handleForgotPassword" class="forgot-link">忘记密码？</a>
          </div>

          <el-form-item>
            <el-button
              type="primary"
              :loading="loginLoading"
              @click="handleLogin"
              style="width: 100%"
              class="login-btn"
            >
              {{ loginLoading ? '正在登录...' : '登录' }}
            </el-button>
          </el-form-item>

          <div class="global-error" v-if="globalError" role="alert">{{ globalError }}</div>
        </el-form>

        <div class="register-footer">
          <span class="footer-text">还没有账号？</span>
          <el-button text @click="goToRegister" class="register-link">立即注册</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/api/index'
import { useRouter } from 'vue-router'
import { clearAuth, isFirstLogin } from '@/utils/auth'

export default {
  setup() {
    const router = useRouter()
    const formRef = ref()
    const form = reactive({
      username: '',
      password: '',
      rememberMe: false,
    })
    const passwordVisible = ref(false)
    const loginLoading = ref(false)
    const globalError = ref('')
    const formErrors = reactive({
      username: '',
      password: '',
    })

    // 读取注册成功后预填的账号，或“记住账号”保存的账号
    onMounted(() => {
      const prefill = localStorage.getItem('fitlife_prefill_username')
      if (prefill) {
        form.username = prefill
        localStorage.removeItem('fitlife_prefill_username')
      } else {
        const remembered = localStorage.getItem('fitlife_remember_username')
        if (remembered) {
          form.username = remembered
          form.rememberMe = true
        }
      }
    })

    // 取消勾选“记住账号”时，清除已保存的账号
    watch(() => form.rememberMe, (checked) => {
      if (!checked) {
        localStorage.removeItem('fitlife_remember_username')
      }
    })

    const togglePasswordVisibility = () => {
      passwordVisible.value = !passwordVisible.value
    }

    const clearErrors = () => {
      globalError.value = ''
      formErrors.username = ''
      formErrors.password = ''
    }

    const rules = {
      username: [
        { required: true, message: '请输入账号', trigger: 'blur' },
      ],
      password: [
        { required: true, message: '请输入密码', trigger: 'blur' },
      ],
    }

    const validateForm = () => {
      return new Promise((resolve, reject) => {
        formRef.value.validate((valid) => {
          if (valid) resolve()
          else reject(new Error('validation failed'))
        })
      })
    }

    const handleLogin = async () => {
      clearErrors()
      try {
        await validateForm()
      } catch {
        return
      }

      loginLoading.value = true
      // 清理可能残留的旧登录态，避免旧 token 影响本次登录
      clearAuth()
      try {
        const res = await request.post('/user/login', {
          username: form.username,
          password: form.password,
        })
        if (res.code === 200 && res.data && res.data.token) {
          localStorage.setItem('token', res.data.token)
          localStorage.setItem('user', JSON.stringify(res.data.user))
          if (form.rememberMe) {
            localStorage.setItem('fitlife_remember_username', form.username)
          } else {
            localStorage.removeItem('fitlife_remember_username')
          }
          ElMessage.success('登录成功')
          // 首次登录用户进入引导流程，已有用户直接进入首页
          if (isFirstLogin()) {
            router.push('/onboarding')
          } else {
            router.push('/')
          }
        } else {
          // 后端业务失败以 HTTP 200 + Result.code 返回，必须显式提示，不能静默忽略
          const message = res.message || '账号或密码不正确，请检查后重试'
          globalError.value = message
          ElMessage.error(message)
        }
      } catch (error) {
        // 后端统一错误提示已由拦截器 ElMessage 处理，这里只记录全局错误用于 UI 反馈
        if (error.response) {
          const data = error.response.data
          globalError.value = (data && data.message) || '账号或密码不正确，请检查后重试'
        } else {
          globalError.value = '网络连接异常，请稍后重试'
        }
      } finally {
        loginLoading.value = false
      }
    }

    const goToRegister = () => {
      router.push('/register')
    }

    const handleForgotPassword = () => {
      ElMessage.info('如需找回密码，请联系管理员')
    }

    return {
      form,
      formRef,
      rules,
      passwordVisible,
      passwordToggle: togglePasswordVisibility,
      loginLoading,
      globalError,
      formErrors,
      handleLogin,
      goToRegister,
      handleForgotPassword,
    }
  },
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  background: var(--bg-color);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  position: relative;
  overflow: hidden;
}

.login-page::before {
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

.brand-panel {
  position: relative;
  z-index: 1;
  width: 420px;
  height: 560px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
  box-sizing: border-box;
}

.brand-content {
  text-align: center;
  max-width: 300px;
}

.brand-logo {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-bottom: 24px;
}

.brand-name {
  font-size: 26px;
  font-weight: 800;
  color: var(--primary);
}

.brand-title {
  font-size: 22px;
  font-weight: 700;
  color: var(--text-main);
  margin: 0 0 12px 0;
}

.brand-desc {
  font-size: 14px;
  color: var(--text-secondary);
  line-height: 1.6;
  margin: 0 0 28px 0;
}

.brand-features {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: center;
}

.feature-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--text-secondary);
}

.feature-dot {
  width: 6px;
  height: 6px;
  background: var(--primary);
  border-radius: 50%;
}

.form-panel {
  position: relative;
  z-index: 1;
  width: 420px;
  padding: 40px 24px;
  box-sizing: border-box;
}

.form-wrapper {
  background: var(--card-bg);
  border-radius: 24px;
  border: 1px solid var(--border);
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.06);
  padding: 40px 32px;
  width: 100%;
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

.login-form {
  margin-bottom: 20px;
}

.field-error {
  color: var(--error);
  font-size: 12px;
  margin-top: 6px;
  padding-left: 2px;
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

.form-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
  font-size: 13px;
}

.remember-checkbox {
  color: var(--text-secondary) !important;
}

.forgot-link {
  color: var(--primary);
  text-decoration: none;
  font-weight: 500;
}

.forgot-link:hover {
  text-decoration: underline;
  color: var(--primary-hover);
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

.login-btn {
  border-radius: 12px !important;
  background: var(--primary) !important;
  border-color: var(--primary) !important;
  font-weight: 600 !important;
  font-size: 16px !important;
  height: 48px !important;
  color: #fff !important;
}

.login-btn:hover {
  background: var(--primary-hover) !important;
}

.register-footer {
  margin-top: 24px;
  text-align: center;
  color: var(--text-secondary);
  font-size: 14px;
}

.footer-text {
  color: var(--text-secondary);
}

.register-link {
  color: var(--primary) !important;
  font-weight: 600 !important;
  padding: 0 !important;
  font-size: 14px !important;
}

.register-link:hover {
  color: var(--primary-hover) !important;
}

/* 响应式：窄屏下隐藏左侧品牌面板，改为单列 */
@media (max-width: 900px) {
  .login-page {
    padding: 24px 16px;
  }
  .brand-panel {
    display: none;
  }
  .form-panel {
    width: 100%;
    padding: 24px 0;
  }
  .form-wrapper {
    padding: 32px 24px;
  }
}
</style>
