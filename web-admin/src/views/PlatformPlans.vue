<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>套餐配置</h1>
      </div>
      <el-button type="primary" :loading="loading" @click="loadPlans">刷新</el-button>
    </div>
    <el-table :data="plans" border v-loading="loading">
      <el-table-column prop="name" label="套餐" />
      <el-table-column prop="priceCent" label="价格（分）" />
      <el-table-column prop="memberLimit" label="成员上限" />
      <el-table-column prop="customerLimit" label="客户上限" />
      <el-table-column label="导出">
        <template slot-scope="{ row }">
          <el-tag :type="row.exportEnabled ? 'success' : 'info'" size="small">
            {{ row.exportEnabled ? '开启' : '关闭' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="数据看板">
        <template slot-scope="{ row }">
          <el-tag :type="row.analyticsEnabled ? 'success' : 'info'" size="small">
            {{ row.analyticsEnabled ? '开启' : '关闭' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120">
        <template slot-scope="{ row }">
          <el-button type="text" @click="openEdit(row)">编辑</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog title="编辑套餐" :visible.sync="dialogVisible" width="520px">
      <el-form ref="form" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="套餐编码">
          <el-input v-model="form.code" disabled />
        </el-form-item>
        <el-form-item label="套餐名称" prop="name">
          <el-input v-model="form.name" maxlength="30" />
        </el-form-item>
        <el-form-item label="价格（分）" prop="priceCent">
          <el-input-number v-model="form.priceCent" :min="0" :step="100" controls-position="right" />
        </el-form-item>
        <el-form-item label="成员上限" prop="memberLimit">
          <el-input-number v-model="form.memberLimit" :min="1" :step="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="客户上限" prop="customerLimit">
          <el-input-number v-model="form.customerLimit" :min="1" :step="10" controls-position="right" />
        </el-form-item>
        <el-form-item label="权益开关">
          <el-checkbox v-model="form.exportEnabled">允许导出</el-checkbox>
          <el-checkbox v-model="form.analyticsEnabled">数据看板</el-checkbox>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="savePlan">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import { fetchPlatformPlans, updatePlatformPlan } from '../api/platform'

export default {
  name: 'PlatformPlans',
  data() {
    return {
      plans: [],
      loading: false,
      saving: false,
      dialogVisible: false,
      form: {
        code: '',
        name: '',
        priceCent: 0,
        memberLimit: 1,
        customerLimit: 1,
        exportEnabled: false,
        analyticsEnabled: false
      },
      rules: {
        name: [{ required: true, message: '请输入套餐名称', trigger: 'blur' }],
        priceCent: [{ required: true, message: '请输入套餐价格', trigger: 'change' }],
        memberLimit: [{ required: true, message: '请输入成员上限', trigger: 'change' }],
        customerLimit: [{ required: true, message: '请输入客户上限', trigger: 'change' }]
      }
    }
  },
  async created() {
    await this.loadPlans()
  },
  methods: {
    // 加载平台套餐配置，真实数据来自 billing_plan 表。
    async loadPlans() {
      this.loading = true
      try {
        const response = await fetchPlatformPlans()
        this.plans = response.data.data
      } finally {
        this.loading = false
      }
    },
    // 打开套餐编辑弹窗，复制当前行数据避免未保存修改直接污染表格展示。
    openEdit(row) {
      this.form = {
        code: row.code,
        name: row.name,
        priceCent: row.priceCent,
        memberLimit: row.memberLimit,
        customerLimit: row.customerLimit,
        exportEnabled: Boolean(row.exportEnabled),
        analyticsEnabled: Boolean(row.analyticsEnabled)
      }
      this.dialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.form) {
          this.$refs.form.clearValidate()
        }
      })
    },
    // 保存套餐配置，后端会统一校验价格、容量和功能开关并写入审计日志。
    async savePlan() {
      await this.$refs.form.validate()
      this.saving = true
      try {
        await updatePlatformPlan(this.form.code, {
          name: this.form.name,
          priceCent: this.form.priceCent,
          memberLimit: this.form.memberLimit,
          customerLimit: this.form.customerLimit,
          exportEnabled: this.form.exportEnabled,
          analyticsEnabled: this.form.analyticsEnabled
        })
        this.$message.success('套餐配置已保存')
        this.dialogVisible = false
        await this.loadPlans()
      } finally {
        this.saving = false
      }
    }
  }
}
</script>
