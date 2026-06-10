<template>
  <section class="tenant-campaigns-page">
    <div class="page-header">
      <div>
        <h1>Campaign 管理</h1>
        <p>管理站内营销活动、负责人、预算窗口和线索转化结果</p>
      </div>
      <div class="header-actions">
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadCampaigns">刷新</el-button>
        <el-button type="primary" icon="el-icon-plus" @click="openCampaignDialog()">新增 Campaign</el-button>
      </div>
    </div>

    <section class="campaign-filter-panel">
      <el-form inline size="small">
        <el-form-item label="关键词">
          <el-input v-model.trim="filters.keyword" clearable placeholder="名称或编码" @keyup.enter.native="searchCampaigns" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="filters.status" clearable placeholder="全部状态">
            <el-option label="草稿" value="draft" />
            <el-option label="启用" value="active" />
            <el-option label="停用" value="inactive" />
          </el-select>
        </el-form-item>
        <el-form-item label="负责人">
          <tenant-member-select v-model="filters.ownerUserId" placeholder="全部负责人" />
        </el-form-item>
        <el-form-item label="来源">
          <el-input v-model.trim="filters.source" clearable placeholder="例如 官网表单" />
        </el-form-item>
        <el-form-item label="渠道">
          <el-input v-model.trim="filters.channel" clearable placeholder="例如 web" />
        </el-form-item>
        <el-form-item label="时间窗口">
          <el-date-picker
            v-model="filters.dateRange"
            type="datetimerange"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="yyyy-MM-ddTHH:mm:ss"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="el-icon-search" @click="searchCampaigns">筛选</el-button>
          <el-button icon="el-icon-refresh-left" @click="resetFilters">重置</el-button>
        </el-form-item>
      </el-form>
    </section>

    <el-alert
      v-if="errorMessage"
      class="campaign-state"
      :title="errorMessage"
      type="error"
      show-icon
      :closable="false"
    />

    <el-table
      class="campaign-table"
      :data="campaigns"
      stripe
      v-loading="loading"
      empty-text="暂无 Campaign"
    >
      <el-table-column prop="campaignName" label="Campaign" min-width="180">
        <template slot-scope="{ row }">
          <button class="campaign-name-button" type="button" @click="openCampaignDetail(row)">
            <strong>{{ row.campaignName }}</strong>
            <span>{{ row.campaignCode }}</span>
          </button>
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="96">
        <template slot-scope="{ row }">
          <el-tag size="small" :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="source" label="来源" min-width="120">
        <template slot-scope="{ row }">{{ row.source || '-' }}</template>
      </el-table-column>
      <el-table-column prop="channel" label="渠道" min-width="110">
        <template slot-scope="{ row }">{{ row.channel || '-' }}</template>
      </el-table-column>
      <el-table-column prop="batchCode" label="批次" min-width="130">
        <template slot-scope="{ row }">{{ row.batchCode || '-' }}</template>
      </el-table-column>
      <el-table-column prop="ownerUserId" label="负责人" width="110">
        <template slot-scope="{ row }">{{ row.ownerUserId || '未分配' }}</template>
      </el-table-column>
      <el-table-column prop="budgetCent" label="预算" width="120">
        <template slot-scope="{ row }">{{ formatMoney(row.budgetCent) }}</template>
      </el-table-column>
      <el-table-column label="时间窗口" min-width="220">
        <template slot-scope="{ row }">{{ formatWindow(row) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="220" fixed="right">
        <template slot-scope="{ row }">
          <el-button type="text" size="mini" @click="openCampaignDetail(row)">详情</el-button>
          <el-button type="text" size="mini" @click="openCampaignDialog(row)">编辑</el-button>
          <el-button
            type="text"
            size="mini"
            :loading="statusChangingId === row.id"
            @click="changeCampaignStatus(row, row.status === 'active' ? 'inactive' : 'active')"
          >{{ row.status === 'active' ? '停用' : '启用' }}</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="!loading && !campaigns.length" class="empty-action-panel">
      <strong>先创建一个站内 Campaign</strong>
      <span>创建后可在线索中关联活动，并在详情查看后端统计的线索数量和转化结果。</span>
      <el-button type="primary" size="small" icon="el-icon-plus" @click="openCampaignDialog()">新增 Campaign</el-button>
    </div>

    <el-drawer
      class="campaign-detail-drawer"
      title="Campaign 详情"
      :visible.sync="detailDrawer.visible"
      size="420px"
      custom-class="campaign-detail-drawer"
    >
      <div v-loading="detailDrawer.loading" class="detail-content">
        <template v-if="detailDrawer.detail">
          <div class="detail-title">
            <h2>{{ detailDrawer.detail.campaignName }}</h2>
            <el-tag size="small" :type="statusTagType(detailDrawer.detail.status)">
              {{ statusText(detailDrawer.detail.status) }}
            </el-tag>
          </div>
          <p class="detail-code">{{ detailDrawer.detail.campaignCode }}</p>
          <section class="stats-grid">
            <div>
              <span>关联线索</span>
              <strong>{{ detailDrawer.detail.leadCount || 0 }}</strong>
            </div>
            <div>
              <span>已转化</span>
              <strong>{{ detailDrawer.detail.convertedLeadCount || 0 }}</strong>
            </div>
            <div>
              <span>转化率</span>
              <strong>{{ detailDrawer.detail.conversionRatePercent || 0 }}%</strong>
            </div>
            <div>
              <span>线索评分合计</span>
              <strong>{{ detailDrawer.detail.totalLeadScore || 0 }}</strong>
            </div>
            <div>
              <span>平均评分</span>
              <strong>{{ detailDrawer.detail.averageLeadScore || 0 }}</strong>
            </div>
            <div>
              <span>SLA 线索</span>
              <strong>{{ detailDrawer.detail.slaDueLeadCount || 0 }}</strong>
            </div>
            <div>
              <span>已首响</span>
              <strong>{{ detailDrawer.detail.firstRespondedLeadCount || 0 }}</strong>
            </div>
            <div>
              <span>首响率</span>
              <strong>{{ detailDrawer.detail.responseRatePercent || 0 }}%</strong>
            </div>
          </section>
          <el-descriptions :column="1" size="small" border>
            <el-descriptions-item label="来源">{{ detailDrawer.detail.source || '-' }}</el-descriptions-item>
            <el-descriptions-item label="渠道">{{ detailDrawer.detail.channel || '-' }}</el-descriptions-item>
            <el-descriptions-item label="批次">{{ detailDrawer.detail.batchCode || '-' }}</el-descriptions-item>
            <el-descriptions-item label="负责人">{{ detailDrawer.detail.ownerUserId || '未分配' }}</el-descriptions-item>
            <el-descriptions-item label="预算">{{ formatMoney(detailDrawer.detail.budgetCent) }}</el-descriptions-item>
            <el-descriptions-item label="预算口径">{{ budgetTypeText(detailDrawer.detail.budgetType) }}</el-descriptions-item>
            <el-descriptions-item label="时间窗口">{{ formatWindow(detailDrawer.detail) }}</el-descriptions-item>
            <el-descriptions-item label="备注">{{ detailDrawer.detail.remark || '-' }}</el-descriptions-item>
          </el-descriptions>
          <div class="drawer-actions">
            <el-button size="small" @click="openCampaignDialog(detailDrawer.detail)">编辑</el-button>
            <el-button
              type="primary"
              size="small"
              :loading="statusChangingId === detailDrawer.detail.id"
              @click="changeCampaignStatus(detailDrawer.detail, detailDrawer.detail.status === 'active' ? 'inactive' : 'active')"
            >{{ detailDrawer.detail.status === 'active' ? '停用' : '启用' }}</el-button>
          </div>
        </template>
        <el-empty v-else description="请选择 Campaign" />
      </div>
    </el-drawer>

    <el-dialog :title="campaignDialogTitle" :visible.sync="campaignDialog.visible" width="560px">
      <el-form ref="campaignForm" :model="campaignDialog.form" :rules="campaignRules" label-width="98px">
        <el-form-item label="活动编码" prop="campaignCode">
          <el-input
            v-model.trim="campaignDialog.form.campaignCode"
            maxlength="64"
            :disabled="Boolean(campaignDialog.form.id)"
            placeholder="例如 CAMP-2026-001"
          />
        </el-form-item>
        <el-form-item label="活动名称" prop="campaignName">
          <el-input v-model.trim="campaignDialog.form.campaignName" maxlength="96" placeholder="请输入活动名称" />
        </el-form-item>
        <el-form-item label="来源">
          <el-input v-model.trim="campaignDialog.form.source" maxlength="64" placeholder="例如 官网表单" />
        </el-form-item>
        <el-form-item label="渠道">
          <el-input v-model.trim="campaignDialog.form.channel" maxlength="64" placeholder="例如 web" />
        </el-form-item>
        <el-form-item label="批次">
          <el-input v-model.trim="campaignDialog.form.batchCode" maxlength="64" placeholder="例如 BATCH-001" />
        </el-form-item>
        <el-form-item label="负责人">
          <tenant-member-select v-model="campaignDialog.form.ownerUserId" placeholder="请选择负责人" />
        </el-form-item>
        <el-form-item label="预算">
          <el-input-number v-model="campaignDialog.form.budgetYuan" class="full-field" :min="0" :step="1000" controls-position="right" />
        </el-form-item>
        <el-form-item label="预算口径">
          <el-select v-model="campaignDialog.form.budgetType" class="full-field">
            <el-option label="人工录入" value="manual" />
            <el-option label="计划预算" value="planned" />
            <el-option label="实际消耗" value="actual" />
          </el-select>
        </el-form-item>
        <el-form-item label="时间窗口">
          <el-date-picker
            v-model="campaignDialog.form.dateRange"
            class="full-field"
            type="datetimerange"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="yyyy-MM-ddTHH:mm:ss"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model.trim="campaignDialog.form.remark" type="textarea" :rows="3" maxlength="300" placeholder="记录站内活动说明" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="campaignDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="campaignDialog.saving" @click="submitCampaign">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantCampaign,
  fetchTenantCampaignDetail,
  fetchTenantCampaigns,
  updateTenantCampaign,
  updateTenantCampaignStatus
} from '../api/tenant'
import TenantMemberSelect from '../components/crm/TenantMemberSelect.vue'

export default {
  name: 'TenantCampaigns',
  components: {
    TenantMemberSelect
  },
  data() {
    return {
      loading: false,
      errorMessage: '',
      statusChangingId: null,
      campaigns: [],
      filters: {
        keyword: '',
        status: '',
        ownerUserId: null,
        source: '',
        channel: '',
        startAt: '',
        endAt: '',
        dateRange: []
      },
      detailDrawer: {
        visible: false,
        loading: false,
        detail: null
      },
      campaignDialog: {
        visible: false,
        saving: false,
        form: this.emptyCampaignForm()
      },
      campaignRules: {
        campaignCode: [{ required: true, message: '请输入 Campaign 编码', trigger: 'blur' }],
        campaignName: [{ required: true, message: '请输入 Campaign 名称', trigger: 'blur' }]
      }
    }
  },
  computed: {
    campaignDialogTitle() {
      return this.campaignDialog.form.id ? '编辑 Campaign' : '新增 Campaign'
    }
  },
  created() {
    this.loadCampaigns()
  },
  methods: {
    // 查询 Campaign 列表，筛选条件只描述业务字段，租户和负责人范围由后端登录态收敛。
    async loadCampaigns() {
      this.loading = true
      this.errorMessage = ''
      try {
        const response = await fetchTenantCampaigns(this.normalizedFilters())
        this.campaigns = response.data.data || []
      } catch (error) {
        this.campaigns = []
        this.errorMessage = 'Campaign 列表加载失败，请稍后重试'
      } finally {
        this.loading = false
      }
    },
    // 点击筛选时统一同步时间范围字段，避免页面把日期数组原样传给接口。
    async searchCampaigns() {
      await this.loadCampaigns()
    },
    // 重置页面筛选项后重新读取当前用户可见 Campaign。
    resetFilters() {
      this.filters = {
        keyword: '',
        status: '',
        ownerUserId: null,
        source: '',
        channel: '',
        startAt: '',
        endAt: '',
        dateRange: []
      }
      this.loadCampaigns()
    },
    // 打开详情抽屉后再读取后端详情，关联线索统计与转化结果不在前端自行聚合。
    async openCampaignDetail(row) {
      this.detailDrawer.visible = true
      this.detailDrawer.loading = true
      this.detailDrawer.detail = row
      try {
        const response = await fetchTenantCampaignDetail(row.id)
        this.detailDrawer.detail = response.data.data || row
      } catch (error) {
        this.$message.error('Campaign 详情加载失败')
      } finally {
        this.detailDrawer.loading = false
      }
    },
    // 打开新增或编辑弹窗，编辑态从当前行复制业务字段，不携带租户编号。
    openCampaignDialog(row) {
      this.campaignDialog.visible = true
      this.campaignDialog.form = row ? this.formFromCampaign(row) : this.emptyCampaignForm()
      this.$nextTick(() => {
        if (this.$refs.campaignForm) {
          this.$refs.campaignForm.clearValidate()
        }
      })
    },
    // 保存 Campaign 时只提交业务字段，API wrapper 会再次排除 tenantId。
    async submitCampaign() {
      const valid = await this.validateForm('campaignForm')
      if (!valid) {
        return
      }
      this.campaignDialog.saving = true
      try {
        const payload = this.campaignPayload()
        const response = this.campaignDialog.form.id
          ? await updateTenantCampaign(this.campaignDialog.form.id, payload)
          : await createTenantCampaign(payload)
        this.$message.success(this.campaignDialog.form.id ? 'Campaign 已更新' : 'Campaign 已创建')
        this.campaignDialog.visible = false
        await this.loadCampaigns()
        this.refreshVisibleDetail(response.data.data)
      } catch (error) {
        this.$message.error(this.businessErrorMessage(error, 'Campaign 保存失败'))
      } finally {
        this.campaignDialog.saving = false
      }
    },
    // 启停 Campaign 走后端状态白名单和审计链路，页面只提交目标状态。
    async changeCampaignStatus(row, status) {
      this.statusChangingId = row.id
      try {
        const response = await updateTenantCampaignStatus(row.id, { status })
        const updated = response.data.data || { ...row, status }
        this.$message.success(status === 'active' ? 'Campaign 已启用' : 'Campaign 已停用')
        await this.loadCampaigns()
        this.refreshVisibleDetail(updated)
      } catch (error) {
        this.$message.error(this.businessErrorMessage(error, 'Campaign 状态更新失败'))
      } finally {
        this.statusChangingId = null
      }
    },
    // 将筛选表单转换为接口参数，时间窗口分拆为后端已支持的 startAt/endAt。
    normalizedFilters() {
      const range = this.filters.dateRange || []
      const startAt = range[0] || this.filters.startAt || undefined
      const endAt = range[1] || this.filters.endAt || undefined
      return {
        keyword: this.filters.keyword || undefined,
        status: this.filters.status || undefined,
        ownerUserId: this.filters.ownerUserId || undefined,
        source: this.filters.source || undefined,
        channel: this.filters.channel || undefined,
        startAt,
        endAt
      }
    },
    // 构造 Campaign 保存载荷，预算在页面用元展示，提交时转换为分。
    campaignPayload() {
      const range = this.campaignDialog.form.dateRange || []
      return {
        campaignCode: this.campaignDialog.form.campaignCode,
        campaignName: this.campaignDialog.form.campaignName,
        source: this.campaignDialog.form.source,
        channel: this.campaignDialog.form.channel,
        batchCode: this.campaignDialog.form.batchCode,
        ownerUserId: this.campaignDialog.form.ownerUserId,
        budgetCent: Math.round(Number(this.campaignDialog.form.budgetYuan || 0) * 100),
        budgetType: this.campaignDialog.form.budgetType || 'manual',
        startAt: range[0] || null,
        endAt: range[1] || null,
        remark: this.campaignDialog.form.remark
      }
    },
    emptyCampaignForm() {
      return {
        id: null,
        campaignCode: '',
        campaignName: '',
        source: '',
        channel: '',
        batchCode: '',
        ownerUserId: null,
        budgetYuan: 0,
        budgetType: 'manual',
        dateRange: [],
        remark: ''
      }
    },
    formFromCampaign(row) {
      return {
        id: row.id,
        campaignCode: row.campaignCode || '',
        campaignName: row.campaignName || '',
        source: row.source || '',
        channel: row.channel || '',
        batchCode: row.batchCode || '',
        ownerUserId: row.ownerUserId || null,
        budgetYuan: Number(row.budgetCent || 0) / 100,
        budgetType: row.budgetType || 'manual',
        dateRange: row.startAt && row.endAt ? [row.startAt, row.endAt] : [],
        remark: row.remark || ''
      }
    },
    // 如果抽屉打开的是同一条 Campaign，用写入或启停返回值刷新状态，统计仍等待详情接口再次读取。
    refreshVisibleDetail(updated) {
      if (!updated || !this.detailDrawer.detail || String(this.detailDrawer.detail.id) !== String(updated.id)) {
        return
      }
      this.detailDrawer.detail = {
        ...this.detailDrawer.detail,
        ...updated
      }
    },
    validateForm(refName) {
      return new Promise(resolve => {
        const form = this.$refs[refName]
        if (!form) {
          resolve(true)
          return
        }
        form.validate(valid => resolve(valid))
      })
    },
    businessErrorMessage(error, fallback) {
      const message = error && error.response && error.response.data && error.response.data.message
        ? error.response.data.message
        : fallback
      return String(message)
    },
    statusText(status) {
      const labels = {
        draft: '草稿',
        active: '启用',
        inactive: '停用'
      }
      return labels[status] || status || '-'
    },
    statusTagType(status) {
      if (status === 'active') {
        return 'success'
      }
      if (status === 'inactive') {
        return 'info'
      }
      return 'warning'
    },
    budgetTypeText(type) {
      const labels = {
        manual: '人工录入',
        planned: '计划预算',
        actual: '实际消耗'
      }
      return labels[type] || type || '-'
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { maximumFractionDigits: 0 })} 元`
    },
    formatWindow(row) {
      if (!row.startAt && !row.endAt) {
        return '-'
      }
      return `${row.startAt || '-'} 至 ${row.endAt || '-'}`
    }
  }
}
</script>

<style scoped>
.tenant-campaigns-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page-header {
  align-items: flex-start;
  display: flex;
  gap: 16px;
  justify-content: space-between;
}

.page-header h1 {
  color: #111827;
  font-size: 24px;
  line-height: 32px;
  margin: 0;
}

.page-header p {
  color: #64748b;
  font-size: 13px;
  margin: 6px 0 0;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.campaign-filter-panel {
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 14px 16px 2px;
}

.campaign-state {
  margin: 0;
}

.campaign-name-button {
  background: transparent;
  border: 0;
  cursor: pointer;
  display: grid;
  font: inherit;
  gap: 4px;
  padding: 0;
  text-align: left;
}

.campaign-name-button strong {
  color: #111827;
  font-size: 14px;
  font-weight: 600;
}

.campaign-name-button span,
.detail-code {
  color: #64748b;
  font-size: 12px;
}

.empty-action-panel {
  align-items: start;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  display: grid;
  gap: 8px;
  padding: 14px;
}

.empty-action-panel span {
  color: #64748b;
  font-size: 13px;
}

.detail-content {
  padding: 0 20px 20px;
}

.detail-title {
  align-items: center;
  display: flex;
  gap: 10px;
  justify-content: space-between;
}

.detail-title h2 {
  color: #111827;
  font-size: 18px;
  line-height: 26px;
  margin: 0;
}

.stats-grid {
  display: grid;
  gap: 10px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin: 16px 0;
}

.stats-grid div {
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  padding: 12px;
}

.stats-grid span {
  color: #64748b;
  display: block;
  font-size: 12px;
}

.stats-grid strong {
  color: #111827;
  display: block;
  font-size: 22px;
  line-height: 30px;
  margin-top: 4px;
}

.drawer-actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
  margin-top: 16px;
}

.full-field {
  width: 100%;
}

@media (max-width: 900px) {
  .page-header,
  .header-actions {
    align-items: stretch;
    flex-direction: column;
  }

  .campaign-filter-panel :deep(.el-form-item) {
    display: block;
    margin-right: 0;
  }

  .campaign-filter-panel :deep(.el-date-editor),
  .campaign-filter-panel :deep(.el-input),
  .campaign-filter-panel :deep(.el-select) {
    width: 100%;
  }
}
</style>
