<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 流程</p>
        <h1>审批中心</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadApprovals">刷新</el-button>
      </div>
    </div>

    <el-tabs v-model="activeScope" @tab-click="loadApprovals">
      <el-tab-pane label="待我审批" name="pending" />
      <el-tab-pane label="我发起的" name="initiated" />
      <el-tab-pane label="已完成" name="completed" />
    </el-tabs>

    <el-table :data="approvalRows" stripe v-loading="loading" empty-text="暂无审批记录">
      <el-table-column prop="definitionName" label="审批类型" min-width="140" />
      <el-table-column label="对象" min-width="180">
        <template slot-scope="{ row }">
          <span>{{ approvalObjectText(row) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template slot-scope="{ row }">
          <el-tag size="mini" :type="approvalStatusTagType(row.approvalStatus)">
            {{ approvalStatusText(row.approvalStatus) }}
          </el-tag>
          <el-tag v-if="isApprovalOverdue(row)" size="mini" type="danger" class="approval-overdue-tag">超时</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="发起时间" min-width="150" />
      <el-table-column prop="updatedAt" label="更新时间" min-width="150" />
      <el-table-column label="操作" width="220">
        <template slot-scope="{ row }">
          <el-button type="text" size="small" @click="openApprovalDetail(row)">查看详情</el-button>
          <el-button type="text" size="small" @click="openBusinessObject(row)">查看对象</el-button>
          <template v-if="row.approvalStatus === 'pending' && activeScope === 'pending'">
            <el-button type="text" size="small" :loading="actingApprovalId === row.id" @click="submitApproval(row, 'approve')">通过</el-button>
            <el-button type="text" size="small" class="danger-action" :loading="actingApprovalId === row.id" @click="submitApproval(row, 'reject')">拒绝</el-button>
          </template>
          <el-button
            v-if="row.approvalStatus === 'pending' && activeScope === 'initiated'"
            type="text"
            size="small"
            class="danger-action"
            :loading="actingApprovalId === row.id"
            @click="submitApproval(row, 'withdraw')"
          >撤回</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-drawer
      title="审批详情"
      :visible.sync="approvalDetailVisible"
      size="420px"
      custom-class="approval-detail-drawer"
    >
      <div v-if="selectedApproval" class="approval-detail-body">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="审批类型">{{ approvalObjectTypeText(selectedApproval.objectType) }}</el-descriptions-item>
          <el-descriptions-item label="关联对象">{{ selectedApproval.objectSummary || approvalObjectText(selectedApproval) }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ approvalStatusText(selectedApproval.approvalStatus) }}</el-descriptions-item>
          <el-descriptions-item label="发起人">{{ selectedApproval.initiatorUserId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="审批角色">{{ selectedApproval.currentApproverRoleCode || '-' }}</el-descriptions-item>
          <el-descriptions-item label="发起时间">{{ selectedApproval.createdAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="更新时间">{{ selectedApproval.updatedAt || '-' }}</el-descriptions-item>
        </el-descriptions>
        <el-alert
          v-if="isApprovalOverdue(selectedApproval)"
          class="approval-detail-alert"
          type="warning"
          title="该审批已超过 24 小时未处理"
          :closable="false"
        />
      </div>
    </el-drawer>
  </section>
</template>

<script>
import {
  approveTenantApproval,
  fetchTenantApprovals,
  rejectTenantApproval,
  withdrawTenantApproval
} from '../api/tenant'

export default {
  name: 'TenantApprovalCenter',
  data() {
    return {
      activeScope: 'pending',
      loading: false,
      actingApprovalId: null,
      approvalRows: [],
      approvalDetailVisible: false,
      selectedApproval: null
    }
  },
  created() {
    this.loadApprovals()
  },
  methods: {
    // 按当前页签读取审批中心列表，具体可见范围由后端基于登录人和角色收敛。
    async loadApprovals() {
      this.loading = true
      try {
        const response = await fetchTenantApprovals({ scope: this.activeScope })
        this.approvalRows = response.data.data || []
      } catch (error) {
        this.approvalRows = []
        this.$message.error('审批列表加载失败')
      } finally {
        this.loading = false
      }
    },
    // 审批动作只提交意见，实例归属、节点权限和业务状态变更都由后端统一校验。
    async submitApproval(row, action) {
      this.actingApprovalId = row.id
      try {
        if (action === 'approve') {
          await approveTenantApproval(row.id, { comment: '审批通过' })
          this.$message.success('审批已通过')
        } else if (action === 'reject') {
          await rejectTenantApproval(row.id, { comment: '审批拒绝' })
          this.$message.success('审批已拒绝')
        } else {
          await withdrawTenantApproval(row.id, { comment: '发起人撤回' })
          this.$message.success('审批已撤回')
        }
        await this.loadApprovals()
      } catch (error) {
        this.$message.error('审批操作失败')
      } finally {
        this.actingApprovalId = null
      }
    },
    // 打开审批详情抽屉，只展示审批摘要、状态和对象编号，不展示敏感配置。
    openApprovalDetail(row) {
      this.selectedApproval = row
      this.approvalDetailVisible = true
    },
    // 根据审批对象类型跳转到现有业务页面，详情定位由目标页面继续处理。
    openBusinessObject(row) {
      const objectType = row.objectType
      if (objectType === 'quote' || objectType === 'contract' || objectType === 'opportunity') {
        this.$router.push({ path: '/tenant/crm/opportunities', query: { objectId: row.objectId, objectType } })
        return
      }
      this.$router.push({ path: '/tenant/crm/customers', query: { objectId: row.objectId, objectType } })
    },
    approvalObjectText(row) {
      return `${this.approvalObjectTypeText(row.objectType)} #${row.objectId || '-'}`
    },
    approvalObjectTypeText(value) {
      const labels = {
        quote: '报价',
        contract: '合同',
        contract_void: '合同作废',
        customer_transfer: '客户转移',
        handover_review: '交接复核',
        quote_discount: '折扣',
        opportunity: '商机',
        customer: '客户'
      }
      return labels[value] || '业务对象'
    },
    approvalStatusText(value) {
      const labels = {
        pending: '待审批',
        approved: '已通过',
        rejected: '已拒绝',
        withdrawn: '已撤回'
      }
      return labels[value] || value || '-'
    },
    approvalStatusTagType(value) {
      if (value === 'approved') return 'success'
      if (value === 'rejected') return 'danger'
      if (value === 'withdrawn') return 'info'
      return 'warning'
    },
    isApprovalOverdue(row) {
      return Boolean(row && row.overdue)
    }
  }
}
</script>

<style scoped>
.approval-overdue-tag {
  margin-left: 6px;
}

.approval-detail-body {
  padding: 0 16px 16px;
}

.approval-detail-alert {
  margin-top: 12px;
}
</style>
