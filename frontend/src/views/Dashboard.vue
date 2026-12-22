<template>
  <div class="dashboard-page">
    <div class="welcome-banner">
      <div class="welcome-content">
        <div class="welcome-text">
          <h2 class="welcome-greeting">你好，{{ userName }}！</h2>
          <p class="welcome-subtitle">{{ todayStatus }}</p>
        </div>
        <div class="welcome-actions">
          <el-button type="primary" @click="gotoPlans" class="btn-plan">开始训练</el-button>
          <el-button @click="gotoRecords" class="btn-record">查看训练记录</el-button>
        </div>
      </div>
      <div class="welcome-visual">
        <div class="visual-item visual-dumbbell"></div>
        <div class="visual-item visual-bottle"></div>
        <div class="visual-item visual-towel"></div>
      </div>
    </div>

    <div class="stats-row">
      <div class="stat-card stat-count">
        <div class="stat-icon stat-icon--orange"><el-icon size="20"><DataLine /></el-icon></div>
        <div class="stat-info">
          <div class="stat-value">{{ formatNumber(stats.totalRecords) }}</div>
          <div class="stat-label">累计训练次数</div>
        </div>
      </div>
      <div class="stat-card stat-volume">
        <div class="stat-icon stat-icon--green"><el-icon size="20"><Notebook /></el-icon></div>
        <div class="stat-info">
          <div class="stat-value">{{ formatVolume(volumeStats.totalVolume) }}</div>
          <div class="stat-label">累计训练量(kg)</div>
        </div>
      </div>
      <div class="stat-card stat-sets">
        <div class="stat-icon stat-icon--blue"><el-icon size="20"><Document /></el-icon></div>
        <div class="stat-info">
          <div class="stat-value">{{ formatDuration(volumeStats.validSets) }}</div>
          <div class="stat-label">累计训练组数</div>
        </div>
      </div>
      <div class="stat-card stat-completion">
        <div class="stat-icon stat-icon--orange"><el-icon size="20"><TrendCharts /></el-icon></div>
        <div class="stat-info">
          <div class="stat-value">{{ completionRate }}%</div>
          <div class="stat-label">计划完成率</div>
        </div>
      </div>
    </div>

    <div class="mid-row">
      <div class="chart-panel">
        <div class="panel-header">
          <span class="panel-title">训练数据分析</span>
          <div class="period-toggle">
            <el-button size="small" :class="{ active: period === 'week' }" @click="switchPeriod('week')">本周</el-button>
            <el-button size="small" :class="{ active: period === 'month' }" @click="switchPeriod('month')">本月</el-button>
          </div>
        </div>
        <div v-if="loading" class="chart-skeleton">
          <div class="skeleton-line" style="height: 8px; width: 60%; margin-bottom: 12px;"></div>
          <div class="skeleton-line" style="height: 8px; width: 80%; margin-bottom: 12px;"></div>
          <div class="skeleton-line" style="height: 8px; width: 40%;"></div>
        </div>
        <div v-else-if="trendData.length === 0" class="chart-empty">
          <p>暂无训练数据，去记录第一条训练吧</p>
        </div>
        <v-chart v-else class="chart" :option="trendOption" />
      </div>

      <div class="plan-panel">
        <div class="fit-card-title">每周训练活跃度</div>
        <div class="weekly-header">
          <el-button size="small" @click="goPrevWeek">上一周</el-button>
          <span class="weekly-range" v-if="weeklyActivity">{{ weeklyActivity.weekStart }} ~ {{ weeklyActivity.weekEnd }}</span>
          <el-button size="small" @click="goNextWeek">下一周</el-button>
        </div>
        <div class="weekly-days" v-if="weeklyActivity">
          <div v-for="d in weeklyActivity.dailyActivity" :key="d.date" :class="['weekly-day', { active: d.active }]">
            <div class="weekly-day-name">{{ d.dayOfWeek }}</div>
            <div class="weekly-day-num">{{ d.date.substring(8,10) }}</div>
            <div class="weekly-day-count">{{ d.active ? d.recordCount + '条' : '-' }}</div>
          </div>
        </div>
        <div v-else class="weekly-empty">加载中...</div>
        <div class="weekly-stats" v-if="weeklyActivity">
          <div class="weekly-stat">
            <div class="weekly-stat-val">{{ weeklyActivity.activeDays }}</div>
            <div class="weekly-stat-label">本周训练天数</div>
          </div>
          <div class="weekly-stat">
            <div class="weekly-stat-val">{{ weeklyActivity.recordCount }}</div>
            <div class="weekly-stat-label">本周训练记录数量</div>
          </div>
          <div class="weekly-stat">
            <div class="weekly-stat-val">{{ weeklyActivity.streakDays }}</div>
            <div class="weekly-stat-label">连续训练天数</div>
          </div>
        </div>
        <div class="weekly-tip" v-if="weeklyActivity && weeklyActivity.activeDays === 0">本周还没有训练记录，开始记录你的第一次训练吧</div>
      </div>
    </div>

    <div class="bento-grid">
      <div class="bento-item-wide goals-card">
        <div class="fit-card-title">健身目标</div>
        <div v-if="goals.length > 0" class="goals-list">
          <div class="goal-item" v-for="g in goals" :key="g.id">
            <div class="goal-info">
              <span class="goal-title">{{ g.title }}</span>
              <span class="goal-value">{{ g.currentValue }} / {{ g.targetValue }}</span>
            </div>
            <el-progress :percentage="goalProgress(g)" stroke-width="6" :color="g.status === 1 ? '#91A984' : '#FF8A00'" />
          </div>
        </div>
        <div v-else class="empty-state compact">
          <p>暂无健身目标</p>
          <el-button type="primary" size="small" @click="$router.push('/goals')">创建第一个目标</el-button>
        </div>
      </div>

      <div class="bento-item-wide records-card">
        <div class="fit-card-title">最近训练记录</div>
        <div v-if="loading" class="chart-skeleton">
          <div class="skeleton-line" style="height: 14px; width: 100%; margin-bottom: 10px; border-radius: 7px;"></div>
          <div class="skeleton-line" style="height: 14px; width: 70%; margin-bottom: 10px; border-radius: 7px;"></div>
          <div class="skeleton-line" style="height: 14px; width: 50%; border-radius: 7px;"></div>
        </div>
        <div v-else-if="recentRecords.length === 0" class="empty-state compact">
          <p>暂无训练记录</p>
          <el-button type="primary" size="small" @click="gotoRecords">添加第一条记录</el-button>
        </div>
        <el-table v-else :data="recentRecords" size="small" style="width: 100%; border: none">
          <el-table-column prop="date" label="训练日期" width="140" />
          <el-table-column prop="action" label="训练动作" />
          <el-table-column prop="weight" label="重量(kg)" width="100" />
          <el-table-column prop="reps" label="次数" width="80" />
        </el-table>
      </div>

      <div class="bento-item-wide weekly-card">
        <div class="fit-card-title">每周训练活跃度（详细）</div>
        <div class="weekly-header">
          <el-button size="small" @click="goPrevWeek">上一周</el-button>
          <span class="weekly-range" v-if="weeklyActivity">{{ weeklyActivity.weekStart }} ~ {{ weeklyActivity.weekEnd }}</span>
          <el-button size="small" @click="goNextWeek">下一周</el-button>
        </div>
        <div class="weekly-days" v-if="weeklyActivity">
          <div v-for="d in weeklyActivity.dailyActivity" :key="d.date" :class="['weekly-day', { active: d.active }]">
            <div class="weekly-day-name">{{ d.dayOfWeek }}</div>
            <div class="weekly-day-num">{{ d.date.substring(8,10) }}</div>
            <div class="weekly-day-count">{{ d.active ? d.recordCount + '条' : '-' }}</div>
          </div>
        </div>
        <div v-else class="weekly-empty">加载中...</div>
        <div class="weekly-stats" v-if="weeklyActivity">
          <div class="weekly-stat">
            <div class="weekly-stat-val">{{ weeklyActivity.activeDays }}</div>
            <div class="weekly-stat-label">本周训练天数</div>
          </div>
          <div class="weekly-stat">
            <div class="weekly-stat-val">{{ weeklyActivity.recordCount }}</div>
            <div class="weekly-stat-label">本周训练记录数量</div>
          </div>
          <div class="weekly-stat">
            <div class="weekly-stat-val">{{ weeklyActivity.streakDays }}</div>
            <div class="weekly-stat-label">连续训练天数</div>
          </div>
        </div>
        <div class="weekly-tip" v-if="weeklyActivity && weeklyActivity.activeDays === 0">本周还没有训练记录，开始记录你的第一次训练吧</div>
      </div>
    </div>
  </div>
