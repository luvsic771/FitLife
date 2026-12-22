import { createRouter, createWebHistory } from 'vue-router'
import { isLoggedIn, isFirstLogin } from '@/utils/auth'

const routes = [
  { path: '/login', name: 'Login', component: () => import('@/views/Login.vue') },
  { path: '/register', name: 'Register', component: () => import('@/views/Register.vue') },
  { path: '/onboarding', name: 'Onboarding', component: () => import('@/views/Onboarding.vue') },
  {
    path: '/',
    name: 'Layout',
    component: () => import('@/views/Layout.vue'),
    redirect: '/today',
    children: [
      { path: 'today', name: 'Today', component: () => import('@/views/Today.vue'), meta: { title: '今日训练' } },
      {
        path: 'plan',
        component: () => import('@/views/TrainingPlan.vue'),
        redirect: '/plan/schedules',
        children: [
          { path: 'schedules', name: 'PlanSchedules', component: () => import('@/views/TrainingScheduleList.vue'), meta: { title: '训练计划' } },
          { path: 'schedules/create', name: 'PlanScheduleCreate', component: () => import('@/views/TrainingScheduleCreate.vue'), meta: { title: '新建安排' } },
          { path: 'schedules/:id/edit', name: 'PlanScheduleEdit', component: () => import('@/views/TrainingScheduleEdit.vue'), meta: { title: '编辑安排' } },
          { path: 'schedules/:id', name: 'PlanScheduleDetail', component: () => import('@/views/TrainingScheduleDetail.vue'), meta: { title: '安排详情' } },
          { path: 'templates', name: 'PlanTemplates', component: () => import('@/views/TrainingTemplates.vue'), meta: { title: '训练模板' } },
        ],
      },
      { path: 'calendar', name: 'Calendar', component: () => import('@/views/CalendarMonth.vue'), meta: { title: '训练日历' } },
      {
        path: 'data',
        component: () => import('@/views/DataCenter.vue'),
        redirect: '/data/history',
        children: [
          { path: 'history', name: 'DataHistory', component: () => import('@/views/TrainingSessionList.vue'), meta: { title: '训练历史' } },
          { path: 'statistics', name: 'DataStatistics', component: () => import('@/views/Statistics.vue'), meta: { title: '数据统计' } },
          { path: 'goals', name: 'DataGoals', component: () => import('@/views/Goals.vue'), meta: { title: '健身目标' } },
          { path: 'body', name: 'DataBody', component: () => import('@/views/BodyData.vue'), meta: { title: '身体数据' } },
        ],
      },
      { path: 'training-execution/:sessionId?', name: 'TrainingExecution', component: () => import('@/views/TrainingExecution.vue'), meta: { title: '训练执行' } },
      { path: 'profile', name: 'Profile', component: () => import('@/views/Profile.vue'), meta: { title: '个人资料' } },
      { path: 'settings', name: 'Settings', component: () => import('@/views/Settings.vue'), meta: { title: '系统设置' } },
      { path: 'dashboard', redirect: '/today' },
      { path: 'training-schedule', redirect: '/plan/schedules' },
      { path: 'training-schedule/create', redirect: '/plan/schedules/create' },
      { path: 'training-schedule/edit/:id', redirect: to => `/plan/schedules/${to.params.id}/edit` },
      { path: 'training-schedule/:id', redirect: to => `/plan/schedules/${to.params.id}` },
      { path: 'templates', redirect: '/plan/templates' },
      { path: 'training-calendar', redirect: '/calendar' },
      { path: 'training-sessions', redirect: '/data/history' },
      { path: 'records', redirect: '/data/history' },
      { path: 'goals', redirect: '/data/goals' },
      { path: 'statistics', redirect: '/data/statistics' },
      { path: 'actions', redirect: '/plan/schedules' },
    ],
  },
]

const router = createRouter({ history: createWebHistory(), routes })
router.beforeEach((to, from, next) => {
  const loggedIn = isLoggedIn()
  const firstLogin = isFirstLogin()
  if (!loggedIn && to.path !== '/login' && to.path !== '/register') return next('/login')
  if (loggedIn && (to.path === '/login' || to.path === '/register')) return next('/')
  if (firstLogin && to.path !== '/onboarding') return next('/onboarding')
  next()
})
export default router
