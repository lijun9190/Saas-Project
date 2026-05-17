<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>套餐配置</h1>
      </div>
      <el-button type="primary">保存配置</el-button>
    </div>
    <el-table :data="plans" border>
      <el-table-column prop="name" label="套餐" />
      <el-table-column prop="priceCent" label="价格（分）" />
      <el-table-column prop="memberLimit" label="成员上限" />
      <el-table-column prop="customerLimit" label="客户上限" />
    </el-table>
  </section>
</template>

<script>
import { fetchPlatformPlans } from '../api/platform'

export default {
  name: 'PlatformPlans',
  data() {
    return { plans: [] }
  },
  async created() {
    await this.loadPlans()
  },
  methods: {
    // 加载平台套餐配置，后续编辑保存会写入套餐表并记录审计日志。
    async loadPlans() {
      const response = await fetchPlatformPlans()
      this.plans = response.data.data
    }
  }
}
</script>
