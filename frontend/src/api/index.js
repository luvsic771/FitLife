import axios from 'axios'
import { ElMessage } from 'element-plus'
import { clearAuth } from '@/utils/auth'

const request = axios.create({
  baseURL: '/api',
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json',
  },
})

// 标记是否已在处理 401，避免多个并发请求重复触发跳转和提示
let isHandling401 = false

request.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = token
    }
    return config
  },
  (error) => {
    return Promise.reject(error)
  }
)

request.interceptors.response.use(
  (response) => {
    return response.data
  },
  (error) => {
    if (error.response) {
      const { status } = error.response

      if (status === 401) {
        // 清除认证信息
        clearAuth()

        // 只处理一次 401，避免并发请求触发重复跳转和提示
        if (!isHandling401) {
          isHandling401 = true
          ElMessage.error('登录已过期，请重新登录')
          // 使用 router 替代 window.location，避免整页刷新导致的状态丢失
          // 这里通过设置 location 做统一入口，router 守卫会处理后续跳转逻辑
          window.location.href = '/login'
        }
        return Promise.reject(error)
      }

      ElMessage.error(error.response.data?.message || '请求失败')
    } else {
      ElMessage.error('网络连接失败')
    }
    return Promise.reject(error)
  }
)

export default request
