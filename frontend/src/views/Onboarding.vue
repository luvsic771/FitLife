<template>
  <div class="onboarding-page">
    <div class="onboarding-card">
      <!-- 顶部品牌 -->
      <div class="brand-header">
        <div class="brand-logo">
          <el-icon size="24"><Histogram /></el-icon>
          <span class="brand-name">FitLife</span>
        </div>
        <h2 class="brand-title">欢迎加入 FitLife</h2>
        <p class="brand-subtitle">让我们了解您的基础情况，为您制定更合适的训练计划</p>
      </div>

      <!-- 步骤进度条 -->
      <div class="progress-container">
        <el-steps :active="activeStep" finish-status="success" align-center class="onboarding-steps">
          <el-step title="基础身体资料" />
          <el-step title="健身目标" />
          <el-step title="训练习惯" />
        </el-steps>
      </div>

      <!-- 步骤内容 -->
      <transition name="slide-fade" mode="out-in">
        <div :key="activeStep" class="step-content">
          <!-- 第一步：基础身体资料 -->
          <div v-if="activeStep === 0" class="step">
            <h3 class="step-title">第一步：基础身体资料</h3>
            <p class="step-desc">请填写您的身高、体重和年龄，帮助我们更好地了解您。</p>

            <el-form :model="form" ref="formRef" label-position="top" class="onboarding-form">
              <el-form-item prop="height" class="input-item">
                <label class="field-label">身高 (cm)</label>
                <el-input-number v-model="form.height" :min="100" :max="250" :step="0.5" />
                <div v-if="errors.height" class="field-error">{{ errors.height }}</div>
              </el-form-item>
              <el-form-item prop="weight" class="input-item">
                <label class="field-label">体重 (kg)</label>
                <el-input-number v-model="form.weight" :min="30" :max="200" :step="0.5" />
                <div v-if="errors.weight" class="field-error">{{ errors.weight }}</div>
              </el-form-item>
              <el-form-item prop="age" class="input-item">
                <label class="field-label">年龄</label>
                <el-input-number v-model="form.age" :min="10" :max="100" />
                <div v-if="errors.age" class="field-error">{{ errors.age }}</div>
              </el-form-item>
            </el-form>
          </div>

          <!-- 第二步：健身目标 -->
          <div v-else-if="activeStep === 1" class="step">
            <h3 class="step-title">第二步：健身目标</h3>
            <p class="step-desc">您希望通过健身达成什么目标？</p>

            <div class="goal-options">
              <el-button
                v-for="goal in goalOptions"
                :key="goal.value"
                :class="{ selected: selectedGoal === goal.value }"
                type="primary"
                plain
                @click="selectGoal(goal.value)"
                class="goal-btn"
              >
                <span class="goal-name">{{ goal.label }}</span>
                <span class="goal-desc-text">{{ goal.desc }}</span>
              </el-button>
            </div>
            <div v-if="errors.goalType" class="field-error">{{ errors.goalType }}</div>
          </div>

          <!-- 第三步：训练习惯 -->
          <div v-else-if="activeStep === 2" class="step">
            <h3 class="step-title">第三步：训练习惯</h3>
            <p class="step-desc">请告诉我们您的训练经验和习惯，帮助我们制定更合理的计划。</p>

            <el-form :model="form" ref="formRef" label-position="top" class="onboarding-form">
              <el-form-item prop="experience" class="input-item">
                <label class="field-label">训练经验</label>
                <el-select v-model="form.experience" placeholder="请选择训练经验">
                  <el-option label="初学者（很少或从未训练过）" value="初学者" />
                  <el-option label="爱好者（偶尔训练）" value="爱好者" />
                  <el-option label="进阶者（有规律训练）" value="进阶者" />
                  <el-option label="专业者（长期系统训练）" value="专业者" />
                </el-select>
                <div v-if="errors.experience" class="field-error">{{ errors.experience }}</div>
              </el-form-item>
              <el-form-item prop="frequency" class="input-item">
                <label class="field-label">每周训练频率</label>
                <el-select v-model="form.frequency" placeholder="请选择每周训练次数">
                  <el-option label="每周 1-2 次" value="1-2" />
                  <el-option label="每周 3-4 次" value="3-4" />
                  <el-option label="每周 5 次以上" value="5+" />
                </el-select>
                <div v-if="errors.frequency" class="field-error">{{ errors.frequency }}</div>
              </el-form-item>
              <el-form-item prop="duration" class="input-item">
                <label class="field-label">每次训练时长</label>
                <el-select v-model="form.duration" placeholder="请选择每次训练时长">
                  <el-option label="30 分钟以内" value="30" />
                  <el-option label="30-60 分钟" value="60" />
                  <el-option label="60-90 分钟" value="90" />
                  <el-option label="90 分钟以上" value="90+" />
                </el-select>
                <div v-if="errors.duration" class="field-error">{{ errors.duration }}</div>
              </el-form-item>
            </el-form>
          </div>
        </div>
      </transition>

      <!-- 底部按钮 -->
      <div class="footer-actions">
        <el-button v-if="activeStep > 0" text native-type="button" @click="prevStep" class="prev-btn">上一步</el-button>
        <el-button
          v-if="activeStep < totalSteps - 1"
          type="primary"
          native-type="button"
          @click="nextStep"
          class="next-btn"
        >
          下一步
        </el-button>
        <el-button
          v-else
          type="primary"
          native-type="button"
          @click="completeOnboarding"
          class="finish-btn"
        >
          完成并进入首页
        </el-button>
        <el-button v-if="activeStep > 0" text native-type="button" @click="skipOnboarding" class="skip-link">跳过引导</el-button>
      </div>

      <div class="skip-hint" v-if="activeStep === 0">
        <el-button text native-type="button" @click="skipOnboarding" class="skip-link">跳过引导，稍后在个人中心完善</el-button>
      </div>
    </div>
  </div>
