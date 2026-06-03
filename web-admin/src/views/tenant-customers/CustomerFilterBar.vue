<template>
  <div class="page-actions">
    <el-input
      v-model="keyword"
      class="search-input"
      clearable
      placeholder="搜索客户或联系人"
      prefix-icon="el-icon-search"
      @clear="$emit('search')"
      @keyup.enter.native="$emit('search')"
    />
    <el-select
      v-model="priority"
      class="search-input"
      clearable
      placeholder="客户优先级"
      @change="$emit('search')"
    >
      <el-option
        v-for="option in customerPriorityOptions"
        :key="option.value"
        :label="option.label"
        :value="option.value"
      />
    </el-select>
    <el-button type="primary" icon="el-icon-search" @click="$emit('search')">搜索</el-button>
    <el-button
      v-if="canUseTenantButton('crm.customer.update')"
      icon="el-icon-copy-document"
      :loading="duplicateCustomerLoading"
      @click="$emit('open-duplicates')"
    >疑似重复客户</el-button>
    <el-button
      v-if="canUseTenantButton('crm.customer.update')"
      icon="el-icon-upload2"
      @click="$emit('open-import')"
    >导入治理</el-button>
    <el-button
      v-if="canUseTenantButton('crm.customer.create')"
      type="primary"
      plain
      icon="el-icon-plus"
      @click="$emit('create')"
    >新增客户</el-button>
    <el-button
      v-if="canUseTenantButton('crm.customer.export')"
      :loading="exporting"
      @click="$emit('export')"
    >导出客户</el-button>
  </div>
</template>

<script>
export default {
  name: 'CustomerFilterBar',
  props: {
    filters: {
      type: Object,
      required: true
    },
    customerPriorityOptions: {
      type: Array,
      required: true
    },
    duplicateCustomerLoading: {
      type: Boolean,
      default: false
    },
    exporting: {
      type: Boolean,
      default: false
    },
    canUseTenantButton: {
      type: Function,
      required: true
    }
  },
  computed: {
    // 筛选字段变更统一通知父页面更新，避免子组件直接改写 prop。
    keyword: {
      get() {
        return this.filters.keyword
      },
      set(value) {
        this.$emit('update-filter', { key: 'keyword', value })
      }
    },
    priority: {
      get() {
        return this.filters.priority
      },
      set(value) {
        this.$emit('update-filter', { key: 'priority', value })
      }
    }
  }
}
</script>
