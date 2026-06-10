<template>
  <section class="assignment-config-page">
    <div class="page-header">
      <div>
        <h1>分配规则</h1>
        <p>区域、线索队列、成员容量和当前规则影响范围</p>
      </div>
      <el-button icon="el-icon-refresh" :loading="loading" @click="loadOverview">刷新</el-button>
    </div>

    <section class="filter-bar">
      <el-select v-model="filters.objectScope" size="small" @change="loadOverview">
        <el-option label="线索" value="lead" />
        <el-option label="客户" value="customer" />
      </el-select>
      <el-select v-model="filters.queueId" size="small" clearable placeholder="全部队列" @change="loadOverview">
        <el-option
          v-for="queue in queues"
          :key="queue.id"
          :label="queue.queueName"
          :value="queue.id"
        />
      </el-select>
    </section>

    <section class="summary-grid">
      <div class="summary-item">
        <span>启用区域</span>
        <strong>{{ summary.activeRegionCount || 0 }}/{{ summary.regionCount || 0 }}</strong>
      </div>
      <div class="summary-item">
        <span>启用队列</span>
        <strong>{{ summary.activeQueueCount || 0 }}/{{ summary.queueCount || 0 }}</strong>
      </div>
      <div class="summary-item">
        <span>可用成员</span>
        <strong>{{ summary.activeMemberCount || 0 }}/{{ summary.memberCount || 0 }}</strong>
      </div>
      <div class="summary-item">
        <span>命中候选</span>
        <strong>{{ summary.eligibleCount || 0 }}</strong>
      </div>
      <div class="summary-item warning">
        <span>排除项</span>
        <strong>{{ summary.excludedCount || 0 }}</strong>
      </div>
    </section>

    <section class="config-section">
      <div class="section-title">
        <h2>区域配置</h2>
        <el-tag size="small" type="info">{{ regions.length }} 个区域</el-tag>
      </div>
      <el-table :data="regions" size="small" border>
        <el-table-column prop="regionCode" label="区域编码" min-width="130" />
        <el-table-column prop="regionName" label="区域名称" min-width="160" />
        <el-table-column prop="ownerUserId" label="负责人" width="120" />
        <el-table-column prop="status" label="状态" width="100">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="180" />
      </el-table>
    </section>

    <section class="config-section">
      <div class="section-title">
        <h2>线索队列</h2>
        <el-tag size="small" type="info">按 priority 升序命中</el-tag>
      </div>
      <el-table :data="queues" size="small" border>
        <el-table-column prop="queueCode" label="队列编码" min-width="130" />
        <el-table-column prop="queueName" label="队列名称" min-width="160" />
        <el-table-column prop="regionName" label="区域" min-width="130" />
        <el-table-column prop="objectScope" label="对象" width="90" />
        <el-table-column prop="priority" label="优先级" width="90" />
        <el-table-column prop="defaultCapacity" label="默认容量" width="100" />
        <el-table-column prop="claimLimit" label="claimLimit" width="110" />
        <el-table-column prop="status" label="状态" width="100">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <section class="config-section">
      <div class="section-title">
        <h2>队列成员</h2>
        <el-tag size="small" type="info">容量与轮询权重</el-tag>
      </div>
      <el-table :data="members" size="small" border>
        <el-table-column prop="queueId" label="队列编号" width="110" />
        <el-table-column prop="memberUserId" label="成员用户" width="120" />
        <el-table-column prop="capacity" label="容量" width="90" />
        <el-table-column prop="currentLoad" label="当前负载" width="100" />
        <el-table-column prop="roundRobinWeight" label="roundRobinWeight" width="150" />
        <el-table-column label="容量占用" min-width="180">
          <template slot-scope="{ row }">
            <el-progress :percentage="loadPercent(row)" :stroke-width="8" />
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <section class="config-section">
      <div class="section-title">
        <h2>规则影响范围</h2>
        <el-tag size="small" :type="ruleImpact.excludedCount ? 'warning' : 'success'">
          {{ ruleImpact.eligibleCount || 0 }} 可分配 / {{ ruleImpact.excludedCount || 0 }} 排除
        </el-tag>
      </div>
      <div class="impact-layout">
        <div>
          <h3>可用候选</h3>
          <el-table :data="ruleImpact.eligibleMembers || []" size="small" border>
            <el-table-column prop="memberUserId" label="成员" width="100" />
            <el-table-column prop="queueName" label="队列" min-width="140" />
            <el-table-column prop="capacity" label="容量" width="80" />
            <el-table-column prop="currentLoad" label="负载" width="80" />
            <el-table-column prop="roundRobinWeight" label="权重" width="80" />
          </el-table>
        </div>
        <div>
          <h3>排除说明</h3>
          <el-table :data="ruleImpact.excludedMembers || []" size="small" border>
            <el-table-column prop="memberUserId" label="成员" width="100" />
            <el-table-column prop="queueName" label="队列" min-width="140" />
            <el-table-column prop="excludeReason" label="原因" min-width="160" />
          </el-table>
        </div>
      </div>
    </section>
  </section>
