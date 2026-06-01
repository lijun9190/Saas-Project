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
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="发起时间" min-width="150" />
      <el-table-column prop="updatedAt" label="更新时间" min-width="150" />
      <el-table-column label="操作" width="220">
        <template slot-scope="{ row }">
          <el-button type="text" size="small" @click="openBusinessObject(row)">查看对象</el-button>
          <template v-if="row.approvalStatus === 'pending' && activeScope === 'pending'">
            <el-button type="text" size="small" :loading="actingApprovalId === row.id" @click="submitApproval(row, 'approve')">通过</el-button>
            <el-button type="text" size="small" class="danger-action" :loading="actingApprovalId === row.id" @click="submitApproval(row, 'reject')">拒绝</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script>
import {
  approveTenantApproval,
  fetchTenantApprovals,
  rejectTenantApproval
} from '../api/tenant'

export default {
  name: 'TenantApprovalCenter',
  data() {
    return {
      activeScope: 'pending',
      loading: false,
      actingApprovalId: null,
      approvalRows: []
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
        } else {
          await rejectTenantApproval(row.id, { comment: '审批拒绝' })
          this.$message.success('审批已拒绝')
        }
        await this.loadApprovals()
      } catch (error) {
        this.$message.error('审批操作失败')
      } finally {
        this.actingApprovalId = null
      }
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
        opportunity: '商机',
        customer: '客户'
      }
      return labels[value] || '业务对象'
    },
    approvalStatusText(value) {
      const labels = {
        pending: '待审批',
        approved: '已通过',
        rejected: '已拒绝'
      }
      return labels[value] || value || '-'
    },
    approvalStatusTagType(value) {
      if (value === 'approved') return 'success'
      if (value === 'rejected') return 'danger'
      return 'warning'
    }
  }
}
</script>
