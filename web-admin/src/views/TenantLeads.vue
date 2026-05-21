<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 工作区</p>
        <h1>线索管理</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="filters.keyword"
          class="search-input"
          clearable
          placeholder="搜索线索或来源"
          prefix-icon="el-icon-search"
          @clear="searchLeads"
          @keyup.enter.native="searchLeads"
        />
        <el-select
          v-model="filters.status"
          class="status-select"
          clearable
          placeholder="线索状态"
          @change="searchLeads"
          @clear="searchLeads"
        >
          <el-option label="新线索" value="new" />
          <el-option label="跟进中" value="following" />
          <el-option label="已转化" value="converted" />
        </el-select>
        <el-select
          v-model="filters.source"
          class="source-select"
          clearable
          placeholder="线索来源"
          @change="searchLeads"
          @clear="searchLeads"
        >
          <el-option label="官网表单" value="官网表单" />
          <el-option label="展会" value="展会" />
          <el-option label="手动录入" value="手动录入" />
          <el-option label="活动" value="活动" />
        </el-select>
        <el-select
          v-model="filters.ownerUserId"
          class="owner-select"
          clearable
          placeholder="负责人"
          @change="searchLeads"
          @clear="searchLeads"
        >
          <el-option
            v-for="member in owners"
            :key="member.userId"
            :label="member.name"
            :value="member.userId"
          />
        </el-select>
        <el-button type="primary" icon="el-icon-search" @click="searchLeads">搜索</el-button>
        <el-button @click="clearLeadFilters">清空筛选</el-button>
        <input
          ref="leadCsvFileInput"
          class="hidden-file-input"
          type="file"
          accept=".csv,text/csv"
          @change="importLeadsCsv"
        />
        <el-button
          v-if="canUseTenantButton('crm.lead.create')"
          :loading="importingLeads"
          @click="triggerLeadCsvImport"
        >导入 CSV</el-button>
        <el-button v-if="canUseTenantButton('crm.customer.export')" :loading="exporting" @click="exportLeads">导出线索</el-button>
        <el-button v-if="canUseTenantButton('crm.lead.create')" type="primary" @click="openCreateDialog">新增线索</el-button>
      </div>
    </div>
    <div class="lead-toolbar">
      <el-radio-group v-model="leadViewScope" size="small" @change="searchLeads">
        <el-radio-button label="team">团队线索</el-radio-button>
        <el-radio-button label="mine">我的线索</el-radio-button>
        <el-radio-button label="unassigned">未分配线索</el-radio-button>
      </el-radio-group>
      <el-select
        v-model="filters.followScope"
        class="follow-scope-select"
        clearable
        placeholder="跟进状态"
        size="small"
        @change="searchLeads"
        @clear="searchLeads"
      >
        <el-option label="未跟进" value="unfollowed" />
        <el-option label="逾期未跟进" value="overdue" />
      </el-select>
      <el-date-picker
        v-model="filters.createdRange"
        class="created-range-picker"
        type="daterange"
        size="small"
        value-format="yyyy-MM-dd"
        start-placeholder="创建开始"
        end-placeholder="创建结束"
        @change="searchLeads"
      />
      <el-button
        v-if="canUseTenantButton('crm.lead.assign')"
        size="small"
        type="primary"
        :disabled="selectedLeads.length === 0"
        @click="openBatchAssignDialog"
      >批量分配</el-button>
      <el-button
        v-if="canUseTenantButton('crm.lead.assign')"
        size="small"
        :loading="autoAssigning"
        :disabled="selectedLeads.length === 0"
        @click="submitAutoAssignLeads"
      >自动分配</el-button>
    </div>
    <div class="lead-quality" v-loading="qualityLoading">
      <div class="quality-section">
        <div class="quality-title">来源聚合</div>
        <div v-if="qualitySummary.sourceStats.length" class="quality-tags">
          <el-tag
            v-for="item in qualitySummary.sourceStats"
            :key="item.source"
            class="quality-tag"
            type="info"
            size="small"
            @click="applySourceFilter(item.source)"
          >
            {{ item.source }} {{ item.count }}
          </el-tag>
        </div>
        <span v-else class="quality-empty">暂无来源数据</span>
      </div>
      <div class="quality-section">
        <div class="quality-title">重复线索</div>
        <div v-if="qualitySummary.duplicateNameGroups.length" class="duplicate-list">
          <el-alert
            v-for="item in qualitySummary.duplicateNameGroups"
            :key="item.name"
            class="duplicate-alert"
            type="warning"
            :closable="false"
            show-icon
            @click.native="searchDuplicateLead(item.name)"
            :title="`${item.name} 出现 ${item.count} 次`"
          />
        </div>
        <span v-else class="quality-empty">暂无重复名称</span>
      </div>
    </div>
    <el-table :data="leads" stripe v-loading="loading" @selection-change="handleLeadSelectionChange">
      <el-table-column type="selection" width="48" />
      <el-table-column prop="name" label="线索名称" />
      <el-table-column prop="source" label="来源" />
      <el-table-column prop="owner" label="负责人" />
      <el-table-column prop="status" label="状态" />
      <el-table-column prop="lastFollowAt" label="最近跟进" min-width="150">
        <template slot-scope="scope">{{ scope.row.lastFollowAt || '未跟进' }}</template>
      </el-table-column>
      <el-table-column prop="unfollowedDays" label="未跟进天数" width="120">
        <template slot-scope="scope">
          <el-tag :type="scope.row.overdue ? 'danger' : 'info'" size="small">
            {{ formatUnfollowedDays(scope.row) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200">
        <template slot-scope="scope">
          <el-button type="text" @click="openFollowDialog(scope.row)">跟进</el-button>
          <el-button v-if="canUseTenantButton('crm.lead.assign')" type="text" @click="openAssignDialog(scope.row)">分配</el-button>
          <el-button
            v-if="canUseTenantButton('crm.lead.convert')"
            type="text"
            :disabled="scope.row.status === 'converted'"
            @click="openConvertDialog(scope.row)"
          >转客户</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination
      class="pagination"
      background
      layout="total, prev, pager, next, sizes"
      :current-page="pagination.page"
      :page-size="pagination.pageSize"
      :page-sizes="[10, 20, 50, 100]"
      :total="pagination.total"
      @current-change="handlePageChange"
      @size-change="handlePageSizeChange"
    />
    <el-dialog title="新增线索" :visible.sync="leadDialog.visible" width="420px">
      <el-form ref="leadForm" :model="leadDialog.form" :rules="leadRules" label-width="88px">
        <el-form-item label="线索名称" prop="name">
          <el-input v-model.trim="leadDialog.form.name" maxlength="64" placeholder="请输入线索名称" />
        </el-form-item>
        <el-form-item label="线索来源" prop="source">
          <el-select v-model="leadDialog.form.source" class="dialog-select" filterable allow-create placeholder="请选择或输入来源">
            <el-option label="官网表单" value="官网表单" />
            <el-option label="展会" value="展会" />
            <el-option label="手动录入" value="手动录入" />
            <el-option label="活动" value="活动" />
          </el-select>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="leadDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="leadDialog.saving" @click="saveLead">保存</el-button>
      </span>
    </el-dialog>
    <el-dialog
      :title="assignDialog.mode === 'batch' ? `批量分配 ${selectedLeads.length} 条线索` : (assignDialog.lead ? `分配线索：${assignDialog.lead.name}` : '分配线索')"
      :visible.sync="assignDialog.visible"
      width="420px"
    >
      <el-form ref="assignForm" :model="assignDialog.form" :rules="assignRules" label-width="88px">
        <el-form-item label="负责人" prop="ownerUserId">
          <el-select v-model="assignDialog.form.ownerUserId" class="dialog-select" placeholder="请选择负责人">
            <el-option
              v-for="member in owners"
              :key="member.userId"
              :label="member.name"
              :value="member.userId"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <div v-if="assignDialog.mode === 'single'" class="assignment-history" v-loading="assignmentHistory.loading">
        <div class="assignment-history__title">负责人变更历史</div>
        <div v-if="assignmentHistory.records.length" class="assignment-history__list">
          <div v-for="record in assignmentHistory.records" :key="record.id" class="assignment-history__item">
            <span>{{ record.fromOwnerName || '未分配' }} -> {{ record.toOwnerName || record.toOwnerUserId }}</span>
            <small>{{ record.assignedAt || '-' }}</small>
          </div>
        </div>
        <el-empty v-else description="暂无分配历史" />
      </div>
      <span slot="footer">
        <el-button @click="assignDialog.visible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="assignDialog.saving"
          @click="assignDialog.mode === 'batch' ? submitBatchAssignLeads() : submitAssignLead()"
        >确认分配</el-button>
      </span>
    </el-dialog>
    <el-dialog
      :title="convertDialog.lead ? `转为客户：${convertDialog.lead.name}` : '转为客户'"
      :visible.sync="convertDialog.visible"
      width="420px"
    >
      <el-alert
        v-if="convertDialog.lead"
        class="convert-tip"
        type="info"
        :closable="false"
        show-icon
        :title="`客户名称将继承线索名称：${convertDialog.lead.name}`"
      />
      <el-form ref="convertForm" :model="convertDialog.form" :rules="convertRules" label-width="88px">
        <el-form-item label="联系人" prop="contactName">
          <el-input v-model.trim="convertDialog.form.contactName" maxlength="64" placeholder="请输入联系人姓名" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="convertDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="convertDialog.saving" @click="submitConvertLead">确认转客户</el-button>
      </span>
    </el-dialog>
    <el-dialog
      :visible.sync="followDialog.visible"
      :title="followDialog.lead ? `跟进记录：${followDialog.lead.name}` : '跟进记录'"
      width="90%"
      custom-class="follow-dialog"
    >
      <div v-loading="followDialog.loading">
        <div v-if="followDialog.records.length" class="follow-list">
          <div v-for="record in followDialog.records" :key="record.id" class="follow-record">
            <div class="follow-record__meta">
              <span>{{ followTypeLabel(record.followType) }}</span>
              <span>{{ record.followedAt || '-' }}</span>
            </div>
            <p>{{ record.content }}</p>
          </div>
        </div>
        <el-empty v-else description="暂无跟进记录" />
        <el-form label-position="top" class="follow-form">
          <el-form-item label="跟进方式">
            <el-select v-model="followDialog.form.followType" class="follow-type-select">
              <el-option label="备注" value="note" />
              <el-option label="电话" value="phone" />
              <el-option label="微信" value="wechat" />
              <el-option label="面谈" value="meeting" />
            </el-select>
          </el-form-item>
          <el-form-item label="跟进内容">
            <el-input
              v-model="followDialog.form.content"
              type="textarea"
              :rows="4"
              maxlength="1000"
              show-word-limit
              placeholder="记录本次沟通要点、客户意向和下一步动作"
            />
          </el-form-item>
        </el-form>
      </div>
      <span slot="footer">
        <el-button @click="followDialog.visible = false">关闭</el-button>
        <el-button type="primary" :loading="followDialog.submitting" @click="submitFollowRecord">保存跟进</el-button>
      </span>
    </el-dialog>
    <el-dialog
      title="客户已创建"
      :visible.sync="convertNextDialog.visible"
      width="420px"
    >
      <p class="convert-next-text">
        {{ convertNextDialog.customerName }} 已进入客户库，接下来可以继续补联系人或创建首个商机。
      </p>
      <span slot="footer">
        <el-button @click="convertNextDialog.visible = false">稍后处理</el-button>
        <el-button @click="openConvertedCustomerContacts">补联系人</el-button>
        <el-button type="primary" @click="openConvertedCustomerOpportunity">创建商机</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  assignTenantLead,
  autoAssignTenantLeads,
  batchAssignTenantLeads,
  convertTenantLead,
  createTenantLead,
  createTenantLeadFollowRecord,
  exportTenantLeads,
  fetchTenantLeadAssignmentHistory,
  fetchTenantLeadQualitySummary,
  fetchTenantLeadFollowRecords,
  fetchTenantLeadsPage,
  fetchTenantMembers,
  importTenantLeads
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'

const LEAD_FILTER_STORAGE_KEY = 'tenant-leads:last-filters'

export default {
  name: 'TenantLeads',
  data() {
    return {
      leads: [],
      owners: [],
      selectedLeads: [],
      qualitySummary: {
        totalCount: 0,
        sourceStats: [],
        duplicateNameGroups: []
      },
      filters: {
        keyword: '',
        status: '',
        source: '',
        ownerUserId: '',
        followScope: '',
        createdRange: []
      },
      leadViewScope: 'team',
      pagination: {
        page: 1,
        pageSize: 10,
        total: 0
      },
      leadDialog: {
        visible: false,
        saving: false,
        form: {
          name: '',
          source: '手动录入'
        }
      },
      assignDialog: {
        visible: false,
        saving: false,
        mode: 'single',
        lead: null,
        form: {
          ownerUserId: ''
        }
      },
      assignmentHistory: {
        loading: false,
        records: []
      },
      convertDialog: {
        visible: false,
        saving: false,
        lead: null,
        form: {
          contactName: ''
        }
      },
      convertNextDialog: {
        visible: false,
        customerId: null,
        customerName: ''
      },
      followDialog: {
        visible: false,
        loading: false,
        submitting: false,
        lead: null,
        records: [],
        form: {
          followType: 'note',
          content: ''
        }
      },
      exporting: false,
      importingLeads: false,
      autoAssigning: false,
      loading: false,
      qualityLoading: false,
      leadRules: {
        name: [{ required: true, message: '请输入线索名称', trigger: 'blur' }],
        source: [{ required: true, message: '请选择或输入线索来源', trigger: 'change' }]
      },
      assignRules: {
        ownerUserId: [{ required: true, message: '请选择负责人', trigger: 'change' }]
      },
      convertRules: {
        contactName: [{ required: true, message: '请输入联系人姓名', trigger: 'blur' }]
      }
    }
  },
  async created() {
    this.restoreLeadFilters()
    await Promise.all([this.loadOwners(), this.loadLeads(), this.loadLeadQualitySummary()])
  },
  methods: {
    // 按服务端按钮权限摘要控制线索页操作入口，摘要未加载时保留入口以避免首屏闪烁。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions
      )
    },
    // 加载当前租户成员作为负责人筛选项，失败时保留空列表避免阻塞线索分页。
    async loadOwners() {
      try {
        const response = await fetchTenantMembers()
        this.owners = (response.data.data || []).filter(member => member.userId)
      } catch (error) {
        this.owners = []
      }
    },
    // 读取线索质量摘要，来源聚合和重复名称都由后端按登录态租户与角色边界计算。
    async loadLeadQualitySummary() {
      this.qualityLoading = true
      try {
        const response = await fetchTenantLeadQualitySummary()
        const data = response.data.data || {}
        this.qualitySummary = {
          totalCount: data.totalCount || 0,
          sourceStats: data.sourceStats || [],
          duplicateNameGroups: data.duplicateNameGroups || []
        }
      } finally {
        this.qualityLoading = false
      }
    },
    // 加载当前用户可见线索，关键词、状态、来源和负责人由后端在当前租户范围内组合筛选。
    async loadLeads() {
      this.loading = true
      try {
        const keyword = this.filters.keyword.trim()
        const response = await fetchTenantLeadsPage({
          keyword: keyword || undefined,
          status: this.filters.status || undefined,
          source: this.filters.source || undefined,
          ownerUserId: this.filters.ownerUserId || undefined,
          viewScope: this.leadViewScope,
          followScope: this.filters.followScope || undefined,
          createdStart: this.filters.createdRange && this.filters.createdRange.length === 2 ? this.filters.createdRange[0] : undefined,
          createdEnd: this.filters.createdRange && this.filters.createdRange.length === 2 ? this.filters.createdRange[1] : undefined,
          page: this.pagination.page,
          pageSize: this.pagination.pageSize
        })
        const data = response.data.data
        this.leads = data.records
        this.pagination.total = data.total
        this.pagination.page = data.page
        this.pagination.pageSize = data.pageSize
      } finally {
        this.loading = false
      }
    },
    // 新搜索从第一页开始，避免沿用旧页码导致用户误以为空结果。
    async searchLeads() {
      this.pagination.page = 1
      this.saveLeadFilters()
      await this.loadLeads()
    },
    // 把最近一次线索筛选保存在当前浏览器，销售返回页面时可继续同一工作上下文。
    saveLeadFilters() {
      try {
        window.localStorage.setItem(LEAD_FILTER_STORAGE_KEY, JSON.stringify({
          leadViewScope: this.leadViewScope,
          filters: this.filters
        }))
      } catch (error) {
        // 浏览器禁用本地存储时继续按当前页筛选，不阻断核心线索查询。
      }
    },
    // 恢复当前浏览器最近一次线索筛选，非法缓存直接忽略并保持默认条件。
    restoreLeadFilters() {
      try {
        const saved = JSON.parse(window.localStorage.getItem(LEAD_FILTER_STORAGE_KEY) || 'null')
        if (saved && saved.filters) {
          this.leadViewScope = saved.leadViewScope || 'team'
          this.filters = Object.assign({}, this.filters, saved.filters)
        }
      } catch (error) {
        this.clearSavedLeadFilters()
      }
    },
    // 清掉最近一次筛选缓存，避免用户明确重置后又被旧条件自动恢复。
    clearSavedLeadFilters() {
      try {
        window.localStorage.removeItem(LEAD_FILTER_STORAGE_KEY)
      } catch (error) {
        // 本地存储不可用时没有缓存需要清理。
      }
    },
    // 重置当前页筛选并回到团队线索默认视图，随后同步移除浏览器缓存。
    async clearLeadFilters() {
      this.filters = {
        keyword: '',
        status: '',
        source: '',
        ownerUserId: '',
        followScope: '',
        createdRange: []
      }
      this.leadViewScope = 'team'
      this.clearSavedLeadFilters()
      this.pagination.page = 1
      await this.loadLeads()
    },
    // 导出当前租户线索列表，后端会按登录态租户和套餐权益决定导出范围。
    async exportLeads() {
      this.exporting = true
      try {
        const response = await exportTenantLeads()
        const data = response.data.data
        const blob = new Blob([`\uFEFF${data.content}`], { type: 'text/csv;charset=utf-8;' })
        const url = window.URL.createObjectURL(blob)
        const link = document.createElement('a')
        link.href = url
        link.download = data.filename
        link.click()
        window.URL.revokeObjectURL(url)
        this.$message.success(`已导出 ${data.count} 条线索`)
      } finally {
        this.exporting = false
      }
    },
    // 打开隐藏文件选择框，线索导入仍由后端校验登录态租户和 CSV 清洗规则。
    triggerLeadCsvImport() {
      if (this.$refs.leadCsvFileInput) {
        this.$refs.leadCsvFileInput.value = ''
        this.$refs.leadCsvFileInput.click()
      }
    },
    // 读取线索 CSV 并展示导入清洗统计，避免无效行和重复项被误认为全部写入成功。
    async importLeadsCsv(event) {
      const file = event.target.files && event.target.files[0]
      if (!file) {
        return
      }
      this.importingLeads = true
      try {
        const content = await this.readTextFile(file)
        const response = await importTenantLeads(content)
        const data = response.data.data || {}
        const skippedCount = Number(data.skippedCount || 0)
        this.$message.success(skippedCount
          ? `导入成功 ${data.count || 0} 条，跳过 ${skippedCount} 条`
          : `导入成功 ${data.count || 0} 条`)
        await Promise.all([this.loadLeadQualitySummary(), this.searchLeads()])
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
          ? error.response.data.message
          : '线索导入失败'
        this.$message.error(message)
      } finally {
        this.importingLeads = false
        if (event.target) {
          event.target.value = ''
        }
      }
    },
    // 使用浏览器 FileReader 读取 CSV 文本，复用轻量文件导入模式而不增加额外依赖。
    readTextFile(file) {
      return new Promise((resolve, reject) => {
        const reader = new FileReader()
        reader.onload = event => resolve(event.target.result)
        reader.onerror = () => reject(new Error('CSV 文件读取失败'))
        reader.readAsText(file, 'UTF-8')
      })
    },
    // 切换页码时重新读取当前租户范围内的线索数据。
    async handlePageChange(page) {
      this.pagination.page = page
      await this.loadLeads()
    },
    // 切换每页数量时回到第一页，避免当前页超出新的分页范围。
    async handlePageSizeChange(pageSize) {
      this.pagination.pageSize = pageSize
      this.pagination.page = 1
      await this.loadLeads()
    },
    // 记录当前页勾选的线索，批量分配时只提交服务端可见的线索编号。
    handleLeadSelectionChange(selection) {
      this.selectedLeads = selection
    },
    // 打开新增线索弹窗时重置表单，线索归属只由后端登录态决定。
    openCreateDialog() {
      this.leadDialog.visible = true
      this.leadDialog.form = {
        name: '',
        source: '手动录入'
      }
      this.$nextTick(() => {
        if (this.$refs.leadForm) {
          this.$refs.leadForm.clearValidate()
        }
      })
    },
    // 保存新线索时只提交名称和来源，不允许前端指定租户或负责人。
    async saveLead() {
      const valid = await this.validateForm('leadForm')
      if (!valid) {
        return
      }
      this.leadDialog.saving = true
      try {
        await createTenantLead({
          name: this.leadDialog.form.name,
          source: this.leadDialog.form.source
        })
        this.$message.success('线索已新增')
        this.leadDialog.visible = false
        await this.loadLeadQualitySummary()
        await this.searchLeads()
      } finally {
        this.leadDialog.saving = false
      }
    },
    // 打开分配弹窗时以当前负责人作为默认值，便于主管快速调整销售归属。
    openAssignDialog(lead) {
      this.assignDialog.visible = true
      this.assignDialog.mode = 'single'
      this.assignDialog.lead = lead
      this.assignDialog.form = {
        ownerUserId: lead.ownerUserId || ''
      }
      this.loadAssignmentHistory(lead.id)
      this.$nextTick(() => {
        if (this.$refs.assignForm) {
          this.$refs.assignForm.clearValidate()
        }
      })
    },
    // 打开批量分配弹窗时不预设负责人，避免误把多条线索分给原单条负责人。
    openBatchAssignDialog() {
      if (this.selectedLeads.length === 0) {
        this.$message.warning('请先选择线索')
        return
      }
      this.assignDialog.visible = true
      this.assignDialog.mode = 'batch'
      this.assignDialog.lead = null
      this.assignDialog.form = {
        ownerUserId: ''
      }
      this.assignmentHistory.records = []
      this.$nextTick(() => {
        if (this.$refs.assignForm) {
          this.$refs.assignForm.clearValidate()
        }
      })
    },
    // 加载单条线索负责人历史，失败时保留空态，不阻塞主管继续分配。
    async loadAssignmentHistory(leadId) {
      this.assignmentHistory.loading = true
      try {
        const response = await fetchTenantLeadAssignmentHistory(leadId)
        this.assignmentHistory.records = response.data.data || []
      } catch (error) {
        this.assignmentHistory.records = []
      } finally {
        this.assignmentHistory.loading = false
      }
    },
    // 提交线索分配，负责人有效性和租户归属由后端二次校验。
    async submitAssignLead() {
      const valid = await this.validateForm('assignForm')
      if (!valid || !this.assignDialog.lead) {
        return
      }
      this.assignDialog.saving = true
      try {
        await assignTenantLead(this.assignDialog.lead.id, {
          ownerUserId: this.assignDialog.form.ownerUserId
        })
        this.$message.success('线索已分配')
        this.assignDialog.visible = false
        await this.loadLeads()
      } finally {
        this.assignDialog.saving = false
      }
    },
    // 提交批量线索分配，负责人有效性、租户边界和历史留痕由后端统一处理。
    async submitBatchAssignLeads() {
      const valid = await this.validateForm('assignForm')
      if (!valid || this.selectedLeads.length === 0) {
        return
      }
      this.assignDialog.saving = true
      try {
        const leadIds = this.selectedLeads.map(lead => lead.id)
        const response = await batchAssignTenantLeads({
          leadIds,
          ownerUserId: this.assignDialog.form.ownerUserId
        })
        const data = response.data.data || {}
        this.$message.success(`已分配 ${data.assignedCount || leadIds.length} 条线索`)
        this.assignDialog.visible = false
        await this.loadLeads()
      } finally {
        this.assignDialog.saving = false
      }
    },
    // 自动分配按后端成员负载计算负责人，前端只提交选中线索，避免暴露分配规则细节。
    async submitAutoAssignLeads() {
      if (this.selectedLeads.length === 0) {
        this.$message.warning('请先选择线索')
        return
      }
      this.autoAssigning = true
      try {
        const leadIds = this.selectedLeads.map(lead => lead.id)
        const response = await autoAssignTenantLeads({ leadIds })
        const data = response.data.data || {}
        this.$message.success(`已自动分配 ${data.assignedCount || leadIds.length} 条线索`)
        await this.loadLeads()
      } finally {
        this.autoAssigning = false
      }
    },
    // 打开转客户弹窗，已转化线索不允许重复进入转化流程。
    openConvertDialog(lead) {
      if (lead.status === 'converted') {
        this.$message.warning('该线索已转为客户')
        return
      }
      this.convertDialog.visible = true
      this.convertDialog.lead = lead
      this.convertDialog.form = {
        contactName: ''
      }
      this.$nextTick(() => {
        if (this.$refs.convertForm) {
          this.$refs.convertForm.clearValidate()
        }
      })
    },
    // 提交线索转客户，客户名称由后端继承线索名称以保持转化链路一致。
    async submitConvertLead() {
      const valid = await this.validateForm('convertForm')
      if (!valid || !this.convertDialog.lead) {
        return
      }
      this.convertDialog.saving = true
      try {
        const response = await convertTenantLead(this.convertDialog.lead.id, {
          contactName: this.convertDialog.form.contactName
        })
        const customer = response.data.data || {}
        this.$message.success('线索已转为客户')
        this.convertDialog.visible = false
        this.convertNextDialog = {
          visible: true,
          customerId: customer.customerId || customer.id,
          customerName: customer.name || this.convertDialog.lead.name
        }
        await this.loadLeadQualitySummary()
        await this.loadLeads()
      } finally {
        this.convertDialog.saving = false
      }
    },
    // 转化成功后进入客户详情，便于继续补充电话、邮箱、职务等联系人资料。
    openConvertedCustomerContacts() {
      if (!this.convertNextDialog.customerId) {
        this.convertNextDialog.visible = false
        return
      }
      this.$router.push({
        path: '/tenant/crm/customers',
        query: {
          customerId: this.convertNextDialog.customerId
        }
      })
    },
    // 转化成功后进入商机创建流程，首个商机仍由后端按客户归属和套餐权益校验。
    openConvertedCustomerOpportunity() {
      if (!this.convertNextDialog.customerId) {
        this.convertNextDialog.visible = false
        return
      }
      this.$router.push({
        path: '/tenant/crm/sales-workbench',
        query: {
          createOpportunity: '1',
          customerId: this.convertNextDialog.customerId,
          customerName: this.convertNextDialog.customerName
        }
      })
    },
    // 将 Element UI 表单校验包装为 Promise，避免多个弹窗保存逻辑重复回调处理。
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
    // 打开线索跟进弹窗时实时读取当前线索记录，避免列表页携带过多历史数据。
    async openFollowDialog(lead) {
      this.followDialog.visible = true
      this.followDialog.lead = lead
      this.followDialog.records = []
      this.followDialog.form = {
        followType: 'note',
        content: ''
      }
      await this.loadFollowRecords()
    },
    // 读取跟进记录时只传线索编号，租户边界由后端登录态和线索归属共同校验。
    async loadFollowRecords() {
      if (!this.followDialog.lead) {
        return
      }
      this.followDialog.loading = true
      try {
        const response = await fetchTenantLeadFollowRecords(this.followDialog.lead.id)
        this.followDialog.records = response.data.data || []
      } finally {
        this.followDialog.loading = false
      }
    },
    // 保存跟进记录时只提交业务内容，租户、线索和操作者不信任前端传值。
    async submitFollowRecord() {
      const content = this.followDialog.form.content.trim()
      if (!content) {
        this.$message.warning('请输入跟进内容')
        return
      }
      this.followDialog.submitting = true
      try {
        await createTenantLeadFollowRecord(this.followDialog.lead.id, {
          followType: this.followDialog.form.followType,
          content
        })
        this.$message.success('跟进记录已保存')
        this.followDialog.form.content = ''
        await this.loadFollowRecords()
      } finally {
        this.followDialog.submitting = false
      }
    },
    followTypeLabel(type) {
      const labels = {
        note: '备注',
        phone: '电话',
        wechat: '微信',
        meeting: '面谈'
      }
      return labels[type] || type
    },
    // 点击来源聚合项时直接套用来源筛选，帮助销售定位某个渠道的线索质量。
    async applySourceFilter(source) {
      if (source === '未标注') {
        return
      }
      this.filters.source = source
      await this.searchLeads()
    },
    // 点击重复线索提示时使用名称搜索，让销售快速核对并处理同名线索。
    async searchDuplicateLead(name) {
      this.filters.keyword = name
      await this.searchLeads()
    },
    formatUnfollowedDays(row) {
      if (row.unfollowedDays === null || row.unfollowedDays === undefined) {
        return '-'
      }
      return row.unfollowedDays === 0 ? '今天' : `${row.unfollowedDays} 天`
    }
  }
}
</script>