</template>

<script>
import { ref, reactive, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/api/index'
import { saveAuth, markOnboardingCompleted } from '@/utils/auth'

export default {
  setup() {
    const totalSteps = 3
    const activeStep = ref(0)
    const form = reactive({
      height: '',
      weight: '',
      age: '',
      goalType: '',
      experience: '',
      frequency: '',
      duration: '',
    })
    const selectedGoal = ref('')
    const errors = reactive({
      height: '',
      weight: '',
      age: '',
      goalType: '',
      experience: '',
      frequency: '',
      duration: '',
    })

    const goalOptions = [
      { value: 'muscle', label: '增肌', desc: '增加肌肉量，塑造体型' },
      { value: 'fat_loss', label: '减脂', desc: '降低体脂，塑造线条' },
      { value: 'maintain', label: '保持健康', desc: '维持体能，改善体质' },
      { value: 'performance', label: '提升体能', desc: '增强力量与耐力' },
    ]

    const selectGoal = (value) => {
      selectedGoal.value = value
      form.goalType = value
      errors.goalType = ''
    }

    const prevStep = () => {
      console.log('[Onboarding] prevStep called, activeStep before:', activeStep.value)
      if (activeStep > 0) activeStep.value--
      console.log('[Onboarding] prevStep: activeStep after:', activeStep.value)
    }

    const nextStep = async () => {
      console.log('[Onboarding] nextStep called, activeStep:', activeStep.value)
      // 验证当前步骤
      if (activeStep === 0) {
        if (!form.height || form.height < 100 || form.height > 250) {
          errors.height = '请输入有效的身高（100-250 cm）'
          return
        }
        if (!form.weight || form.weight < 30 || form.weight > 200) {
          errors.weight = '请输入有效的体重（30-200 kg）'
          return
        }
        if (!form.age || form.age < 10 || form.age > 100) {
          errors.age = '请输入有效的年龄（10-100 岁）'
          return
        }
      } else if (activeStep === 1) {
        if (!selectedGoal.value) {
          errors.goalType = '请选择一个健身目标'
          return
        }
      } else if (activeStep === 2) {
        if (!form.experience) {
          errors.experience = '请选择训练经验'
          return
        }
        if (!form.frequency) {
          errors.frequency = '请选择每周训练频率'
          return
        }
        if (!form.duration) {
          errors.duration = '请选择每次训练时长'
          return
        }
      }

      if (activeStep < totalSteps - 1) {
        activeStep.value++
      }
      console.log('[Onboarding] nextStep: activeStep after:', activeStep.value)
    }

    const completeOnboarding = async () => {
      console.log('[Onboarding] completeOnboarding called')
      // 最后一步验证
      if (!form.experience || !form.frequency || !form.duration) {
        if (!form.experience) errors.experience = '请选择训练经验'
        if (!form.frequency) errors.frequency = '请选择每周训练频率'
        if (!form.duration) errors.duration = '请选择每次训练时长'
        return
      }

      // 将身体资料保存到后端（复用 /user/profile 接口）
      try {
        const profileData = {}
        if (form.height) profileData.height = Number(form.height)
        if (form.weight) profileData.weight = Number(form.weight)
        if (form.age) profileData.age = Number(form.age)

        if (Object.keys(profileData).length > 0) {
          await request.put('/user/profile', profileData)
        }
      } catch (err) {
        // 保存失败不阻断引导完成，仅提示
        console.warn('保存身体资料失败:', err.message)
      }

      // 标记引导完成（localStorage，避免已有用户反复进入）
      markOnboardingCompleted()

      ElMessage.success('引导完成！欢迎使用 FitLife')
      // 页面刷新后路由守卫会将已完成引导的用户正常放行
      window.location.reload()
    }

    const skipOnboarding = () => {
      console.log('[Onboarding] skipOnboarding called')
      markOnboardingCompleted()
      ElMessage.success('已跳过引导，可在个人中心随时完善资料')
      window.location.reload()
    }

    watch(() => activeStep.value, () => {
      // 步骤切换时清除当前步骤的错误
      Object.keys(errors).forEach((key) => {
        errors[key] = ''
      })
    })

    return {
      activeStep,
      totalSteps,
      form,
      errors,
      goalOptions,
      selectedGoal,
      prevStep,
      nextStep,
      selectGoal,
      completeOnboarding,
      skipOnboarding,
    }
  },
}
</script>

<style scoped>
.onboarding-page {
  min-height: 100vh;
  background: var(--bg-color);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 24px;
}

.onboarding-card {
  width: 100%;
  max-width: 560px;
  background: var(--card-bg);
  border-radius: 24px;
  padding: 40px 32px;
  box-shadow: var(--shadow-md);
  box-sizing: border-box;
}

.brand-header {
  text-align: center;
  margin-bottom: 32px;
}

.brand-logo {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  margin-bottom: 16px;
}

.brand-name {
  font-size: 22px;
  font-weight: 800;
  color: var(--primary);
}

.brand-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-main);
  margin: 0 0 8px 0;
}

