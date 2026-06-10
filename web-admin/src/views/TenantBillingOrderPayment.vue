<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">套餐订阅</p>
        <h1>订单支付</h1>
      </div>
      <el-button @click="backToBilling">返回套餐订阅</el-button>
    </div>

    <el-alert
      v-if="loadError"
      class="payment-alert"
      type="error"
      :title="loadError"
      show-icon
    />

    <div v-if="order" v-loading="loading" class="payment-layout">
      <el-card shadow="never" class="payment-card">
        <div slot="header" class="card-head">
          <strong>订单详情</strong>
          <el-tag :type="orderStatusTagType(order.status)" size="small">{{ orderStatusLabel(order.status) }}</el-tag>
        </div>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="订单号">{{ order.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="订单类型">{{ orderTypeLabel(order.orderType) }}</el-descriptions-item>
          <el-descriptions-item label="套餐">{{ order.planName || order.planCode }}</el-descriptions-item>
          <el-descriptions-item label="金额">{{ formatPrice(order.amountCent) }}</el-descriptions-item>
          <el-descriptions-item label="支付渠道">{{ channelLabel(order.channel) }}</el-descriptions-item>
          <el-descriptions-item label="支付有效期">{{ formatTime(order.paymentExpiresAt) }}</el-descriptions-item>
        </el-descriptions>

        <div v-if="order.renewalPreview" class="preview-panel">
          <div class="panel-title">预计续期结果</div>
          <p>当前到期：{{ formatTime(order.renewalPreview.currentExpiresAt) }}</p>
          <p>续期天数：{{ order.renewalPreview.renewDays }} 天</p>
          <p>支付后到期：{{ formatTime(order.renewalPreview.expectedExpiresAt) }}</p>
          <p>{{ order.renewalPreview.billingNote }}</p>
        </div>
      </el-card>

      <el-card shadow="never" class="payment-card">
        <div slot="header" class="card-head">
          <strong>支付状态</strong>
          <span>正式支付渠道接入后，将在此展示可信支付结果。</span>
        </div>
        <el-alert
          class="payment-alert"
          type="warning"
          title="支付能力暂未开放，当前页面仅展示订单状态，不会修改订单或订阅。"
          show-icon
          :closable="false"
        />
      </el-card>
    </div>

    <el-empty v-if="!loading && !order && !loadError" description="订单不存在" />
  </section>
</template>

<script>
import { fetchTenantBillingOrder } from '../api/tenant'

export default {
  name: 'TenantBillingOrderPayment',
  data() {
    return {
      order: null,
      loading: false,
      loadError: ''
    }
  },
  async created() {
    await this.loadOrder()
  },
  methods: {
    // 加载当前租户订单详情，页面只读展示服务端状态，不提供任何支付结果写入口。
    async loadOrder() {
      this.loading = true
      this.loadError = ''
      try {
        const response = await fetchTenantBillingOrder(this.$route.params.orderNo)
        this.order = response.data.data
      } catch (error) {
        this.loadError = this.extractErrorMessage(error, '订单加载失败')
      } finally {
        this.loading = false
      }
    },
    // 返回套餐页，订单状态保持不变。
    backToBilling() {
      this.$router.push('/tenant/billing')
    },
    // 统一提取后端错误，避免只展示网络异常。
    extractErrorMessage(error, fallback) {
      return (error.response && error.response.data && error.response.data.message) || fallback
    },
    // 金额统一按分转元展示。
    formatPrice(amountCent) {
      if (amountCent === null || amountCent === undefined || amountCent === '') {
        return '-'
      }
      return `${Number(amountCent) / 100} 元`
    },
    // 时间字段兼容后端 LocalDateTime 字符串和空值。
    formatTime(value) {
      if (!value) {
        return '-'
      }
      return String(value).replace('T', ' ').slice(0, 19)
    },
    // 订单类型文案保持与平台订单一致。
    orderTypeLabel(orderType) {
      if (orderType === 'renewal') {
        return '续费'
      }
      if (orderType === 'upgrade') {
        return '升级'
      }
      return '新购'
    },
    // 支付渠道文案用于只读展示订单创建时选择的渠道。
    channelLabel(channel) {
      if (channel === 'wechat') {
        return '微信支付'
      }
      if (channel === 'alipay') {
        return '支付宝'
      }
      return '线下转账'
    },
    // 订单状态标签文案。
    orderStatusLabel(status) {
      if (status === 'paid') {
        return '已支付'
      }
      if (status === 'failed') {
        return '支付失败'
      }
      if (status === 'closed') {
        return '已关单'
      }
      return '待支付'
    },
    // 订单状态标签样式。
    orderStatusTagType(status) {
      if (status === 'paid') {
        return 'success'
      }
      if (status === 'failed') {
        return 'danger'
      }
      if (status === 'closed') {
        return 'info'
      }
      return 'warning'
    }
  }
}
</script>

<style scoped>
.payment-layout {
  display: grid;
  grid-template-columns: 1.25fr 1fr;
  gap: 20px;
}

.payment-card {
  border: 1px solid #e5e7eb;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.card-head span {
  color: #64748b;
  font-size: 13px;
}

.preview-panel {
  margin-top: 18px;
  color: #334155;
}

.preview-panel p {
  margin: 10px 0 0;
}

.panel-title {
  margin-bottom: 10px;
  font-weight: 600;
  color: #0f172a;
}

.payment-alert {
  margin: 0 0 16px;
}

@media (max-width: 960px) {
  .payment-layout {
    grid-template-columns: 1fr;
  }

  .card-head {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