</template>

<script>
import { fetchTenantAssignmentConfigOverview } from '../api/tenant'

export default {
  name: 'TenantAssignmentConfig',
  data() {
    return {
      loading: false,
      filters: {
        objectScope: 'lead',
        queueId: null
      },
      regions: [],
      queues: [],
      members: [],
      summary: {},
      ruleImpact: {}
    }
  },
  created() {
    this.loadOverview()
  },
  methods: {
    // 加载当前租户分配配置总览，后端会按登录态校验租户和权限。
    async loadOverview() {
      this.loading = true
      try {
        const { data } = await fetchTenantAssignmentConfigOverview(this.filters)
        const overview = data || {}
        this.regions = overview.regions || []
        this.queues = overview.queues || []
        this.members = overview.members || []
        this.summary = overview.summary || {}
        this.ruleImpact = overview.ruleImpact || {}
      } finally {
        this.loading = false
      }
    },
    // 将状态编码转为 Element UI 标签类型，便于表格快速扫描。
    statusType(status) {
      return status === 'active' ? 'success' : 'info'
    },
    // 将状态编码转为中文展示，避免配置页暴露过多内部枚举。
    statusText(status) {
      return status === 'active' ? '启用' : '停用'
    },
    // 计算成员容量占用比例，容量异常时回退为 0，避免进度条显示错误。
    loadPercent(row) {
      const capacity = Number(row.capacity || 0)
      const currentLoad = Number(row.currentLoad || 0)
      if (!capacity) {
        return 0
      }
      return Math.min(100, Math.round((currentLoad / capacity) * 100))
    }
  }
}
</script>

<style scoped>
.assignment-config-page {
  padding: 24px;
  background: #f8fafc;
  min-height: 100%;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.page-header h1 {
  margin: 0;
  font-size: 24px;
  color: #0f172a;
}

.page-header p {
  margin: 6px 0 0;
  color: #64748b;
}

.filter-bar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.summary-item {
  border: 1px solid #e2e8f0;
  background: #ffffff;
  border-radius: 8px;
  padding: 14px 16px;
}

.summary-item span {
  display: block;
  color: #64748b;
  font-size: 13px;
  margin-bottom: 8px;
}

.summary-item strong {
  color: #0f172a;
  font-size: 22px;
}

.summary-item.warning strong {
  color: #b45309;
}

.config-section {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 16px;
}

.section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.section-title h2 {
  margin: 0;
  font-size: 17px;
  color: #0f172a;
}

.impact-layout {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.impact-layout h3 {
  margin: 0 0 10px;
  color: #334155;
  font-size: 14px;
}

@media (max-width: 768px) {
  .assignment-config-page {
    padding: 16px;
  }

  .page-header,
  .filter-bar,
  .section-title {
    align-items: stretch;
    flex-direction: column;
  }

  .summary-grid,
  .impact-layout {
    grid-template-columns: 1fr;
  }
}
</style>
