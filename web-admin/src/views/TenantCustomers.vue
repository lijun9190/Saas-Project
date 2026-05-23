<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 工作区</p>
        <h1>客户管理</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="filters.keyword"
          class="search-input"
          clearable
          placeholder="搜索客户或联系人"
          prefix-icon="el-icon-search"
          @clear="searchCustomers"
          @keyup.enter.native="searchCustomers"
        />
        <el-select
          v-model="filters.priority"
          class="search-input"
          clearable
          placeholder="客户优先级"
          @change="searchCustomers"
        >
          <el-option
            v-for="option in customerPriorityOptions"
            :key="option.value"
            :label="option.label"
            :value="option.value"
          />
        </el-select>
        <el-button type="primary" icon="el-icon-search" @click="searchCustomers">搜索</el-button>
        <el-button
          v-if="canUseTenantButton('crm.customer.create')"
          type="primary"
          plain
          icon="el-icon-plus"
          @click="openCreateDialog"
        >新增客户</el-button>
        <el-button v-if="canUseTenantButton('crm.customer.export')" :loading="exporting" @click="exportCustomers">导出客户</el-button>
      </div>
    </div>
    <el-table :data="customers" stripe v-loading="loading">
      <el-table-column prop="name" label="客户名称" />
      <el-table-column prop="contactName" label="联系人" />
      <el-table-column prop="owner" label="负责人" />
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
          <el-button type="text" size="small" @click="showCustomerDetail(scope.row)">详情</el-button>
          <el-button
            v-if="canUseTenantButton('crm.customer.update')"
            type="text"
            size="small"
            @click="openEditDialog(scope.row)"
          >编辑</el-button>
          <el-button
            v-if="canUseTenantButton('crm.customer.delete')"
            type="text"
            size="small"
            class="danger-action"
            :loading="deletingCustomerId === scope.row.id"
            @click="deleteCustomer(scope.row)"
          >删除</el-button>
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

    <el-dialog :title="customerDialogTitle" :visible.sync="customerDialogVisible" width="420px">
      <el-form ref="customerForm" :model="customerForm" :rules="customerRules" label-width="88px">
        <el-form-item label="客户名称" prop="name">
          <el-input v-model.trim="customerForm.name" maxlength="64" placeholder="请输入客户名称" />
        </el-form-item>
        <el-form-item label="联系人" prop="contactName">
          <el-input v-model.trim="customerForm.contactName" maxlength="64" placeholder="请输入联系人姓名" />
        </el-form-item>
        <el-form-item label="优先级" prop="priority">
          <el-select v-model="customerForm.priority" class="full-field">
            <el-option
              v-for="option in customerPriorityOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="负责人ID" prop="ownerUserId">
          <el-input-number v-model="customerForm.ownerUserId" :min="1" controls-position="right" />
        </el-form-item>
      </el-form>
      <span slot="footer" class="dialog-footer">
        <el-button @click="customerDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingCustomer" @click="saveCustomer">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="客户详情" :visible.sync="detailDialogVisible" width="720px">
      <el-descriptions v-if="customerDetail" :column="1" border>
        <el-descriptions-item label="客户名称">{{ customerDetail.name || '-' }}</el-descriptions-item>
        <el-descriptions-item label="联系人">{{ customerDetail.contactName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="优先级">{{ customerDetail.priorityName || customerPriorityLabel(customerDetail.priority) }}</el-descriptions-item>
        <el-descriptions-item label="负责人ID">{{ customerDetail.ownerUserId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="来源线索ID">{{ customerDetail.sourceLeadId || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div class="timeline-panel" v-loading="timelineLoading">
        <div class="panel-title">
          <span>客户时间线</span>
          <el-radio-group v-model="timelineTypeFilter" class="timeline-filter" size="mini">
            <el-radio-button
              v-for="option in timelineTypeOptions"
              :key="option.value"
              :label="option.value"
            >{{ option.label }}</el-radio-button>
          </el-radio-group>
        </div>
        <el-empty
          v-if="!timelineLoading && filteredCustomerTimeline.length === 0"
          class="timeline-empty"
          description="暂无客户动态"
          :image-size="80"
        />
        <el-timeline v-else class="customer-timeline">
          <el-timeline-item
            v-for="item in filteredCustomerTimeline"
            :key="`${item.type}-${item.relatedId || 'none'}-${item.occurredAt || item.title}`"
            :timestamp="formatTimelineTime(item.occurredAt)"
            :type="timelineItemType(item.type)"
            placement="top"
          >
            <div class="timeline-title">{{ item.title || '-' }}</div>
            <div class="timeline-detail">{{ item.detail || '-' }}</div>
          </el-timeline-item>
        </el-timeline>
      </div>
      <div class="contact-panel">
        <div class="panel-title">
          <span>联系人维护</span>
          <div class="panel-actions">
            <input
              ref="contactCsvFileInput"
              class="hidden-file-input"
              type="file"
              accept=".csv,text/csv"
              @change="importContactsCsv"
            />
            <el-button
              v-if="canUseTenantButton('crm.contact.import')"
              size="mini"
              :loading="importingContacts"
              @click="triggerContactCsvImport"
            >导入 CSV</el-button>
            <el-button
              v-if="canUseTenantButton('crm.contact.export')"
              size="mini"
              :loading="exportingContacts"
              @click="exportContacts"
            >导出 CSV</el-button>
          </div>
        </div>
        <el-alert
          v-if="contactImportError"
          class="contact-import-error"
          type="error"
          :title="contactImportError"
          show-icon
          :closable="false"
        />
        <el-table :data="customerContacts" size="small" border v-loading="contactsLoading" empty-text="暂无联系人">
          <el-table-column prop="name" label="姓名" min-width="110" />
          <el-table-column prop="title" label="职务" min-width="120" />
          <el-table-column prop="phone" label="电话" min-width="130" />
          <el-table-column prop="email" label="邮箱" min-width="160" />
          <el-table-column label="主要联系人" width="110">
            <template slot-scope="scope">
              <el-tag v-if="scope.row.primary" size="mini" type="success">是</el-tag>
              <span v-else>否</span>
            </template>
          </el-table-column>
          <el-table-column v-if="canUseTenantButton('crm.contact.manage')" label="操作" width="130">
            <template slot-scope="scope">
              <el-button type="text" size="small" @click="editContact(scope.row)">编辑</el-button>
              <el-button
                type="text"
                size="small"
                class="danger-action"
                :loading="deletingContactId === scope.row.id"
                @click="deleteContact(scope.row)"
              >删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-form
          v-if="canUseTenantButton('crm.contact.manage')"
          ref="contactForm"
          class="contact-form"
          :model="contactForm"
          :rules="contactRules"
          label-width="88px"
        >
          <el-row :gutter="12">
            <el-col :xs="24" :sm="12">
              <el-form-item label="联系人姓名" prop="name">
                <el-input v-model.trim="contactForm.name" maxlength="64" placeholder="请输入联系人姓名" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="职务" prop="title">
                <el-input v-model.trim="contactForm.title" maxlength="64" placeholder="请输入职务" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="电话" prop="phone">
                <el-input v-model.trim="contactForm.phone" maxlength="32" placeholder="请输入电话" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="邮箱" prop="email">
                <el-input v-model.trim="contactForm.email" maxlength="128" placeholder="请输入邮箱" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="主要联系人" prop="primaryContact">
                <el-checkbox v-model="contactForm.primaryContact">设为主要联系人</el-checkbox>
              </el-form-item>
            </el-col>
          </el-row>
          <div class="contact-actions">
            <el-button v-if="editingContactId" @click="cancelEditContact">取消编辑</el-button>
            <el-button type="primary" :loading="savingContact" @click="saveContact">{{ contactSubmitText }}</el-button>
          </div>
        </el-form>
      </div>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantCustomerContact,
  createTenantCustomer,
  deleteTenantCustomer,
  deleteTenantCustomerContact,
  exportTenantCustomerContacts,
  exportTenantCustomers,
  fetchTenantCustomerContacts,
  fetchTenantCustomerDetail,
  fetchTenantCustomerTimeline,
  fetchTenantCustomersPage,
  importTenantCustomerContacts,
  updateTenantCustomerContact,
  updateTenantCustomer
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'
import { buildPlanLimitMessageFromError } from '../utils/planLimitMessages'

export default {
  name: 'TenantCustomers',
  data() {
    return {
      customers: [],
      filters: {
        keyword: '',
        priority: ''
      },
      pagination: {
        page: 1,
        pageSize: 10,
        total: 0
      },
      loading: false,
      exporting: false,
      customerDialogVisible: false,
      detailDialogVisible: false,
      savingCustomer: false,
      contactsLoading: false,
      timelineLoading: false,
      savingContact: false,
      importingContacts: false,
      exportingContacts: false,
      deletingCustomerId: null,
      deletingContactId: null,
      editingCustomerId: null,
      editingContactId: null,
      customerDetail: null,
      customerContacts: [],
      customerTimeline: [],
      timelineTypeFilter: 'all',
      timelineTypeOptions: [
        { label: '全部', value: 'all' },
        { label: '资料', value: 'profile' },
        { label: '联系人', value: 'contact' },
        { label: '跟进', value: 'follow' },
        { label: '商机', value: 'opportunity' },
        { label: '评分', value: 'score' },
        { label: '负责人', value: 'owner' },
        { label: '备注', value: 'note' }
      ],
      customerPriorityOptions: [
        { label: '普通客户', value: 'normal' },
        { label: '高优先级', value: 'high' },
        { label: '重点客户', value: 'vip' }
      ],
      contactImportError: '',
      customerForm: {
        name: '',
        contactName: '',
        priority: 'normal',
        ownerUserId: null
      },
      contactForm: {
        name: '',
        title: '',
        phone: '',
        email: '',
        primaryContact: false
      },
      customerRules: {
        name: [{ required: true, message: '请输入客户名称', trigger: 'blur' }],
        ownerUserId: [{ required: true, message: '请输入负责人ID', trigger: 'change' }]
      },
      contactRules: {
        name: [{ required: true, message: '请输入联系人姓名', trigger: 'blur' }],
        email: [{ type: 'email', message: '请输入正确的邮箱', trigger: 'blur' }]
      }
    }
  },
  async created() {
    await this.loadCustomers()
    await this.openRouteCustomerDetail()
  },
  methods: {
    // 按服务端按钮权限摘要控制导出入口，导出权益和租户边界仍以后端校验为准。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions
      )
    },
    // 加载当前租户客户分页列表，关键词由后端在当前租户范围内匹配客户名称和联系人。
    async loadCustomers() {
      this.loading = true
      try {
        const keyword = this.filters.keyword.trim()
        const response = await fetchTenantCustomersPage({
          keyword: keyword || undefined,
          priority: this.filters.priority || undefined,
          page: this.pagination.page,
          pageSize: this.pagination.pageSize
        })
        const data = response.data.data
        this.customers = data.records
        this.pagination.total = data.total
        this.pagination.page = data.page
        this.pagination.pageSize = data.pageSize
      } finally {
        this.loading = false
      }
    },
    // 新搜索从第一页开始，避免沿用旧页码导致用户误以为空结果。
    async searchCustomers() {
      this.pagination.page = 1
      await this.loadCustomers()
    },
    // 导出当前租户客户列表，后端会按套餐权益开关决定是否允许导出。
    async exportCustomers() {
      this.exporting = true
      try {
        const response = await exportTenantCustomers()
        const data = response.data.data
        const blob = new Blob([`\uFEFF${data.content}`], { type: 'text/csv;charset=utf-8;' })
        const url = window.URL.createObjectURL(blob)
        const link = document.createElement('a')
        link.href = url
        link.download = data.filename
        link.click()
        window.URL.revokeObjectURL(url)
        this.$message.success(`已导出 ${data.count} 条客户`)
      } catch (error) {
        this.showPlanLimitError(error, '客户导出失败')
      } finally {
        this.exporting = false
      }
    },
    // 打开新增弹窗，联系人字段会随客户一起提交到后端 contactName。
    openCreateDialog() {
      this.editingCustomerId = null
      this.customerForm = {
        name: '',
        contactName: '',
        priority: 'normal',
        ownerUserId: null
      }
      this.customerDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.customerForm) {
          this.$refs.customerForm.clearValidate()
        }
      })
    },
    // 打开编辑弹窗，只回填客户基础字段，不改变页面原有列表结构。
    openEditDialog(customer) {
      this.editingCustomerId = customer.id
      this.customerForm = {
        name: customer.name || '',
        contactName: customer.contactName || '',
        priority: customer.priority || 'normal',
        ownerUserId: customer.ownerUserId || null
      }
      this.customerDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.customerForm) {
          this.$refs.customerForm.clearValidate()
        }
      })
    },
    // 保存客户时复用同一表单，新建和编辑都提交 contactName。
    async saveCustomer() {
      await this.$refs.customerForm.validate()
      this.savingCustomer = true
      try {
        const payload = {
          name: this.customerForm.name,
          contactName: this.customerForm.contactName || null,
          priority: this.customerForm.priority || 'normal',
          ownerUserId: this.customerForm.ownerUserId
        }
        if (this.editingCustomerId) {
          await updateTenantCustomer(this.editingCustomerId, payload)
          this.$message.success('客户已更新')
        } else {
          await createTenantCustomer(payload)
          this.$message.success('客户已新增')
        }
        this.customerDialogVisible = false
        await this.loadCustomers()
      } catch (error) {
        this.showPlanLimitError(error, this.editingCustomerId ? '客户更新失败' : '客户新增失败')
      } finally {
        this.savingCustomer = false
      }
    },
    // 删除客户前二次确认，实际删除范围由后端按登录态租户和客户编号强制限定。
    async deleteCustomer(customer) {
      try {
        await this.$confirm(`确认删除客户 ${customer.name || ''}？`, '删除客户', {
          type: 'warning'
        })
      } catch (error) {
        return
      }
      this.deletingCustomerId = customer.id
      try {
        await deleteTenantCustomer(customer.id)
        this.$message.success('客户已删除')
        if (this.customerDetail && this.customerDetail.id === customer.id) {
          this.detailDialogVisible = false
          this.customerDetail = null
          this.customerContacts = []
          this.customerTimeline = []
          this.resetContactForm()
        }
        await this.loadCustomers()
      } catch (error) {
        this.$message.error('客户删除失败')
      } finally {
        this.deletingCustomerId = null
      }
    },
    // 读取当前租户客户详情，并在详情弹窗内同步加载独立联系人列表。
    async showCustomerDetail(customer) {
      try {
        const response = await fetchTenantCustomerDetail(customer.id)
        this.customerDetail = response.data.data
        this.customerContacts = []
        this.customerTimeline = []
        this.timelineTypeFilter = 'all'
        this.resetContactForm()
        this.detailDialogVisible = true
        await Promise.all([
          this.loadCustomerContacts(),
          this.loadCustomerTimeline()
        ])
      } catch (error) {
        this.$message.error('客户详情加载失败')
      }
    },
    // 从线索转化后的连续动作进入时，按路由客户编号直接打开客户详情和联系人维护区。
    async openRouteCustomerDetail() {
      const customerId = this.$route.query.customerId
      if (!customerId) {
        return
      }
      await this.showCustomerDetail({ id: customerId })
    },
    // 加载当前客户联系人列表，客户归属和租户隔离由后端按登录态校验。
    async loadCustomerContacts() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      this.contactsLoading = true
      try {
        const response = await fetchTenantCustomerContacts(this.customerDetail.id)
        this.customerContacts = response.data.data || []
      } catch (error) {
        this.customerContacts = []
        this.$message.error('联系人列表加载失败')
      } finally {
        this.contactsLoading = false
      }
    },
    // 加载客户时间线，用于把客户创建、来源线索、联系人和商机事件串成可追溯的客户上下文。
    async loadCustomerTimeline() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      this.timelineLoading = true
      try {
        const response = await fetchTenantCustomerTimeline(this.customerDetail.id)
        this.customerTimeline = response.data.data || []
      } catch (error) {
        this.customerTimeline = []
        this.$message.error('时间线加载失败')
      } finally {
        this.timelineLoading = false
      }
    },
    // 导出当前客户联系人 CSV，客户归属和联系人范围由后端按登录态租户校验。
    async exportContacts() {
      if (!this.customerDetail || !this.customerDetail.id) {
        this.$message.error('请先选择客户')
        return
      }
      this.exportingContacts = true
      try {
        const response = await exportTenantCustomerContacts(this.customerDetail.id)
        const data = response.data.data
        const blob = new Blob([`\uFEFF${data.content}`], { type: 'text/csv;charset=utf-8;' })
        const url = window.URL.createObjectURL(blob)
        const link = document.createElement('a')
        link.href = url
        link.download = data.filename
        link.click()
        window.URL.revokeObjectURL(url)
        this.$message.success(`已导出 ${data.count} 条联系人`)
      } catch (error) {
        this.showPlanLimitError(error, '联系人导出失败')
      } finally {
        this.exportingContacts = false
      }
    },
    // 打开隐藏文件选择框，导入动作仍通过后端校验客户归属和 CSV 行内容。
    triggerContactCsvImport() {
      if (!this.customerDetail || !this.customerDetail.id) {
        this.$message.error('请先选择客户')
        return
      }
      this.contactImportError = ''
      if (this.$refs.contactCsvFileInput) {
        this.$refs.contactCsvFileInput.value = ''
        this.$refs.contactCsvFileInput.click()
      }
    },
    // 读取 CSV 文件内容并提交导入，失败时优先展示后端返回的中文行号错误。
    async importContactsCsv(event) {
      const file = event.target.files && event.target.files[0]
      if (!file || !this.customerDetail || !this.customerDetail.id) {
        return
      }
      this.importingContacts = true
      this.contactImportError = ''
      try {
        const content = await this.readTextFile(file)
        const response = await importTenantCustomerContacts(this.customerDetail.id, content)
        const data = response.data.data
        this.$message.success(`已导入 ${data.count} 条联系人`)
        await this.loadCustomerContacts()
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
          ? error.response.data.message
          : '联系人导入失败'
        this.contactImportError = message
        this.$message.error(message)
      } finally {
        this.importingContacts = false
        if (event.target) {
          event.target.value = ''
        }
      }
    },
    // 使用浏览器 FileReader 读取用户选择的 CSV 文本，避免引入额外依赖。
    readTextFile(file) {
      return new Promise((resolve, reject) => {
        const reader = new FileReader()
        reader.onload = event => resolve(event.target.result)
        reader.onerror = () => reject(new Error('CSV 文件读取失败'))
        reader.readAsText(file, 'UTF-8')
      })
    },
    // 重置联系人表单，避免切换客户详情时沿用上一位客户的联系人输入。
    resetContactForm() {
      this.editingContactId = null
      this.contactForm = {
        name: '',
        title: '',
        phone: '',
        email: '',
        primaryContact: false
      }
      this.$nextTick(() => {
        if (this.$refs.contactForm) {
          this.$refs.contactForm.clearValidate()
        }
      })
    },
    // 将联系人行回填到表单，后续保存仍由后端按当前登录态租户校验归属。
    editContact(contact) {
      this.editingContactId = contact.id
      this.contactForm = {
        name: contact.name || '',
        title: contact.title || '',
        phone: contact.phone || '',
        email: contact.email || '',
        primaryContact: Boolean(contact.primary)
      }
      this.$nextTick(() => {
        if (this.$refs.contactForm) {
          this.$refs.contactForm.clearValidate()
        }
      })
    },
    // 退出联系人编辑态，避免用户切换客户或新增联系人时沿用旧联系人编号。
    cancelEditContact() {
      this.resetContactForm()
    },
    // 新增或编辑当前客户联系人，姓名必填，其余字段按用户填写可选提交。
    async saveContact() {
      if (!this.customerDetail || !this.customerDetail.id) {
        this.$message.error('请先选择客户')
        return
      }
      await this.$refs.contactForm.validate()
      this.savingContact = true
      try {
        if (this.editingContactId) {
          await updateTenantCustomerContact(this.customerDetail.id, this.editingContactId, this.contactForm)
          this.$message.success('联系人已更新')
        } else {
          await createTenantCustomerContact(this.customerDetail.id, this.contactForm)
          this.$message.success('联系人已新增')
        }
        this.resetContactForm()
        await this.loadCustomerContacts()
      } catch (error) {
        this.showPlanLimitError(error, this.editingContactId ? '联系人更新失败' : '联系人新增失败')
      } finally {
        this.savingContact = false
      }
    },
    // 删除联系人前二次确认，后端仍会用租户、客户和联系人编号联合限定真实删除范围。
    async deleteContact(contact) {
      if (!this.customerDetail || !this.customerDetail.id) {
        this.$message.error('请先选择客户')
        return
      }
      try {
        await this.$confirm(`确认删除联系人 ${contact.name || ''}？`, '删除联系人', {
          type: 'warning'
        })
      } catch (error) {
        return
      }
      this.deletingContactId = contact.id
      try {
        await deleteTenantCustomerContact(this.customerDetail.id, contact.id)
        this.$message.success('联系人已删除')
        if (this.editingContactId === contact.id) {
          this.resetContactForm()
        }
        await this.loadCustomerContacts()
      } catch (error) {
        this.$message.error('联系人删除失败')
      } finally {
        this.deletingContactId = null
      }
    },
    // 切换页码时重新读取当前租户范围内的客户数据。
    async handlePageChange(page) {
      this.pagination.page = page
      await this.loadCustomers()
    },
    // 切换每页数量时回到第一页，避免当前页超出新的分页范围。
    async handlePageSizeChange(pageSize) {
      this.pagination.pageSize = pageSize
      this.pagination.page = 1
      await this.loadCustomers()
    },
    // 将后端事件时间转为页面短日期时间，不改变后端返回的真实时间字段。
    formatTimelineTime(value) {
      if (!value) {
        return '-'
      }
      return String(value).replace('T', ' ').slice(0, 16)
    },
    // 将后端时间线事件归入页面筛选组，未知类型只在“全部”里兜底展示。
    timelineEventGroup(type) {
      const groups = {
        customer_created: 'profile',
        lead_converted: 'profile',
        contact: 'contact',
        customer_follow: 'follow',
        opportunity: 'opportunity',
        opportunity_stage_changed: 'opportunity',
        customer_score_changed: 'score',
        customer_owner_changed: 'owner',
        customer_note: 'note'
      }
      return groups[type] || 'other'
    },
    // 按事件类型映射 Element UI 时间线样式，帮助销售快速区分资料、跟进、负责人、备注和商机事件。
    timelineItemType(type) {
      const types = {
        customer_created: 'primary',
        lead_converted: 'success',
        contact: 'warning',
        customer_follow: 'primary',
        opportunity: 'success',
        opportunity_stage_changed: 'success',
        customer_score_changed: 'danger',
        customer_owner_changed: 'info',
        customer_note: 'warning'
      }
      return types[type] || 'info'
    },
    // 展示套餐限制或普通业务错误，容量和导出次数触达时给出升级方向。
    showPlanLimitError(error, fallback) {
      this.$message.error(buildPlanLimitMessageFromError(error, fallback))
    },
    // 将客户活跃度状态转为业务文案，后端已返回文案时优先使用后端口径。
    customerActivityStatusLabel(row) {
      if (row.activityStatusName) {
        return row.activityStatusName
      }
      if (row.activityStatus === 'recent') {
        return '近期跟进'
      }
      if (row.activityStatus === 'stale') {
        return '长期未跟进'
      }
      return '暂无跟进'
    },
    // 按客户活跃度返回标签样式，让长期未跟进客户在列表中更容易被销售识别。
    customerActivityStatusTagType(status) {
      if (status === 'recent') {
        return 'success'
      }
      if (status === 'stale') {
        return 'danger'
      }
      return 'info'
    },
    customerPriorityLabel(priority) {
      const labels = {
        normal: '普通客户',
        high: '高优先级',
        vip: '重点客户'
      }
      return labels[priority] || '普通客户'
    },
    customerPriorityTagType(priority) {
      if (priority === 'vip') {
        return 'danger'
      }
      if (priority === 'high') {
        return 'warning'
      }
      return 'info'
    },
    // 客户评分由后端按优先级、未跟进天数和推进中商机金额计算，前端只映射展示强弱。
    customerScoreTagType(score) {
      const value = Number(score || 0)
      if (value >= 85) {
        return 'danger'
      }
      if (value >= 60) {
        return 'warning'
      }
      if (value >= 30) {
        return 'success'
      }
      return 'info'
    },
    // 评分构成由后端返回，前端仅把服务端因素转换为可读文案。
    customerScoreFactorText(factor) {
      if (!factor) {
        return '-'
      }
      if (factor.code === 'open_opportunity_amount') {
        return `${factor.label || '推进中商机金额'}`
      }
      return factor.detail || factor.label || factor.code || '-'
    }
  },
  computed: {
    customerDialogTitle() {
      return this.editingCustomerId ? '编辑客户' : '新增客户'
    },
    contactSubmitText() {
      return this.editingContactId ? '保存联系人' : '新增联系人'
    },
    filteredCustomerTimeline() {
      if (this.timelineTypeFilter === 'all') {
        return this.customerTimeline
      }
      return this.customerTimeline.filter(item => this.timelineEventGroup(item.type) === this.timelineTypeFilter)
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

.score-factor-trigger {
  margin-left: 6px;
  padding: 0;
}

.score-factor-title {
  margin-bottom: 8px;
  font-weight: 600;
}

.score-factor-row {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  line-height: 24px;
  font-size: 13px;
}

.search-input {
  width: 240px;
}

.pagination {
  margin-top: 16px;
  text-align: right;
}

.el-input-number {
  width: 100%;
}

.contact-panel {
  margin-top: 18px;
}

.timeline-panel {
  margin-top: 18px;
}

.panel-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  font-weight: 600;
  color: #1f2d3d;
}

.panel-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.timeline-filter {
  max-width: 520px;
  overflow-x: auto;
  white-space: nowrap;
}

.hidden-file-input {
  display: none;
}

.contact-import-error {
  margin-bottom: 10px;
}

.full-field {
  width: 100%;
}

.customer-timeline {
  margin-top: 12px;
  padding-left: 4px;
}

.timeline-title {
  font-weight: 600;
  color: #1f2d3d;
}

.timeline-detail {
  margin-top: 4px;
  color: #606266;
  line-height: 1.5;
  word-break: break-word;
}

.timeline-empty {
  padding: 12px 0;
}

.contact-form {
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid #ebeef5;
}

.contact-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.danger-action {
  color: #f56c6c;
}

@media (max-width: 720px) {
  .page-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .search-input {
    width: 100%;
  }

  .pagination {
    text-align: left;
  }

  .panel-title {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }

  .timeline-filter {
    max-width: 100%;
  }
}
</style>
