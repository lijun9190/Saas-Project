<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">套餐订阅</p>
        <h1>商业化闭环</h1>
      </div>
      <el-button type="primary" :loading="submitting" @click="simulatePaymentFailure">模拟支付失败</el-button>
    </div>

    <div class="billing-layout">
      <el-card shadow="never" class="billing-card">
        <div slot="header" class="card-head">
          <strong>套餐列表</strong>
          <span>价格和权益以后以平台配置为准。</span>
        </div>
        <el-table :data="plans" border>
          <el-table-column prop="name" label="套餐" />
          <el-table-column prop="price" label="价格" />
          <el-table-column prop="members" label="成员上限" />
          <el-table-column prop="customers" label="客户上限" />
          <el-table-column prop="rights" label="权益" />
        </el-table>
      </el-card>

      <el-card shadow="never" class="billing-card">
        <div slot="header" class="card-head">
          <strong>异常订单演练</strong>
          <span>本轮用于验证失败支付状态、失败原因和异常订单审计链路。</span>
        </div>
        <div class="failure-box" v-if="lastFailure">
          <el-tag type="danger" size="small">支付失败</el-tag>
          <p><strong>订单号：</strong>{{ lastFailure.orderNo }}</p>
          <p><strong>套餐：</strong>{{ lastFailure.planCode }}</p>
          <p><strong>状态：</strong>{{ lastFailure.status }}</p>
          <p><strong>流水号：</strong>{{ lastFailure.providerTradeNo }}</p>
          <p><strong>失败原因：</strong>{{ lastFailure.failureReason }}</p>
        </div>
        <div v-else class="empty-state">
          暂无失败支付结果，点击右上角按钮可创建一笔订单并模拟支付失败。
        </div>
      </el-card>
    </div>
  </section>
</template>

<script>
import { createTenantOrder, fetchTenantPlans, markTenantOrderFailed } from '../api/tenant'

export default {
  name: 'BillingCenter',
  data() {
    return {
      plans: [],
      submitting: false,
      lastFailure: null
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
        code: item.code,
        name: item.name,
        price: `${item.priceCent / 100} 元/月`,
        members: item.memberLimit,
        customers: item.customerLimit,
        rights: item.code === 'professional' ? '数据看板' : item.code === 'basic' ? '导入导出' : '基础 CRM'
      }))
    },
    // 创建一笔订单并立即模拟支付失败，用于验证失败状态和失败原因展示闭环。
    async simulatePaymentFailure() {
      const targetPlan = this.plans.find(item => item.code !== 'free') || this.plans[0]
      if (!targetPlan) {
        this.$message.warning('当前没有可用套餐')
        return
      }
      this.submitting = true
      try {
        const orderResponse = await createTenantOrder({
          planCode: targetPlan.code,
          channel: 'wechat'
        })
        const orderNo = orderResponse.data.data.orderNo
        const failResponse = await markTenantOrderFailed(orderNo, {
          providerTradeNo: `wx-fail-${orderNo}`,
          reason: '余额不足'
        })
        this.lastFailure = failResponse.data.data
        this.$message.success('已模拟订单支付失败')
      } finally {
        this.submitting = false
      }
    }
  }
}
</script>

<style scoped>
.billing-layout {
  display: grid;
  grid-template-columns: 2fr 1fr;
  gap: 20px;
}

.billing-card {
  border: 1px solid #e5e7eb;
}

.card-head {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.card-head span {
  color: #64748b;
  font-size: 13px;
}

.failure-box p,
.empty-state {
  margin: 12px 0 0;
  color: #334155;
}

@media (max-width: 960px) {
  .billing-layout {
    grid-template-columns: 1fr;
  }
}
</style>
