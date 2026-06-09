<template>
  <el-select
    :value="value"
    class="full-field"
    filterable
    remote
    clearable
    reserve-keyword
    :remote-method="remoteSearch"
    :loading="loading"
    :placeholder="placeholder"
    @focus="ensureOptions"
    @change="handleChange"
    @clear="handleClear"
  >
    <el-option
      v-for="option in options"
      :key="optionValue(option)"
      :label="optionLabel(option)"
      :value="optionValue(option)"
    >
      <span>{{ optionLabel(option) }}</span>
      <small v-if="option.subtitle">{{ option.subtitle }}</small>
    </el-option>
  </el-select>
</template>

<script>
import { fetchTenantSelectableMembers } from '../../api/tenant'

export default {
  name: 'TenantMemberSelect',
  props: {
    value: {
      type: [Number, String],
      default: null
    },
    scope: {
      type: String,
      default: 'assignable'
    },
    departmentId: {
      type: [Number, String],
      default: null
    },
    placeholder: {
      type: String,
      default: '请选择成员'
    },
    limit: {
      type: Number,
      default: 20
    }
  },
  data() {
    return {
      loading: false,
      options: []
    }
  },
  watch: {
    value() {
      this.ensureSelectedOption()
    },
    departmentId() {
      this.loadOptions('')
    }
  },
  created() {
    this.loadOptions('')
  },
  methods: {
    // 远程搜索成员时只提交白名单筛选项，租户和数据范围由后端登录态计算。
    async loadOptions(keyword) {
      this.loading = true
      try {
        const response = await fetchTenantSelectableMembers({
          scope: this.scope,
          departmentId: this.departmentId || undefined,
          keyword: keyword || undefined,
          limit: this.limit
        })
        this.options = response.data.data || []
        this.ensureSelectedOption()
      } catch (error) {
        this.options = []
      } finally {
        this.loading = false
      }
    },
    remoteSearch(keyword) {
      this.loadOptions(keyword)
    },
    ensureOptions() {
      if (!this.options.length) {
        this.loadOptions('')
      }
    },
    // 当前值还没被远程结果带回时保留一个占位项，避免编辑态选择框显示裸 ID。
    ensureSelectedOption() {
      if (this.value === null || this.value === undefined || this.value === '') {
        return
      }
      const exists = this.options.some(option => String(this.optionValue(option)) === String(this.value))
      if (!exists) {
        this.options = [{
          id: this.value,
          userId: this.value,
          label: `成员 ${this.value}`,
          subtitle: '当前负责人'
        }].concat(this.options)
      }
    },
    handleChange(value) {
      this.$emit('input', value || null)
      this.$emit('change', value || null)
    },
    handleClear() {
      this.$emit('input', null)
      this.$emit('change', null)
    },
    optionValue(option) {
      return option.userId || option.id
    },
    optionLabel(option) {
      return option.label || option.name || `成员 ${this.optionValue(option)}`
    }
  }
}
</script>

<style scoped>
.full-field {
  width: 100%;
}

.el-select-dropdown__item small {
  color: #909399;
  float: right;
  font-size: 12px;
}
</style>
