<template>
  <div>
    <el-alert
      type="info"
      title="批量清洗会对当前勾选客户执行手机号、邮箱、空白字符和重复标签整理。"
      :closable="false"
      show-icon
    />
    <div class="contact-actions import-clean-actions">
      <el-button
        type="primary"
        :loading="batchCleaningCustomers"
        :disabled="selectedCustomerIds.length === 0"
        @click="$emit('clean')"
      >批量清洗</el-button>
    </div>
  </div>
</template>

<script>
export default {
  name: 'CustomerBatchActions',
  props: {
    selectedCustomerIds: {
      type: Array,
      required: true
    },
    batchCleaningCustomers: {
      type: Boolean,
      default: false
    }
  }
}
</script>
