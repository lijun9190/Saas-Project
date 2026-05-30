<template>
  <div class="report-chart" :class="`report-chart-${type}`">
    <div v-if="type === 'funnel'" class="chart-funnel">
      <button
        v-for="row in normalizedRows"
        :key="row.key"
        type="button"
        class="chart-funnel-row"
        @click="$emit('select', row.raw)"
      >
        <span>{{ row.label }}</span>
        <div>
          <i :style="{ width: row.width }"></i>
        </div>
        <strong>{{ row.valueText }}</strong>
        <em>{{ row.metaText }}</em>
      </button>
    </div>
    <div v-else-if="type === 'line'" class="chart-line">
      <svg viewBox="0 0 320 120" preserveAspectRatio="none">
        <polyline :points="linePoints" fill="none" stroke="#2563eb" stroke-width="3" />
      </svg>
    </div>
    <div v-else class="chart-bars">
      <div v-for="row in normalizedRows" :key="row.key" class="chart-bar-row">
        <span>{{ row.label }}</span>
        <div><i :style="{ width: row.width }"></i></div>
        <strong>{{ row.valueText }}</strong>
      </div>
    </div>
  </div>
</template>

<script>
export default {
  name: 'ReportChart',
  props: {
    type: {
      type: String,
      default: 'bar',
      validator: value => ['bar', 'line', 'funnel'].indexOf(value) >= 0
    },
    rows: {
      type: Array,
      default: () => []
    },
    labelKey: {
      type: String,
      default: 'label'
    },
    valueKey: {
      type: String,
      default: 'value'
    },
    metaKey: {
      type: String,
      default: ''
    }
  },
  computed: {
    // 将不同报表行归一为图表渲染字段，页面只负责传入业务数据。
    normalizedRows() {
      const max = Math.max(...(this.rows || []).map(row => Number(row[this.valueKey] || 0)), 1)
      return (this.rows || []).map((row, index) => {
        const value = Number(row[this.valueKey] || 0)
        const meta = this.metaKey ? row[this.metaKey] : null
        return {
          key: row.stage || row.id || row[this.labelKey] || index,
          raw: row,
          label: row[this.labelKey] || '-',
          valueText: String(value),
          metaText: meta === null || meta === undefined ? '' : String(meta),
          width: `${Math.max(8, Math.round(value * 100 / max))}%`
        }
      })
    },
    linePoints() {
      const rows = this.normalizedRows
      if (!rows.length) {
        return '0,110 320,110'
      }
      const max = Math.max(...rows.map(row => Number(row.raw[this.valueKey] || 0)), 1)
      return rows.map((row, index) => {
        const x = rows.length === 1 ? 160 : Math.round(index * 320 / (rows.length - 1))
        const y = 110 - Math.round(Number(row.raw[this.valueKey] || 0) * 100 / max)
        return `${x},${y}`
      }).join(' ')
    }
  }
}
</script>

<style scoped>
.report-chart {
  width: 100%;
}

.chart-funnel,
.chart-bars {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chart-funnel-row,
.chart-bar-row {
  display: grid;
  grid-template-columns: minmax(90px, 1fr) minmax(120px, 2fr) 80px 80px;
  gap: 10px;
  align-items: center;
  width: 100%;
  padding: 8px 0;
  text-align: left;
  background: transparent;
  border: 0;
  border-bottom: 1px solid #edf2f7;
  cursor: pointer;
}

.chart-bar-row {
  grid-template-columns: minmax(90px, 1fr) minmax(120px, 2fr) 80px;
  cursor: default;
}

.chart-funnel-row span,
.chart-bar-row span,
.chart-funnel-row em {
  overflow: hidden;
  color: #64748b;
  font-size: 12px;
  font-style: normal;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chart-funnel-row div,
.chart-bar-row div {
  overflow: hidden;
  height: 12px;
  background: #e5e7eb;
  border-radius: 999px;
}

.chart-funnel-row i,
.chart-bar-row i {
  display: block;
  height: 100%;
  background: #2563eb;
  border-radius: 999px;
}

.chart-funnel-row strong,
.chart-bar-row strong {
  color: #111827;
  font-size: 13px;
}

.chart-line {
  height: 160px;
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.chart-line svg {
  width: 100%;
  height: 100%;
}

@media (max-width: 720px) {
  .chart-funnel-row,
  .chart-bar-row {
    grid-template-columns: 1fr;
  }
}
</style>
