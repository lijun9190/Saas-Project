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
        <el-alert
          v-if="loadError"
          class="billing-alert"
          type="error"
          :title="loadError"
          show-icon
        />
        <el-table v-loading="loading" :data="plans" border>
          <el-table-column prop="name" label="套餐" />
          <el-table-column prop="price" label="价格" />
          <el-table-column prop="members" label="成员上限" />
          <el-table-column prop="customers" label="客户上限" />
          <el-table-column prop="rights" label="权益" />
        </el-table>
      </el-card>

      <el-card shadow="never" class="billing-card">
        <div slot="header" class="card-head">
          <strong>当前订阅续费</strong>
          <span>续费套餐由服务端当前订阅决定，创建后进入订单支付页。</span>
        </div>
        <div v-loading="loading" class="renewal-box">
          <div class="renewal-summary">
            <span>当前套餐</span>
            <strong>{{ tenantSummary.planName || '-' }}</strong>
          </div>
          <el-select v-model="renewalChannel" class="renewal-channel" size="small">
            <el-option label="微信支付" value="wechat" />
            <el-option label="支付宝" value="alipay" />
            <el-option label="线下转账" value="manual" />
          </el-select>
          <el-button type="primary" :loading="renewSubmitting" @click="createRenewalOrder">
            创建续费订单
          </el-button>
        </div>
        <el-alert
          v-if="renewalError"
          class="billing-alert"
          type="error"
          :title="renewalError"
          show-icon
        />
        <el-alert
          v-if="renewalOrder"
          class="billing-alert"
          type="success"
          :title="`续费订单已创建：${renewalOrder.orderNo}，正在进入支付确认页`"
          show-icon
        />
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
import {
  createTenantOrder,
  createTenantRenewalOrder,
  fetchTenantCurrent,
  fetchTenantPlans,
  markTenantOrderFailed
} from '../api/tenant'

export default {
  name: 'BillingCenter',
  data() {
    return {
      plans: [],
      loading: false,
      loadError: '',
      submitting: false,
      renewSubmitting: false,
      tenantSummary: {},
      renewalOrder: null,
      renewalError: '',
      renewalChannel: 'wechat',
      lastFailure: null
    }
  },
  async created() {
    await this.loadBillingData()
  },
  methods: {
    // 加载套餐和当前租户摘要，续费入口需要展示当前订阅套餐。
    async loadBillingData() {
      this.loading = true
      this.loadError = ''
      try {
        await Promise.all([this.loadPlans(), this.loadTenantSummary()])
      } catch (error) {
        this.loadError = this.extractErrorMessage(error, '账单数据加载失败')
      } finally {
        this.loading = false
      }
    },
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
    // 加载当前企业摘要，后端会按登录态返回当前套餐名称。
    async loadTenantSummary() {
      const response = await fetchTenantCurrent()
      this.tenantSummary = response.data.data || {}
    },
    // 创建续费订单时不提交套餐编码，避免前端决定续费金额和套餐范围。
    async createRenewalOrder() {
      this.renewSubmitting = true
      this.renewalError = ''
      try {
        const response = await createTenantRenewalOrder({ channel: this.renewalChannel })
        this.renewalOrder = response.data.data
        this.$message.success(`续费订单已创建：${this.renewalOrder.orderNo}`)
        this.$router.push({
          name: 'TenantBillingOrderPayment',
          params: { orderNo: this.renewalOrder.orderNo }
        })
      } catch (error) {
        this.renewalError = this.extractErrorMessage(error, '续费订单创建失败')
        this.$message.error(this.renewalError)
      } finally {
        this.renewSubmitting = false
      }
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
    },
    // 统一提取后端业务错误，避免页面只显示网络异常。
    extractErrorMessage(error, fallback) {
      return (error.response && error.response.data && error.response.data.message) || fallback
    },
    // 金额统一按分转元展示，续费结果可直接核对订单金额。
    formatPrice(amountCent) {
      if (amountCent === null || amountCent === undefined || amountCent === '') {
        return '-'
      }
      return `${Number(amountCent) / 100} 元`
    },
    // 将服务端订单类型转换为租户可理解的新购/续费文案。
    orderTypeLabel(orderType) {
      return orderType === 'renewal' ? '续费' : '新购'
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
.renewal-result p,
.empty-state {
  margin: 12px 0 0;
  color: #334155;
}

.billing-alert {
  margin-bottom: 16px;
}

.renewal-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-height: 58px;
}

.renewal-summary {
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: #64748b;
}

.renewal-summary strong {
  color: #0f172a;
  font-size: 18px;
}

.renewal-channel {
  width: 120px;
}

.renewal-result {
  margin-top: 16px;
}

@media (max-width: 960px) {
  .billing-layout {
    grid-template-columns: 1fr;
  }

  .renewal-box {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
