<template>
  <section class="tenant-import-center">
    <div class="import-center__header">
      <div>
        <p class="eyebrow">CRM 数据导入</p>
        <h1>导入中心</h1>
        <p>先按受控模板预检客户、联系人、线索、商机、合同、工单、拜访和跟进记录。</p>
      </div>
      <el-button icon="el-icon-refresh" :loading="templatesLoading" @click="loadTemplates">刷新模板</el-button>
    </div>

    <section class="import-center__toolbar">
      <el-select v-model="selectedObjectType" size="small" @change="resetPreview">
        <el-option
          v-for="item in objectOptions"
          :key="item.objectType"
          :label="item.objectName"
          :value="item.objectType"
        />
      </el-select>
      <div class="import-center__actions">
        <el-button size="small" icon="el-icon-download" @click="downloadCurrentTemplate">下载模板</el-button>
        <el-button size="small" icon="el-icon-document" @click="triggerCsvFile">选择 CSV</el-button>
        <el-button
          v-if="canUseTenantButton('crm.data.import')"
          size="small"
          type="primary"
          icon="el-icon-search"
          :loading="previewLoading"
          @click="submitPreview"
        >开始预检</el-button>
        <el-tag v-else size="small" type="info">无导入权限</el-tag>
      </div>
    </section>

    <section class="import-center__workspace">
      <div class="import-center__panel">
        <div class="import-center__panel-head">
          <div>
            <h2>{{ selectedTemplate.objectName || selectedObjectTypeText }}</h2>
            <p>{{ selectedTemplate.description || '当前对象导入模板' }}</p>
          </div>
          <el-tag size="small" type="success">{{ templateFields.length }} 个字段</el-tag>
        </div>
        <el-table :data="templateFields" size="small" border empty-text="暂无模板字段">
          <el-table-column prop="displayName" label="字段" min-width="120" />
          <el-table-column prop="fieldCode" label="编码" min-width="140" />
          <el-table-column label="约束" width="120">
            <template slot-scope="{ row }">
              <el-tag v-if="row.required" size="mini" type="danger">必填</el-tag>
              <el-tag v-else size="mini" type="info">可选</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="dataType" label="类型" width="120" />
        </el-table>
      </div>

      <div class="import-center__panel import-center__input">
        <div class="import-center__panel-head">
          <div>
            <h2>CSV 文件</h2>
            <p>预检只解析表头和行内容，不写入业务表。</p>
          </div>
          <span v-if="selectedFileName" class="import-center__filename">{{ selectedFileName }}</span>
        </div>
        <input
          ref="csvFile"
          class="import-center__file"
          type="file"
          accept=".csv,text/csv"
          @change="handleCsvFileChange"
        >
        <el-input
          v-model="csvContent"
          class="import-center__textarea"
          type="textarea"
          :rows="12"
          placeholder="客户名称,手机号,邮箱&#10;未来科技,13800000001,sales@example.com"
        />
        <el-alert
          v-if="previewError"
          class="import-center__alert"
          :title="previewError"
          type="error"
          show-icon
          :closable="false"
        />
      </div>
    </section>

    <section v-if="previewResult" class="import-center__result">
      <div class="import-center__summary">
        <div><span>总行数</span><strong>{{ previewSummary.totalRows }}</strong></div>
        <div><span>有效行</span><strong>{{ previewSummary.validRows }}</strong></div>
        <div><span>错误行</span><strong>{{ previewSummary.errorRows }}</strong></div>
        <div><span>跳过行</span><strong>{{ previewSummary.skippedRows }}</strong></div>
      </div>
      <div v-if="recognizedFields.length" class="import-center__tags">
        <span>已识别字段</span>
        <el-tag v-for="field in recognizedFields" :key="field" size="mini">{{ fieldLabel(field) }}</el-tag>
      </div>
      <div v-if="previewResult.jobId" class="import-center__result-actions">
        <el-button
          size="small"
          icon="el-icon-download"
          :loading="reportLoading"
          @click="downloadErrorReport(previewResult.jobId)"
        >下载错误报告</el-button>
        <el-button
          size="small"
          icon="el-icon-refresh"
          :loading="retryLoading"
          @click="retryImportJob(previewResult.jobId)"
        >重新上传修正文件</el-button>
      </div>
      <el-tabs v-model="resultTab">
        <el-tab-pane :label="`行级错误 ${rowErrors.length}`" name="rows">
          <el-table :data="rowErrors" size="small" border empty-text="暂无行级错误">
            <el-table-column prop="lineNumber" label="行号" width="90" />
            <el-table-column label="字段" width="160">
              <template slot-scope="{ row }">{{ fieldLabel(row.fieldCode) }}</template>
            </el-table-column>
            <el-table-column label="原因" min-width="220">
              <template slot-scope="{ row }">{{ sanitizeErrorMessage(row.reason) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane :label="`表头错误 ${headerErrors.length}`" name="headers">
          <el-table :data="headerErrors" size="small" border empty-text="暂无表头错误">
            <el-table-column prop="header" label="表头" width="180" />
            <el-table-column label="原因" min-width="220">
              <template slot-scope="{ row }">{{ sanitizeErrorMessage(row.reason) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </section>
  </section>
</template>

<script>
import {
  downloadTenantImportErrorReport,
  fetchTenantImportTemplates,
  previewTenantImportCsv,
  retryTenantImportJob
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'
import { downloadCsvFile } from '../utils/csvDownload'

export default {
  name: 'TenantImportCenter',
  data() {
    return {
      templatesLoading: false,
      previewLoading: false,
      reportLoading: false,
      retryLoading: false,
      selectedObjectType: 'customer',
      selectedFileName: '',
      csvContent: '',
      previewResult: null,
      previewError: '',
      resultTab: 'rows',
      templates: []
    }
  },
  computed: {
    // 将后端模板转换为对象选择项，接口短暂失败时保留基础对象入口。
    objectOptions() {
      if (this.templates.length) {
        return this.templates.map(item => ({
          objectType: item.objectType,
          objectName: item.objectName || this.objectName(item.objectType)
        }))
      }
      return this.defaultObjectOptions()
    },
    // 当前选中模板用于字段表格和模板下载。
    selectedTemplate() {
      return this.templates.find(item => item.objectType === this.selectedObjectType) || {}
    },
    // 当前模板字段统一兜底为空数组，避免接口异常导致页面访问报错。
    templateFields() {
      return this.selectedTemplate.fields || []
    },
    // 预检摘要做默认值归一化，旧响应或空响应不会挤压布局。
    previewSummary() {
      const summary = (this.previewResult && this.previewResult.summary) || {}
      return {
        totalRows: summary.totalRows || 0,
        validRows: summary.validRows || 0,
        errorRows: summary.errorRows || 0,
        skippedRows: summary.skippedRows || 0
      }
    },
    // 行级错误直接来自服务端预检结果，原因展示前再次脱敏。
    rowErrors() {
      const summary = (this.previewResult && this.previewResult.summary) || {}
      return summary.rowErrors || []
    },
    // 表头错误直接来自服务端预检结果，未知表头不参与正式导入。
    headerErrors() {
      const summary = (this.previewResult && this.previewResult.summary) || {}
      return summary.headerErrors || []
    },
    // 已识别字段用于运营快速确认表头映射结果。
    recognizedFields() {
      const summary = (this.previewResult && this.previewResult.summary) || {}
      return summary.recognizedFields || []
    },
    // 当前对象中文名用于模板缺失时的页面兜底。
    selectedObjectTypeText() {
      return this.objectName(this.selectedObjectType)
    }
  },
  created() {
    this.loadTemplates()
  },
  methods: {
    // 按服务端按钮权限摘要控制导入动作展示，最终仍以后端接口鉴权为准。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions,
        this.$store.state.tenantCommercialEntitlements
      )
    },
    // 加载导入中心模板，后端返回字段白名单、字典和阶段选项。
    async loadTemplates() {
      this.templatesLoading = true
      try {
        const response = await fetchTenantImportTemplates()
        this.templates = response.data.data || []
        if (!this.templates.find(item => item.objectType === this.selectedObjectType) && this.templates.length) {
          this.selectedObjectType = this.templates[0].objectType
        }
      } catch (error) {
        this.templates = []
        this.previewError = this.sanitizeErrorMessage(error && error.message)
      } finally {
        this.templatesLoading = false
      }
    },
    // 对象类型切换后清理上一次预检结果，避免不同对象的错误摘要混在一起。
    resetPreview() {
      this.previewResult = null
      this.previewError = ''
      this.resultTab = 'rows'
    },
    // 触发隐藏文件选择框，文件内容读取完成后仍允许用户在文本框内微调。
    triggerCsvFile() {
      if (this.$refs.csvFile) {
        this.$refs.csvFile.click()
      }
    },
    // 读取 CSV 文件内容，文件名先脱敏再展示和提交。
    handleCsvFileChange(event) {
      const file = event.target.files && event.target.files[0]
      if (!file) {
        return
      }
      this.selectedFileName = this.sanitizeFileName(file.name)
      const reader = new FileReader()
      reader.onload = () => {
        this.csvContent = String(reader.result || '')
        this.resetPreview()
      }
      reader.onerror = () => {
        this.previewError = 'CSV 文件读取失败'
      }
      reader.readAsText(file, 'UTF-8')
    },
    // 调用服务端 CSV 预检接口，结果只用于展示摘要和错误，不会写入业务表。
    async submitPreview() {
      if (!this.csvContent.trim()) {
        this.previewError = '请先选择或填写 CSV 内容'
        return
      }
      this.previewLoading = true
      this.previewError = ''
      try {
        const response = await previewTenantImportCsv({
          objectType: this.selectedObjectType,
          content: this.csvContent,
          fileName: this.selectedFileName,
          fieldMapping: {}
        })
        this.previewResult = response.data.data || {}
        this.resultTab = this.rowErrors.length ? 'rows' : 'headers'
      } catch (error) {
        const data = error && error.response && error.response.data
        this.previewResult = null
        this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
      } finally {
        this.previewLoading = false
      }
    },
    // 下载持久化导入任务的错误报告，并复用 CSV 下载工具保存脱敏内容。
    async downloadErrorReport(jobId) {
      if (!jobId) {
        return
      }
      this.reportLoading = true
      try {
        const response = await downloadTenantImportErrorReport(jobId)
        const data = response.data.data || {}
        downloadCsvFile(data.filename || 'import-errors.csv', data.content || '', 'import-errors.csv')
      } catch (error) {
        const data = error && error.response && error.response.data
        this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
      } finally {
        this.reportLoading = false
      }
    },
    // 基于失败任务创建重试任务，修正文件仍按导入中心预检流程重新提交。
    async retryImportJob(jobId) {
      if (!jobId) {
        return
      }
      this.retryLoading = true
      try {
        await retryTenantImportJob(jobId, {
          fileName: this.selectedFileName || `${this.selectedObjectType}-retry.csv`,
          fileSize: this.csvContent.length,
          fileDigest: ''
        })
        this.$message && this.$message.success('已创建重试任务')
      } catch (error) {
        const data = error && error.response && error.response.data
        this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
      } finally {
        this.retryLoading = false
      }
    },
    // 下载当前对象的 CSV 模板，表头和示例值均来自后端模板字段。
    downloadCurrentTemplate() {
      const fields = this.templateFields
      const headers = fields.map(field => field.displayName || field.fieldCode)
      const examples = fields.map(field => field.exampleValue || '')
      const content = [headers, examples].map(row => row.map(this.csvValue).join(',')).join('\n')
      const fileName = `${this.selectedObjectType}-import-template.csv`
      downloadCsvFile(fileName, content, 'tenant-import-template.csv')
    },
    // 清理文件名中的路径片段和存储键，避免浏览器 fake path 或后端 storageKey 外显。
    sanitizeFileName(value) {
      const text = String(value || '').replace(/storageKey/ig, '').split(/[\\/]/).pop()
      return text || '未选择文件'
    },
    // 清理错误信息中的本地路径、storageKey、堆栈关键字和租户存储路径。
    sanitizeErrorMessage(value) {
      let text = String(value || '导入预检失败')
      text = text.replace(/[A-Za-z]:\\[^\s，。；]+/g, '[已脱敏]')
      text = text.replace(/storageKey\s*[:=]\s*[^\s，。；]+/ig, '[已脱敏]')
      text = text.replace(/tenant\/\d+\/[^\s，。；]+/ig, '[已脱敏]')
      text = text.replace(/\b(Exception|StackTrace)\b/ig, '')
      return text.trim() || '导入预检失败'
    },
    // 将字段编码转换为展示名，未命中模板时回退编码便于定位。
    fieldLabel(fieldCode) {
      const field = this.templateFields.find(item => item.fieldCode === fieldCode)
      return field ? field.displayName : fieldCode
    },
    // CSV 下载值统一转义逗号、引号和换行。
    csvValue(value) {
      const text = String(value == null ? '' : value)
      return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text
    },
    // 导入对象兜底名称，模板接口失败时仍能展示基本对象选项。
    objectName(objectType) {
      const labels = {
        customer: '客户',
        contact: '联系人',
        lead: '线索',
        opportunity: '商机',
        contract: '合同',
        ticket: '工单',
        visit: '拜访',
        follow_record: '跟进记录'
      }
      return labels[objectType] || objectType
    },
    // 默认对象顺序与后端导入模板顺序保持一致。
    defaultObjectOptions() {
      return ['customer', 'contact', 'lead', 'opportunity', 'contract', 'ticket', 'visit', 'follow_record']
        .map(objectType => ({ objectType, objectName: this.objectName(objectType) }))
    }
  }
}
</script>

<style scoped>
.tenant-import-center {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.import-center__header,
.import-center__toolbar,
.import-center__panel,
.import-center__result {
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.import-center__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 22px 24px;
}

.import-center__header h1,
.import-center__panel h2 {
  margin: 0;
  color: #111827;
}

.import-center__header h1 {
  font-size: 28px;
  line-height: 36px;
}

.import-center__header p,
.import-center__panel p {
  margin: 6px 0 0;
  color: #64748b;
  line-height: 22px;
}

.import-center__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 16px;
}

.import-center__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  min-width: 0;
}

.import-center__workspace {
  display: grid;
  grid-template-columns: minmax(360px, 0.95fr) minmax(420px, 1.05fr);
  gap: 18px;
}

.import-center__panel {
  min-width: 0;
  padding: 18px;
}

.import-center__panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.import-center__filename {
  max-width: 240px;
  min-width: 0;
  color: #0f766e;
  font-size: 13px;
  line-height: 20px;
  text-align: right;
  word-break: break-all;
}

.import-center__file {
  display: none;
}

.import-center__textarea {
  width: 100%;
}

.import-center__alert {
  margin-top: 12px;
}

.import-center__result {
  padding: 18px;
}

.import-center__summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}

.import-center__summary div {
  min-width: 0;
  padding: 14px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
}

.import-center__summary span {
  display: block;
  color: #64748b;
  font-size: 12px;
}

.import-center__summary strong {
  display: block;
  margin-top: 6px;
  color: #111827;
  font-size: 24px;
  line-height: 30px;
}

.import-center__tags {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  color: #64748b;
}

.import-center__result-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 0 0 14px;
}

@media (max-width: 960px) {
  .import-center__workspace {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 720px) {
  .import-center__header,
  .import-center__toolbar,
  .import-center__panel-head {
    align-items: stretch;
    flex-direction: column;
  }

  .import-center__actions {
    justify-content: flex-start;
  }

  .import-center__summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .import-center__filename {
    max-width: 100%;
    text-align: left;
  }
}
</style>
