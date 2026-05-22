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

    <div v-loading="loading" class="payment-layout" v-if="order">
      <el-card shadow="never" class="payment-card">
        <div slot="header" class="card-head">
          <strong>续费订单确认</strong>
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

        <div class="preview-panel" v-if="order.renewalPreview">
          <div class="panel-title">预计续期结果</div>
          <p>当前到期：{{ formatTime(order.renewalPreview.currentExpiresAt) }}</p>
          <p>续期天数：{{ order.renewalPreview.renewDays }} 天</p>
          <p>支付后到期：{{ formatTime(order.renewalPreview.expectedExpiresAt) }}</p>
          <p>{{ order.renewalPreview.billingNote }}</p>
        </div>
      </el-card>

      <el-card shadow="never" class="payment-card">
        <div slot="header" class="card-head">
          <strong>Mock 支付</strong>
          <span>不会真实扣款，确认支付只触发本系统 mock 成功回调。</span>
        </div>
        <div class="mock-pay-box" v-if="order.paymentMock">
          <div class="mock-qr">{{ order.paymentMock.mockQrText }}</div>
          <p><strong>模拟支付单号：</strong>{{ order.paymentMock.paymentNo }}</p>
          <p><strong>收款方：</strong>{{ order.paymentMock.payeeName }}</p>
          <p><strong>付款备注：</strong>{{ order.paymentMock.paymentRemark }}</p>
          <p class="mock-hint">{{ order.paymentMock.nextAction }}</p>
        </div>

        <el-alert
          v-if="paymentResult"
          class="payment-alert"
          type="success"
          :title="`支付成功，订阅已续期至 ${formatTime(paymentResult.subscription && paymentResult.subscription.expiresAt)}`"
          show-icon
        />

        <div class="payment-actions">
          <el-button
            type="primary"
            :disabled="order.status === 'paid'"
            :loading="paying"
            @click="confirmPayment"
          >确认支付</el-button>
          <el-button :disabled="paying || order.status === 'paid'" @click="cancelPayment">取消支付</el-button>
        </div>
      </el-card>
    </div>

    <el-empty v-if="!loading && !order && !loadError" description="订单不存在" />
  </section>
</template>

<script>
import {
  fetchTenantBillingOrder,
  markTenantOrderPaid
} from '../api/tenant'

export default {
  name: 'TenantBillingOrderPayment',
  data() {
    return {
      order: null,
      loading: false,
      paying: false,
      loadError: '',
      paymentResult: null
    }
  },
  async created() {
    await this.loadOrder()
  },
  methods: {
    // 加载当前租户订单详情，后端会用登录态租户和订单号共同限定读取范围。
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
    // 确认支付只发送 mock 流水号，真正的订单状态和订阅续期由后端支付成功链路完成。
    async confirmPayment() {
      if (!this.order || this.order.status === 'paid') {
        return
      }
      this.paying = true
      try {
        const paymentNo = this.order.paymentMock && this.order.paymentMock.paymentNo
          ? this.order.paymentMock.paymentNo
          : `mock-pay-${this.order.orderNo}`
        const response = await markTenantOrderPaid(this.order.orderNo, {
          providerTradeNo: paymentNo
        })
        this.paymentResult = response.data.data
        this.order = Object.assign({}, this.order, this.paymentResult)
        this.$message.success('Mock 支付成功，订阅已续期')
      } catch (error) {
        this.$message.error(this.extractErrorMessage(error, '支付确认失败'))
      } finally {
        this.paying = false
      }
    },
    // 取消支付不修改订单状态，保持 pending，后续可在有效期内继续支付。
    cancelPayment() {
      if (!this.order || this.order.status === 'paid') {
        this.$message.info('订单已支付，不能再取消支付')
        return
      }
      this.$message.info('订单保持待支付，可在有效期内继续支付')
      this.backToBilling()
    },
    // 返回套餐页，保留订单真实状态不变。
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
    // 支付渠道文案只用于当前 mock 支付确认页展示。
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

.preview-panel p,
.mock-pay-box p {
  margin: 10px 0 0;
}

.panel-title {
  margin-bottom: 10px;
  font-weight: 600;
  color: #0f172a;
}

.mock-qr {
  min-height: 116px;
  padding: 16px;
  border: 1px dashed #94a3b8;
  background: #f8fafc;
  color: #0f172a;
  font-family: Consolas, Monaco, monospace;
  line-height: 1.5;
  word-break: break-all;
}

.mock-hint {
  color: #64748b;
}

.payment-alert {
  margin: 0 0 16px;
}

.payment-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 18px;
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
