<template>
  <div>
    <div class="metric-grid">
      <div class="metric">
        <span>当前套餐</span>
        <strong>{{ summary.planName || '-' }}</strong>
      </div>
      <div class="metric">
        <span>推进中商机</span>
        <strong>{{ summary.openCount || 0 }}</strong>
      </div>
      <div class="metric">
        <span>预计成交金额</span>
        <strong>{{ formatMoney(summary.openAmountCent) }}</strong>
      </div>
    </div>

    <div class="mobile-priority-strip">
      <button type="button" @click="$emit('show-today')">
        <span>今日跟进</span>
        <strong>{{ notificationDigest.todayTaskCount || 0 }}</strong>
      </button>
      <button type="button" @click="$emit('open-opportunities')">
        <span>推进商机</span>
        <strong>{{ summary.openCount || 0 }}</strong>
      </button>
      <button type="button" @click="$emit('open-reports')">
        <span>预测金额</span>
        <strong>{{ formatMoney(summary.openAmountCent) }}</strong>
      </button>
    </div>
  </div>
</template>

<script>
export default {
  name: 'WorkbenchMetricStrip',
  props: {
    summary: {
      type: Object,
      required: true
    },
    notificationDigest: {
      type: Object,
      required: true
    },
    formatMoney: {
      type: Function,
      required: true
    }
  }
}
</script>
