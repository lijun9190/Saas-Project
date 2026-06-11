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
      <el-select v-model="selectedObjectType" size="small" @change="handleObjectTypeChange">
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
          v-if="canUseTenantButton('crm.import.upload')"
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

    <section class="import-center__panel import-center__mapping">
      <div class="import-center__panel-head">
        <div>
          <h2>字段映射</h2>
          <p>按 CSV 表头选择目标字段，预检和正式导入都会使用同一份受控映射。</p>
        </div>
        <el-tag size="small" type="info">{{ mappingRows.length }} 个表头</el-tag>
      </div>
      <div class="import-center__mapping-toolbar">
        <el-select
          v-model="selectedMappingTemplateId"
          size="small"
          clearable
          :loading="mappingTemplatesLoading"
          placeholder="映射模板"
        >
          <el-option
            v-for="template in mappingTemplates"
            :key="template.id || template.templateName"
            :label="template.templateName"
            :value="String(template.id || template.templateName)"
          />
        </el-select>
        <el-button size="small" icon="el-icon-magic-stick" @click="applySelectedMappingTemplate">套用模板</el-button>
        <el-input
          v-model.trim="mappingTemplateName"
          size="small"
          maxlength="64"
          placeholder="模板名称"
        />
        <el-button
          size="small"
          type="primary"
          icon="el-icon-folder-checked"
          :loading="mappingTemplateSaving"
          @click="saveCurrentImportMappingTemplate"
        >保存映射模板</el-button>
      </div>
      <el-alert
        v-if="missingRequiredFields.length"
        class="import-center__alert"
        type="warning"
        show-icon
        :closable="false"
        :title="`仍有必填字段未映射：${missingRequiredFields.map(field => field.displayName).join('、')}`"
      />
      <el-table :data="mappingRows" size="small" border empty-text="请先选择或填写 CSV 内容">
        <el-table-column label="CSV 表头" min-width="150">
          <template slot-scope="{ row }">{{ safeHeaderText(row.header) }}</template>
        </el-table-column>
        <el-table-column label="目标字段" min-width="220">
          <template slot-scope="{ row }">
            <el-select
              v-model="fieldMappingDraft[row.header]"
              size="small"
              clearable
              filterable
              placeholder="选择目标字段"
            >
              <el-option
                v-for="field in targetFieldOptions"
                :key="field.fieldCode"
                :label="`${field.displayName} (${field.fieldCode})`"
                :value="field.fieldCode"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="必填" width="100">
          <template slot-scope="{ row }">
            <el-tag v-if="row.targetField && row.targetField.required" size="mini" type="danger">必填</el-tag>
            <el-tag v-else-if="row.targetField" size="mini" type="info">可选</el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="130">
          <template slot-scope="{ row }">{{ row.targetField ? row.targetField.dataType : '-' }}</template>
        </el-table-column>
        <el-table-column label="字典/阶段选项" min-width="180">
          <template slot-scope="{ row }">{{ fieldOptionsText(row.targetField) }}</template>
        </el-table-column>
        <el-table-column label="识别状态" width="120">
          <template slot-scope="{ row }">
            <el-tag :type="mappingStatus(row).type" size="mini">{{ mappingStatus(row).label }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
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
        <el-tag v-if="previewStatusLabel" size="small" type="info">{{ previewStatusLabel }}</el-tag>
        <el-button
          size="small"
          icon="el-icon-tickets"
          :loading="jobDetailLoading"
          @click="loadImportJobDetail(previewResult.jobId)"
        >查看批次详情</el-button>
        <el-button
          size="small"
          icon="el-icon-view"
          :loading="rollbackPreviewLoading"
          :disabled="!canPreviewRollback"
          @click="previewRollback(previewResult.jobId)"
        >回滚预览</el-button>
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
        <el-button
          size="small"
          type="primary"
          icon="el-icon-upload2"
          :loading="executeLoading"
          :disabled="!canExecuteImport"
          @click="executeImportJob(previewResult.jobId)"
        >正式导入</el-button>
      </div>
      <div v-if="hasBatchContext" class="import-center__detail">
        <div class="import-center__section-head">
          <div>
            <h3>批次详情</h3>
            <p>任务上下文和写入审计</p>
          </div>
          <el-tag v-if="jobDetailLoading" size="mini" type="info">加载中</el-tag>
        </div>
        <dl class="import-center__meta">
          <div>
            <dt>任务编号</dt>
            <dd>{{ currentJobId || '-' }}</dd>
          </div>
          <div>
            <dt>文件名</dt>
            <dd>{{ batchFileName }}</dd>
          </div>
          <div>
            <dt>操作者</dt>
            <dd>{{ batchOperatorText }}</dd>
          </div>
          <div>
            <dt>状态</dt>
            <dd>{{ batchStatusText }}</dd>
          </div>
        </dl>
      </div>
      <div v-if="hasBatchContext" class="import-center__impact">
        <div class="import-center__section-head">
          <div>
            <h3>影响范围</h3>
            <p>本批次创建、更新、跳过和失败记录</p>
          </div>
        </div>
        <div class="import-center__impact-grid">
          <div v-for="item in impactStats" :key="item.label">
            <span>{{ item.label }}</span>
            <strong>{{ item.value }}</strong>
          </div>
        </div>
        <div v-if="referencedObjectItems.length" class="import-center__inline-list">
          <span>引用对象</span>
          <el-tag
            v-for="(item, index) in referencedObjectItems"
            :key="`reference-${index}`"
            size="mini"
            type="info"
          >{{ objectItemText(item) }}</el-tag>
        </div>
        <div v-if="errorSummaryItems.length" class="import-center__reason-list">
          <span>错误摘要</span>
          <ul>
            <li v-for="(item, index) in errorSummaryItems" :key="`error-summary-${index}`">
              {{ sanitizeErrorMessage(errorItemText(item)) }}
            </li>
          </ul>
        </div>
      </div>
      <div v-if="hasBatchContext" class="import-center__quality">
        <div class="import-center__section-head">
          <div>
            <h3>数据质量任务</h3>
            <p>跟踪导入后的重复、缺失和关联问题</p>
          </div>
          <el-button
            size="small"
            icon="el-icon-refresh"
            :loading="qualityTasksLoading"
            @click="generateImportQualityTasks(currentJobId)"
          >重新扫描</el-button>
        </div>
        <div class="import-center__quality-toolbar">
          <el-select
            v-model="qualityTaskStatus"
            size="small"
            clearable
            placeholder="处理状态"
            @change="loadImportQualityTasks(currentJobId)"
          >
            <el-option label="待处理" value="pending" />
            <el-option label="已解决" value="resolved" />
            <el-option label="已忽略" value="ignored" />
          </el-select>
          <el-select
            v-model="qualityTaskIssueType"
            size="small"
            clearable
            placeholder="问题类型"
            @change="loadImportQualityTasks(currentJobId)"
          >
            <el-option label="重复数据" value="duplicate" />
            <el-option label="缺失字段" value="missing_field" />
            <el-option label="金额异常" value="abnormal_amount" />
            <el-option label="缺少关联客户" value="missing_relation" />
            <el-option label="未分配负责人" value="unassigned_owner" />
          </el-select>
        </div>
        <el-table
          :data="qualityTasks"
          size="small"
          border
          empty-text="暂无数据质量任务"
        >
          <el-table-column prop="issueLabel" label="问题类型" width="140" />
          <el-table-column label="影响范围" min-width="140">
            <template slot-scope="{ row }">
              {{ qualityTaskContextText(row) }}
            </template>
          </el-table-column>
          <el-table-column prop="issueSummary" label="问题摘要" min-width="220" />
          <el-table-column label="状态" width="100">
            <template slot-scope="{ row }">
              <el-tag :type="qualityTaskStatusType(row.status)" size="mini">
                {{ row.statusLabel || row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="250">
            <template slot-scope="{ row }">
              <el-button
                type="text"
                icon="el-icon-position"
                @click="openQualityTaskContext(row)"
              >查看</el-button>
              <el-button
                v-if="row.status !== 'resolved'"
                type="text"
                @click="changeQualityTaskStatus(row, 'resolved')"
              >标记解决</el-button>
              <el-button
                v-if="row.status !== 'ignored'"
                type="text"
                @click="changeQualityTaskStatus(row, 'ignored')"
              >忽略</el-button>
              <el-button
                v-if="row.status !== 'pending'"
                type="text"
                @click="changeQualityTaskStatus(row, 'pending')"
              >重新打开</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div v-if="rollbackPreviewResult" class="import-center__rollback">
        <div class="import-center__section-head">
          <div>
            <h3>回滚预览</h3>
            <p>仅展示可回滚影响范围</p>
          </div>
          <el-button
            size="small"
            type="danger"
            icon="el-icon-refresh-left"
            :loading="rollbackExecuteLoading"
            :disabled="!canExecuteRollback"
            @click="confirmExecuteRollback(currentJobId)"
          >确认执行受控回滚</el-button>
        </div>
        <div class="import-center__impact-grid import-center__impact-grid--compact">
          <div>
            <span>可回滚</span>
            <strong>{{ rollbackPreviewDetail.rollbackableCount || 0 }}</strong>
          </div>
          <div>
            <span>阻塞</span>
            <strong>{{ rollbackPreviewDetail.blockedCount || 0 }}</strong>
          </div>
        </div>
        <el-alert
          v-if="rollbackBlocked"
          class="import-center__alert"
          title="当前预览存在阻塞项，需处理后重新预览才能执行回滚"
          type="warning"
          show-icon
          :closable="false"
        />
        <div v-if="rollbackObjectCountItems.length" class="import-center__inline-list">
          <span>对象数量</span>
          <el-tag
            v-for="(item, index) in rollbackObjectCountItems"
            :key="`rollback-object-${index}`"
            size="mini"
            type="warning"
          >{{ objectCountText(item) }}</el-tag>
        </div>
        <div v-if="nonRollbackReasonItems.length" class="import-center__reason-list">
          <span>不可回滚原因</span>
          <ul>
            <li v-for="(item, index) in nonRollbackReasonItems" :key="`rollback-reason-${index}`">
              {{ sanitizeErrorMessage(errorItemText(item)) }}
            </li>
          </ul>
        </div>
      </div>
      <div v-if="rollbackExecuteResult" class="import-center__rollback">
        <div class="import-center__section-head">
          <div>
            <h3>回滚结果</h3>
            <p>受控回滚执行摘要</p>
          </div>
        </div>
        <div class="import-center__impact-grid import-center__impact-grid--compact">
          <div>
            <span>已回滚</span>
            <strong>{{ rollbackExecuteDetail.rolledBackCount || 0 }}</strong>
          </div>
          <div>
            <span>阻塞</span>
            <strong>{{ rollbackExecuteDetail.blockedCount || 0 }}</strong>
          </div>
        </div>
        <div v-if="rollbackExecuteObjectCountItems.length" class="import-center__inline-list">
          <span>对象数量</span>
          <el-tag
            v-for="(item, index) in rollbackExecuteObjectCountItems"
            :key="`rollback-execute-object-${index}`"
            size="mini"
            type="success"
          >{{ objectCountText(item) }}</el-tag>
        </div>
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
  executeTenantImportJob,
  executeTenantImportRollback,
  fetchTenantImportJobDetail,
  fetchTenantImportQualityTasks,
  fetchTenantImportMappingTemplates,
  fetchTenantImportTemplates,
  generateTenantImportQualityTasks,
  previewTenantImportCsv,
  previewTenantImportRollback,
  retryTenantImportJob,
  saveTenantImportMappingTemplate,
  updateTenantImportQualityTaskStatus
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'
import { downloadCsvFile } from '../utils/csvDownload'
import { isExpectedDialogCancellation, reportSafeFrontendError } from '../utils/expectedErrors'

export default {
  name: 'TenantImportCenter',
  data() {
    return {
      templatesLoading: false,
      previewLoading: false,
      reportLoading: false,
      retryLoading: false,
      executeLoading: false,
      jobDetailLoading: false,
      rollbackPreviewLoading: false,
      rollbackExecuteLoading: false,
      selectedObjectType: 'customer',
      selectedFileName: '',
      csvContent: '',
      previewResult: null,
      batchDetail: null,
      rollbackPreviewResult: null,
      rollbackExecuteResult: null,
      previewError: '',
      resultTab: 'rows',
      templates: [],
      csvHeaders: [],
      fieldMappingDraft: {},
      mappingTemplates: [],
      mappingTemplatesLoading: false,
      mappingTemplateSaving: false,
      selectedMappingTemplateId: '',
      mappingTemplateName: '默认导入映射',
      qualityTasks: [],
      qualityTasksLoading: false,
      qualityTaskStatus: '',
      qualityTaskIssueType: ''
    }
  },
  watch: {
    // CSV 内容变化时重新解析表头，并保留仍然有效的字段选择。
    csvContent() {
      this.refreshCsvHeaders()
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
    // 目标字段只来自后端模板白名单，前端不提供自由填写字段编码入口。
    targetFieldOptions() {
      return this.templateFields.filter(field => field && field.visible !== false)
    },
    // 当前对象允许提交的目标字段编码集合，用于模板套用和提交前过滤。
    knownTargetFieldCodes() {
      return this.targetFieldOptions.map(field => field.fieldCode)
    },
    // 映射表按 CSV 表头顺序展示，目标字段元数据来自模板字段。
    mappingRows() {
      return this.csvHeaders.map((header, index) => {
        const targetCode = this.fieldMappingDraft[header]
        return {
          index,
          header,
          targetCode,
          targetField: this.fieldOptionByCode(targetCode)
        }
      })
    },
    // 必填字段必须由某个 CSV 表头映射，最终仍由后端预检兜底校验。
    missingRequiredFields() {
      const mappedFields = Object.values(this.buildFieldMapping())
      return this.targetFieldOptions.filter(field => field.required && mappedFields.indexOf(field.fieldCode) === -1)
    },
    // 后端状态文案只用于展示，按钮可用性仍由受控状态编码判断。
    previewStatusLabel() {
      return (this.previewResult && this.previewResult.statusLabel) || ''
    },
    // 正式导入只允许基于当前预检通过的任务执行，不提供手动输入 jobId 的入口。
    canExecuteImport() {
      return Boolean(this.previewResult && this.previewResult.jobId && this.previewResult.status === 'preview_passed')
    },
    // 当前任务编号始终来自后端返回的预检或执行结果，不提供手工输入入口。
    currentJobId() {
      return this.previewResult && this.previewResult.jobId
    },
    // 回滚预览只在服务端已写入或已评估的受控状态开放，不提供真实回滚入口。
    canPreviewRollback() {
      const status = this.previewResult && this.previewResult.status
      return Boolean(this.currentJobId && ['import_success', 'partial_success', 'rollback_preview', 'non_rollbackable'].indexOf(status) !== -1)
    },
    // 批次详情兼容详情接口 batchDetail/detail 字段，也兼容执行结果直接返回详情字段。
    importJobDetail() {
      const previewDetail = (this.previewResult && (this.previewResult.batchDetail || this.previewResult.detail)) || {}
      return Object.assign({}, previewDetail, this.batchDetail || {})
    },
    // 有任务上下文时展示批次详情和影响范围，详情可由按钮按需补齐。
    hasBatchContext() {
      return Boolean(this.currentJobId || Object.keys(this.importJobDetail).length)
    },
    // 批次摘要兼容根级 summary 与详情内 summary 两种结构。
    batchDetailSummary() {
      return this.importJobDetail.summary || this.resultSummary || {}
    },
    // 文件名展示统一复用脱敏逻辑，避免路径和存储键外显。
    batchFileName() {
      return this.sanitizeFileName(this.importJobDetail.fileName || this.importJobDetail.originalFileName || this.selectedFileName)
    },
    // 操作者兼容 operatorName 和 createdByUserId 等审计字段。
    batchOperatorText() {
      return this.safeDisplayText(
        this.importJobDetail.operatorName ||
          this.importJobDetail.createdByUserName ||
          this.importJobDetail.createdByName ||
          this.importJobDetail.createdByUserId ||
          this.importJobDetail.operatorUserId ||
          (this.previewResult && this.previewResult.createdByUserId),
        '-'
      )
    },
    // 状态优先使用详情状态文案，未返回时回退当前执行结果状态。
    batchStatusText() {
      return this.safeDisplayText(
        this.importJobDetail.statusLabel ||
          this.importJobDetail.status ||
          this.previewStatusLabel ||
          (this.previewResult && this.previewResult.status),
        '-'
      )
    },
    // 创建记录可来自详情、summary 或导入执行结果。
    createdRecords() {
      return this.normalizedRecordList(this.firstDefinedValue([this.importJobDetail.createdRecords, this.batchDetailSummary.createdRecords]))
    },
    // 更新记录可来自详情、summary 或导入执行结果。
    updatedRecords() {
      return this.normalizedRecordList(this.firstDefinedValue([this.importJobDetail.updatedRecords, this.batchDetailSummary.updatedRecords]))
    },
    // 跳过记录兼容 skippedRecords 与 skippedRows 命名。
    skippedRecords() {
      return this.normalizedRecordList(
        this.firstDefinedValue([
          this.importJobDetail.skippedRecords,
          this.importJobDetail.skippedRows,
          this.batchDetailSummary.skippedRecords,
          this.batchDetailSummary.skippedRows
        ])
      )
    },
    // 失败记录兼容 failedRecords 与 rowErrors 命名。
    failedRecords() {
      return this.normalizedRecordList(
        this.firstDefinedValue([
          this.importJobDetail.failedRecords,
          this.importJobDetail.rowErrors,
          this.batchDetailSummary.failedRecords,
          this.batchDetailSummary.rowErrors
        ])
      )
    },
    // 影响范围统一归一化为四个稳定指标，便于移动端固定排布。
    impactStats() {
      const detail = this.importJobDetail
      const summary = this.batchDetailSummary
      return [
        {
          label: '创建',
          value: this.recordCount(this.firstDefinedValue([detail.createdRecords, summary.createdRecords]), summary, ['createdCount', 'createdRecords', 'createdRows', 'successRows', 'successCount'])
        },
        {
          label: '更新',
          value: this.recordCount(this.firstDefinedValue([detail.updatedRecords, summary.updatedRecords]), summary, ['updatedCount', 'updatedRecords', 'updatedRows'])
        },
        {
          label: '跳过',
          value: this.recordCount(this.firstDefinedValue([detail.skippedRecords, detail.skippedRows, summary.skippedRecords, summary.skippedRows]), summary, ['skippedCount', 'skippedRecords', 'skippedRows', 'skipCount'])
        },
        {
          label: '失败',
          value: this.recordCount(this.firstDefinedValue([detail.failedRecords, detail.rowErrors, summary.failedRecords, summary.rowErrors]), summary, ['failedCount', 'failedRecords', 'failedRows', 'failCount', 'errorRows'])
        }
      ]
    },
    // 引用对象兼容 referencedObjects/referenceObjects 两种返回名。
    referencedObjectItems() {
      const detail = this.importJobDetail
      const summary = this.batchDetailSummary
      return this.normalizedRecordList(this.firstDefinedValue([detail.referencedObjects, detail.referenceObjects, summary.referencedObjects, summary.referenceObjects]))
    },
    // 错误摘要优先使用服务端摘要，缺失时从失败记录或行级错误中提取。
    errorSummaryItems() {
      const detail = this.importJobDetail
      const summary = this.batchDetailSummary
      return this.normalizedRecordList(
        this.firstDefinedValue([
          detail.errorSummary,
          detail.errorSummaries,
          summary.errorSummary,
          summary.errorSummaries,
          detail.failedRecords,
          detail.rowErrors,
          summary.failedRecords,
          summary.rowErrors
        ])
      ).slice(0, 6)
    },
    // 回滚预览兼容根级返回和 rollbackPreview/detail 包裹结构。
    rollbackPreviewDetail() {
      const result = this.rollbackPreviewResult || {}
      return result.rollbackPreview || result.preview || result.detail || result
    },
    // 回滚对象数量兼容 objectCounts 映射和数组结构。
    rollbackObjectCountItems() {
      return this.objectCountEntries(this.rollbackPreviewDetail.objectCounts)
    },
    // 不可回滚原因兼容 nonRollbackReasons 和通用阻塞原因字段。
    nonRollbackReasonItems() {
      const detail = this.rollbackPreviewDetail
      return this.normalizedRecordList(detail.nonRollbackReasons || detail.blockedReasons || detail.reasons)
    },
    // 回滚阻塞只基于预览摘要判断，用于提示用户重新处理后再预览。
    rollbackBlocked() {
      const detail = this.rollbackPreviewDetail
      const status = detail.status || (this.rollbackPreviewResult && this.rollbackPreviewResult.status)
      const blockedCount = Number(detail.blockedCount || 0)
      return Boolean(blockedCount > 0 || status === 'non_rollbackable')
    },
    // 受控回滚必须来自最近一次成功预览，且预览无阻塞并存在可回滚记录。
    canExecuteRollback() {
      const detail = this.rollbackPreviewDetail
      const status = detail.status || (this.rollbackPreviewResult && this.rollbackPreviewResult.status)
      const rollbackableCount = Number(detail.rollbackableCount || 0)
      const blockedCount = Number(detail.blockedCount || 0)
      const previewSignature = detail.previewSignature || (this.rollbackPreviewResult && this.rollbackPreviewResult.previewSignature)
      return Boolean(
        this.currentJobId &&
          this.rollbackPreviewResult &&
          previewSignature &&
          status === 'rollback_preview' &&
          blockedCount === 0 &&
          rollbackableCount > 0
      )
    },
    // 确认文案只展示预览摘要数量和对象名称，避免外显对象编号或错误明细。
    rollbackConfirmText() {
      const detail = this.rollbackPreviewDetail
      const rollbackableCount = Number(detail.rollbackableCount || 0)
      const blockedCount = Number(detail.blockedCount || 0)
      const objectText = this.rollbackObjectCountItems.map(item => this.objectCountText(item)).filter(Boolean).join('、') || '暂无对象数量'
      return `确认执行受控回滚？预计回滚 ${rollbackableCount} 条记录，阻塞 ${blockedCount} 条。对象范围：${objectText}。执行后需重新预览才能再次回滚。`
    },
    // 回滚执行结果兼容根级返回和 rollbackResult/detail 包裹结构。
    rollbackExecuteDetail() {
      const result = this.rollbackExecuteResult || {}
      return result.rollbackResult || result.result || result.detail || result
    },
    // 回滚执行对象数量复用预览的对象数量归一化逻辑。
    rollbackExecuteObjectCountItems() {
      return this.objectCountEntries(this.rollbackExecuteDetail.objectCounts)
    },
    // 导入结果摘要兼容直接 summary 和任务行 JSON 字符串两种返回结构。
    resultSummary() {
      if (!this.previewResult) {
        return {}
      }
      return this.previewResult.summary ||
        this.parseResultJsonSummary(this.previewResult.importResultJson) ||
        this.parseResultJsonSummary(this.previewResult.previewResultJson) ||
        {}
    },
    // 正式导入完成后用后端状态文案叠加行数摘要，避免在前端重新翻译状态码。
    importExecuteSummary() {
      const summary = this.resultSummary
      const parts = []
      const successRows = this.firstSummaryCount(summary, ['createdCount', 'successRows', 'successCount', 'validRows', 'success'])
      const failedRows = this.firstSummaryCount(summary, ['failedCount', 'failedRows', 'failCount', 'errorRows', 'failed'])
      const skippedRows = this.firstSummaryCount(summary, ['skippedCount', 'skippedRows', 'skipCount', 'skipped'])
      if (successRows !== null) {
        parts.push(`成功 ${successRows} 行`)
      }
      if (failedRows !== null) {
        parts.push(`失败 ${failedRows} 行`)
      }
      if (skippedRows !== null) {
        parts.push(`跳过 ${skippedRows} 行`)
      }
      return `${this.previewStatusLabel || '正式导入已完成'}${parts.length ? `：${parts.join('，')}` : ''}`
    },
    // 预检摘要做默认值归一化，旧响应或空响应不会挤压布局。
    previewSummary() {
      const summary = this.resultSummary
      const successRows = this.firstSummaryCount(summary, ['createdCount', 'successRows', 'successCount', 'validRows'])
      const failedRows = this.firstSummaryCount(summary, ['failedCount', 'failedRows', 'failCount', 'errorRows'])
      const skippedRows = this.firstSummaryCount(summary, ['skippedCount', 'skippedRows', 'skipCount'])
      return {
        totalRows: summary.totalRows || [successRows, failedRows, skippedRows]
          .filter(value => value !== null)
          .reduce((total, value) => total + value, 0),
        validRows: summary.validRows || successRows || 0,
        errorRows: summary.errorRows || failedRows || 0,
        skippedRows: summary.skippedRows || skippedRows || 0
      }
    },
    // 行级错误直接来自服务端预检结果，原因展示前再次脱敏。
    rowErrors() {
      const summary = this.resultSummary
      return summary.rowErrors || []
    },
    // 表头错误直接来自服务端预检结果，未知表头不参与正式导入。
    headerErrors() {
      const summary = this.resultSummary
      return summary.headerErrors || []
    },
    // 已识别字段用于运营快速确认表头映射结果。
    recognizedFields() {
      const summary = this.resultSummary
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
        this.refreshCsvHeaders()
        await this.loadImportMappingTemplates()
      } catch (error) {
        this.templates = []
        this.previewError = this.sanitizeErrorMessage(error && error.message)
      } finally {
        this.templatesLoading = false
      }
    },
    // 切换对象时同步清理结果并加载当前对象的映射模板。
    async handleObjectTypeChange() {
      this.resetPreview()
      this.selectedMappingTemplateId = ''
      this.refreshCsvHeaders()
      await this.loadImportMappingTemplates()
    },
    // 对象类型切换后清理上一次预检结果，避免不同对象的错误摘要混在一起。
    resetPreview() {
      this.previewResult = null
      this.batchDetail = null
      this.rollbackPreviewResult = null
      this.rollbackExecuteResult = null
      this.qualityTasks = []
      this.qualityTaskStatus = ''
      this.qualityTaskIssueType = ''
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
    // 解析 CSV 首行作为表头，支持引号内逗号和换行，避免只用字符串切分造成错列。
    parseCsvHeaders(content) {
      const text = String(content || '')
      const headers = []
      let current = ''
      let inQuotes = false
      for (let i = 0; i < text.length; i++) {
        const ch = text.charAt(i)
        if (ch === '"') {
          if (inQuotes && text.charAt(i + 1) === '"') {
            current += '"'
            i++
          } else {
            inQuotes = !inQuotes
          }
          continue
        }
        if (ch === ',' && !inQuotes) {
          headers.push(current.trim())
          current = ''
          continue
        }
        if ((ch === '\n' || ch === '\r') && !inQuotes) {
          headers.push(current.trim())
          break
        }
        current += ch
      }
      if (headers.length === 0 && current) {
        headers.push(current.trim())
      }
      return headers.filter(header => header)
    },
    // 重新解析表头并自动匹配模板字段，手动选择仍按现有有效值优先保留。
    refreshCsvHeaders() {
      const headers = this.parseCsvHeaders(this.csvContent)
      this.csvHeaders = headers
      this.autoBuildFieldMappingDraft()
    },
    // 根据展示名或字段编码自动构造初始映射，目标字段始终来自当前模板白名单。
    autoBuildFieldMappingDraft() {
      const draft = {}
      this.csvHeaders.forEach(header => {
        const current = this.fieldMappingDraft[header]
        if (this.knownTargetFieldCodes.includes(current)) {
          draft[header] = current
          return
        }
        const matched = this.targetFieldOptions.find(field =>
          field.displayName === header || field.fieldCode === header
        )
        draft[header] = matched ? matched.fieldCode : ''
      })
      this.fieldMappingDraft = draft
    },
    // 构造提交给后端的表头到目标字段映射，只保留当前对象白名单内的字段编码。
    buildFieldMapping() {
      const mapping = {}
      Object.keys(this.fieldMappingDraft || {}).forEach(header => {
        const targetField = this.fieldMappingDraft[header]
        if (header && this.knownTargetFieldCodes.includes(targetField)) {
          mapping[header] = targetField
        }
      })
      return mapping
    },
    // 加载当前对象类型的字段映射模板，模板仍由服务端租户边界隔离。
    async loadImportMappingTemplates() {
      this.mappingTemplatesLoading = true
      try {
        const response = await fetchTenantImportMappingTemplates({ objectType: this.selectedObjectType })
        const rows = this.extractResponseData(response)
        this.mappingTemplates = Array.isArray(rows) ? rows : []
      } catch (error) {
        this.mappingTemplates = []
      } finally {
        this.mappingTemplatesLoading = false
      }
    },
    // 从下拉框中定位选中的映射模板并套用。
    applySelectedMappingTemplate() {
      const template = this.mappingTemplates.find(item =>
        String(item.id || item.templateName) === String(this.selectedMappingTemplateId)
      )
      if (template) {
        this.applyImportMappingTemplate(template)
      }
    },
    // 套用模板时只保留当前 CSV 表头和当前对象白名单字段，避免跨对象字段混入。
    applyImportMappingTemplate(template) {
      const rawMapping = this.parseMappingTemplate(template)
      const draft = Object.assign({}, this.fieldMappingDraft)
      Object.keys(rawMapping).forEach(header => {
        const targetField = rawMapping[header]
        if (this.csvHeaders.indexOf(header) !== -1 && this.knownTargetFieldCodes.includes(targetField)) {
          draft[header] = targetField
        }
      })
      this.fieldMappingDraft = draft
      this.mappingTemplateName = template.templateName || this.mappingTemplateName
    },
    // 解析后端模板中的映射内容，兼容 fieldMapping 对象和 JSON 字符串两种返回。
    parseMappingTemplate(template) {
      if (!template) {
        return {}
      }
      if (template.fieldMapping && typeof template.fieldMapping === 'object') {
        return template.fieldMapping
      }
      try {
        return JSON.parse(template.fieldMappingJson || '{}')
      } catch (error) {
        return {}
      }
    },
    // 保存当前可视化映射模板，载荷只包含对象类型、模板名称和受控字段映射。
    async saveCurrentImportMappingTemplate() {
      const fieldMapping = this.buildFieldMapping()
      if (!Object.keys(fieldMapping).length) {
        this.previewError = '请先完成至少一个字段映射'
        return
      }
      this.mappingTemplateSaving = true
      try {
        await saveTenantImportMappingTemplate({
          objectType: this.selectedObjectType,
          templateName: this.mappingTemplateName || `${this.selectedObjectTypeText}导入映射`,
          fieldMapping
        })
        await this.loadImportMappingTemplates()
        this.$message && this.$message.success('映射模板已保存')
      } catch (error) {
        const data = error && error.response && error.response.data
        this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
      } finally {
        this.mappingTemplateSaving = false
      }
    },
    // 调用服务端 CSV 预检接口，结果只用于展示摘要和错误，不会写入业务表。
    async submitPreview() {
      if (!this.csvContent.trim()) {
        this.previewError = '请先选择或填写 CSV 内容'
        return
      }
      this.previewLoading = true
      this.previewError = ''
      this.batchDetail = null
      this.rollbackPreviewResult = null
      this.rollbackExecuteResult = null
      try {
        const response = await previewTenantImportCsv({
          objectType: this.selectedObjectType,
          content: this.csvContent,
          fileName: this.selectedFileName,
          fieldMapping: this.buildFieldMapping()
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
    // 执行当前预检通过的导入任务，jobId 只来自后端预检结果，CSV 内容用于服务端复跑预检后再写表。
    async executeImportJob(jobId) {
      if (!this.canExecuteImport || !jobId) {
        return
      }
      this.executeLoading = true
      this.previewError = ''
      this.rollbackPreviewResult = null
      this.rollbackExecuteResult = null
      try {
        const response = await executeTenantImportJob(jobId, {
          objectType: this.selectedObjectType,
          content: this.csvContent,
          fileName: this.selectedFileName,
          fieldMapping: this.buildFieldMapping()
        })
        this.previewResult = response.data.data || {}
        this.resultTab = this.rowErrors.length ? 'rows' : 'headers'
        this.notifyImportExecuteResult()
        if (this.shouldAutoLoadImportJobDetail(this.previewResult.status) && this.currentJobId) {
          await this.loadImportJobDetail(this.currentJobId, { silent: true })
          await this.loadImportQualityTasks(this.currentJobId, { generate: true, silent: true })
        }
      } catch (error) {
        const data = error && error.response && error.response.data
        this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
      } finally {
        this.executeLoading = false
      }
    },
    // 拉取导入批次详情，兼容后端返回 batchDetail/detail 包裹或根级详情字段。
    async loadImportJobDetail(jobId, options = {}) {
      if (!jobId) {
        return
      }
      this.jobDetailLoading = true
      if (!options.silent) {
        this.previewError = ''
      }
      try {
        const response = await fetchTenantImportJobDetail(jobId)
        this.batchDetail = this.mergeBatchDetailData(this.extractResponseData(response))
        await this.loadImportQualityTasks(jobId, { silent: true })
      } catch (error) {
        if (!options.silent) {
          const data = error && error.response && error.response.data
          this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
        }
      } finally {
        this.jobDetailLoading = false
      }
    },
    // 从已持久化导入结果补生成任务后刷新列表，重复扫描不会创建重复任务。
    async generateImportQualityTasks(jobId) {
      if (!jobId) {
        return
      }
      await this.loadImportQualityTasks(jobId, { generate: true })
    },
    // 查询当前导入任务的质量任务，状态和问题类型只作为服务端收窄条件。
    async loadImportQualityTasks(jobId, options = {}) {
      if (!jobId) {
        return
      }
      this.qualityTasksLoading = true
      try {
        if (options.generate) {
          await generateTenantImportQualityTasks(jobId)
        }
        const response = await fetchTenantImportQualityTasks(jobId, {
          status: this.qualityTaskStatus,
          issueType: this.qualityTaskIssueType
        })
        this.qualityTasks = this.extractResponseData(response) || []
      } catch (error) {
        if (!options.silent) {
          const data = error && error.response && error.response.data
          this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
        }
      } finally {
        this.qualityTasksLoading = false
      }
    },
    // 更新质量任务状态后局部替换当前行，避免重置用户筛选条件。
    async changeQualityTaskStatus(task, status) {
      if (!task || !task.id) {
        return
      }
      try {
        const response = await updateTenantImportQualityTaskStatus(task.id, status)
        const updated = this.extractResponseData(response) || {}
        this.qualityTasks = this.qualityTasks
          .map(item => (item.id === task.id ? updated : item))
          .filter(item => !this.qualityTaskStatus || item.status === this.qualityTaskStatus)
      } catch (error) {
        const data = error && error.response && error.response.data
        this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
      }
    },
    // 质量任务只允许跳转租户站内路由，拒绝后端异常返回的外部地址。
    openQualityTaskContext(task) {
      const routePath = task && task.routePath
      if (!routePath || !routePath.startsWith('/tenant/')) {
        return
      }
      this.$router && this.$router.push(routePath)
    },
    // 生成稳定影响范围文本，没有业务对象编号时保留 CSV 行号上下文。
    qualityTaskContextText(task) {
      if (task && task.objectId) {
        return `${this.objectName(task.objectType)} #${task.objectId}`
      }
      return task && task.lineNumber ? `CSV 第 ${task.lineNumber} 行` : '导入任务'
    },
    // Element 标签颜色按任务状态统一映射。
    qualityTaskStatusType(status) {
      if (status === 'resolved') {
        return 'success'
      }
      if (status === 'ignored') {
        return 'info'
      }
      return 'warning'
    },
    // 构造受控回滚确认载荷，仅提交最近一次预览的状态、计数和签名摘要。
    buildRollbackConfirmPayload() {
      const detail = this.rollbackPreviewDetail
      const result = this.rollbackPreviewResult || {}
      const status = detail.status || result.status
      const rollbackableCount = Number(detail.rollbackableCount || 0)
      const blockedCount = Number(detail.blockedCount || 0)
      const rawTotalCount = Number(detail.totalCount || detail.totalRows || rollbackableCount + blockedCount || 0)
      const totalCount = Number.isNaN(rawTotalCount) ? rollbackableCount + blockedCount : rawTotalCount
      const objectCounts = {}
      this.rollbackObjectCountItems.forEach((item, index) => {
        const fallbackKey = `object_${index + 1}`
        if (item && typeof item === 'object') {
          const objectType = item.objectType || item.objectCode || item.type || item.name || item.label || fallbackKey
          const count = this.firstSummaryCount(item, ['count', 'total', 'totalCount', 'recordCount', 'rollbackableCount', 'rows', 'size'])
          objectCounts[this.safeDisplayText(objectType, fallbackKey)] = count === null ? 0 : count
        } else {
          const count = this.valueCount(item)
          objectCounts[fallbackKey] = count === null ? 0 : count
        }
      })
      const previewSignature = detail.previewSignature || result.previewSignature || detail.signature || result.signature || ''
      const confirmedPreview = {
        jobId: this.currentJobId,
        status,
        previewStatus: status,
        totalCount,
        rollbackableCount,
        blockedCount,
        objectCounts,
        previewSignature
      }
      return {
        confirmAction: 'ROLLBACK_IMPORT_JOB',
        jobId: this.currentJobId,
        status,
        previewStatus: status,
        totalCount,
        rollbackableCount,
        blockedCount,
        objectCounts,
        previewSignature,
        nonRollbackReasonCount: this.nonRollbackReasonItems.length,
        confirmedPreview
      }
    },
    // 执行前要求用户确认最近一次回滚预览摘要；无确认组件时直接进入执行流程。
    confirmExecuteRollback(jobId) {
      if (!this.canExecuteRollback || !jobId) {
        return
      }
      if (!this.$confirm) {
        this.executeRollback(jobId)
        return
      }
      this.$confirm(this.rollbackConfirmText, '确认执行受控回滚', {
        confirmButtonText: '确认执行',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => this.executeRollback(jobId)).catch(error => {
        if (!isExpectedDialogCancellation(error)) {
          reportSafeFrontendError('导入回滚确认失败', error)
          this.$message.error('回滚确认失败，请重试')
        }
      })
    },
    // 调用受控回滚接口，成功后刷新批次详情并清理旧预览，失败时要求重新预览。
    async executeRollback(jobId) {
      if (!this.canExecuteRollback || !jobId) {
        return
      }
      this.rollbackExecuteLoading = true
      this.previewError = ''
      this.rollbackExecuteResult = null
      try {
        const response = await executeTenantImportRollback(jobId, this.buildRollbackConfirmPayload())
        const result = this.extractResponseData(response)
        this.rollbackExecuteResult = result
        this.previewResult = Object.assign({}, this.previewResult || {}, result, {
          jobId: (result && result.jobId) || jobId
        })
        this.rollbackPreviewResult = null
        await this.loadImportJobDetail(jobId, { silent: true })
        if (this.$message) {
          this.$message.success(`受控回滚完成，已回滚 ${this.rollbackExecuteDetail.rolledBackCount || 0} 条`)
        }
      } catch (error) {
        const data = error && error.response && error.response.data
        const message = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
        this.previewError = message
        this.rollbackPreviewResult = null
        this.rollbackExecuteResult = null
        if (this.$message) {
          this.$message.error(message)
        }
      } finally {
        this.rollbackExecuteLoading = false
      }
    },
    // 只请求回滚预览影响范围，前端不提供任何真实回滚或删除入口。
    async previewRollback(jobId) {
      if (!this.canPreviewRollback || !jobId) {
        return
      }
      this.rollbackPreviewLoading = true
      this.previewError = ''
      this.rollbackExecuteResult = null
      try {
        const response = await previewTenantImportRollback(jobId)
        this.rollbackPreviewResult = this.extractResponseData(response)
      } catch (error) {
        const data = error && error.response && error.response.data
        this.previewError = this.sanitizeErrorMessage((data && (data.message || data.error)) || (error && error.message))
      } finally {
        this.rollbackPreviewLoading = false
      }
    },
    // 根据后端执行状态选择 Element 消息类型，展示文案仍使用 statusLabel 和摘要计数。
    notifyImportExecuteResult() {
      if (!this.$message) {
        return
      }
      const status = this.previewResult && this.previewResult.status
      if (status === 'partial_success') {
        this.$message.warning(this.importExecuteSummary)
      } else if (status === 'import_failed') {
        this.$message.error(this.importExecuteSummary)
      } else {
        this.$message.success(this.importExecuteSummary)
      }
    },
    // 判断正式导入完成后是否需要自动补齐批次详情。
    shouldAutoLoadImportJobDetail(status) {
      return ['import_success', 'partial_success'].indexOf(status) !== -1
    },
    // 从 Axios 响应中提取业务数据，兼容 data.data 和直接 data 两种结构。
    extractResponseData(response) {
      return (response && response.data && (response.data.data || response.data)) || {}
    },
    // 合并批次详情包裹字段，保留根级状态、文件名和 summary 等上下文。
    mergeBatchDetailData(data) {
      if (!data || typeof data !== 'object') {
        return {}
      }
      const detail = data.batchDetail || data.detail || {}
      return Object.assign({}, data, detail)
    },
    // 普通展示文本只做空值兜底，不用于错误原因和文件名脱敏。
    safeDisplayText(value, fallback = '-') {
      const text = String(value == null ? '' : value).trim()
      return text || fallback
    },
    // 从候选字段中取第一个已返回的值，保留 0 这类有效计数。
    firstDefinedValue(values) {
      for (const value of values || []) {
        if (value !== undefined && value !== null && value !== '') {
          return value
        }
      }
      return null
    },
    // 将数组、对象映射或单值统一转成列表，便于详情和预览区域渲染。
    normalizedRecordList(value) {
      if (!value) {
        return []
      }
      if (Array.isArray(value)) {
        return value
      }
      if (typeof value === 'object') {
        return Object.keys(value).map(key => {
          const item = value[key]
          if (item && typeof item === 'object') {
            return Object.assign({ objectType: key }, item)
          }
          return { objectType: key, count: item }
        })
      }
      return [value]
    },
    // 从明细值或 summary 候选字段中提取记录数量。
    recordCount(value, summary, keys) {
      const count = this.valueCount(value)
      if (count !== null) {
        return count
      }
      const summaryCount = this.firstSummaryCount(summary, keys)
      return summaryCount === null ? 0 : summaryCount
    },
    // 计算数组、数字、数字字符串或对象映射的数量。
    valueCount(value) {
      if (value === undefined || value === null || value === '') {
        return null
      }
      if (Array.isArray(value)) {
        return value.length
      }
      if (typeof value === 'number') {
        return value
      }
      if (typeof value === 'string') {
        const numberValue = Number(value)
        return Number.isNaN(numberValue) ? 1 : numberValue
      }
      if (typeof value === 'object') {
        const directCount = this.firstSummaryCount(value, ['count', 'total', 'totalCount', 'recordCount', 'rows', 'size'])
        if (directCount !== null) {
          return directCount
        }
        const numericValues = Object.keys(value)
          .map(key => this.valueCount(value[key]))
          .filter(count => count !== null)
        if (numericValues.length) {
          return numericValues.reduce((total, count) => total + count, 0)
        }
        return Object.keys(value).length
      }
      return null
    },
    // 将 objectCounts 映射转换为对象数量标签列表。
    objectCountEntries(objectCounts) {
      return this.normalizedRecordList(objectCounts)
    },
    // 格式化引用对象展示文本，优先使用后端对象名并补充数量。
    objectItemText(item) {
      if (!item || typeof item !== 'object') {
        return this.safeDisplayText(item)
      }
      const objectType = item.objectType || item.objectCode || item.type || item.name || item.label
      const label = item.objectName || item.label || this.objectName(objectType)
      const count = this.firstSummaryCount(item, ['count', 'total', 'totalCount', 'recordCount'])
      return count === null ? this.safeDisplayText(label) : `${this.safeDisplayText(label)} ${count}`
    },
    // 格式化回滚预览对象数量文本。
    objectCountText(item) {
      return this.objectItemText(item)
    },
    // 提取错误摘要和不可回滚原因的核心文案，最终展示前仍会统一脱敏。
    errorItemText(item) {
      if (!item || typeof item !== 'object') {
        return item
      }
      const reason = item.reason || item.message || item.error || item.errorMessage || item.description || item.summary
      if (reason) {
        return reason
      }
      const line = item.lineNumber || item.rowNumber
      const field = item.fieldCode || item.fieldName || item.header
      const parts = []
      if (line) {
        parts.push(`第 ${line} 行`)
      }
      if (field) {
        parts.push(this.fieldLabel(field))
      }
      return parts.join(' ') || '导入记录存在异常'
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
      text = text.replace(/\b(password|passwd|secret|token|api[-_]?key|access[-_]?key)\s*[:=]\s*[^\s，。；]+/ig, '[已脱敏]')
      text = text.replace(/\s+at\s+[^\n]+/ig, '')
      text = text.replace(/\b(Exception|StackTrace)\b/ig, '')
      return text.trim() || '导入预检失败'
    },
    // 解析后端任务行中的结果 JSON，兼容根级摘要和 summary 包裹结构。
    parseResultJsonSummary(value) {
      if (!value) {
        return null
      }
      if (typeof value === 'object') {
        return value.summary || value
      }
      try {
        const parsed = JSON.parse(value)
        return (parsed && (parsed.summary || parsed)) || null
      } catch (error) {
        return null
      }
    },
    // 从多个候选计数字段中取第一个有效值，兼容预检和正式导入的不同命名。
    firstSummaryCount(summary, keys) {
      if (!summary || !keys) {
        return null
      }
      for (const key of keys) {
        if (summary[key] !== undefined && summary[key] !== null && summary[key] !== '') {
          const value = Number(summary[key])
          return Number.isNaN(value) ? null : value
        }
      }
      return null
    },
    // 将字段编码转换为展示名，未命中模板时回退编码便于定位。
    fieldLabel(fieldCode) {
      const field = this.templateFields.find(item => item.fieldCode === fieldCode)
      return field ? field.displayName : fieldCode
    },
    // 查找目标字段元数据，用于映射行展示必填、类型、字典和阶段选项。
    fieldOptionByCode(fieldCode) {
      return this.targetFieldOptions.find(field => field.fieldCode === fieldCode) || null
    },
    // 映射状态用于提示运营当前表头是否已匹配模板字段。
    mappingStatus(row) {
      if (!row || !row.targetField) {
        return { label: '未识别', type: 'warning' }
      }
      const duplicate = this.mappingRows.filter(item => item.targetCode === row.targetCode).length > 1
      return duplicate ? { label: '重复', type: 'danger' } : { label: '已识别', type: 'success' }
    },
    // 字典和阶段选项只展示服务端模板给出的受控名称，不作为前端信任边界。
    fieldOptionsText(field) {
      if (!field) {
        return '-'
      }
      const dictionaryItems = field.dictionaryItems || []
      const stageOptions = field.stageOptions || []
      const options = dictionaryItems.map(item => item.itemName || item.itemCode)
        .concat(stageOptions.map(item => item.stageName || item.stageCode))
        .filter(Boolean)
      return options.length ? options.join('、') : '-'
    },
    // 表头展示做轻量脱敏，内部映射 key 仍保留原始表头供后端精确匹配。
    safeHeaderText(header) {
      return this.sanitizeErrorMessage(header)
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

.import-center__mapping-toolbar {
  display: grid;
  grid-template-columns: minmax(180px, 1fr) auto minmax(180px, 1fr) auto;
  gap: 10px;
  align-items: center;
  margin-bottom: 12px;
}

.import-center__mapping .el-select {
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

.import-center__detail,
.import-center__impact,
.import-center__quality,
.import-center__rollback {
  min-width: 0;
  margin: 14px 0;
  padding-top: 14px;
  border-top: 1px solid #e5e7eb;
}

.import-center__quality-toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.import-center__quality-toolbar .el-select {
  width: 180px;
}

.import-center__section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  min-width: 0;
  margin-bottom: 12px;
}

.import-center__section-head h3 {
  margin: 0;
  color: #111827;
  font-size: 16px;
  line-height: 24px;
}

.import-center__section-head p {
  margin: 2px 0 0;
  color: #64748b;
  font-size: 13px;
  line-height: 20px;
}

.import-center__meta {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin: 0;
}

.import-center__meta div,
.import-center__impact-grid div {
  min-width: 0;
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
}

.import-center__meta dt,
.import-center__impact-grid span,
.import-center__inline-list > span,
.import-center__reason-list > span {
  color: #64748b;
  font-size: 12px;
  line-height: 18px;
}

.import-center__meta dd {
  margin: 4px 0 0;
  color: #111827;
  font-size: 14px;
  line-height: 20px;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.import-center__impact-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.import-center__impact-grid--compact {
  grid-template-columns: repeat(2, minmax(0, 1fr));
  max-width: 420px;
}

.import-center__impact-grid strong {
  display: block;
  margin-top: 4px;
  color: #111827;
  font-size: 22px;
  line-height: 28px;
}

.import-center__inline-list,
.import-center__reason-list {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  gap: 8px;
  min-width: 0;
  margin-top: 12px;
}

.import-center__reason-list ul {
  flex: 1 1 240px;
  min-width: 0;
  margin: 0;
  padding-left: 18px;
  color: #334155;
  line-height: 22px;
}

.import-center__reason-list li {
  overflow-wrap: anywhere;
  word-break: break-word;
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

  .import-center__mapping-toolbar {
    grid-template-columns: 1fr;
  }

  .import-center__meta,
  .import-center__impact-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .import-center__filename {
    max-width: 100%;
    text-align: left;
  }

  .import-center__quality-toolbar .el-select {
    width: 100%;
  }
}
</style>
