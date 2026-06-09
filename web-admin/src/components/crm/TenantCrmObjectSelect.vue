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
import { fetchTenantCrmSelectorOptions } from '../../api/tenant'

export default {
  name: 'TenantCrmObjectSelect',
  props: {
    value: {
      type: [Number, String],
      default: null
    },
    objectType: {
      type: String,
      required: true
    },
    customerId: {
      type: [Number, String],
      default: null
    },
    ownerUserId: {
      type: [Number, String],
      default: null
    },
    status: {
      type: String,
      default: ''
    },
    placeholder: {
      type: String,
      default: '请选择对象'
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
    objectType() {
      this.loadOptions('')
    },
    customerId() {
      this.loadOptions('')
    },
    ownerUserId() {
      this.loadOptions('')
    },
    status() {
      this.loadOptions('')
    }
  },
  created() {
    this.loadOptions('')
  },
  methods: {
    // 远程搜索 CRM 对象时只提交选择器白名单参数，租户和权限范围由后端兜底。
    async loadOptions(keyword) {
      if (!this.objectType) {
        this.options = []
        return
      }
      this.loading = true
      try {
        const response = await fetchTenantCrmSelectorOptions(this.objectType, {
          keyword: keyword || undefined,
          customerId: this.customerId || undefined,
          ownerUserId: this.ownerUserId || undefined,
          status: this.status || undefined,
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
    // 当前对象值未在远程结果中时保留占位，避免编辑态或复核态直接显示裸编号。
    ensureSelectedOption() {
      if (this.value === null || this.value === undefined || this.value === '') {
        return
      }
      const exists = this.options.some(option => String(this.optionValue(option)) === String(this.value))
      if (!exists) {
        this.options = [{
          id: this.value,
          label: `对象 ${this.value}`,
          subtitle: '当前选择',
          objectType: this.objectType,
          status: ''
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
      return option.id
    },
    optionLabel(option) {
      return option.label || `对象 ${this.optionValue(option)}`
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
