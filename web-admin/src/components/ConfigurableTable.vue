<template>
  <div class="configurable-table">
    <div class="configurable-table__toolbar">
      <el-select
        v-model="activeColumnKeys"
        class="configurable-table__columns"
        multiple
        collapse-tags
        size="small"
        placeholder="显示列"
        @change="emitColumnChange"
      >
        <el-option
          v-for="column in columns"
          :key="column.prop"
          :label="column.label"
          :value="column.prop"
        />
      </el-select>
      <el-button size="small" icon="el-icon-star-off" @click="saveCurrentView">保存视图</el-button>
    </div>
    <el-table :data="data" stripe v-loading="loading">
      <el-table-column
        v-for="column in visibleColumns"
        :key="column.prop"
        :prop="column.prop"
        :label="column.label"
        :min-width="column.minWidth || 120"
      />
    </el-table>
  </div>
</template>

<script>
export default {
  name: 'ConfigurableTable',
  props: {
    data: {
      type: Array,
      default: () => []
    },
    columns: {
      type: Array,
      default: () => []
    },
    value: {
      type: Array,
      default: () => []
    },
    loading: {
      type: Boolean,
      default: false
    }
  },
  data() {
    return {
      activeColumnKeys: []
    }
  },
  computed: {
    // 根据用户保存的列配置计算实际渲染列，空配置时默认展示全部列。
    visibleColumns() {
      const keys = this.activeColumnKeys.length ? this.activeColumnKeys : this.columns.map(column => column.prop)
      return this.columns.filter(column => keys.indexOf(column.prop) >= 0)
    }
  },
  watch: {
    // 同步外部列配置，刷新页面后可由父组件传入保存的列偏好。
    value: {
      immediate: true,
      handler(value) {
        this.activeColumnKeys = Array.isArray(value) && value.length ? value.slice() : this.columns.map(column => column.prop)
      }
    },
    // 列定义变化时补齐默认列，避免动态列为空导致表格不可读。
    columns() {
      if (!this.activeColumnKeys.length) {
        this.activeColumnKeys = this.columns.map(column => column.prop)
      }
    }
  },
  methods: {
    // 通知父组件列配置变化，父组件负责调用后端保存个人偏好。
    emitColumnChange() {
      this.$emit('input', this.activeColumnKeys.slice())
      this.$emit('column-change', this.activeColumnKeys.slice())
    },
    // 触发保存当前视图事件，视图名和筛选条件由父组件按具体页面提供。
    saveCurrentView() {
      this.$emit('save-view', {
        columns: this.activeColumnKeys.slice()
      })
    }
  }
}
</script>

<style scoped>
.configurable-table__toolbar {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-bottom: 12px;
}

.configurable-table__columns {
  width: 220px;
}
</style>