</template>

<script>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import request from '@/api/index'
import VChart from 'vue-echarts'
import { use } from 'echarts/core'
import { LineChart } from 'echarts/charts'
import { TitleComponent, TooltipComponent, GridComponent, LegendComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([TitleComponent, TooltipComponent, GridComponent, LegendComponent, LineChart, CanvasRenderer])

export default {
  components: { VChart },
  setup() {
    const router = useRouter()
    const userName = ref('用户')
    const stats = ref({ totalRecords: 0, totalPlans: 0, totalActions: 0, totalGoals: 0 })
    const volumeStats = ref({ totalVolume: 0, validSets: 0, recordCount: 0 })
    const completionRate = ref(0)
    const recentRecords = ref([])
    const goals = ref([])
    const currentPlan = ref(null)
    const period = ref('week')
    const loading = ref(false)
    const trendData = ref([])
    const weeklyActivity = ref(null)
    const weeklyWeekStart = ref('')

    const todayStatus = computed(() => {
      if (stats.value.totalRecords > 0) {
        return `累计已完成 ${stats.value.totalRecords} 条训练记录`
      }
      return '今天还没有训练记录，去开始吧'
    })

    const formatNumber = (n) => (n || 0).toString()
    const formatVolume = (n) => (n || 0).toString()
    const formatDuration = (n) => (n || 0).toString()

    const loadStats = async () => {
      try {
        const res = await request.get('/statistics/overview')
        if (res.code === 200 && res.data) stats.value = res.data
      } catch {}
    }

    const loadVolumeStats = async () => {
      try {
        const res = await request.get('/statistics/volume')
        if (res.code === 200 && res.data) volumeStats.value = res.data
      } catch {}
    }

    const loadGoals = async () => {
      try {
        const res = await request.get('/goal/list')
        if (res.code === 200) goals.value = res.data
      } catch {}
    }

    const loadRecentRecords = async () => {
      try {
        const res = await request.get('/record/list/1')
        if (res.code === 200 && res.data) {
          trendData.value = res.data
          recentRecords.value = res.data.slice(0, 5).map(r => ({
            date: r.recordDate ? r.recordDate.substring(0, 10) : '--',
            action: `动作${r.actionId}`,
            weight: r.weight,
            reps: r.reps,
          }))
        }
      } catch {}
    }

    const loadTrend = async () => {
      try {
        const days = period.value === 'week' ? 7 : 30
        const res = await request.get('/statistics/trend', { params: { days } })
        if (res.code === 200 && res.data) {
          trendData.value = res.data
          const dates = res.data.map(r => r.recordDate ? r.recordDate.substring(0, 10) : '')
          trendOption.value.xAxis.data = dates
          trendOption.value.series[0].data = res.data.map(r => r.weight || 0)
          trendOption.value.series[1].data = res.data.map(r => r.sets || 0)
        }
      } catch {}
    }

    const loadWeeklyActivity = async () => {
      try {
        const res = await request.get('/statistics/weekly-activity', {
          params: weeklyWeekStart.value ? { weekStart: weeklyWeekStart.value } : {}
        })
        if (res.code === 200 && res.data) {
          weeklyActivity.value = res.data
        }
      } catch {}
    }

    const goPrevWeek = () => {
      if (!weeklyActivity.value?.weekStart) return
      const d = new Date(weeklyActivity.value.weekStart)
      d.setDate(d.getDate() - 7)
      const y = d.getFullYear()
      const m = String(d.getMonth() + 1).padStart(2, '0')
      const day = String(d.getDate()).padStart(2, '0')
      weeklyWeekStart.value = `${y}-${m}-${day}`
      loadWeeklyActivity()
    }

    const goNextWeek = () => {
      if (!weeklyActivity.value?.weekStart) return
      const d = new Date(weeklyActivity.value.weekStart)
      d.setDate(d.getDate() + 7)
      const now = new Date()
      const nowMon = new Date(now)
      const dow = nowMon.getDay()
      const diff = (dow === 0 ? -6 : 1) - dow
      nowMon.setDate(nowMon.getDate() + diff)
      if (d > nowMon) return
      const y = d.getFullYear()
      const m = String(d.getMonth() + 1).padStart(2, '0')
      const dd = String(d.getDate()).padStart(2, '0')
      weeklyWeekStart.value = `${y}-${m}-${dd}`
      loadWeeklyActivity()
    }

    const goalProgress = (g) => {
      if (!g.targetValue) return 0
      return Math.min(100, Math.round((g.currentValue / g.targetValue) * 100))
    }

    const trendOption = ref({
      backgroundColor: 'transparent',
      tooltip: { trigger: 'axis' },
      legend: { data: ['训练量', '组数'], textStyle: { color: '#B3B3B3' } },
      xAxis: { type: 'category', data: [], axisLine: { lineStyle: { color: '#4A4A4A' } }, axisLabel: { color: '#B3B3B3' } },
      yAxis: { type: 'value', axisLine: { lineStyle: { color: '#4A4A4A' } }, axisLabel: { color: '#B3B3B3' }, splitLine: { lineStyle: { color: '#2A2A2A', type: 'dashed' } } },
      series: [
        { name: '训练量', type: 'line', smooth: true, data: [], itemStyle: { color: '#FF8A00' }, lineStyle: { color: '#FF8A00', width: 2 } },
        { name: '组数', type: 'line', smooth: true, data: [], itemStyle: { color: '#82A9C6' }, lineStyle: { color: '#82A9C6', width: 2 } },
      ],
    })

    const switchPeriod = (p) => {
      period.value = p
      loadTrend()
    }

    const gotoPlans = () => router.push('/actions')
    const gotoRecords = () => router.push('/records')
    const gotoPlanDetail = (id) => router.push(`/records?planId=${id}`)

    const loadDashboard = async () => {
      try {
        const user = JSON.parse(localStorage.getItem('user') || '{}')
        if (user && user.nickname) userName.value = user.nickname
      } catch {}
      loading.value = true
      await Promise.all([loadStats(), loadVolumeStats(), loadGoals()])
      loadRecentRecords()
      loadTrend()
      loadWeeklyActivity()
      loading.value = false
    }

    onMounted(loadDashboard)

    return {
      userName, stats, volumeStats, completionRate, recentRecords, goals, currentPlan, period, loading, trendData, todayStatus, trendOption, goalProgress, switchPeriod, gotoPlans, gotoRecords, gotoPlanDetail, formatNumber, formatVolume, formatDuration, weeklyActivity, weeklyWeekStart, goPrevWeek, goNextWeek
    }
  }
}
</script>

<style scoped>
.dashboard-page { min-height: 100%; background: var(--bg-color); }
.welcome-banner { background: linear-gradient(135deg, #FFF0DD 0%, #FFFFFF 100%); border-radius: 20px; padding: 32px 40px; margin-bottom: 32px; display: flex; align-items: center; justify-content: space-between; position: relative; overflow: hidden; box-shadow: var(--shadow-sm); }
.welcome-content { flex: 1; z-index: 1; }
.welcome-greeting { font-size: 24px; font-weight: 700; color: var(--text-main); margin: 0 0 8px 0 !important; }
.welcome-subtitle { font-size: 14px; color: var(--text-secondary); margin: 0 !important; }
.welcome-actions { display: flex; gap: 12px; margin-top: 16px; }
.welcome-actions .btn-plan, .welcome-actions .btn-record { font-size: 14px; padding: 10px 20px; border-radius: 10px; }
.welcome-visual { position: relative; width: 220px; height: 140px; z-index: 1; display: flex; align-items: flex-end; justify-content: flex-end; }
.visual-item { position: absolute; bottom: 0; right: 0; opacity: 0.6; }
.visual-dumbbell { width: 120px; height: 120px; background: radial-gradient(circle at 50% 50%, #FF8A00 0%, transparent 70%); border-radius: 50%; filter: blur(20px); right: -40px; bottom: -40px; }
.visual-bottle { width: 80px; height: 80px; background: radial-gradient(circle at 50% 50%, #91A984 0%, transparent 70%); border-radius: 50%; filter: blur(16px); right: -20px; bottom: -30px; }
.visual-towel { width: 60px; height: 60px; background: radial-gradient(circle at 50% 50%, #82A9C6 0%, transparent 70%); border-radius: 50%; filter: blur(12px); right: 0; bottom: 0; }
.stats-row { display: flex; gap: 16px; margin-bottom: 32px; }
.stat-card { flex: 1; background: var(--card-bg); border-radius: 16px; padding: 20px 24px; display: flex; align-items: center; gap: 16px; box-shadow: var(--shadow-sm); border: 1px solid var(--border); transition: transform 0.2s ease, box-shadow 0.2s ease; }
.stat-card:hover { transform: translateY(-2px); box-shadow: var(--shadow-md); }
.stat-icon { width: 44px; height: 44px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.stat-icon--orange { background: #FFF0DD; color: #FF8A00; }
.stat-icon--green { background: #E8F3E8; color: #91A984; }
.stat-icon--blue { background: #E6F0F8; color: #82A9C6; }
.stat-info { display: flex; flex-direction: column; }
.stat-value { font-size: 24px; font-weight: 700; color: var(--text-main); margin: 0 !important; }
.stat-label { font-size: 13px; color: var(--text-secondary); margin: 4px 0 0 0 !important; }
.mid-row { display: flex; gap: 20px; margin-bottom: 32px; }
.chart-panel { flex: 2; background: var(--dark-panel); border-radius: 20px; padding: 24px; box-shadow: var(--shadow-md); min-height: 320px; }
.panel-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px; }
.panel-title { color: var(--dark-card-text); font-size: 18px; font-weight: 600; margin: 0 !important; }
.period-toggle .el-button { border-radius: 8px !important; padding: 6px 16px !important; font-size: 13px !important; background: transparent !important; border-color: #4A4A4A !important; color: #B3B3B3 !important; }
.period-toggle .el-button.active { background: #FF8A00 !important; border-color: #FF8A00 !important; color: #FFFFFF !important; }
.chart { height: 220px; }
.chart-skeleton { display: flex; flex-direction: column; gap: 12px; height: 220px; justify-content: center; align-items: center; }
.skeleton-line { background: #33363D; border-radius: 4px; }
.chart-empty { display: flex; flex-direction: column; align-items: center; justify-content: center; height: 220px; color: var(--dark-card-muted); }
.plan-panel { flex: 1; min-height: 320px; background: var(--card-bg); border-radius: 16px; padding: 24px; box-shadow: var(--shadow-sm); border: 1px solid var(--border); }
.fit-card-title { font-size: 18px; font-weight: 600; color: var(--text-main); margin: 0 0 20px 0 !important; padding-left: 4px; }
.weekly-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
.weekly-range { color: var(--text-secondary); font-size: 13px; }
.weekly-days { display: grid; grid-template-columns: repeat(7, 1fr); gap: 8px; }
.weekly-day { background: #F7F7F7; border-radius: 10px; padding: 10px 6px; text-align: center; border: 1px solid var(--border); }
.weekly-day.active { background: #FFF0DD; border-color: #FF8A00; }
.weekly-day-name { font-size: 12px; color: var(--text-secondary); }
.weekly-day-num { font-size: 16px; font-weight: 700; color: var(--text-main); margin: 4px 0; }
.weekly-day-count { font-size: 12px; color: var(--text-secondary); }
.weekly-empty { text-align: center; color: var(--text-secondary); padding: 20px; }
.weekly-stats { display: flex; gap: 16px; margin-top: 14px; }
.weekly-stat { flex: 1; background: var(--card-bg); border: 1px solid var(--border); border-radius: 12px; padding: 10px; text-align: center; }
.weekly-stat-val { font-size: 18px; font-weight: 700; color: var(--text-main); }
.weekly-stat-label { font-size: 12px; color: var(--text-secondary); }
.weekly-tip { margin-top: 10px; font-size: 13px; color: var(--text-secondary); }
.bento-grid { display: grid; grid-template-columns: repeat(12, 1fr); grid-auto-rows: 280px; gap: 20px; }
.bento-item-wide { grid-column: span 6; }
.bento-item-wide.weekly-card { grid-column: span 12; }
.fit-card { background: var(--card-bg); border-radius: 16px; padding: 24px; box-shadow: var(--shadow-sm); border: 1px solid var(--border); height: 100%; display: flex; flex-direction: column; }
.goals-list { display: flex; flex-direction: column; gap: 16px; }
.goal-item { display: flex; flex-direction: column; gap: 8px; }
.goal-info { display: flex; align-items: center; justify-content: space-between; }
.goal-title { font-size: 14px; color: var(--text-main); font-weight: 500; }
.goal-value { font-size: 13px; color: var(--text-secondary); }
.empty-state { display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 40px 20px; color: var(--text-secondary); }
.empty-state p { font-size: 14px; margin: 0 0 12px 0 !important; }
.empty-state.compact { padding: 24px 16px; }
@media (max-width: 1024px) {
  .stats-row { flex-wrap: wrap; }
  .stat-card { min-width: calc(50% - 8px); }
  .mid-row { flex-direction: column; }
  .bento-grid { grid-template-columns: repeat(6, 1fr); }
  .bento-item-wide { grid-column: span 6; }
  .bento-item-wide.weekly-card { grid-column: span 6; }
}
@media (max-width: 640px) {
  .dashboard-page { padding: 16px; }
  .welcome-banner { padding: 24px; flex-direction: column; align-items: flex-start; gap: 24px; }
  .welcome-visual { width: 100%; height: 120px; justify-content: flex-end; }
  .stats-row { flex-direction: column; }
  .stat-card { min-width: 100%; }
  .mid-row { flex-direction: column; }
  .chart-panel, .plan-panel { min-height: 260px; }
  .bento-grid { grid-template-columns: repeat(4, 1fr); grid-auto-rows: 220px; }
  .bento-item-wide { grid-column: span 4; }
  .bento-item-wide.weekly-card { grid-column: span 4; }
  .weekly-days { grid-template-columns: repeat(4, 1fr); }
}
</style>
