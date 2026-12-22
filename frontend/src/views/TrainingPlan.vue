<template>
  <div class="plan-shell">
    <div class="tabs">
      <router-link to="/plan/schedules" class="tab" active-class="active">我的训练安排</router-link>
      <router-link to="/plan/templates" class="tab" active-class="active">训练模板</router-link>
    </div>
    <router-view />
  </div>
</template>
<style scoped>
.plan-shell { display: flex; flex-direction: column; gap: 12px; }
.tabs { display: flex; gap: 8px; background: #fff; padding: 8px; border-radius: 12px; border: 1px solid #e5e7eb; }
.tab { padding: 8px 18px; border-radius: 8px; color: #4b5563; text-decoration: none; font-weight: 500; }
.tab:hover { background: #f3f4f6; }
.tab.active { color: #16a34a; background: #ecfdf5; }
</style>
