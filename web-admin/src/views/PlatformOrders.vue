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
      <el-table-column label="状态" width="120">
        <template slot-scope="{ row }">
          <el-tag :type="statusTagType(row.status)" size="small">
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="failureReason" label="失败原因" min-width="180" />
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
    },
    // 将订单状态映射为平台后台更易读的状态文案。
    statusLabel(status) {
      if (status === 'paid') {
        return '支付成功'
      }
      if (status === 'failed') {
        return '支付失败'
      }
      return '待支付'
    },
    // 根据订单状态返回标签样式，突出异常订单。
    statusTagType(status) {
      if (status === 'paid') {
        return 'success'
      }
      if (status === 'failed') {
        return 'danger'
      }
      return 'warning'
    }
  }
}
</script>
