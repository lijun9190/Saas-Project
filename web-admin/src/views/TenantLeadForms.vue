<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">线索获客</p>
        <h1>公开表单</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadLeadForms">刷新</el-button>
        <el-button type="primary" icon="el-icon-plus" @click="openFormDialog">生成表单 key</el-button>
      </div>
    </div>

    <el-card shadow="never" class="lead-form-card">
      <div slot="header" class="card-head">
        <strong>表单配置</strong>
        <span>表单提交地址可嵌入官网或投放页，提交后进入当前租户线索池。</span>
      </div>
      <el-table v-loading="loading" :data="leadForms" size="small" empty-text="暂无公开表单">
        <el-table-column prop="formKey" label="表单 key" min-width="180" />
        <el-table-column label="提交地址" min-width="280">
          <template slot-scope="{ row }">
            <el-input :value="publicSubmitUrl(row)" size="mini" readonly />
          </template>
        </el-table-column>
        <el-table-column prop="defaultSource" label="默认来源" width="130" />
        <el-table-column label="负责人策略" width="130">
          <template slot-scope="{ row }">{{ ownerStrategyName(row.ownerStrategy) }}</template>
        </el-table-column>
        <el-table-column prop="defaultOwnerUserId" label="默认负责人" width="110" />
        <el-table-column prop="status" label="状态" width="90" />
        <el-table-column label="操作" width="120">
          <template slot-scope="{ row }">
            <el-button
              type="text"
              size="mini"
              @click="toggleLeadFormStatus(row)"
            >{{ row.status === 'active' ? '停用' : '启用' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog title="生成公开表单 key" :visible.sync="formDialog.visible" width="520px">
      <el-form label-width="110px" size="small">
        <el-form-item label="默认来源">
          <el-input v-model="formDialog.form.defaultSource" placeholder="官网表单" />
        </el-form-item>
        <el-form-item label="负责人策略">
          <el-select v-model="formDialog.form.ownerStrategy">
            <el-option label="按负载自动分配" value="load" />
            <el-option label="进入未分配池" value="pool" />
            <el-option label="指定负责人" value="specified" />
          </el-select>
        </el-form-item>
        <el-form-item label="默认负责人">
          <el-input-number v-model="formDialog.form.defaultOwnerUserId" :min="1" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="formDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="formDialog.saving" @click="submitLeadForm">生成</el-button>
      </div>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantLeadForm,
  fetchTenantLeadForms,
  updateTenantLeadFormStatus
} from '../api/tenant'

export default {
  name: 'TenantLeadForms',
  data() {
    return {
      loading: false,
      leadForms: [],
      formDialog: {
        visible: false,
        saving: false,
        form: {
          defaultSource: '官网表单',
          ownerStrategy: 'load',
          defaultOwnerUserId: null
        }
      }
    }
  },
  created() {
    this.loadLeadForms()
  },
  methods: {
    // 查询当前租户公开表单，表单 key 由后端按租户范围返回。
    async loadLeadForms() {
      this.loading = true
      try {
        const response = await fetchTenantLeadForms()
        this.leadForms = response.data.data || []
      } finally {
        this.loading = false
      }
    },
    // 拼接公开提交地址，便于复制到官网或投放落地页。
    publicSubmitUrl(row) {
      const origin = window.location.origin
      return `${origin}/api/public/leads/${row.formKey}`
    },
    openFormDialog() {
      this.formDialog.form = {
        defaultSource: '官网表单',
        ownerStrategy: 'load',
        defaultOwnerUserId: null
      }
      this.formDialog.visible = true
    },
    // 生成公开表单 key，默认来源和负责人策略由管理员配置。
    async submitLeadForm() {
      this.formDialog.saving = true
      try {
        await createTenantLeadForm(this.formDialog.form)
        this.formDialog.visible = false
        this.$message.success('公开表单已生成')
        await this.loadLeadForms()
      } finally {
        this.formDialog.saving = false
      }
    },
    // 启停公开表单 key，停用后公开提交接口会拒绝继续写入线索。
    async toggleLeadFormStatus(row) {
      const status = row.status === 'active' ? 'inactive' : 'active'
      await updateTenantLeadFormStatus(row.id, { status })
      this.$message.success(status === 'active' ? '表单已启用' : '表单已停用')
      await this.loadLeadForms()
    },
    ownerStrategyName(strategy) {
      if (strategy === 'load') {
        return '按负载分配'
      }
      if (strategy === 'specified') {
        return '指定负责人'
      }
      return '未分配池'
    }
  }
}
</script>

<style scoped>
.lead-form-card {
  border: 1px solid #e5e7eb;
}

.card-head {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.card-head span {
  color: #64748b;
  font-size: 13px;
}
</style>
