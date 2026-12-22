<template>
  <div class="stats-page">
    <div class="head"><h2>数据统计</h2>
      <div class="exports">
        <el-button size="small" @click="exportCsv('/export/training-history','训练历史')">导出历史</el-button>
        <el-button size="small" @click="exportCsv('/export/training-statistics','训练统计')">导出统计</el-button>
        <el-button size="small" @click="exportCsv('/export/body-weights','体重记录')">导出体重</el-button>
        <el-dropdown @command="exportExcel">
          <el-button size="small" type="primary" plain>导出 Excel</el-button>
          <template #dropdown><el-dropdown-menu>
            <el-dropdown-item command="history">训练历史 Excel</el-dropdown-item>
            <el-dropdown-item command="statistics">训练统计 Excel</el-dropdown-item>
            <el-dropdown-item command="body">体重记录 Excel</el-dropdown-item>
          </el-dropdown-menu></template>
        </el-dropdown>
      </div>
    </div>
    <div class="cards">
      <el-card shadow="never"><div class="metric">{{ overview.trainingCount || 0 }}</div><div class="label">完成训练次数</div></el-card>
      <el-card shadow="never"><div class="metric">{{ hours(overview.totalDurationSeconds) }}</div><div class="label">有效训练时长</div></el-card>
      <el-card shadow="never"><div class="metric">{{ overview.weekCount || 0 }}</div><div class="label">本周训练</div></el-card>
      <el-card shadow="never"><div class="metric">{{ overview.monthCount || 0 }}</div><div class="label">近30天训练</div></el-card>
      <el-card shadow="never"><div class="metric">{{ round(overview.totalVolume) }}</div><div class="label">实际训练量(kg)</div></el-card>
    </div>
    <el-card shadow="never">
      <template #header><span>训练量趋势（新会话）</span></template>
      <div v-if="trend.length === 0" class="empty">暂无有效训练数据</div>
      <v-chart v-else class="chart" :option="trendOption" />
    </el-card>
    <div class="two">
      <el-card shadow="never"><template #header><span>肌群训练量分布</span></template>
        <div v-if="Object.keys(volume).length === 0" class="empty">暂无数据</div>
        <v-chart v-else class="chart" :option="volumeOption" />
      </el-card>
      <el-card shadow="never"><template #header><span>个人最佳 / 力量表现</span></template>
        <div v-if="strength.length === 0" class="empty">暂无数据</div>
        <el-table v-else :data="strength" size="small"><el-table-column prop="actionName" label="动作"/><el-table-column prop="maxWeight" label="最大重量(kg)"/></el-table>
      </el-card>
    </div>
    <el-card shadow="never">
      <template #header><div class="head"><span>体重变化趋势（仅有效日期记录）</span>
        <el-radio-group v-model="weightRange" size="small" @change="loadWeight">
          <el-radio-button :label="7">近7天</el-radio-button><el-radio-button :label="30">近30天</el-radio-button><el-radio-button :label="3650">全部</el-radio-button>
        </el-radio-group></div></template>
      <div v-if="weightTrend.length === 0" class="empty">暂无有效日期体重记录</div>
      <template v-else>
        <div class="weight-metrics">
          <div><span>最新体重</span><b>{{ weightTrend[weightTrend.length-1]?.weight }} kg</b></div>
          <div><span>初始有效体重</span><b>{{ weightTrend[0]?.weight }} kg</b></div>
          <div><span>变化量</span><b>{{ (weightTrend[weightTrend.length-1]?.weight - weightTrend[0]?.weight).toFixed(1) }} kg</b></div>
        </div>
        <v-chart class="chart" :option="weightOption" />
      </template>
    </el-card>
    <el-card shadow="never">
      <template #header><span>历史兼容数据（只读，不推算逐组/训练量/PR）</span></template>
      <div v-if="!overview.legacy">暂无旧记录</div>
      <div v-else>旧记录条数：{{ overview.legacy.recordCount }}；有效日期数：{{ overview.legacy.distinctDates }}；说明：{{ overview.legacy.note }}</div>
    </el-card>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/api'
