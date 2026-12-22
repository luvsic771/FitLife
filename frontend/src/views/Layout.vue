<template>
  <el-container style="height: 100vh">
    <!-- 左侧导航栏：白色侧边栏，顶部品牌 Logo，底部品牌宣传区 -->
    <el-aside width="260px" class="sidebar">
      <div class="logo">
        <el-icon size="24"><Histogram /></el-icon>
        <span class="brand-name">FitLife</span>
      </div>
      <el-menu
        :default-active="activeMenu"
        router
        background-color="transparent"
        text-color="var(--text-secondary)"
        active-text-color="var(--primary)"
      >
        <el-menu-item index="/today">
          <el-icon><DataLine /></el-icon>
          <span>今日训练</span>
        </el-menu-item>
        <el-menu-item index="/plan/schedules">
          <el-icon><Document /></el-icon>
          <span>训练计划</span>
        </el-menu-item>
        <el-menu-item index="/calendar">
          <el-icon><Calendar /></el-icon>
          <span>训练日历</span>
        </el-menu-item>
        <el-menu-item index="/data/history">
          <el-icon><DataAnalysis /></el-icon>
          <span>训练数据</span>
        </el-menu-item>
      </el-menu>
      <div class="sidebar-bottom">
        <div class="side-action" @click="$router.push('/profile')"><el-icon><User /></el-icon><span>个人资料</span></div>
        <div class="side-action" @click="$router.push('/settings')"><el-icon><Setting /></el-icon><span>系统设置</span></div>
        <div class="side-action" @click="handleLogout"><el-icon><SwitchButton /></el-icon><span>退出登录</span></div>
      </div>
    </el-aside>

    <el-container>
      <!-- 顶部区域：页面标题 + 用户头像与下拉菜单 -->
      <el-header class="header">
        <div class="header-left">
          <h1 class="header-title">{{ $route.meta.title || 'FitLife 首页' }}</h1>
        </div>
        <div class="header-right">
          <el-dropdown>
            <span class="user-info">
              <el-avatar :size="36" :src="userAvatar" />
              <span class="user-name">{{ userName }}</span>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item @click="$router.push('/profile')">
                  个人中心
                </el-dropdown-item>
                <el-divider />
                <el-dropdown-item @click="handleLogout">
                  退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <!-- 主内容区域：纯白背景 -->
      <el-main class="main">
        <router-view />
      </el-main>
      <div v-if="activeSession" class="active-session-bar">
        <div class="as-left">
          <el-icon><Timer /></el-icon>
          <span class="as-name">{{ activeSession.scheduleName || '自由训练' }}</span>
          <el-tag size="small" :type="activeSession.status === 3 ? 'warning' : 'success'">{{ activeSession.statusLabel }}</el-tag>
          <span class="as-time">{{ formatDuration(activeSession) }}</span>
        </div>
        <div class="as-actions">
          <el-button size="small" @click="$router.push('/training-execution/' + activeSession.id)">返回训练</el-button>
          <el-button v-if="activeSession.status === 0" size="small" @click="pauseActive">暂停</el-button>
          <el-button v-else size="small" type="primary" @click="resumeActive">继续</el-button>
        </div>
      </div>
    </el-container>

    <!-- 退出登录确认弹窗 -->
    <el-dialog v-model="logoutDialogVisible" title="确认退出" width="420px">
      <div class="logout-dialog-content">
        <p>确定要退出当前账号吗？</p>
        <p class="hint">退出后将清除登录状态，需要重新登录才能继续使用。</p>
      </div>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="logoutDialogVisible = false">取消</el-button>
          <el-button type="primary" @click="confirmLogout">退出登录</el-button>
        </span>
      </template>
    </el-dialog>
  </el-container>
</template>

<script>
import { computed, ref, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElNotification } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { clearAuth, getUser } from '@/utils/auth'
import request from '@/api'

