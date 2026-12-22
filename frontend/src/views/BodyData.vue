<template>
  <div class="body-page">
    <el-card shadow="never">
      <template #header><span>身体数据 · 体重</span></template>
      <div class="row">
        <el-input-number v-model="weight" :min="30" :max="300" :precision="1" />
        <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" placeholder="记录日期" />
        <el-button type="primary" @click="add">记录体重</el-button>
      </div>
      <div v-if="list.length === 0" class="empty">暂无体重记录</div>
      <el-table v-else :data="list" size="small">
        <el-table-column label="日期" width="160">
          <template #default="{ row }">{{ row.dateKnown === 0 ? '日期未知（迁移）' : row.recordDate }}</template>
        </el-table-column>
        <el-table-column prop="weight" label="体重(kg)" />
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>
<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api'
const weight = ref(70); const date = ref(new Date().toISOString().slice(0,10)); const list = ref([])
async function load(){ const r=await request.get('/body-weights'); if(r.code===200) list.value=r.data||[] }
async function add(){ const r=await request.post('/body-weights',{weight:weight.value,recordDate:date.value}); if(r.code===200){ElMessage.success('已记录');load()}else ElMessage.error(r.message) }
async function remove(row){ try{ await ElMessageBox.confirm('删除该体重记录？','确认',{type:'warning'}); const r=await request.delete('/body-weights/'+row.id); if(r.code===200){ElMessage.success('已删除');load()} }catch(e){} }
onMounted(load)
</script>
<style scoped>.row{display:flex;gap:10px;margin-bottom:16px}.empty{color:#6b7280;padding:20px;text-align:center}</style>
