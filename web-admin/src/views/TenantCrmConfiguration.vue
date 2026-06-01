<template>
  <section class="crm-config-page">
    <div class="page-header">
      <div>
        <h1>CRM 配置</h1>
        <p>行业模板、对象布局、字段必填和显隐规则</p>
      </div>
      <el-button icon="el-icon-refresh" :loading="loading" @click="loadConfiguration">刷新</el-button>
    </div>

    <el-tabs v-model="objectType" @tab-click="loadConfiguration">
      <el-tab-pane label="客户" name="customer" />
      <el-tab-pane label="线索" name="lead" />
      <el-tab-pane label="商机" name="opportunity" />
      <el-tab-pane label="合同" name="contract" />
      <el-tab-pane label="工单" name="ticket" />
    </el-tabs>

    <el-row :gutter="16">
      <el-col :xs="24" :lg="24">
        <section class="config-panel">
          <h2>行业模板</h2>
          <el-table :data="industryTemplates" size="small" border>
            <el-table-column prop="templateName" label="模板名称" min-width="140" />
            <el-table-column prop="templateCategory" label="分类" width="120" />
            <el-table-column prop="fieldConfig" label="字段配置" min-width="180" />
            <el-table-column label="操作" width="110">
              <template slot-scope="{ row }">
                <el-button type="text" size="small" :loading="applyingTemplateCode === row.templateCode" @click="applyTemplate(row)">套用</el-button>
              </template>
            </el-table-column>
          </el-table>
        </section>
      </el-col>
      <el-col :xs="24" :lg="12">
        <section class="config-panel">
          <h2>对象布局</h2>
          <el-table :data="layouts" size="small" border>
            <el-table-column prop="layoutName" label="布局名称" min-width="160" />
            <el-table-column prop="fieldGroups" label="字段分组" min-width="220" />
          </el-table>
        </section>
      </el-col>
      <el-col :xs="24" :lg="12">
        <section class="config-panel">
          <h2>字段规则</h2>
          <el-table :data="fieldRules" size="small" border>
            <el-table-column prop="fieldCode" label="字段" min-width="120" />
            <el-table-column prop="ruleType" label="规则" width="100" />
            <el-table-column prop="conditionStage" label="阶段条件" width="110" />
            <el-table-column prop="conditionStatus" label="状态条件" width="110" />
          </el-table>
        </section>
      </el-col>
    </el-row>
  </section>
</template>

<script>
import {
  applyTenantIndustryTemplate,
  fetchTenantFieldRules,
  fetchTenantIndustryTemplates,
  fetchTenantObjectLayouts
} from '../api/tenant'

export default {
  name: 'TenantCrmConfiguration',
  data() {
    return {
      loading: false,
      applyingTemplateCode: '',
      objectType: 'customer',
      industryTemplates: [],
      layouts: [],
      fieldRules: []
    }
  },
  created() {
    this.loadConfiguration()
  },
  methods: {
    // 加载当前对象的布局和字段规则，配置页面不接入任何外部系统。
    async loadConfiguration() {
      this.loading = true
      try {
        const params = { objectType: this.objectType }
        const [templateResponse, layoutResponse, ruleResponse] = await Promise.all([
          fetchTenantIndustryTemplates(),
          fetchTenantObjectLayouts(params),
          fetchTenantFieldRules(params)
        ])
        this.industryTemplates = templateResponse.data.data || []
        this.layouts = layoutResponse.data.data || []
        this.fieldRules = ruleResponse.data.data || []
      } catch (error) {
        this.industryTemplates = []
        this.layouts = []
        this.fieldRules = []
        this.$message.error('CRM 配置加载失败')
      } finally {
        this.loading = false
      }
    },
    // 套用行业模板只影响站内 CRM 配置，服务端负责写入审计。
    async applyTemplate(row) {
      this.applyingTemplateCode = row.templateCode
      try {
        await applyTenantIndustryTemplate({ templateCode: row.templateCode })
        this.$message.success('行业模板已套用')
      } catch (error) {
        this.$message.error('行业模板套用失败')
      } finally {
        this.applyingTemplateCode = ''
      }
    }
  }
}
</script>

<style scoped>
.crm-config-page {
  padding: 24px;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}

.page-header h1,
.config-panel h2 {
  margin: 0 0 8px;
}

.page-header p {
  margin: 0;
  color: #64748b;
}

.config-panel {
  margin-top: 12px;
}
</style>
