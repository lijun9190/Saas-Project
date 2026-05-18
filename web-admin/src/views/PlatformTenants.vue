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
      <el-table-column prop="usage" label="客户使用量" />
      <el-table-column label="操作" width="240">
        <template slot-scope="{ row }">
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
      try {
        await this.$confirm(`确认${actionText}企业「${row.name}」？`, '租户状态确认', {
          confirmButtonText: actionText,
          cancelButtonText: '取消',
          type: status === 'active' ? 'info' : 'warning'
        })
      } catch (error) {
        return
      }
      this.$set(this.statusLoading, row.tenantId, true)
      try {
        await updatePlatformTenantStatus(row.tenantId, { status })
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
</style>