<style scoped>
.page-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.hidden-file-input {
  display: none;
}

.search-input {
  width: 240px;
}

.status-select,
.source-select,
.owner-select {
  width: 140px;
}

.pagination {
  margin-top: 16px;
  text-align: right;
}

.lead-toolbar {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 0 0 12px;
}

.follow-scope-select {
  width: 140px;
}

.created-range-picker {
  width: 260px;
}

.lead-quality {
  border: 1px solid #ebeef5;
  display: grid;
  gap: 12px;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  margin-bottom: 12px;
  padding: 12px;
}

.quality-section {
  min-width: 0;
}

.quality-title {
  color: #606266;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}

.quality-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.quality-tag {
  cursor: pointer;
}

.duplicate-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.duplicate-alert {
  cursor: pointer;
}

.quality-empty {
  color: #909399;
  font-size: 13px;
}

.dialog-select {
  width: 100%;
}

.assignment-history {
  border-top: 1px solid #ebeef5;
  margin-top: 16px;
  padding-top: 12px;
}

.assignment-history__title {
  color: #606266;
  font-size: 13px;
  margin-bottom: 8px;
}

.assignment-history__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 160px;
  overflow-y: auto;
}

.assignment-history__item {
  align-items: center;
  display: flex;
  justify-content: space-between;
}

.assignment-history__item small {
  color: #909399;
}

.convert-tip {
  margin-bottom: 16px;
}

.convert-next-text {
  color: #303133;
  line-height: 1.7;
  margin: 0;
}

.follow-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 16px;
  max-height: 240px;
  overflow-y: auto;
}

.follow-record {
  border-bottom: 1px solid #ebeef5;
  padding-bottom: 10px;
}

.follow-record__meta {
  display: flex;
  justify-content: space-between;
  color: #909399;
  font-size: 12px;
  margin-bottom: 6px;
}

.follow-record p {
  color: #303133;
  line-height: 1.6;
  margin: 0;
  white-space: pre-wrap;
}

.follow-form {
  margin-top: 8px;
}

.follow-type-select {
  width: 160px;
}

::v-deep .follow-dialog {
  max-width: 560px;
}

@media (max-width: 720px) {
  .page-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .search-input {
    width: 100%;
  }

  .status-select,
  .source-select,
  .owner-select,
  .follow-scope-select,
  .created-range-picker {
    width: 100%;
  }

  .lead-quality {
    grid-template-columns: 1fr;
  }

  .pagination {
    text-align: left;
  }
}
</style>
