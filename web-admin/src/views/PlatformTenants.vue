<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>租户管理</h1>
      </div>
      <el-button type="primary" @click="createTenant">新增演示租户</el-button>
    </div>
    <el-table :data="tenants" stripe v-loading="loading">
      <el-table-column prop="name" label="企业" />
      <el-table-column prop="planName" label="套餐" />
      <el-table-column label="状态" width="110">
        <template slot-scope="{ row }">
          <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">
            {{ statusText(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="statusReason" label="状态原因" min-width="180">
        <template slot-scope="{ row }">{{ row.statusReason || '-' }}</template>
      </el-table-column>
      <el-table-column prop="usage" label="客户使用量" />
      <el-table-column label="操作" width="300">
        <template slot-scope="{ row }">
          <el-button type="text" @click="openTenantDetail(row)">详情</el-button>
          <el-button type="text" @click="openManualSubscription(row)">调整套餐</el-button>
          <el-button
            v-if="row.status === 'active'"
            type="text"
            class="danger-action"
            :loading="statusLoading[row.tenantId]"
            @click="changeTenantStatus(row, 'inactive')"
          >
            停用
          </el-button>
          <el-button
            v-else
            type="text"
            :loading="statusLoading[row.tenantId]"
            @click="changeTenantStatus(row, 'active')"
          >
            启用
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog title="租户详情" :visible.sync="detailDialogVisible" width="720px" @closed="resetTenantDetail">
      <div v-loading="detailLoading">
        <el-descriptions v-if="tenantDetail" :column="2" border size="small">
          <el-descriptions-item label="企业名称">{{ tenantDetail.name }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusText(tenantDetail.status) }}</el-descriptions-item>
          <el-descriptions-item label="状态原因" :span="2">{{ tenantDetail.statusReason || '-' }}</el-descriptions-item>
          <el-descriptions-item label="行业">{{ tenantDetail.industry || '-' }}</el-descriptions-item>
          <el-descriptions-item label="规模">{{ tenantDetail.companySize || '-' }}</el-descriptions-item>
          <el-descriptions-item label="联系人">{{ tenantDetail.contactName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="联系邮箱">{{ tenantDetail.contactEmail || '-' }}</el-descriptions-item>
          <el-descriptions-item label="当前套餐">{{ tenantDetail.subscription.planName }}</el-descriptions-item>
          <el-descriptions-item label="订阅来源">{{ tenantDetail.subscription.source }}</el-descriptions-item>
          <el-descriptions-item label="成员数">{{ tenantDetail.memberCount }}</el-descriptions-item>
          <el-descriptions-item label="客户容量">
            {{ tenantDetail.customerUsage }} / {{ tenantDetail.customerLimit }}
          </el-descriptions-item>
          <el-descriptions-item label="线索数">{{ tenantDetail.leadCount }}</el-descriptions-item>
          <el-descriptions-item label="地址">{{ tenantDetail.address || '-' }}</el-descriptions-item>
        </el-descriptions>

        <h3 class="detail-title">近期订单</h3>
        <el-table :data="tenantDetail ? tenantDetail.recentOrders : []" size="small" empty-text="暂无订单">
          <el-table-column prop="orderNo" label="订单号" min-width="140" />
          <el-table-column prop="planName" label="套餐" />
          <el-table-column prop="amountCent" label="金额（分）" width="100" />
          <el-table-column prop="status" label="状态" width="90" />
          <el-table-column prop="handlingStatus" label="处理状态" width="100" />
        </el-table>

        <h3 class="detail-title">状态变更历史</h3>
        <el-table
          :data="tenantStatusHistory"
          size="small"
          v-loading="statusHistoryLoading"
          empty-text="暂无状态变更记录"
        >
          <el-table-column prop="createdAt" label="时间" min-width="150" />
          <el-table-column prop="actionLabel" label="动作" width="110" />
          <el-table-column prop="detail" label="原因/详情" min-width="180">
            <template slot-scope="{ row }">{{ row.detail || '-' }}</template>
          </el-table-column>
          <el-table-column prop="actor" label="操作者" min-width="120">
            <template slot-scope="{ row }">{{ row.actor || '-' }}</template>
          </el-table-column>
        </el-table>
      </div>
      <span slot="footer">
        <el-button @click="detailDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="手动调整套餐" :visible.sync="manualDialogVisible" width="520px">
      <el-form ref="manualForm" :model="manualForm" :rules="manualRules" label-width="100px">
        <el-form-item label="企业">
          <el-input v-model="manualForm.tenantName" disabled />
        </el-form-item>
        <el-form-item label="目标套餐" prop="planCode">
          <el-select v-model="manualForm.planCode" placeholder="请选择套餐" style="width: 100%">
            <el-option
              v-for="plan in plans"
              :key="plan.code"
              :label="`${plan.name}（${plan.priceCent} 分）`"
              :value="plan.code"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="调整原因" prop="reason">
          <el-input
            v-model="manualForm.reason"
            type="textarea"
            :rows="3"
            maxlength="120"
            show-word-limit
            placeholder="例如：客户线下续费、补偿开通或运营调整"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="manualDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingManual" @click="saveManualSubscription">确认调整</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createPlatformTenant,
  fetchPlatformTenantDetail,
  fetchPlatformTenantStatusHistory,
  fetchPlatformPlans,
  fetchPlatformTenants,
  manualAdjustTenantSubscription,
  updatePlatformTenantStatus
} from '../api/platform'

export default {
  name: 'PlatformTenants',
  data() {
    return {
      tenants: [],
      plans: [],
      loading: false,
      savingManual: false,
      statusLoading: {},
      detailDialogVisible: false,
      detailLoading: false,
      tenantDetail: null,
      currentDetailTenantId: null,
      statusHistoryLoading: false,
      tenantStatusHistory: [],
      manualDialogVisible: false,
      manualForm: {
        tenantId: null,
        tenantName: '',
        planCode: '',
        reason: ''
      },
      manualRules: {
        planCode: [{ required: true, message: '请选择目标套餐', trigger: 'change' }],
        reason: [{ required: true, message: '请输入调整原因', trigger: 'blur' }]
      }
    }
  },
  async created() {
    await Promise.all([this.loadTenants(), this.loadPlans()])
  },
  methods: {
    // 加载平台租户列表，只有平台角色可以访问该接口。
    async loadTenants() {
      this.loading = true
      try {
        const response = await fetchPlatformTenants()
        this.tenants = response.data.data
      } finally {
        this.loading = false
      }
    },
    // 加载平台套餐列表，手动调整订阅时只能选择服务端真实套餐定义。
    async loadPlans() {
      const response = await fetchPlatformPlans()
      this.plans = response.data.data
    },
    // 创建演示租户，模拟平台运营新增企业客户。
    async createTenant() {
      await createPlatformTenant({
        name: `演示租户${this.tenants.length + 1}`,
        planCode: 'basic'
      })
      await this.loadTenants()
    },
    // 将租户启停用操作显式交给平台运营触发，后端负责校验平台角色并记录审计。
    async changeTenantStatus(row, status) {
      const actionText = status === 'active' ? '启用' : '停用'
      let statusReason = ''
      try {
        const result = await this.$prompt(`请输入${actionText}企业「${row.name}」的原因`, '租户状态确认', {
          confirmButtonText: actionText,
          cancelButtonText: '取消',
          inputType: 'textarea',
          inputPlaceholder: status === 'active' ? '例如：客户续费后恢复服务' : '例如：客户长期欠费，暂停服务',
          inputValidator: value => {
            if (!value || !value.trim()) {
              return '请输入状态变更原因'
            }
            if (value.trim().length > 120) {
              return '状态变更原因不能超过 120 个字符'
            }
            return true
          },
          type: status === 'active' ? 'info' : 'warning'
        })
        statusReason = result.value.trim()
      } catch (error) {
        return
      }
      this.$set(this.statusLoading, row.tenantId, true)
      try {
        await updatePlatformTenantStatus(row.tenantId, { status, statusReason })
        this.$message.success(`租户已${actionText}`)
        await this.loadTenants()
      } finally {
        this.$set(this.statusLoading, row.tenantId, false)
      }
    },
    // 将后端状态码转换为平台运营可读文本，避免直接展示内部枚举。
    statusText(status) {
      return status === 'active' ? '启用中' : '已停用'
    },
    // 打开租户详情弹窗，详情数据来自平台真实聚合接口，避免列表字段不足影响运营判断。
    async openTenantDetail(row) {
      this.resetTenantDetail()
      const tenantId = row.tenantId
      this.currentDetailTenantId = tenantId
      this.detailDialogVisible = true
      this.detailLoading = true
      this.statusHistoryLoading = true
      try {
        const [detailResponse] = await Promise.all([
          fetchPlatformTenantDetail(row.tenantId),
          this.loadTenantStatusHistory(tenantId)
        ])
        if (this.currentDetailTenantId === tenantId) {
          this.tenantDetail = detailResponse.data.data
        }
      } finally {
        if (this.currentDetailTenantId === tenantId) {
          this.detailLoading = false
          this.statusHistoryLoading = false
        }
      }
    },
    // 加载租户状态变更历史，只展示后端返回的脱敏审计字段，避免暴露敏感信息。
    async loadTenantStatusHistory(tenantId) {
      const response = await fetchPlatformTenantStatusHistory(tenantId)
      if (this.currentDetailTenantId === tenantId) {
        this.tenantStatusHistory = response.data.data || []
      }
    },
    // 清理租户详情弹窗状态，避免重新打开时短暂展示上一租户的状态历史。
    resetTenantDetail() {
      this.tenantDetail = null
      this.currentDetailTenantId = null
      this.tenantStatusHistory = []
      this.detailLoading = false
      this.statusHistoryLoading = false
    },
    // 打开手动调整弹窗，操作必须记录原因以便后续审计追踪。
    openManualSubscription(row) {
      this.manualForm = {
        tenantId: row.tenantId,
        tenantName: row.name,
        planCode: row.planCode || '',
        reason: ''
      }
      this.manualDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.manualForm) {
          this.$refs.manualForm.clearValidate()
        }
      })
    },
    // 保存手动套餐调整，后端会真实写入订阅表并记录审计日志。
    async saveManualSubscription() {
      await this.$refs.manualForm.validate()
      this.savingManual = true
      try {
        await manualAdjustTenantSubscription(this.manualForm.tenantId, {
          planCode: this.manualForm.planCode,
          reason: this.manualForm.reason
        })
        this.$message.success('租户套餐已调整')
        this.manualDialogVisible = false
        await this.loadTenants()
      } finally {
        this.savingManual = false
      }
    }
  }
}
</script>

<style scoped>
.danger-action {
  color: #f56c6c;
}

.detail-title {
  margin: 18px 0 10px;
  font-size: 15px;
}
</style>
