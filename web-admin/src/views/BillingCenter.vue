<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">套餐订阅</p>
        <h1>商业化闭环</h1>
      </div>
      <el-button type="primary">升级套餐</el-button>
    </div>

    <el-table :data="plans" border>
      <el-table-column prop="name" label="套餐" />
      <el-table-column prop="price" label="价格" />
      <el-table-column prop="members" label="成员上限" />
      <el-table-column prop="customers" label="客户上限" />
      <el-table-column prop="rights" label="权益" />
    </el-table>
  </section>
</template>

<script>
import { fetchTenantPlans } from '../api/tenant'

export default {
  name: 'BillingCenter',
  data() {
    return {
      plans: []
    }
  },
  async created() {
    await this.loadPlans()
  },
  methods: {
    // 加载套餐列表，价格和权益以后以平台配置为准。
    async loadPlans() {
      const response = await fetchTenantPlans()
      this.plans = response.data.data.map(item => ({
        name: item.name,
        price: `${item.priceCent / 100} 元/月`,
        members: item.memberLimit,
        customers: item.customerLimit,
        rights: item.code === 'professional' ? '数据看板' : item.code === 'basic' ? '导入导出' : '基础 CRM'
      }))
    }
  }
}
</script>
