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
        <el-button type="primary" icon="el-icon-search" @click="searchCustomers">搜索</el-button>
        <el-button type="primary" plain icon="el-icon-plus" @click="openCreateDialog">新增客户</el-button>
        <el-button v-if="canUseTenantButton('crm.customer.export')" :loading="exporting" @click="exportCustomers">导出客户</el-button>
      </div>
    </div>
    <el-table :data="customers" stripe v-loading="loading">
      <el-table-column prop="name" label="客户名称" />
      <el-table-column prop="contactName" label="联系人" />
      <el-table-column prop="owner" label="负责人" />
      <el-table-column label="操作" width="180">
        <template slot-scope="scope">
          <el-button type="text" size="small" @click="showCustomerDetail(scope.row)">详情</el-button>
          <el-button type="text" size="small" @click="openEditDialog(scope.row)">编辑</el-button>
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
        <el-form-item label="负责人ID" prop="ownerUserId">
          <el-input-number v-model="customerForm.ownerUserId" :min="1" controls-position="right" />
        </el-form-item>
      </el-form>
      <span slot="footer" class="dialog-footer">
        <el-button @click="customerDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingCustomer" @click="saveCustomer">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="客户详情" :visible.sync="detailDialogVisible" width="420px">
      <el-descriptions v-if="customerDetail" :column="1" border>
        <el-descriptions-item label="客户名称">{{ customerDetail.name || '-' }}</el-descriptions-item>
        <el-descriptions-item label="联系人">{{ customerDetail.contactName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="负责人ID">{{ customerDetail.ownerUserId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="来源线索ID">{{ customerDetail.sourceLeadId || '-' }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantCustomer,
  exportTenantCustomers,
  fetchTenantCustomerDetail,
  fetchTenantCustomersPage,
  updateTenantCustomer
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'

export default {
  name: 'TenantCustomers',
  data() {
    return {
      customers: [],
      filters: {
        keyword: ''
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
      editingCustomerId: null,
      customerDetail: null,
      customerForm: {
        name: '',
        contactName: '',
        ownerUserId: null
      },
      customerRules: {
        name: [{ required: true, message: '请输入客户名称', trigger: 'blur' }],
        ownerUserId: [{ required: true, message: '请输入负责人ID', trigger: 'change' }]
      }
    }
  },
  async created() {
    await this.loadCustomers()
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
      } finally {
        this.savingCustomer = false
      }
    },
    // 读取当前租户客户详情，确认详情页展示后端返回的联系人字段。
    async showCustomerDetail(customer) {
      const response = await fetchTenantCustomerDetail(customer.id)
      this.customerDetail = response.data.data
      this.detailDialogVisible = true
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
    }
  },
  computed: {
    customerDialogTitle() {
      return this.editingCustomerId ? '编辑客户' : '新增客户'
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
}
</style>
