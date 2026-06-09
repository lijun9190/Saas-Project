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
import { fetchTenantSelectableDepartments } from '../../api/tenant'

export default {
  name: 'TenantDepartmentSelect',
  props: {
    value: {
      type: [Number, String],
      default: null
    },
    placeholder: {
      type: String,
      default: '请选择部门'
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
    }
  },
  created() {
    this.loadOptions('')
  },
  methods: {
    // 远程搜索部门时只提交关键词和数量，部门可见范围由后端数据范围收敛。
    async loadOptions(keyword) {
      this.loading = true
      try {
        const response = await fetchTenantSelectableDepartments({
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
    // 编辑态已有部门值但远程列表未命中时，先显示占位项并等待后续搜索结果替换。
    ensureSelectedOption() {
      if (this.value === null || this.value === undefined || this.value === '') {
        return
      }
      const exists = this.options.some(option => String(this.optionValue(option)) === String(this.value))
      if (!exists) {
        this.options = [{
          id: this.value,
          label: `部门 ${this.value}`,
          subtitle: '当前部门'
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
      return option.id || option.departmentId
    },
    optionLabel(option) {
      return option.label || option.departmentName || `部门 ${this.optionValue(option)}`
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
