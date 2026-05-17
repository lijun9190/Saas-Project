<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">运营后台</p>
        <h1>租户与订单监控</h1>
      </div>
      <el-button>手动开通套餐</el-button>
    </div>

    <el-table :data="tenants" stripe>
      <el-table-column prop="name" label="企业" />
      <el-table-column prop="plan" label="套餐" />
      <el-table-column prop="status" label="订阅状态" />
      <el-table-column prop="usage" label="客户使用量" />
    </el-table>
  </section>
</template>

<script>
export default {
  name: 'AdminConsole',
  data() {
    return {
      tenants: [
        { name: '星河科技', plan: '免费版', status: '正常', usage: '18/20' },
        { name: '北辰咨询', plan: '专业版', status: '正常', usage: '316/5000' }
      ]
    }
  }
}
</script>