.brand-subtitle {
  font-size: 14px;
  color: var(--text-secondary);
  margin: 0;
}

.progress-container {
  margin-bottom: 32px;
}

.onboarding-steps .el-step__title {
  font-size: 14px !important;
  color: var(--text-secondary) !important;
  font-weight: 500 !important;
}

.onboarding-steps .el-step__head.is-finish .el-step__title,
.onboarding-steps .el-step__head.is-process .el-step__title {
  color: var(--primary) !important;
  font-weight: 600 !important;
}

.step-content {
  min-height: 320px;
}

.step {
  animation: fadeIn 0.3s ease;
}

.step-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--text-main);
  margin: 0 0 8px 0;
}

.step-desc {
  font-size: 14px;
  color: var(--text-secondary);
  margin: 0 0 24px 0;
}

.onboarding-form .input-item {
  margin-bottom: 20px !important;
}

.field-label {
  display: block;
  font-size: 14px;
  font-weight: 500;
  color: var(--text-main);
  margin-bottom: 8px;
}

.field-error {
  color: var(--error);
  font-size: 12px;
  margin-top: 6px;
}

.goal-options {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 12px;
}

.goal-btn {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  padding: 16px 16px;
  height: auto;
  min-height: 80px;
  border-radius: 12px !important;
  font-size: 14px !important;
  position: relative;
  overflow: hidden;
}

.goal-btn.selected {
  background: var(--primary-light) !important;
  border-color: var(--primary) !important;
  color: var(--primary) !important;
}

.goal-name {
  font-weight: 600;
  font-size: 16px;
  color: var(--text-main);
}

.goal-btn.selected .goal-name {
  color: var(--primary) !important;
}

.goal-desc-text {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
}

.goal-btn.selected .goal-desc-text {
  color: var(--primary) !important;
}

.footer-actions {
  margin-top: 32px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.prev-btn {
  color: var(--text-secondary) !important;
}

.skip-link {
  color: var(--text-secondary) !important;
  font-size: 13px;
}

.skip-hint {
  margin-top: 16px;
  text-align: center;
}

.finish-btn {
  background: var(--primary) !important;
  border-color: var(--primary) !important;
  font-weight: 600 !important;
  height: 48px !important;
}

@keyframes fadeIn {
  from { opacity: 0; transform: translateY(10px); }
  to { opacity: 1; transform: translateY(0); }
}

/* 响应式 */
@media (max-width: 600px) {
  .onboarding-card {
    padding: 32px 20px;
  }
  .goal-options {
    grid-template-columns: 1fr;
  }
}
</style>
