<template>
  <el-drawer
    title="客户详情"
    :visible.sync="innerVisible"
    direction="rtl"
    size="min(760px, 92vw)"
    custom-class="customer-detail-drawer"
    :modal="false"
    :append-to-body="true"
  >
    <slot />
  </el-drawer>
</template>

<script>
export default {
  name: 'CustomerDetailDrawer',
  props: {
    visible: {
      type: Boolean,
      default: false
    }
  },
  computed: {
    // 将抽屉显隐权交回父页面，避免详情加载和路由联动逻辑分散。
    innerVisible: {
      get() {
        return this.visible
      },
      set(value) {
        this.$emit('update:visible', value)
      }
    }
  }
}
</script>