export default {
  name: 'Layout',
  setup() {
    const router = useRouter()
    const route = useRoute()
    const logoutDialogVisible = ref(false)
    const activeSession = ref(null)
    let timer = null
    const loadActive = async () => {
      try { const res = await request.get('/training-sessions/active'); if (res.code === 200) activeSession.value = res.data ? (res.data.session || res.data) : null } catch (e) { activeSession.value = null }
    }
    const pauseActive = async () => { if (!activeSession.value) return; await request.post('/training-sessions/' + activeSession.value.id + '/pause'); loadActive() }
    const resumeActive = async () => { if (!activeSession.value) return; await request.post('/training-sessions/' + activeSession.value.id + '/resume'); loadActive() }
    const formatDuration = (s) => {
      const sec = s.durationSeconds || 0
      const h = Math.floor(sec / 3600), m = Math.floor((sec % 3600) / 60)
      return h > 0 ? h + '小时' + m + '分' : m + '分钟'
    }
    const loadDue = async () => {
      try {
        const res = await request.get('/reminders/due')
        for (const r of (res.data || [])) {
          const seen = localStorage.getItem('reminder_notified_' + r.id)
          if (seen) continue
          const msg = r.title || '训练提醒'
          if (r.priority === 1) ElNotification({ title: '重要训练提醒', message: msg, type: 'warning', duration: 0, position: 'bottom-right' })
          else ElMessage({ message: msg, type: 'info', duration: 4000 })
          localStorage.setItem('reminder_notified_' + r.id, '1')
          await request.post('/reminders/' + r.id + '/notified')
        }
      } catch (e) {}
    }
    onMounted(() => { loadActive(); loadDue(); timer = setInterval(loadActive, 60000) })
    onUnmounted(() => { if (timer) clearInterval(timer) })

    const user = computed(() => getUser())
    const userName = computed(() => user.value.nickname || '用户')
    const userAvatar = computed(() => user.value.avatar || '')

    // 详情 / 编辑 / 执行页也保持对应一级菜单高亮
    const activeMenu = computed(() => {
      const path = route.path
      if (path.startsWith('/training-execution')) return '/today'
      if (path.startsWith('/plan')) return '/plan/schedules'
      if (path.startsWith('/calendar')) return '/calendar'
      if (path.startsWith('/data')) return '/data/history'
      if (path.startsWith('/profile')) return '/profile'
      if (path.startsWith('/settings')) return '/settings'
      return path
    })

    const handleLogout = () => {
      logoutDialogVisible.value = true
    }

    const confirmLogout = () => {
      clearAuth()
      logoutDialogVisible.value = false
      ElMessage.success('已退出登录')
      router.push('/login')
    }

    return { userName, userAvatar, activeMenu, logoutDialogVisible, handleLogout, confirmLogout, activeSession, pauseActive, resumeActive, formatDuration }
  },
}
</script>

<style scoped>
.sidebar {
  background: var(--card-bg) !important;
  border-right: none !important;
  display: flex !important;
  flex-direction: column !important;
}

.el-menu {
  background: transparent !important;
  border-right: none !important;
  flex: 1 !important;
}

.el-menu-item {
  color: var(--text-secondary) !important;
  height: 56px !important;
  line-height: 56px !important;
  border-radius: 0 16px 16px 0 !important;
  margin: 6px 18px !important;
  font-size: 15px !important;
  font-weight: 500 !important;
  transition: all 0.2s ease !important;
}

.el-menu-item i {
  font-size: 18px !important;
  width: 20px !important;
  text-align: center !important;
}

.el-menu-item:hover {
  background: var(--primary-light) !important;
  color: var(--primary) !important;
}

.el-menu-item.is-active {
  background: var(--primary-light) !important;
  color: var(--primary) !important;
  border-left: 3px solid var(--primary) !important;
}

.logo {
  height: 72px;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  padding: 0 24px !important;
  color: var(--primary);
  font-size: 24px;
  font-weight: 800;
  gap: 10px;
  border-bottom: 1px solid var(--border);
}

.header {
  background: transparent !important;
  border-bottom: none !important;
  height: 64px !important;
  padding: 0 32px !important;
  display: flex !important;
  align-items: center !important;
  justify-content: space-between !important;
}

.header-title {
  font-size: 22px;
  font-weight: 700;
  color: var(--text-main);
  margin: 0 !important;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 12px;
  cursor: pointer;
}

.user-name {
  font-size: 14px;
  color: var(--text-main);
  font-weight: 500;
}

.main {
  background: #FFFFFF !important;
  min-height: calc(100vh - 64px);
  padding: 32px 48px;
}

.logout-dialog-content {
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 14px;
  color: var(--text-main);
}

.logout-dialog-content .hint {
  color: var(--text-secondary);
  font-size: 13px;
  margin-top: 4px;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 8px;
}

.sidebar-footer {
  margin-top: auto !important;
  padding: 24px !important;
  border-top: 1px solid var(--border);
}

.footer-text {
  font-size: 18px;
  font-weight: 800;
  color: var(--primary);
  margin: 0 0 4px 0 !important;
}

.footer-desc {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 0 !important;
}
</style>
<style scoped>
.sidebar-bottom { padding: 10px 18px 18px; border-top: 1px solid #f1f5f9; display: flex; flex-direction: column; gap: 4px; }
.side-action { display: flex; align-items: center; gap: 10px; padding: 9px 10px; border-radius: 8px; color: #4b5563; cursor: pointer; font-size: 14px; }
.side-action:hover { background: #f0fdf4; color: #16a34a; }
.active-session-bar { position: fixed; right: 24px; bottom: 24px; z-index: 2000; background: #fff; border: 1px solid #bbf7d0; box-shadow: 0 12px 30px rgba(22,163,74,.18); border-radius: 14px; padding: 12px 16px; display: flex; align-items: center; gap: 20px; }
.as-left { display: flex; align-items: center; gap: 10px; }
.as-name { font-weight: 600; color: #14532d; }
.as-time { color: #6b7280; font-size: 13px; }
.as-actions { display: flex; gap: 8px; }

</style>
