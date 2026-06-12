<template>
  <div>
    <el-table class="customer-table-desktop" :data="customers" stripe v-loading="loading" @selection-change="$emit('selection-change', $event)">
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
          <el-button type="text" size="small" @click="$emit('open-playbook', scope.row)">内容助手</el-button>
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
    <div v-if="customers.length" v-loading="loading" class="mobile-customer-list">
      <article v-for="customer in customers" :key="customer.id" class="mobile-customer-card">
        <div class="mobile-customer-card__head">
          <div>
            <strong>{{ customer.name }}</strong>
            <span>{{ customer.contactName || '暂无联系人' }} · {{ customer.owner || '未分配' }}</span>
          </div>
          <el-tag size="small" :type="customerPriorityTagType(customer.priority)">
            {{ customer.priorityName || customerPriorityLabel(customer.priority) }}
          </el-tag>
        </div>
        <div class="mobile-customer-card__meta">
          <span>{{ customerLifecycleLabel(customer.lifecycleStage) }}</span>
          <span>{{ customerHealthLabel(customer.healthStatus) }}</span>
          <span>{{ customerActivityStatusLabel(customer) }}</span>
        </div>
        <div class="mobile-customer-card__score">
          <span>评分 {{ customer.customerScore || 0 }} · {{ customer.customerScoreLevel || '普通维护' }}</span>
          <span>{{ customer.unfollowedDays === null || customer.unfollowedDays === undefined ? '未跟进天数 -' : `${customer.unfollowedDays} 天未跟进` }}</span>
        </div>
        <div class="mobile-customer-bottom-actions">
          <el-button size="mini" @click="$emit('show-detail', customer)">详情</el-button>
          <el-button size="mini" @click="$emit('open-playbook', customer)">内容</el-button>
          <el-button
            v-if="canUseTenantButton('crm.customer.update')"
            size="mini"
            @click="$emit('edit', customer)"
          >编辑</el-button>
          <el-button
            v-if="canUseTenantButton('crm.customer.update')"
            size="mini"
            @click="$emit('transfer', customer)"
          >转移</el-button>
          <el-button
            v-if="canUseTenantButton('crm.customer.delete')"
            size="mini"
            class="danger-action"
            :loading="deletingCustomerId === customer.id"
            @click="$emit('delete', customer)"
          >删除</el-button>
        </div>
      </article>
    </div>
  </div>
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

<style scoped>
.mobile-customer-list {
  display: none;
}

.mobile-customer-card {
  display: grid;
  gap: 10px;
  padding: 12px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.mobile-customer-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.mobile-customer-card__head div {
  min-width: 0;
}

.mobile-customer-card__head strong,
.mobile-customer-card__head span,
.mobile-customer-card__meta span,
.mobile-customer-card__score span {
  display: block;
}

.mobile-customer-card__head strong {
  overflow-wrap: anywhere;
  color: #111827;
  font-size: 15px;
}

.mobile-customer-card__head span,
.mobile-customer-card__meta,
.mobile-customer-card__score {
  color: #64748b;
  font-size: 12px;
}

.mobile-customer-card__meta,
.mobile-customer-card__score {
  display: grid;
  gap: 6px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.mobile-customer-card__score {
  grid-template-columns: 1fr;
}

.mobile-customer-bottom-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.mobile-customer-bottom-actions .el-button {
  flex: 1 1 68px;
  min-height: 30px;
  margin-left: 0;
}

@media (max-width: 720px) {
  .customer-table-desktop {
    display: none;
  }

  .mobile-customer-list {
    display: grid;
    gap: 10px;
  }
}
</style>
