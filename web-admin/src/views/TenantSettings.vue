<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">租户后台</p>
        <h1>企业设置</h1>
      </div>
      <el-button type="primary" :loading="saving" @click="submitForm">保存资料</el-button>
    </div>

    <el-card shadow="never" class="settings-card" v-loading="loading">
      <div slot="header" class="card-head">
        <div>
          <strong>企业基础资料</strong>
          <p>以下资料将用于企业后台展示、运营联系和后续订阅服务跟进。</p>
        </div>
      </div>

      <el-form ref="form" :model="form" :rules="rules" label-width="110px">
        <el-row :gutter="20">
          <el-col :xs="24" :md="12">
            <el-form-item label="企业名称" prop="name">
              <el-input v-model.trim="form.name" maxlength="128" placeholder="请输入企业名称" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="所属行业" prop="industry">
              <el-input v-model.trim="form.industry" maxlength="64" placeholder="如：企业服务、制造业" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="企业规模" prop="companySize">
              <el-select v-model="form.companySize" placeholder="请选择企业规模" clearable class="full-width">
                <el-option label="1-10人" value="1-10人" />
                <el-option label="11-50人" value="11-50人" />
                <el-option label="51-200人" value="51-200人" />
                <el-option label="201-500人" value="201-500人" />
                <el-option label="500人以上" value="500人以上" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="联系人" prop="contactName">
              <el-input v-model.trim="form.contactName" maxlength="64" placeholder="请输入联系人姓名" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="联系电话" prop="contactPhone">
              <el-input v-model.trim="form.contactPhone" maxlength="32" placeholder="请输入联系电话" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="联系邮箱" prop="contactEmail">
              <el-input v-model.trim="form.contactEmail" maxlength="128" placeholder="请输入联系邮箱" />
            </el-form-item>
          </el-col>
          <el-col :xs="24">
            <el-form-item label="联系地址" prop="address">
              <el-input
                v-model.trim="form.address"
                type="textarea"
                :rows="3"
                maxlength="255"
                show-word-limit
                placeholder="请输入企业联系地址"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
    </el-card>
  </section>
</template>

<script>
import { fetchTenantCurrent, updateTenantCurrent } from '../api/tenant'

// 构造企业设置表单默认值，避免接口字段为空时触发受控表单警告。
function createEmptyForm() {
  return {
    name: '',
    industry: '',
    companySize: '',
    contactName: '',
    contactPhone: '',
    contactEmail: '',
    address: ''
  }
}

export default {
  name: 'TenantSettings',
  data() {
    return {
      loading: false,
      saving: false,
      form: createEmptyForm(),
      rules: {
        name: [
          { required: true, message: '请输入企业名称', trigger: 'blur' }
        ],
        contactEmail: [
          { type: 'email', message: '请输入正确的联系邮箱', trigger: 'blur' }
        ]
      }
    }
  },
  async created() {
    await this.loadTenantProfile()
  },
  methods: {
    // 加载当前企业资料，用于初始化企业设置表单。
    async loadTenantProfile() {
      this.loading = true
      try {
        const response = await fetchTenantCurrent()
        this.applyFormData(response.data.data)
      } finally {
        this.loading = false
      }
    },
    // 将接口返回的当前企业资料映射到页面表单，未填写字段统一显示为空字符串。
    applyFormData(data) {
      this.form = {
        name: data.name || '',
        industry: data.industry || '',
        companySize: data.companySize || '',
        contactName: data.contactName || '',
        contactPhone: data.contactPhone || '',
        contactEmail: data.contactEmail || '',
        address: data.address || ''
      }
    },
    // 提交企业资料前先做前端校验，避免无效名称和错误邮箱直接打到后端。
    submitForm() {
      this.$refs.form.validate(async valid => {
        if (!valid) {
          return
        }
        this.saving = true
        try {
          const response = await updateTenantCurrent(this.form)
          this.applyFormData(response.data.data)
          this.$message.success('企业资料已保存')
        } finally {
          this.saving = false
        }
      })
    }
  }
}
</script>

<style scoped>
.settings-card {
  border: 1px solid #e5e7eb;
}

.card-head p {
  margin: 8px 0 0;
  color: #64748b;
}

.full-width {
  width: 100%;
}
</style>
