<template>
  <section class="platform-plans">
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>套餐配置</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadPlans">刷新</el-button>
        <el-button type="primary" icon="el-icon-plus" :disabled="!canManagePlatformPlan" @click="openCreatePlan">
          新增套餐
        </el-button>
      </div>
    </div>

    <el-table :data="plans" border v-loading="loading" row-key="code" empty-text="暂无套餐">
      <el-table-column type="expand">
        <template slot-scope="{ row }">
          <div class="plan-detail">
            <div class="limit-block">
              <h3>限额说明</h3>
              <dl>
                <div v-for="item in planLimits(row)" :key="item.label">
                  <dt>{{ item.label }}</dt>
                  <dd>{{ item.value }}</dd>
                </div>
              </dl>
            </div>
            <div class="entitlement-block">
              <div class="section-line">
                <h3>权益列表</h3>
                <el-button
                  size="mini"
                  type="primary"
                  :disabled="!canManagePlatformPlan"
                  @click="openEntitlementDialog(row)"
                >
                  新增权益
                </el-button>
              </div>
              <el-table :data="entitlementRows(row)" size="mini" border empty-text="暂无权益定义">
                <el-table-column prop="entitlementCode" label="权益编码" min-width="150" />
                <el-table-column prop="entitlementName" label="权益名称" min-width="130" />
                <el-table-column label="类型" width="90">
                  <template slot-scope="{ row: entitlement }">
                    {{ entitlementTypeText(entitlement.entitlementType) }}
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="80">
                  <template slot-scope="{ row: entitlement }">
                    <el-tag :type="entitlement.enabled ? 'success' : 'info'" size="mini">
                      {{ entitlement.enabled ? '启用' : '停用' }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="额度" width="110">
                  <template slot-scope="{ row: entitlement }">
                    {{ entitlement.limitValue == null ? '-' : entitlement.limitValue }}{{ entitlement.unit || '' }}
                  </template>
                </el-table-column>
                <el-table-column label="超限" width="80">
                  <template slot-scope="{ row: entitlement }">
                    {{ entitlement.allowOverage ? '允许' : '阻止' }}
                  </template>
                </el-table-column>
                <el-table-column label="操作" width="90">
                  <template slot-scope="{ row: entitlement }">
                    <el-button type="text" size="mini" @click="openEntitlementDialog(row, entitlement)">编辑</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="code" label="编码" min-width="120" />
      <el-table-column prop="name" label="套餐" min-width="140" />
      <el-table-column label="状态" width="118">
        <template slot-scope="{ row }">
          <el-switch
            :value="row.status === 'active'"
            active-text="启用"
            inactive-text="停用"
            :disabled="statusSavingCode === row.code || !canManagePlatformPlan"
            @change="changePlanStatus(row, $event)"
          />
        </template>
      </el-table-column>
      <el-table-column label="适用周期" width="100">
        <template slot-scope="{ row }">
          {{ cycleText(row.billingCycle) }}
        </template>
      </el-table-column>
      <el-table-column label="价格口径" min-width="140">
        <template slot-scope="{ row }">
          <strong>{{ formatPrice(row.priceCent) }}</strong>
          <span class="muted"> / {{ priceModeText(row.priceMode) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="核心限额" min-width="210">
        <template slot-scope="{ row }">
          <span>{{ row.memberLimit }} 成员</span>
          <span class="limit-separator">/</span>
          <span>{{ row.customerLimit }} 客户</span>
          <span class="limit-separator">/</span>
          <span>{{ row.leadLimit }} 线索</span>
        </template>
      </el-table-column>
      <el-table-column label="导出" width="80">
        <template slot-scope="{ row }">
          <el-tag :type="row.exportEnabled ? 'success' : 'info'" size="small">
            {{ row.exportEnabled ? '开启' : '关闭' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="报表" width="90">
        <template slot-scope="{ row }">
          {{ reportLevelText(row.reportLevel) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template slot-scope="{ row }">
          <el-button type="text" :disabled="!canManagePlatformPlan" @click="openEditPlan(row)">编辑</el-button>
          <el-button type="text" :disabled="!canManagePlatformPlan" @click="openEntitlementDialog(row)">维护权益</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog :title="planMode === 'create' ? '新增套餐' : '编辑套餐'" :visible.sync="planDialogVisible" width="720px">
      <el-form ref="planForm" :model="planForm" :rules="planRules" label-width="112px">
        <div class="form-grid">
          <el-form-item label="套餐编码" prop="code">
            <el-input v-model.trim="planForm.code" :disabled="planMode === 'edit'" maxlength="32" />
          </el-form-item>
          <el-form-item label="套餐名称" prop="name">
            <el-input v-model.trim="planForm.name" maxlength="64" />
          </el-form-item>
          <el-form-item label="适用周期" prop="billingCycle">
            <el-select v-model="planForm.billingCycle">
              <el-option label="月度" value="monthly" />
              <el-option label="年度" value="yearly" />
              <el-option label="试用" value="trial" />
            </el-select>
          </el-form-item>
          <el-form-item label="套餐状态" prop="status">
            <el-select v-model="planForm.status">
              <el-option label="启用" value="active" />
              <el-option label="停用" value="inactive" />
              <el-option label="归档" value="archived" />
            </el-select>
          </el-form-item>
          <el-form-item label="价格口径" prop="priceMode">
            <el-select v-model="planForm.priceMode">
              <el-option label="固定价格" value="fixed" />
              <el-option label="商务协商" value="negotiated" />
              <el-option label="免费" value="free" />
            </el-select>
          </el-form-item>
          <el-form-item label="价格（分）" prop="priceCent">
            <el-input-number v-model="planForm.priceCent" :min="0" :step="100" controls-position="right" />
          </el-form-item>
          <el-form-item label="成员上限" prop="memberLimit">
            <el-input-number v-model="planForm.memberLimit" :min="0" :step="1" controls-position="right" />
          </el-form-item>
          <el-form-item label="客户上限" prop="customerLimit">
            <el-input-number v-model="planForm.customerLimit" :min="0" :step="100" controls-position="right" />
          </el-form-item>
          <el-form-item label="线索上限" prop="leadLimit">
            <el-input-number v-model="planForm.leadLimit" :min="0" :step="100" controls-position="right" />
          </el-form-item>
          <el-form-item label="月导出上限" prop="monthlyExportLimit">
            <el-input-number v-model="planForm.monthlyExportLimit" :min="0" :step="10" controls-position="right" />
          </el-form-item>
          <el-form-item label="自动化规则" prop="automationRuleLimit">
            <el-input-number v-model="planForm.automationRuleLimit" :min="0" :step="1" controls-position="right" />
          </el-form-item>
          <el-form-item label="报表等级" prop="reportLevel">
            <el-select v-model="planForm.reportLevel">
              <el-option label="无" value="none" />
              <el-option label="基础" value="basic" />
              <el-option label="高级" value="advanced" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="功能开关">
          <el-checkbox v-model="planForm.exportEnabled">允许导出</el-checkbox>
          <el-checkbox v-model="planForm.analyticsEnabled">数据看板</el-checkbox>
        </el-form-item>
        <el-form-item label="套餐说明">
          <el-input v-model.trim="planForm.description" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="planDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingPlan" @click="submitPlan">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="维护权益" :visible.sync="entitlementDialogVisible" width="640px">
      <el-form ref="entitlementForm" :model="entitlementForm" :rules="entitlementRules" label-width="112px">
        <el-form-item label="套餐">
          <el-input :value="selectedPlan ? selectedPlan.name : ''" disabled />
        </el-form-item>
        <el-form-item label="权益编码" prop="entitlementCode">
          <el-input v-model.trim="entitlementForm.entitlementCode" maxlength="64" />
        </el-form-item>
        <el-form-item label="权益名称" prop="entitlementName">
          <el-input v-model.trim="entitlementForm.entitlementName" maxlength="128" />
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="权益类型" prop="entitlementType">
            <el-select v-model="entitlementForm.entitlementType">
              <el-option label="功能" value="feature" />
              <el-option label="数量" value="quantity" />
              <el-option label="用量" value="usage" />
            </el-select>
          </el-form-item>
          <el-form-item label="额度" prop="limitValue">
            <el-input-number
              v-model="entitlementForm.limitValue"
              :disabled="entitlementForm.entitlementType === 'feature'"
              :min="0"
              :step="1"
              controls-position="right"
            />
          </el-form-item>
          <el-form-item label="单位">
            <el-input v-model.trim="entitlementForm.unit" maxlength="32" />
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="entitlementForm.displayOrder" :min="0" :step="1" controls-position="right" />
          </el-form-item>
        </div>
        <el-form-item label="权益状态">
          <el-switch v-model="entitlementForm.enabled" active-text="启用" inactive-text="停用" />
        </el-form-item>
        <el-form-item label="超限策略">
          <el-switch v-model="entitlementForm.allowOverage" active-text="允许" inactive-text="阻止" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="entitlementDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingEntitlement" @click="submitEntitlement">保存权益</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createPlatformPlan,
  fetchPlatformPlans,
  savePlatformPlanEntitlement,
  updatePlatformPlan,
  updatePlatformPlanStatus
} from '../api/platform'

export default {
  name: 'PlatformPlans',
  data() {
    return {
      plans: [],
      loading: false,
      savingPlan: false,
      savingEntitlement: false,
      statusSavingCode: '',
      planDialogVisible: false,
      entitlementDialogVisible: false,
      planMode: 'create',
      requiredPermission: 'platform.plan.manage',
      selectedPlan: null,
      planForm: this.defaultPlanForm(),
      entitlementForm: this.defaultEntitlementForm(),
      planRules: {
        code: [{ required: true, message: '请输入套餐编码', trigger: 'blur' }],
        name: [{ required: true, message: '请输入套餐名称', trigger: 'blur' }],
        billingCycle: [{ required: true, message: '请选择适用周期', trigger: 'change' }],
        status: [{ required: true, message: '请选择套餐状态', trigger: 'change' }],
        priceMode: [{ required: true, message: '请选择价格口径', trigger: 'change' }],
        priceCent: [{ required: true, message: '请输入套餐价格', trigger: 'change' }],
        memberLimit: [{ required: true, message: '请输入成员上限', trigger: 'change' }],
        customerLimit: [{ required: true, message: '请输入客户上限', trigger: 'change' }],
        leadLimit: [{ required: true, message: '请输入线索上限', trigger: 'change' }],
        monthlyExportLimit: [{ required: true, message: '请输入月导出上限', trigger: 'change' }],
        automationRuleLimit: [{ required: true, message: '请输入自动化规则上限', trigger: 'change' }],
        reportLevel: [{ required: true, message: '请选择报表等级', trigger: 'change' }]
      },
      entitlementRules: {
        entitlementCode: [{ required: true, message: '请输入权益编码', trigger: 'blur' }],
        entitlementName: [{ required: true, message: '请输入权益名称', trigger: 'blur' }],
        entitlementType: [{ required: true, message: '请选择权益类型', trigger: 'change' }]
      }
    }
  },
  async created() {
    await this.loadPlans()
  },
  computed: {
    // 判断当前平台用户是否具备套餐维护权限，前端只做体验层控制，后端仍负责最终拦截。
    canManagePlatformPlan() {
      const user = this.$store.state.user || {}
      const permissions = Array.isArray(user.platformPermissions)
        ? user.platformPermissions
        : (Array.isArray(user.permissions) ? user.permissions : [])
      return permissions.length === 0 || permissions.indexOf(this.requiredPermission) >= 0 || user.roleCode === 'platform_admin'
    }
  },
  methods: {
    // 构造新套餐默认表单，创建和重置弹窗时共用同一套正式商用口径。
    defaultPlanForm() {
      return {
        code: '',
        name: '',
        description: '',
        status: 'active',
        billingCycle: 'monthly',
        priceCent: 0,
        priceMode: 'fixed',
        sortOrder: 0,
        memberLimit: 0,
        customerLimit: 0,
        leadLimit: 0,
        exportEnabled: false,
        analyticsEnabled: false,
        monthlyExportLimit: 0,
        automationRuleLimit: 0,
        reportLevel: 'none'
      }
    },
    // 构造权益默认表单，功能权益默认不需要额度，数量和用量权益由平台录入额度。
    defaultEntitlementForm() {
      return {
        entitlementCode: '',
        entitlementName: '',
        entitlementType: 'feature',
        enabled: true,
        limitValue: null,
        unit: '',
        allowOverage: false,
        displayOrder: 0
      }
    },
    // 加载平台套餐配置，真实数据来自 billing_plan 和 billing_plan_entitlement。
    async loadPlans() {
      this.loading = true
      try {
        const response = await fetchPlatformPlans()
        this.plans = (response.data.data || []).map(this.normalizePlan)
      } finally {
        this.loading = false
      }
    },
    // 标准化后端返回行，避免空数组或旧字段导致页面展开时报错。
    normalizePlan(row) {
      return {
        ...row,
        status: row.status || 'active',
        billingCycle: row.billingCycle || 'monthly',
        priceMode: row.priceMode || 'fixed',
        leadLimit: row.leadLimit == null ? 0 : row.leadLimit,
        monthlyExportLimit: row.monthlyExportLimit == null ? 0 : row.monthlyExportLimit,
        automationRuleLimit: row.automationRuleLimit == null ? 0 : row.automationRuleLimit,
        reportLevel: row.reportLevel || 'none',
        entitlements: Array.isArray(row.entitlements) ? row.entitlements : []
      }
    },
    // 打开创建弹窗，平台只能创建内部套餐定义，不触发外部商业流程。
    openCreatePlan() {
      this.planMode = 'create'
      this.planForm = this.defaultPlanForm()
      this.planDialogVisible = true
      this.clearFormValidate('planForm')
    },
    // 打开编辑弹窗，复制当前套餐字段，避免未保存修改影响列表展示。
    openEditPlan(row) {
      this.planMode = 'edit'
      this.planForm = {
        ...this.defaultPlanForm(),
        code: row.code,
        name: row.name,
        description: row.description || '',
        status: row.status || 'active',
        billingCycle: row.billingCycle || 'monthly',
        priceCent: row.priceCent || 0,
        priceMode: row.priceMode || 'fixed',
        sortOrder: row.sortOrder || 0,
        memberLimit: row.memberLimit || 0,
        customerLimit: row.customerLimit || 0,
        leadLimit: row.leadLimit || 0,
        exportEnabled: Boolean(row.exportEnabled),
        analyticsEnabled: Boolean(row.analyticsEnabled),
        monthlyExportLimit: row.monthlyExportLimit || 0,
        automationRuleLimit: row.automationRuleLimit || 0,
        reportLevel: row.reportLevel || 'none'
      }
      this.planDialogVisible = true
      this.clearFormValidate('planForm')
    },
    // 保存套餐定义，创建和编辑都由后端执行平台权限校验并写入审计。
    async submitPlan() {
      await this.$refs.planForm.validate()
      this.savingPlan = true
      try {
        const payload = { ...this.planForm }
        if (this.planMode === 'create') {
          await createPlatformPlan(payload)
        } else {
          await updatePlatformPlan(this.planForm.code, payload)
        }
        this.$message.success('套餐配置已保存')
        this.planDialogVisible = false
        await this.loadPlans()
      } finally {
        this.savingPlan = false
      }
    },
    // 快捷启停套餐，只提交状态字段，避免误覆盖其它套餐配置。
    async changePlanStatus(row, enabled) {
      const nextStatus = enabled ? 'active' : 'inactive'
      this.statusSavingCode = row.code
      try {
        await updatePlatformPlanStatus(row.code, { status: nextStatus })
        this.$message.success(nextStatus === 'active' ? '套餐已启用' : '套餐已停用')
        await this.loadPlans()
      } finally {
        this.statusSavingCode = ''
      }
    },
    // 打开权益弹窗，新增时绑定当前套餐，编辑时复制权益字段。
    openEntitlementDialog(plan, entitlement) {
      this.selectedPlan = plan
      this.entitlementForm = entitlement ? {
        entitlementCode: entitlement.entitlementCode,
        entitlementName: entitlement.entitlementName,
        entitlementType: entitlement.entitlementType || 'feature',
        enabled: Boolean(entitlement.enabled),
        limitValue: entitlement.limitValue,
        unit: entitlement.unit || '',
        allowOverage: Boolean(entitlement.allowOverage),
        displayOrder: entitlement.displayOrder || 0
      } : this.defaultEntitlementForm()
      this.entitlementDialogVisible = true
      this.clearFormValidate('entitlementForm')
    },
    // 保存权益定义，功能、数量和用量权益统一通过正式商用权益接口维护。
    async submitEntitlement() {
      await this.$refs.entitlementForm.validate()
      if (!this.selectedPlan) {
        return
      }
      this.savingEntitlement = true
      try {
        const payload = { ...this.entitlementForm }
        if (payload.entitlementType === 'feature') {
          payload.limitValue = null
        }
        await savePlatformPlanEntitlement(this.selectedPlan.code, payload)
        this.$message.success('套餐权益已保存')
        this.entitlementDialogVisible = false
        await this.loadPlans()
      } finally {
        this.savingEntitlement = false
      }
    },
    // 延迟清理表单校验状态，保证弹窗渲染后 ref 已存在。
    clearFormValidate(refName) {
      this.$nextTick(() => {
        if (this.$refs[refName]) {
          this.$refs[refName].clearValidate()
        }
      })
    },
    planLimits(row) {
      return [
        { label: '成员上限', value: `${row.memberLimit || 0} 人` },
        { label: '客户上限', value: `${row.customerLimit || 0} 个` },
        { label: '线索上限', value: `${row.leadLimit || 0} 条` },
        { label: '月导出上限', value: `${row.monthlyExportLimit || 0} 次` },
        { label: '自动化规则', value: `${row.automationRuleLimit || 0} 条` },
        { label: '报表等级', value: this.reportLevelText(row.reportLevel) }
      ]
    },
    entitlementRows(row) {
      return Array.isArray(row.entitlements) ? row.entitlements : []
    },
    formatPrice(priceCent) {
      return `¥${((priceCent || 0) / 100).toFixed(2)}`
    },
    cycleText(value) {
      const labels = { monthly: '月度', yearly: '年度', trial: '试用' }
      return labels[value] || value || '-'
    },
    priceModeText(value) {
      const labels = { fixed: '固定价格', negotiated: '商务协商', free: '免费' }
      return labels[value] || value || '-'
    },
    reportLevelText(value) {
      const labels = { none: '无', basic: '基础', advanced: '高级' }
      return labels[value] || value || '-'
    },
    entitlementTypeText(value) {
      const labels = { feature: '功能', quantity: '数量', usage: '用量' }
      return labels[value] || value || '-'
    }
  }
}
</script>

<style scoped>
.platform-plans {
  min-width: 0;
}

.page-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.plan-detail {
  display: grid;
  grid-template-columns: 260px minmax(0, 1fr);
  gap: 18px;
  padding: 12px 10px;
  background: #f8fafc;
}

.limit-block,
.entitlement-block {
  min-width: 0;
}

.limit-block h3,
.entitlement-block h3 {
  margin: 0 0 10px;
  color: #111827;
  font-size: 14px;
  line-height: 20px;
}

.limit-block dl {
  display: grid;
  gap: 8px;
  margin: 0;
}

.limit-block dl div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
  border-bottom: 1px solid #e5e7eb;
}

.limit-block dt {
  color: #64748b;
  font-size: 12px;
}

.limit-block dd {
  margin: 0;
  color: #111827;
  font-weight: 600;
}

.section-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 16px;
}

.muted {
  color: #64748b;
  font-size: 12px;
}

.limit-separator {
  margin: 0 5px;
  color: #cbd5e1;
}

@media (max-width: 920px) {
  .page-actions {
    align-items: stretch;
    flex-direction: column;
  }

  .plan-detail,
  .form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
