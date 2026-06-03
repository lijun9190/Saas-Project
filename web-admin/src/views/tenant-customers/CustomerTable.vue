<template>
  <el-table :data="customers" stripe v-loading="loading" @selection-change="$emit('selection-change', $event)">
    <el-table-column type="selection" width="44" />
    <el-table-column prop="name" label="客户名称" />
    <el-table-column prop="contactName" label="联系人" />
    <el-table-column prop="owner" label="负责人" />
    <el-table-column prop="industry" label="行业" min-width="110" />
    <el-table-column prop="region" label="地区" min-width="100" />
    <el-table-column label="生命周期" min-width="120">
      <template slot-scope="{ row }">
        <el-tag size="mini" type="info">{{ customerLifecycleLabel(row.lifecycleStage) }}</el-tag>
      </template>
    </el-table-column>
    <el-table-column label="健康状态" min-width="110">
      <template slot-scope="{ row }">
        <el-tag size="mini" :type="customerHealthTagType(row.healthStatus)">
          {{ customerHealthLabel(row.healthStatus) }}
        </el-tag>
      </template>
    </el-table-column>
    <el-table-column label="优先级" width="110">
      <template slot-scope="{ row }">
        <el-tag size="mini" :type="customerPriorityTagType(row.priority)">
          {{ row.priorityName || customerPriorityLabel(row.priority) }}
        </el-tag>
      </template>
    </el-table-column>
    <el-table-column label="客户评分" width="120">
      <template slot-scope="{ row }">
        <el-tag size="mini" :type="customerScoreTagType(row.customerScore)">
          {{ row.customerScore || 0 }} · {{ row.customerScoreLevel || '普通维护' }}
        </el-tag>
        <el-popover
          v-if="row.customerScoreFactors && row.customerScoreFactors.length"
          placement="top"
          trigger="hover"
          width="260"
        >
          <div class="score-factor-title">评分构成</div>
          <div
            v-for="factor in row.customerScoreFactors"
            :key="factor.code"
            class="score-factor-row"
          >
            <span>{{ customerScoreFactorText(factor) }}</span>
            <strong>+{{ factor.score || 0 }}</strong>
          </div>
          <el-button slot="reference" type="text" size="mini" class="score-factor-trigger">构成</el-button>
        </el-popover>
      </template>
    </el-table-column>
    <el-table-column label="活跃度" min-width="120">
      <template slot-scope="{ row }">
        <el-tag size="mini" :type="customerActivityStatusTagType(row.activityStatus)">
          {{ customerActivityStatusLabel(row) }}
        </el-tag>
      </template>
    </el-table-column>
    <el-table-column label="未跟进天数" min-width="120">
      <template slot-scope="{ row }">
        <span>{{ row.unfollowedDays === null || row.unfollowedDays === undefined ? '-' : `${row.unfollowedDays} 天` }}</span>
      </template>
    </el-table-column>
    <el-table-column label="操作" width="230">
      <template slot-scope="scope">
        <el-button type="text" size="small" @click="$emit('show-detail', scope.row)">详情</el-button>
        <el-button
          v-if="canUseTenantButton('crm.customer.update')"
          type="text"
          size="small"
          @click="$emit('edit', scope.row)"
        >编辑</el-button>
        <el-button
          v-if="canUseTenantButton('crm.customer.update')"
          type="text"
          size="small"
          @click="$emit('transfer', scope.row)"
        >转移</el-button>
        <el-button
          v-if="canUseTenantButton('crm.customer.delete')"
          type="text"
          size="small"
          class="danger-action"
          :loading="deletingCustomerId === scope.row.id"
          @click="$emit('delete', scope.row)"
        >删除</el-button>
      </template>
    </el-table-column>
  </el-table>
</template>

<script>
export default {
  name: 'CustomerTable',
  props: {
    customers: {
      type: Array,
      required: true
    },
    loading: {
      type: Boolean,
      default: false
    },
    deletingCustomerId: {
      type: [Number, String],
      default: null
    },
    canUseTenantButton: {
      type: Function,
      required: true
    },
    customerLifecycleLabel: {
      type: Function,
      required: true
    },
    customerHealthLabel: {
      type: Function,
      required: true
    },
    customerHealthTagType: {
      type: Function,
      required: true
    },
    customerPriorityLabel: {
      type: Function,
      required: true
    },
    customerPriorityTagType: {
      type: Function,
      required: true
    },
    customerScoreTagType: {
      type: Function,
      required: true
    },
    customerScoreFactorText: {
      type: Function,
      required: true
    },
    customerActivityStatusLabel: {
      type: Function,
      required: true
    },
    customerActivityStatusTagType: {
      type: Function,
      required: true
    }
  }
}
</script>