import VChart from 'vue-echarts'
import { use } from 'echarts/core'
import { LineChart, BarChart } from 'echarts/charts'
import { TitleComponent, TooltipComponent, GridComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
use([LineChart, BarChart, TitleComponent, TooltipComponent, GridComponent, CanvasRenderer])
const overview = ref({}); const trend = ref([]); const volume = ref({}); const strength = ref([])
const weightTrend = ref([]); const weightRange = ref(30)
const hours = (s) => ((s || 0) / 3600).toFixed(1) + 'h'
const round = (v) => Math.round((v || 0) * 10) / 10
const trendOption = computed(() => ({
  tooltip: { trigger: 'axis' },
  grid: { left: 40, right: 20, top: 30, bottom: 30 },
  xAxis: { type: 'category', data: trend.value.map(x => x.date) },
  yAxis: { type: 'value' },
  series: [{ type: 'line', smooth: true, areaStyle: { opacity: 0.15 }, data: trend.value.map(x => x.volume), itemStyle: { color: '#16a34a' } }]
}))
const volumeOption = computed(() => ({
  tooltip: { trigger: 'item' },
  series: [{ type: 'pie', radius: ['35%', '65%'], data: Object.entries(volume.value).map(([name, value]) => ({ name, value: round(value) })) }]
}))
async function load() {
  const [o, t, v, s] = await Promise.all([
    request.get('/data/statistics/overview'), request.get('/data/statistics/trend', { params: { days: 60 } }),
    request.get('/data/statistics/volume'), request.get('/data/statistics/strength')
  ])
  if (o.code === 200) overview.value = o.data || {}
  if (t.code === 200) trend.value = t.data || []
  if (v.code === 200) volume.value = v.data || {}
  if (s.code === 200) strength.value = s.data || []
}
async function exportCsv(url, name) {
  try {
    const blob = await request.get(url, { responseType: 'blob' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob instanceof Blob ? blob : new Blob([blob]))
    a.download = 'FitLife_' + name + '.csv'
    a.click(); URL.revokeObjectURL(a.href)
  } catch (e) { ElMessage.error('导出失败') }
}
async function loadWeight() {
  const res = await request.get('/body-weights/trend', { params: { days: weightRange.value } })
  if (res.code === 200) weightTrend.value = res.data || []
}
const weightOption = computed(() => ({
  tooltip: { trigger: 'axis' }, grid: { left: 40, right: 20, top: 20, bottom: 30 },
  xAxis: { type: 'category', data: weightTrend.value.map(x => x.date) },
  yAxis: { type: 'value', name: 'kg', scale: true },
  series: [{ type: 'line', smooth: true, symbolSize: 6, data: weightTrend.value.map(x => x.weight), itemStyle: { color: '#FF7F50' }, areaStyle: { opacity: .12 } }]
}))
async function exportExcel(type) {
  const map = { history: ['/export/training-history/excel', '训练历史'], statistics: ['/export/training-statistics/excel', '训练统计'], body: ['/export/body-weights/excel', '体重记录'] }
  const [url, name] = map[type] || []
  if (!url) return
  try {
    const blob = await request.get(url, { responseType: 'blob' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob instanceof Blob ? blob : new Blob([blob]))
    a.download = 'FitLife_' + name + '.xlsx'
    a.click(); URL.revokeObjectURL(a.href)
    ElMessage.success('Excel 已下载')
  } catch (e) { ElMessage.error('Excel 导出失败') }
}
onMounted(async () => { await load(); await loadWeight() })
</script>
<style scoped>
.stats-page{display:flex;flex-direction:column;gap:14px}.head{display:flex;justify-content:space-between;align-items:center}.head h2{margin:0;color:#14532d}.exports{display:flex;gap:8px}.cards{display:grid;grid-template-columns:repeat(5,1fr);gap:12px}.metric{font-size:24px;font-weight:700;color:#16a34a}.label{color:#6b7280;font-size:13px;margin-top:4px}.chart{height:300px}.two{display:grid;grid-template-columns:1fr 1fr;gap:14px}.empty{color:#9ca3af;text-align:center;padding:30px}

.weight-metrics{display:flex;gap:28px;margin-bottom:10px}.weight-metrics span{color:#6b7280;font-size:13px;margin-right:8px}.weight-metrics b{font-size:20px;color:#171717}
</style>
