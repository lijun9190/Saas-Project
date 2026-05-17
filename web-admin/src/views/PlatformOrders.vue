<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>订单管理</h1>
      </div>
    </div>
    <el-table :data="orders" stripe>
      <el-table-column prop="orderNo" label="订单号" />
      <el-table-column prop="tenantName" label="企业" />
      <el-table-column prop="planName" label="套餐" />
      <el-table-column prop="status" label="状态" />
    </el-table>
  </section>
</template>

<script>
import { fetchPlatformOrders } from '../api/platform'

export default {
  name: 'PlatformOrders',
  data() {
    return { orders: [] }
  },
  async created() {
    await this.loadOrders()
  },
  methods: {
    // 加载平台订单列表，后续会加入订单详情和异常订单处理。
    async loadOrders() {
      const response = await fetchPlatformOrders()
      this.orders = response.data.data
    }
  }
}
</script>
