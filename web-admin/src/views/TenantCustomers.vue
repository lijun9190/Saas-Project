<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 工作区</p>
        <h1>客户管理</h1>
      </div>
      <customer-filter-bar
        :filters="filters"
        :customer-priority-options="customerPriorityOptions"
        :duplicate-customer-loading="duplicateCustomerLoading"
        :exporting="exporting"
        :can-use-tenant-button="canUseTenantButton"
        @update-filter="updateCustomerFilter"
        @search="searchCustomers"
        @open-duplicates="openDuplicateCustomerDialog"
        @open-import="openImportGovernanceDialog"
        @create="openCreateDialog"
        @export="exportCustomers"
      />
    </div>
    <customer-table
      :customers="customers"
      :loading="loading"
      :deleting-customer-id="deletingCustomerId"
      :can-use-tenant-button="canUseTenantButton"
      :customer-lifecycle-label="customerLifecycleLabel"
      :customer-health-label="customerHealthLabel"
      :customer-health-tag-type="customerHealthTagType"
      :customer-priority-label="customerPriorityLabel"
      :customer-priority-tag-type="customerPriorityTagType"
      :customer-score-tag-type="customerScoreTagType"
      :customer-score-factor-text="customerScoreFactorText"
      :customer-activity-status-label="customerActivityStatusLabel"
      :customer-activity-status-tag-type="customerActivityStatusTagType"
      @selection-change="handleCustomerSelectionChange"
      @show-detail="showCustomerDetail"
      @open-playbook="openSalesPlaybook"
      @edit="openEditDialog"
      @transfer="openTransferDialog"
      @delete="deleteCustomer"
    />
    <div v-if="!loading && !customers.length" class="customer-empty-state empty-action-panel">
      <strong>先创建可经营的客户池</strong>
      <span>客户资料会进入 360 详情、生命周期、健康度和数据质量治理。</span>
      <div>
        <el-button size="small" icon="el-icon-upload2" @click="openImportGovernanceDialog">导入治理</el-button>
        <el-button type="primary" size="small" icon="el-icon-plus" @click="openCreateDialog">新增客户</el-button>
      </div>
    </div>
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

    <el-dialog title="疑似重复客户" :visible.sync="duplicateCustomerDialogVisible" width="760px" custom-class="mobile-customer-dialog">
      <div class="duplicate-toolbar">
        <el-select v-model="duplicateCustomerRule" class="duplicate-rule-select" @change="loadDuplicateCustomers">
          <el-option label="客户名称" value="name" />
          <el-option label="主联系人电话" value="phone" />
          <el-option label="主联系人邮箱" value="email" />
          <el-option label="名称+电话" value="name_phone" />
          <el-option label="名称+邮箱" value="name_email" />
        </el-select>
        <el-button icon="el-icon-refresh" :loading="duplicateCustomerLoading" @click="loadDuplicateCustomers">刷新</el-button>
      </div>
      <el-table :data="duplicateCustomerGroups" stripe v-loading="duplicateCustomerLoading">
        <el-table-column prop="duplicateValue" label="重复值" min-width="180" />
        <el-table-column label="候选客户" min-width="260">
          <template slot-scope="{ row }">
            <el-tag
              v-for="customer in row.customers"
              :key="customer.id"
              size="mini"
              class="duplicate-customer-tag"
            >{{ customer.name }} #{{ customer.id }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140">
          <template slot-scope="{ row }">
            <el-button
              type="text"
              size="small"
              :loading="mergingDuplicateCustomerValue === row.duplicateValue"
              @click="submitMergeCustomerGroup(row)"
            >合并重复客户</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty
        v-if="!duplicateCustomerLoading && duplicateCustomerGroups.length === 0"
        description="暂无疑似重复客户"
      />
    </el-dialog>

    <el-dialog title="导入治理" :visible.sync="importGovernanceDialogVisible" width="720px" custom-class="mobile-customer-dialog">
      <el-tabs v-model="importGovernanceTab">
        <el-tab-pane label="导入预览" name="preview">
          <el-form label-width="96px">
            <el-form-item label="对象类型">
              <el-select v-model="importPreviewForm.objectType" class="full-field">
                <el-option label="客户" value="customer" />
                <el-option label="联系人" value="contact" />
                <el-option label="商机" value="opportunity" />
              </el-select>
            </el-form-item>
            <el-form-item label="CSV 内容">
              <el-input
                v-model="importPreviewForm.content"
                type="textarea"
                :rows="5"
                placeholder="客户名称,联系人&#10;示例客户,张三"
              />
            </el-form-item>
          </el-form>
          <div class="contact-actions">
            <el-button :loading="importPreviewLoading" type="primary" @click="submitImportPreview">导入预览</el-button>
            <el-button :disabled="!importPreviewErrors.length" @click="downloadImportErrors">下载错误行</el-button>
          </div>
          <el-alert
            v-if="importPreviewResult"
            class="contact-import-error"
            type="info"
            :title="importPreviewSummaryText"
            show-icon
            :closable="false"
          />
        </el-tab-pane>
        <el-tab-pane label="字段映射模板" name="template">
          <el-form label-width="96px">
            <el-form-item label="模板名称">
              <el-input v-model.trim="mappingTemplateForm.templateName" maxlength="64" />
            </el-form-item>
            <el-form-item label="对象类型">
              <el-select v-model="mappingTemplateForm.objectType" class="full-field" @change="loadImportMappingTemplates">
                <el-option label="客户" value="customer" />
                <el-option label="联系人" value="contact" />
                <el-option label="商机" value="opportunity" />
              </el-select>
            </el-form-item>
            <el-form-item label="映射 JSON">
              <el-input v-model="mappingTemplateForm.mappingText" type="textarea" :rows="4" />
            </el-form-item>
          </el-form>
          <div class="contact-actions">
            <el-button :loading="mappingTemplateSaving" type="primary" @click="saveImportMappingTemplate">保存字段映射模板</el-button>
          </div>
          <el-table :data="importMappingTemplates" size="small" border empty-text="暂无字段映射模板">
            <el-table-column prop="templateName" label="模板名称" />
            <el-table-column prop="objectType" label="对象类型" width="110" />
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="批量清洗" name="clean">
          <customer-batch-actions
            :selected-customer-ids="selectedCustomerIds"
            :batch-cleaning-customers="batchCleaningCustomers"
            @clean="cleanSelectedCustomers"
          />
        </el-tab-pane>
      </el-tabs>
    </el-dialog>

    <el-dialog :title="customerDialogTitle" :visible.sync="customerDialogVisible" width="560px" custom-class="mobile-customer-dialog">
      <el-form ref="customerForm" :model="customerForm" :rules="customerRules" label-width="88px">
        <el-form-item label="客户名称" prop="name">
          <el-input v-model.trim="customerForm.name" maxlength="64" placeholder="请输入客户名称" />
        </el-form-item>
        <el-form-item label="联系人" prop="contactName">
          <el-input v-model.trim="customerForm.contactName" maxlength="64" placeholder="请输入联系人姓名" />
        </el-form-item>
        <el-form-item label="行业" prop="industry">
          <el-input v-model.trim="customerForm.industry" maxlength="64" placeholder="如 软件服务、智能制造" />
        </el-form-item>
        <el-form-item label="地区" prop="region">
          <el-input v-model.trim="customerForm.region" maxlength="64" placeholder="如 华东、华南" />
        </el-form-item>
        <el-form-item label="规模" prop="companySize">
          <el-input v-model.trim="customerForm.companySize" maxlength="64" placeholder="如 100-499人" />
        </el-form-item>
        <el-form-item label="客户类型" prop="customerType">
          <el-select v-model="customerForm.customerType" clearable class="full-field">
            <el-option label="企业客户" value="enterprise" />
            <el-option label="战略客户" value="strategic" />
            <el-option label="渠道客户" value="channel" />
            <el-option label="个人客户" value="individual" />
          </el-select>
        </el-form-item>
        <el-form-item label="生命周期" prop="lifecycleStage">
          <el-select v-model="customerForm.lifecycleStage" clearable class="full-field">
            <el-option label="潜在客户" value="prospect" />
            <el-option label="活跃客户" value="active" />
            <el-option label="沉默客户" value="dormant" />
            <el-option label="流失风险" value="risk" />
            <el-option label="已流失" value="lost" />
            <el-option label="已成交客户" value="won" />
          </el-select>
        </el-form-item>
        <el-form-item label="客户来源" prop="source">
          <el-input v-model.trim="customerForm.source" maxlength="64" placeholder="如 referral、event" />
        </el-form-item>
        <el-form-item label="最近成交" prop="lastDealAt">
          <el-date-picker
            v-model="customerForm.lastDealAt"
            class="full-field"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            placeholder="选择最近成交时间"
          />
        </el-form-item>
        <el-form-item label="健康状态" prop="healthStatus">
          <el-select v-model="customerForm.healthStatus" clearable class="full-field">
            <el-option label="健康" value="healthy" />
            <el-option label="关注" value="watch" />
            <el-option label="风险" value="risk" />
            <el-option label="未知" value="unknown" />
          </el-select>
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
        <el-form-item label="负责人" prop="ownerUserId">
          <tenant-member-select v-model="customerForm.ownerUserId" scope="assignable" />
        </el-form-item>
      </el-form>
      <el-alert
        v-if="customerDraftRetry.visible"
        class="mobile-draft-alert mobile-safe-break"
        title="冲突提示"
        :description="customerDraftRetry.message"
        type="warning"
        show-icon
        :closable="false"
      />
      <span slot="footer" class="dialog-footer mobile-draft-footer-actions">
        <el-button @click="saveCustomerDraftManually">暂存草稿</el-button>
        <el-button @click="discardCustomerDraft">放弃草稿</el-button>
        <el-button v-if="customerDraftRetry.visible" type="warning" @click="retrySubmitCustomerDraft">重试提交</el-button>
        <el-button type="primary" :loading="savingCustomer" @click="saveCustomer">保存</el-button>
      </span>
    </el-dialog>

    <sales-playbook-assistant
      :visible.sync="salesPlaybook.visible"
      :object-type="salesPlaybook.objectType"
      :object-id="salesPlaybook.objectId"
      :scene-type="salesPlaybook.sceneType"
    />

    <customer-ownership-actions
      ref="transferActions"
      :visible.sync="transferDialogVisible"
      :transfer-form="transferForm"
      :transfer-rules="transferRules"
      :transfer-customer-name="transferCustomerName"
      :transferring-customer="transferringCustomer"
      @update-form="updateTransferFormField"
      @submit="submitTransferCustomer"
    />

    <customer-detail-drawer :visible.sync="detailDialogVisible">
      <el-descriptions v-if="customerDetail" :column="1" border>
        <el-descriptions-item label="客户名称">{{ customerDetail.name || '-' }}</el-descriptions-item>
        <el-descriptions-item label="联系人">{{ customerDetail.contactName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="优先级">{{ customerDetail.priorityName || customerPriorityLabel(customerDetail.priority) }}</el-descriptions-item>
        <el-descriptions-item label="客户画像">{{ customerProfileSummary(customerDetail) }}</el-descriptions-item>
        <el-descriptions-item label="行业">{{ customerDetail.industry || '-' }}</el-descriptions-item>
        <el-descriptions-item label="地区">{{ customerDetail.region || '-' }}</el-descriptions-item>
        <el-descriptions-item label="规模">{{ customerDetail.companySize || '-' }}</el-descriptions-item>
        <el-descriptions-item label="客户类型">{{ customerTypeLabel(customerDetail.customerType) }}</el-descriptions-item>
        <el-descriptions-item label="生命周期">{{ customerLifecycleLabel(customerDetail.lifecycleStage) }}</el-descriptions-item>
        <el-descriptions-item label="客户来源">{{ customerDetail.source || '-' }}</el-descriptions-item>
        <el-descriptions-item label="最近成交">{{ customerDetail.lastDealAt || '-' }}</el-descriptions-item>
        <el-descriptions-item label="健康状态">{{ customerHealthLabel(customerDetail.healthStatus) }}</el-descriptions-item>
        <el-descriptions-item label="负责人">{{ customerDetail.ownerUserId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="来源线索ID">{{ customerDetail.sourceLeadId || '-' }}</el-descriptions-item>
      </el-descriptions>
      <customer-sharing-panel
        :customer-detail="customerDetail"
        :object-sharing-form="objectSharingForm"
        :object-sharing-state="objectSharingState"
        :tenant-members="tenantMembers"
        :sharing-member-name="sharingMemberName"
        :sharing-permission-label="sharingPermissionLabel"
        @update-form="updateObjectSharingForm"
        @submit="submitObjectSharing"
        @refresh="loadObjectSharings"
        @remove="removeObjectSharing"
      />
      <div v-if="customerDetail" class="customer-relationship-grid">
        <div class="customer-360-section">
          <strong>集团客户汇总</strong>
          <span>客户 {{ customerGroupSummary.customerCount || 0 }} 个 · 合同 {{ formatMoney(customerGroupSummary.contractAmountCent) }}</span>
          <span>未关闭工单 {{ customerGroupSummary.openTicketCount || 0 }} 个 · 续约风险 {{ customerGroupSummary.renewalRiskCount || 0 }} 个</span>
        </div>
        <div class="customer-360-section">
          <strong>集团层级</strong>
          <span v-if="customerHierarchy.parentCustomer">上级：{{ customerHierarchy.parentCustomer.name }}</span>
          <span v-else>暂无上级客户</span>
          <span>下级 {{ (customerHierarchy.childCustomers || []).length }} 个 · 同集团 {{ (customerHierarchy.groupCustomers || []).length }} 个</span>
        </div>
        <div class="customer-360-section">
          <strong>关系图谱</strong>
          <span v-if="customerRelationships.length">{{ customerRelationships[0].relationType }} · {{ customerRelationships[0].direction }}</span>
          <span v-else>暂无客户关系</span>
        </div>
        <div class="customer-360-section">
          <strong>联系人决策链</strong>
          <span v-if="contactRelationships.length">{{ contactRelationships[0].relationType }} · {{ contactRelationships[0].remark || '-' }}</span>
          <span v-else>暂无联系人关系</span>
        </div>
      </div>
      <div v-if="customerDetail" class="customer-relationship-actions">
        <el-input
          v-model="relationshipImportForm.content"
          type="textarea"
          :rows="2"
          placeholder="类型,来源客户ID,目标客户ID,关系类型,备注"
        />
        <el-button size="mini" :loading="relationshipImportLoading" @click="previewRelationshipImport">关系导入预览</el-button>
        <el-button size="mini" type="primary" :loading="relationshipImportLoading" @click="submitRelationshipImport">确认导入关系</el-button>
        <el-button size="mini" :disabled="!relationshipImportErrors.length" @click="downloadRelationshipImportErrors">下载错误</el-button>
      </div>
      <div v-if="customerDetail" class="customer-relationship-actions mobile-visit-plan-actions">
        <el-input v-model.trim="createVisitPlanForm.purpose" size="small" placeholder="拜访目的" />
        <el-date-picker
          v-model="createVisitPlanForm.plannedAt"
          size="small"
          type="datetime"
          value-format="yyyy-MM-ddTHH:mm:ss"
          placeholder="计划拜访时间"
        />
        <el-button size="mini" @click="saveVisitPlanDraftManually">暂存草稿</el-button>
        <el-button size="mini" @click="discardVisitPlanDraft">放弃草稿</el-button>
        <el-button v-if="visitPlanDraftRetry.visible" size="mini" type="warning" @click="retrySubmitVisitPlanDraft">重试提交</el-button>
        <el-button size="mini" icon="el-icon-date" :loading="visitPlanSaving" @click="submitVisitPlan">创建拜访计划</el-button>
      </div>
      <el-alert
        v-if="visitPlanDraftRetry.visible"
        class="mobile-draft-alert mobile-safe-break"
        title="冲突提示"
        :description="visitPlanDraftRetry.message"
        type="warning"
        show-icon
        :closable="false"
      />
      <div v-if="customerDetail" class="customer-relationship-actions mobile-visit-checkin-actions">
        <el-input v-model.trim="visitCheckinForm.locationText" size="small" placeholder="签到位置" />
        <el-input v-model.trim="visitCheckinForm.remark" size="small" placeholder="签到备注" />
        <el-button size="mini" @click="saveVisitCheckinDraftManually">暂存草稿</el-button>
        <el-button size="mini" @click="discardVisitCheckinDraft">放弃草稿</el-button>
        <el-button v-if="visitCheckinDraftRetry.visible" size="mini" type="warning" @click="retrySubmitVisitCheckinDraft">重试提交</el-button>
        <el-button size="mini" type="primary" icon="el-icon-location" :loading="visitCheckinSaving" @click="submitVisitCheckin">拜访签到</el-button>
      </div>
      <el-alert
        v-if="visitCheckinDraftRetry.visible"
        class="mobile-draft-alert mobile-safe-break"
        title="冲突提示"
        :description="visitCheckinDraftRetry.message"
        type="warning"
        show-icon
        :closable="false"
      />
      <div v-if="customerDetail" class="attachment-workspace">
        <div class="panel-title">
          <span>业务资料</span>
          <el-button size="mini" icon="el-icon-refresh" :loading="objectAttachmentState.customer.loading" @click="loadObjectAttachments('customer', customerDetail.id)">刷新资料</el-button>
        </div>
        <div class="attachment-upload-bar">
          <input
            ref="attachmentFileInput"
            class="attachment-file-input"
            type="file"
            accept=".pdf,.jpg,.jpeg,.png,.txt,.doc,.docx,.xls,.xlsx,application/pdf,image/jpeg,image/png,text/plain,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document,application/vnd.ms-excel,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            @change="handleObjectAttachmentFileChange"
          >
          <el-button size="small" type="primary" icon="el-icon-upload2" :loading="objectAttachmentState.customer.uploading" @click="triggerObjectAttachmentPicker('customer', customerDetail.id)">选择文件上传</el-button>
          <span class="attachment-upload-hint">支持 PDF、图片、Word、Excel 和文本文件</span>
        </div>
        <el-alert
          v-if="attachmentUploadError"
          class="attachment-error"
          type="error"
          :title="attachmentUploadError"
          show-icon
          :closable="false"
        />
        <div class="attachment-lanes">
          <div
            v-for="lane in attachmentLanes"
            :key="lane.key"
            class="attachment-lane"
          >
            <div class="attachment-lane-head">
              <strong>{{ lane.label }}</strong>
              <el-button size="mini" type="text" :loading="objectAttachmentState[lane.key].loading" @click="loadObjectAttachments(lane.key, lane.objectId)">刷新</el-button>
            </div>
            <div v-if="objectAttachmentState[lane.key].items.length" class="attachment-list">
              <div
                v-for="attachment in objectAttachmentState[lane.key].items"
                :key="attachment.id"
                class="attachment-row"
              >
                <span class="attachment-row-name">{{ attachment.fileName || attachment.name || '-' }}</span>
                <span>{{ formatAttachmentSize(attachment.fileSize) }}</span>
                <div>
                  <el-button size="mini" type="text" @click="downloadObjectAttachment(lane.key, lane.objectId, attachment)">下载</el-button>
                  <el-button size="mini" type="text" class="danger-action" :loading="objectAttachmentState[lane.key].deletingId === attachment.id" @click="deleteObjectAttachment(lane.key, lane.objectId, attachment)">删除</el-button>
                </div>
              </div>
            </div>
            <div v-else class="attachment-empty">暂无附件</div>
          </div>
        </div>
      </div>
      <div v-if="customerDetail" class="customer-360-panel">
        <div class="panel-title">
          <span>客户 360</span>
          <div class="panel-actions mobile-customer-follow-actions">
            <el-button size="mini" icon="el-icon-edit-outline" @click="openQuickFollowDialog">一键跟进</el-button>
            <el-button size="mini" icon="el-icon-s-opportunity" @click="openQuickOpportunityDialog">一键商机</el-button>
          </div>
        </div>
        <div class="customer-360-grid">
          <div>
            <span>联系人</span>
            <strong>{{ (customerDetail.customer360Summary || {}).contactCount || 0 }}</strong>
          </div>
          <div>
            <span>推进中商机</span>
            <strong>{{ (customerDetail.customer360Summary || {}).openOpportunityCount || 0 }}</strong>
          </div>
          <div>
            <span>推进中金额</span>
            <strong>{{ formatMoney((customerDetail.customer360Summary || {}).openOpportunityAmountCent) }}</strong>
          </div>
          <div>
            <span>跟进任务</span>
            <strong>{{ (customerDetail.customer360Summary || {}).followTaskCount || 0 }}</strong>
          </div>
          <div>
            <span>附件</span>
            <strong>{{ (customerDetail.customer360Summary || {}).attachmentCount || 0 }}</strong>
          </div>
          <div>
            <span>标签</span>
            <strong>{{ (customerDetail.customer360Summary || {}).tagCount || 0 }}</strong>
          </div>
          <div>
            <span>合同</span>
            <strong>{{ (customerDetail.customer360Summary || {}).contractCount || 0 }}</strong>
          </div>
          <div>
            <span>工单</span>
            <strong>{{ (customerDetail.customer360Summary || {}).ticketCount || 0 }}</strong>
          </div>
          <div>
            <span>未关闭工单</span>
            <strong>{{ (customerDetail.customer360Summary || {}).openTicketCount || 0 }}</strong>
          </div>
          <div>
            <span>满意度</span>
            <strong>{{ (customerDetail.customer360Summary || {}).latestSatisfactionScore || '-' }}</strong>
          </div>
        </div>
        <div class="customer-360-sections">
          <div class="customer-360-section">
            <strong>来源线索</strong>
            <span v-if="customerDetail.sourceLead">{{ customerDetail.sourceLead.name || '-' }} · {{ customerDetail.sourceLead.source || '-' }}</span>
            <span v-else>暂无来源线索</span>
          </div>
          <div class="customer-360-section">
            <strong>联系人摘要</strong>
            <span v-if="(customerDetail.contacts || []).length">
              {{ customerDetail.contacts[0].name || '-' }} · {{ customerDetail.contacts[0].title || '-' }}
            </span>
            <span v-else>暂无联系人</span>
          </div>
          <div class="customer-360-section">
            <strong>最近备注</strong>
            <span v-if="(customerDetail.notes || []).length">{{ customerDetail.notes[0].content || '-' }}</span>
            <span v-else>暂无备注</span>
          </div>
          <div class="customer-360-section">
            <strong>最近任务</strong>
            <span v-if="(customerDetail.followTasks || []).length">
              {{ customerDetail.followTasks[0].title || '-' }} · {{ customerDetail.followTasks[0].status || '-' }}
            </span>
            <span v-else>暂无跟进任务</span>
          </div>
          <div class="customer-360-section">
            <strong>最近商机</strong>
            <span v-if="(customerDetail.opportunities || []).length">
              {{ customerDetail.opportunities[0].name || '-' }} · {{ customerDetail.opportunities[0].stageName || customerDetail.opportunities[0].stage || '-' }}
            </span>
            <span v-else>暂无商机</span>
          </div>
          <div class="customer-360-section">
            <strong>负责人历史</strong>
            <span v-if="(customerDetail.ownerHistories || []).length">
              {{ customerDetail.ownerHistories[0].fromOwnerUserId || '-' }} → {{ customerDetail.ownerHistories[0].toOwnerUserId || '-' }}
              <template v-if="customerDetail.ownerHistories[0].transferReason">
                · {{ customerDetail.ownerHistories[0].transferReason }}
              </template>
            </span>
            <span v-else>暂无交接记录</span>
          </div>
          <div class="customer-360-section">
            <strong>附件</strong>
            <span v-if="(customerDetail.attachments || []).length">
              {{ customerDetail.attachments[0].fileName || customerDetail.attachments[0].name || '-' }}
            </span>
            <span v-else>暂无附件</span>
          </div>
          <div class="customer-360-section">
            <strong>标签</strong>
            <span v-if="(customerDetail.tags || []).length">
              <el-tag
                v-for="tag in customerDetail.tags"
                :key="tag.id || tag.tagName"
                size="mini"
                class="customer-tag"
              >{{ tag.tagName || tag.name }}</el-tag>
            </span>
            <span v-else>暂无标签</span>
          </div>
          <div class="customer-360-section">
            <strong>合同</strong>
            <span v-if="(customerDetail.contracts || []).length">
              {{ customerDetail.contracts[0].contractName || customerDetail.contracts[0].contractNo || '-' }} ·
              {{ formatMoney(customerDetail.contracts[0].amountCent) }}
            </span>
            <span v-else>暂无合同</span>
          </div>
          <div class="customer-360-section">
            <strong>工单</strong>
            <span v-if="(customerDetail.tickets || []).length">
              {{ customerDetail.tickets[0].title || '-' }} · {{ ticketStatusText(customerDetail.tickets[0].ticketStatus) }}
            </span>
            <span v-else>暂无工单</span>
          </div>
          <div class="customer-360-section">
            <strong>最近回访</strong>
            <span v-if="(customerDetail.successVisits || []).length">
              {{ customerDetail.successVisits[0].issueSummary || '-' }} · 满意度 {{ customerDetail.successVisits[0].satisfactionScore || '-' }}
            </span>
            <span v-else>暂无回访</span>
          </div>
        </div>
      </div>
      <div class="business-record-panel">
        <div class="panel-title">
          <span>客户回访与满意度</span>
          <el-button size="mini" icon="el-icon-refresh" :loading="successVisitsLoading" @click="loadCustomerSuccessVisits">刷新回访</el-button>
        </div>
        <el-table :data="customerSuccessVisits" size="small" border v-loading="successVisitsLoading" empty-text="暂无回访">
          <el-table-column prop="visitedAt" label="回访时间" min-width="150" />
          <el-table-column prop="satisfactionScore" label="满意度" width="90" />
          <el-table-column prop="issueSummary" label="问题摘要" min-width="180" />
          <el-table-column prop="nextAction" label="下一步动作" min-width="180" />
          <el-table-column prop="visitorUserId" label="回访人" width="100" />
        </el-table>
      </div>
      <div class="business-record-panel">
        <div class="panel-title">
          <span>客户工单</span>
          <el-button size="mini" icon="el-icon-refresh" :loading="ticketsLoading" @click="loadCustomerTickets">刷新工单</el-button>
        </div>
        <el-table :data="customerTickets" size="small" border v-loading="ticketsLoading" empty-text="暂无工单">
          <el-table-column prop="title" label="标题" min-width="160" />
          <el-table-column prop="issueType" label="类型" width="100" />
          <el-table-column label="优先级" width="100">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="ticketPriorityTagType(row.priority)">{{ ticketPriorityText(row.priority) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="ticketStatusTagType(row.ticketStatus)">{{ ticketStatusText(row.ticketStatus) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="resolveDueAt" label="SLA 截止" min-width="150" />
          <el-table-column label="操作" width="120">
            <template slot-scope="{ row }">
              <el-button
                v-if="row.ticketStatus !== 'closed' && row.ticketStatus !== 'resolved'"
                type="text"
                size="small"
                :loading="ticketStatusUpdatingId === row.id"
                @click="closeCustomerTicket(row)"
              >关闭</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div class="communication-panel">
        <div class="panel-title">
          <span>客户沟通</span>
        </div>
        <el-table :data="customerCommunications" size="small" border empty-text="暂无沟通记录">
          <el-table-column prop="communicationType" label="类型" width="90">
            <template slot-scope="scope">{{ communicationTypeLabel(scope.row.communicationType) }}</template>
          </el-table-column>
          <el-table-column prop="content" label="内容" min-width="180" />
          <el-table-column prop="communicatedAt" label="沟通时间" min-width="150" />
        </el-table>
        <el-form ref="communicationFormRef" class="communication-form" :model="communicationForm" :rules="communicationRules" label-width="88px">
          <el-row :gutter="12">
            <el-col :xs="24" :sm="8">
              <el-form-item label="沟通类型" prop="communicationType">
                <el-select v-model="communicationForm.communicationType" class="full-field">
                  <el-option
                    v-for="option in communicationTypeOptions"
                    :key="option.value"
                    :label="option.label"
                    :value="option.value"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="16">
              <el-form-item label="沟通时间" prop="communicatedAt">
                <el-date-picker
                  v-model="communicationForm.communicatedAt"
                  type="datetime"
                  value-format="yyyy-MM-ddTHH:mm:ss"
                  class="full-field"
                />
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="沟通内容" prop="content">
                <el-input v-model.trim="communicationForm.content" type="textarea" :rows="2" maxlength="500" />
              </el-form-item>
            </el-col>
          </el-row>
          <div class="contact-actions mobile-draft-footer-actions">
            <el-button @click="saveCustomerFollowDraftManually">暂存草稿</el-button>
            <el-button @click="discardCustomerFollowDraft">放弃草稿</el-button>
            <el-button v-if="customerFollowDraftRetry.visible" type="warning" @click="retrySubmitCustomerFollowDraft">重试提交</el-button>
            <el-button type="primary" :loading="savingCommunication" @click="saveCommunication">新增沟通记录</el-button>
          </div>
        </el-form>
        <el-alert
          v-if="customerFollowDraftRetry.visible"
          class="mobile-draft-alert mobile-safe-break"
          title="冲突提示"
          :description="customerFollowDraftRetry.message"
          type="warning"
          show-icon
          :closable="false"
        />
      </div>
      <div class="business-record-panel">
        <div class="panel-title">
          <span>客户业务记录</span>
        </div>
        <el-table :data="customerBusinessRecords" size="small" border empty-text="暂无业务记录">
          <el-table-column prop="recordName" label="名称" min-width="150" />
          <el-table-column label="金额" width="110">
            <template slot-scope="scope">{{ formatMoney(scope.row.amountCent) }}</template>
          </el-table-column>
          <el-table-column prop="recordStatus" label="状态" width="90" />
          <el-table-column label="周期" min-width="160">
            <template slot-scope="scope">{{ scope.row.startDate || '-' }} 至 {{ scope.row.endDate || '-' }}</template>
          </el-table-column>
        </el-table>
        <el-form ref="businessRecordFormRef" class="communication-form" :model="businessRecordForm" :rules="businessRecordRules" label-width="88px">
          <el-row :gutter="12">
            <el-col :xs="24" :sm="12">
              <el-form-item label="记录名称" prop="recordName">
                <el-input v-model.trim="businessRecordForm.recordName" maxlength="128" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="状态" prop="recordStatus">
                <el-select v-model="businessRecordForm.recordStatus" class="full-field">
                  <el-option label="草稿" value="draft" />
                  <el-option label="生效" value="active" />
                  <el-option label="到期" value="expired" />
                  <el-option label="终止" value="terminated" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="金额分" prop="amountCent">
                <el-input-number v-model="businessRecordForm.amountCent" :min="0" controls-position="right" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="关联商机">
                <tenant-crm-object-select
                  v-model="businessRecordForm.opportunityId"
                  object-type="opportunity"
                  :customer-id="customerDetail.id"
                  placeholder="请选择商机"
                />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="开始日期">
                <el-date-picker v-model="businessRecordForm.startDate" type="date" value-format="yyyy-MM-dd" class="full-field" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="结束日期">
                <el-date-picker v-model="businessRecordForm.endDate" type="date" value-format="yyyy-MM-dd" class="full-field" />
              </el-form-item>
            </el-col>
          </el-row>
          <div class="contact-actions">
            <el-button type="primary" :loading="savingBusinessRecord" @click="saveBusinessRecord">新增业务记录</el-button>
          </div>
        </el-form>
      </div>
      <div class="timeline-panel mobile-customer-timeline-panel" v-loading="timelineLoading">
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
          <el-table-column label="决策链" min-width="120">
            <template slot-scope="scope">
              <el-tag v-if="scope.row.keyContact" size="mini" type="danger">关键联系人</el-tag>
              <span v-else>{{ contactDecisionRoleLabel(scope.row.decisionRole) }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="姓名" min-width="110" />
          <el-table-column prop="title" label="职务" min-width="120" />
          <el-table-column prop="department" label="部门" min-width="100" />
          <el-table-column prop="decisionRelation" label="决策关系" min-width="120" />
          <el-table-column label="影响力" min-width="90">
            <template slot-scope="scope">{{ contactInfluenceLabel(scope.row.influenceLevel) }}</template>
          </el-table-column>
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
              <el-form-item label="决策角色" prop="decisionRole">
                <el-select v-model="contactForm.decisionRole" clearable class="full-field">
                  <el-option label="决策人" value="decision_maker" />
                  <el-option label="影响人" value="influencer" />
                  <el-option label="使用人" value="user" />
                  <el-option label="把关人" value="gatekeeper" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="决策关系" prop="decisionRelation">
                <el-input v-model.trim="contactForm.decisionRelation" maxlength="64" placeholder="如 直接决策" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="影响力" prop="influenceLevel">
                <el-select v-model="contactForm.influenceLevel" clearable class="full-field">
                  <el-option label="高" value="high" />
                  <el-option label="中" value="medium" />
                  <el-option label="低" value="low" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="部门" prop="department">
                <el-input v-model.trim="contactForm.department" maxlength="64" placeholder="请输入部门" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="备注" prop="remark">
                <el-input v-model.trim="contactForm.remark" maxlength="255" placeholder="请输入备注" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="主要联系人" prop="primaryContact">
                <el-checkbox v-model="contactForm.primaryContact">设为主要联系人</el-checkbox>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="关键联系人" prop="keyContact">
                <el-checkbox v-model="contactForm.keyContact">标记为关键联系人</el-checkbox>
              </el-form-item>
            </el-col>
          </el-row>
          <div class="contact-actions">
            <el-button v-if="editingContactId" @click="cancelEditContact">取消编辑</el-button>
            <el-button type="primary" :loading="savingContact" @click="saveContact">{{ contactSubmitText }}</el-button>
          </div>
        </el-form>
      </div>
    </customer-detail-drawer>
  </section>
</template>

<script>
import {
  batchCleanTenantCustomers,
  createTenantCustomerContact,
  createTenantCustomer,
  createTenantCustomerBusinessRecord,
  createTenantCustomerCommunication,
  deleteTenantCustomer,
  deleteTenantAttachment,
  downloadTenantAttachment,
  downloadTenantImportErrors,
  deleteTenantCustomerContact,
  exportTenantCustomerContacts,
  exportTenantCustomers,
  fetchTenantAttachments,
  fetchTenantCustomerDuplicates,
  fetchTenantCustomerContacts,
  fetchTenantCustomerBusinessRecords,
  fetchTenantCustomerCommunications,
  fetchTenantCustomerDetail,
  fetchTenantCustomerGroupSummary,
  fetchTenantCustomerHierarchy,
  fetchTenantCustomerRelationships,
  fetchTenantCustomerSuccessVisits,
  fetchTenantCustomerTickets,
  fetchTenantCustomerTimeline,
  fetchTenantContactRelationships,
  fetchTenantCustomersPage,
  fetchTenantImportMappingTemplates,
  createTenantVisitPlan,
  createTenantVisitCheckin,
  fetchTenantMembers,
  downloadTenantCustomerRelationshipImportErrors,
  importTenantCustomerRelationships,
  importTenantCustomerContacts,
  listTenantObjectSharings,
  addTenantObjectSharing,
  removeTenantObjectSharing,
  previewTenantCustomerRelationshipImport,
  previewTenantCrmImport,
  saveTenantImportMappingTemplate,
  transferTenantCustomer,
  mergeTenantCustomers,
  uploadTenantAttachment,
  updateTenantTicketStatus,
  updateTenantCustomerContact,
  updateTenantCustomer
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'
import { downloadCsvFile } from '../utils/csvDownload'
import { discardMobileFormDraft, restoreMobileFormDraft, saveMobileFormDraft } from '../utils/mobileDraftStorage'
import { buildMobileDraftRetryState } from '../utils/mobileDraftRetry'
import { buildPlanLimitMessageFromError } from '../utils/planLimitMessages'
import CustomerFilterBar from './tenant-customers/CustomerFilterBar.vue'
import CustomerTable from './tenant-customers/CustomerTable.vue'
import CustomerBatchActions from './tenant-customers/CustomerBatchActions.vue'
import CustomerDetailDrawer from './tenant-customers/CustomerDetailDrawer.vue'
import CustomerSharingPanel from './tenant-customers/CustomerSharingPanel.vue'
import CustomerOwnershipActions from './tenant-customers/CustomerOwnershipActions.vue'
import TenantMemberSelect from '../components/crm/TenantMemberSelect.vue'
import TenantCrmObjectSelect from '../components/crm/TenantCrmObjectSelect.vue'
import SalesPlaybookAssistant from '../components/crm/SalesPlaybookAssistant.vue'

export default {
  name: 'TenantCustomers',
  components: {
    CustomerFilterBar,
    CustomerTable,
    CustomerBatchActions,
    CustomerDetailDrawer,
    CustomerSharingPanel,
    CustomerOwnershipActions,
    TenantMemberSelect,
    TenantCrmObjectSelect,
    SalesPlaybookAssistant
  },
  data() {
    return {
      customers: [],
      salesPlaybook: { visible: false, objectType: 'customer', objectId: null, sceneType: 'renewal' },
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
      importGovernanceDialogVisible: false,
      importGovernanceTab: 'preview',
      importPreviewLoading: false,
      mappingTemplateSaving: false,
      batchCleaningCustomers: false,
      selectedCustomerIds: [],
      importPreviewResult: null,
      importPreviewErrors: [],
      importMappingTemplates: [],
      importPreviewForm: {
        objectType: 'customer',
        content: '客户名称,联系人\n示例客户,张三'
      },
      mappingTemplateForm: {
        templateName: '默认客户模板',
        objectType: 'customer',
        mappingText: '{"客户名称":"name","联系人":"contactName"}'
      },
      duplicateCustomerDialogVisible: false,
      quickFollowDialogVisible: false,
      quickOpportunityDialogVisible: false,
      duplicateCustomerLoading: false,
      duplicateCustomerRule: 'name',
      duplicateCustomerGroups: [],
      mergingDuplicateCustomerValue: '',
      customerDialogVisible: false,
      customerDraftRetry: {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      },
      transferDialogVisible: false,
      detailDialogVisible: false,
      savingCustomer: false,
      transferringCustomer: false,
      contactsLoading: false,
      timelineLoading: false,
      savingContact: false,
      savingCommunication: false,
      savingBusinessRecord: false,
      ticketsLoading: false,
      successVisitsLoading: false,
      importingContacts: false,
      exportingContacts: false,
      deletingCustomerId: null,
      deletingContactId: null,
      editingCustomerId: null,
      transferCustomerId: null,
      transferCustomerName: '',
      editingContactId: null,
      customerDetail: null,
      customerContacts: [],
      customerBusinessRecords: [],
      customerCommunications: [],
      customerTickets: [],
      customerSuccessVisits: [],
      tenantMembers: [],
      objectSharingState: {
        items: [],
        loading: false,
        saving: false,
        removingId: null
      },
      objectSharingForm: {
        sharedUserId: null,
        permission: 'read'
      },
      attachmentUploadTarget: { objectType: 'customer', objectId: null },
      attachmentUploadError: '',
      objectAttachmentState: {
        customer: { items: [], loading: false, uploading: false, deletingId: null },
        contract: { items: [], loading: false, uploading: false, deletingId: null },
        ticket: { items: [], loading: false, uploading: false, deletingId: null },
        visit_checkin: { items: [], loading: false, uploading: false, deletingId: null },
        visit_result: { items: [], loading: false, uploading: false, deletingId: null }
      },
      customerGroupSummary: {},
      customerHierarchy: {},
      customerRelationships: [],
      contactRelationships: [],
      relationshipImportForm: {
        content: ''
      },
      relationshipImportLoading: false,
      relationshipImportErrors: [],
      createVisitPlanForm: {
        plannedAt: '',
        purpose: ''
      },
      visitPlanSaving: false,
      visitPlanDraftRetry: {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      },
      visitCheckinForm: {
        visitPlanId: null,
        locationText: '',
        remark: '',
        attachmentMeta: '[]'
      },
      visitCheckinSaving: false,
      visitCheckinDraftRetry: {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      },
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
        { label: '生命周期', value: 'lifecycle' },
        { label: '合并', value: 'merge' },
        { label: '备注', value: 'note' },
        { label: '沟通', value: 'communication' }
      ],
      communicationTypeOptions: [
        { label: '电话', value: 'phone' },
        { label: '邮件', value: 'email' },
        { label: '会议', value: 'meeting' },
        { label: 'IM', value: 'im' },
        { label: '其他', value: 'other' }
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
        industry: '',
        region: '',
        companySize: '',
        customerType: '',
        lifecycleStage: '',
        source: '',
        lastDealAt: '',
        healthStatus: '',
        ownerUserId: null
      },
      contactForm: {
        name: '',
        title: '',
        phone: '',
        email: '',
        decisionRole: '',
        decisionRelation: '',
        influenceLevel: '',
        keyContact: false,
        department: '',
        remark: '',
        primaryContact: false
      },
      communicationForm: {
        communicationType: 'phone',
        content: '',
        communicatedAt: ''
      },
      customerFollowDraftRetry: {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      },
      businessRecordForm: {
        recordName: '',
        amountCent: 0,
        recordStatus: 'active',
        startDate: '',
        endDate: '',
        opportunityId: null
      },
      ticketStatusUpdatingId: null,
      transferForm: {
        toOwnerUserId: null,
        reason: ''
      },
      customerRules: {
        name: [{ required: true, message: '请输入客户名称', trigger: 'blur' }],
        ownerUserId: [{ required: true, message: '请选择负责人', trigger: 'change' }]
      },
      contactRules: {
        name: [{ required: true, message: '请输入联系人姓名', trigger: 'blur' }],
        email: [{ type: 'email', message: '请输入正确的邮箱', trigger: 'blur' }]
      },
      communicationRules: {
        communicationType: [{ required: true, message: '请选择沟通类型', trigger: 'change' }],
        content: [{ required: true, message: '请输入沟通内容', trigger: 'blur' }],
        communicatedAt: [{ required: true, message: '请选择沟通时间', trigger: 'change' }]
      },
      businessRecordRules: {
        recordName: [{ required: true, message: '请输入记录名称', trigger: 'blur' }],
        recordStatus: [{ required: true, message: '请选择状态', trigger: 'change' }]
      },
      transferRules: {
        toOwnerUserId: [{ required: true, message: '请输入接收人ID', trigger: 'change' }],
        reason: [{ required: true, message: '请输入转移原因', trigger: 'blur' }]
      }
    }
  },
  async created() {
    await this.loadCustomers()
    await this.openRouteCustomerDetail()
  },
  methods: {
    // 从客户列表打开内容助手，客户可继续选择续约处理或工单关闭场景。
    openSalesPlaybook(customer) {
      this.salesPlaybook = {
        visible: true,
        objectType: 'customer',
        objectId: customer.id,
        sceneType: 'renewal'
      }
    },
    // 按服务端按钮权限摘要控制导出入口，导出权益和租户边界仍以后端校验为准。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions,
        this.$store.state.tenantCommercialEntitlements
      )
    },
    // 构造客户页移动端草稿公共作用域，避免不同租户、用户和客户之间串草稿。
    mobileDraftBaseScope(objectType, objectId) {
      const user = (this.$store && this.$store.state && this.$store.state.user) || {}
      const tenant = (this.$store && this.$store.state && this.$store.state.tenant) || {}
      return {
        tenantId: user.tenantId || tenant.id || tenant.name || 'tenant',
        userId: user.userId || user.id || user.username || 'user',
        objectType,
        objectId: objectId || 'new',
        sourcePage: this.$route ? this.$route.path : 'tenant-customers'
      }
    },
    // 生成客户基础资料草稿作用域，新增客户和编辑客户分开存放。
    customerDraftScope() {
      return this.mobileDraftBaseScope('customer', this.editingCustomerId || 'new')
    },
    // 打开客户表单时恢复本机草稿，默认字段仍以当前表单初始化结果为准。
    restoreCustomerDraftIfPresent() {
      const draft = restoreMobileFormDraft(this.customerDraftScope())
      if (draft && draft.payload) {
        this.customerForm = Object.assign({}, this.customerForm, draft.payload)
        this.$message.info('已恢复本机客户草稿')
      }
    },
    // 校验失败或提交失败时保存客户草稿，降低手机端切换页面后的输入丢失风险。
    saveCustomerDraft() {
      saveMobileFormDraft(this.customerDraftScope(), this.customerForm)
    },
    // 用户主动暂存客户资料草稿时保留当前弹窗，方便继续编辑。
    saveCustomerDraftManually() {
      this.saveCustomerDraft()
      this.$message.success('客户草稿已暂存')
    },
    // 客户保存成功或用户取消时清理当前客户表单草稿。
    clearCustomerDraft() {
      discardMobileFormDraft(this.customerDraftScope())
      this.customerDraftRetry = {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      }
    },
    // 用户放弃客户草稿时清理本地记录并关闭客户弹窗。
    discardCustomerDraft() {
      this.clearCustomerDraft()
      this.customerDialogVisible = false
      this.$message.info('客户草稿已放弃')
    },
    // 记录客户资料提交失败状态，草稿保留后可直接重试或放弃。
    registerCustomerDraftFailure(error) {
      this.saveCustomerDraft()
      this.customerDraftRetry = buildMobileDraftRetryState(error, '客户提交失败，草稿已保留')
    },
    // 重试客户资料提交时复用原保存入口，由后端重新校验权限、对象状态和必填字段。
    retrySubmitCustomerDraft() {
      this.customerDraftRetry.visible = false
      this.saveCustomer()
    },
    // 生成拜访草稿作用域，计划和签到按同一客户下的不同类型隔离。
    visitDraftScope(kind) {
      const customer = this.customerDetail || {}
      return this.mobileDraftBaseScope(`customer-visit-${kind || 'plan'}`, customer.id || 'new')
    },
    // 进入客户详情时恢复拜访计划或签到草稿，确保不同客户之间不串输入。
    restoreVisitDraftIfPresent(kind = 'plan') {
      const draft = restoreMobileFormDraft(this.visitDraftScope(kind))
      if (!draft || !draft.payload) {
        return
      }
      if (kind === 'checkin') {
        this.visitCheckinForm = Object.assign({}, this.visitCheckinForm, draft.payload)
      } else {
        this.createVisitPlanForm = Object.assign({}, this.createVisitPlanForm, draft.payload)
      }
      this.$message.info('已恢复本机拜访草稿')
    },
    // 拜访计划或签到未提交成功时保存草稿，等待后续重试流程接管。
    saveVisitDraft(kind = 'plan') {
      const payload = kind === 'checkin' ? this.visitCheckinForm : this.createVisitPlanForm
      saveMobileFormDraft(this.visitDraftScope(kind), payload)
    },
    // 用户主动暂存拜访计划草稿时不影响当前客户详情上下文。
    saveVisitPlanDraftManually() {
      this.saveVisitDraft('plan')
      this.$message.success('拜访计划草稿已暂存')
    },
    // 用户主动暂存拜访签到草稿时保留当前位置和备注输入。
    saveVisitCheckinDraftManually() {
      this.saveVisitDraft('checkin')
      this.$message.success('拜访签到草稿已暂存')
    },
    // 拜访提交成功或放弃草稿时清理对应拜访输入。
    clearVisitDraft(kind = 'plan') {
      discardMobileFormDraft(this.visitDraftScope(kind))
      const empty = {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      }
      if (kind === 'checkin') {
        this.visitCheckinDraftRetry = empty
      } else {
        this.visitPlanDraftRetry = empty
      }
    },
    // 用户放弃拜访计划草稿时清空计划输入并移除本地记录。
    discardVisitPlanDraft() {
      this.clearVisitDraft('plan')
      this.createVisitPlanForm = {
        plannedAt: '',
        purpose: ''
      }
      this.$message.info('拜访计划草稿已放弃')
    },
    // 用户放弃拜访签到草稿时清空签到输入并移除本地记录。
    discardVisitCheckinDraft() {
      this.clearVisitDraft('checkin')
      this.visitCheckinForm = {
        visitPlanId: null,
        locationText: '',
        remark: '',
        attachmentMeta: '[]'
      }
      this.$message.info('拜访签到草稿已放弃')
    },
    // 记录拜访计划提交失败状态，保留计划时间和目的用于后续重试。
    registerVisitPlanDraftFailure(error) {
      this.saveVisitDraft('plan')
      this.visitPlanDraftRetry = buildMobileDraftRetryState(error, '拜访计划提交失败，草稿已保留')
    },
    // 重试拜访计划提交时仍使用原接口，服务端继续校验客户归属和必填字段。
    retrySubmitVisitPlanDraft() {
      this.visitPlanDraftRetry.visible = false
      this.submitVisitPlan()
    },
    // 记录拜访签到提交失败状态，保留位置和备注以便移动端重试。
    registerVisitCheckinDraftFailure(error) {
      this.saveVisitDraft('checkin')
      this.visitCheckinDraftRetry = buildMobileDraftRetryState(error, '拜访签到提交失败，草稿已保留')
    },
    // 重试拜访签到提交时仍使用原接口，后端重新校验客户和拜访计划状态。
    retrySubmitVisitCheckinDraft() {
      this.visitCheckinDraftRetry.visible = false
      this.submitVisitCheckin()
    },
    // 生成客户沟通草稿作用域，一键跟进和详情沟通共用当前客户边界。
    customerFollowDraftScope() {
      const customer = this.customerDetail || {}
      return this.mobileDraftBaseScope('customer-follow', customer.id || 'new')
    },
    // 打开客户跟进输入时恢复沟通草稿，避免手机端补录长文本时丢失内容。
    restoreCustomerFollowDraftIfPresent() {
      const draft = restoreMobileFormDraft(this.customerFollowDraftScope())
      if (draft && draft.payload) {
        this.communicationForm = Object.assign({}, this.communicationForm, draft.payload)
        this.$message.info('已恢复本机客户跟进草稿')
      }
    },
    // 沟通记录未提交成功时保存草稿。
    saveCustomerFollowDraft() {
      saveMobileFormDraft(this.customerFollowDraftScope(), this.communicationForm)
    },
    // 用户主动暂存客户跟进草稿，长文本沟通内容可稍后继续填写。
    saveCustomerFollowDraftManually() {
      this.saveCustomerFollowDraft()
      this.$message.success('客户跟进草稿已暂存')
    },
    // 沟通记录提交成功后清理草稿。
    clearCustomerFollowDraft() {
      discardMobileFormDraft(this.customerFollowDraftScope())
      this.customerFollowDraftRetry = {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      }
    },
    // 用户放弃客户跟进草稿时清空沟通表单并关闭快捷入口。
    discardCustomerFollowDraft() {
      this.clearCustomerFollowDraft()
      this.communicationForm = {
        communicationType: 'phone',
        content: '',
        communicatedAt: this.defaultCommunicationTime()
      }
      this.quickFollowDialogVisible = false
      this.$message.info('客户跟进草稿已放弃')
    },
    // 记录客户沟通提交失败状态，提示权限、冲突或必填字段问题。
    registerCustomerFollowDraftFailure(error) {
      this.saveCustomerFollowDraft()
      this.customerFollowDraftRetry = buildMobileDraftRetryState(error, '客户跟进提交失败，草稿已保留')
    },
    // 重试客户沟通提交时复用原保存入口，由服务端重新校验客户状态和权限。
    retrySubmitCustomerFollowDraft() {
      this.customerFollowDraftRetry.visible = false
      this.saveCommunication()
    },
    // 客户筛选对象由父页面维护，子组件只上报字段变更，避免 prop 隐式写入。
    updateCustomerFilter({ key, value }) {
      this.filters = {
        ...this.filters,
        [key]: value
      }
    },
    // 客户转移表单由父页面提交，字段更新从转移组件回传。
    updateTransferFormField({ key, value }) {
      this.transferForm = {
        ...this.transferForm,
        [key]: value
      }
    },
    // 协作人表单由父页面提交，字段更新从协作组件回传。
    updateObjectSharingForm({ key, value }) {
      this.objectSharingForm = {
        ...this.objectSharingForm,
        [key]: value
      }
    },
    // 记录客户列表勾选项，批量清洗只提交当前页面已选客户编号。
    handleCustomerSelectionChange(rows) {
      this.selectedCustomerIds = (rows || []).map(row => row.id).filter(Boolean)
    },
    // 打开导入治理面板时加载当前对象类型模板，方便直接复用字段映射。
    async openImportGovernanceDialog() {
      this.importGovernanceDialogVisible = true
      await this.loadImportMappingTemplates()
    },
    // 加载字段映射模板列表，模板只能在当前租户和对象类型内复用。
    async loadImportMappingTemplates() {
      try {
        const response = await fetchTenantImportMappingTemplates({
          objectType: this.mappingTemplateForm.objectType
        })
        this.importMappingTemplates = response.data.data || []
      } catch (error) {
        this.importMappingTemplates = []
        this.showPlanLimitError(error, '字段映射模板加载失败')
      }
    },
    // 提交 CRM 导入预览，服务端只解析和校验 CSV，不会写入客户、联系人或商机。
    async submitImportPreview() {
      this.importPreviewLoading = true
      try {
        const response = await previewTenantCrmImport({
          objectType: this.importPreviewForm.objectType,
          content: this.importPreviewForm.content,
          fieldMapping: this.safeMappingTemplate()
        })
        this.importPreviewResult = response.data.data || {}
        this.importPreviewErrors = this.importPreviewResult.errors || []
        this.$message.success('导入预览已完成')
      } catch (error) {
        this.showPlanLimitError(error, '导入预览失败')
      } finally {
        this.importPreviewLoading = false
      }
    },
    // 保存字段映射模板，JSON 解析失败时在前端直接提示，避免提交无效模板。
    async saveImportMappingTemplate() {
      this.mappingTemplateSaving = true
      try {
        await saveTenantImportMappingTemplate({
          templateName: this.mappingTemplateForm.templateName,
          objectType: this.mappingTemplateForm.objectType,
          fieldMapping: this.safeMappingTemplate()
        })
        this.$message.success('字段映射模板已保存')
        await this.loadImportMappingTemplates()
      } catch (error) {
        this.showPlanLimitError(error, '字段映射模板保存失败')
      } finally {
        this.mappingTemplateSaving = false
      }
    },
    // 下载导入预览错误行，下载内容来自后端返回，避免前端自行拼接遗漏行号。
    async downloadImportErrors() {
      try {
        const response = await downloadTenantImportErrors({
          objectType: this.importPreviewForm.objectType,
          errors: this.importPreviewErrors
        })
        const data = response.data.data || {}
        downloadCsvFile(data.filename, data.content || '', 'import-errors.csv')
      } catch (error) {
        this.showPlanLimitError(error, '下载错误行失败')
      }
    },
    // 批量清洗客户脏数据，后端会逐条校验租户范围并返回清洗数量。
    async cleanSelectedCustomers() {
      this.batchCleaningCustomers = true
      try {
        const response = await batchCleanTenantCustomers({
          customerIds: this.selectedCustomerIds
        })
        const result = response.data.data || {}
        this.$message.success(`已清洗 ${result.cleanedCount || 0} 个客户`)
        await this.loadCustomers()
      } catch (error) {
        this.showPlanLimitError(error, '批量清洗失败')
      } finally {
        this.batchCleaningCustomers = false
      }
    },
    // 将字段映射 JSON 转为对象，空模板按空对象处理。
    safeMappingTemplate() {
      if (!this.mappingTemplateForm.mappingText) {
        return {}
      }
      try {
        return JSON.parse(this.mappingTemplateForm.mappingText)
      } catch (error) {
        this.$message.error('字段映射 JSON 格式错误')
        throw error
      }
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
        downloadCsvFile(data.filename, data.content, 'tenant-customers.csv')
        this.$message.success(`已导出 ${data.count} 条客户`)
      } catch (error) {
        this.showPlanLimitError(error, '客户导出失败')
      } finally {
        this.exporting = false
      }
    },
    // 打开重复客户治理弹窗，识别范围由后端按当前租户收敛。
    async openDuplicateCustomerDialog() {
      this.duplicateCustomerDialogVisible = true
      await this.loadDuplicateCustomers()
    },
    // 加载疑似重复客户候选组，规则值由后端白名单再次校验。
    async loadDuplicateCustomers() {
      this.duplicateCustomerLoading = true
      try {
        const response = await fetchTenantCustomerDuplicates({
          duplicateRule: this.duplicateCustomerRule
        })
        const data = response.data.data || {}
        this.duplicateCustomerGroups = data.groups || []
      } catch (error) {
        this.duplicateCustomerGroups = []
        this.$message.error('重复客户识别失败')
      } finally {
        this.duplicateCustomerLoading = false
      }
    },
    // 以候选组第一条作为主客户执行合并，具体迁移和审计由后端服务完成。
    async submitMergeCustomerGroup(group) {
      const customers = group.customers || []
      if (customers.length < 2) {
        this.$message.warning('至少需要两个重复客户')
        return
      }
      const masterCustomer = customers[0]
      const mergedCustomerIds = customers.slice(1).map(customer => customer.id)
      try {
        await this.$confirm(`确认将 ${mergedCustomerIds.length} 个重复客户合并到 ${masterCustomer.name}？`, '合并重复客户', {
          type: 'warning'
        })
      } catch (error) {
        return
      }
      this.mergingDuplicateCustomerValue = group.duplicateValue
      try {
        await mergeTenantCustomers({
          masterCustomerId: masterCustomer.id,
          mergedCustomerIds,
          duplicateType: group.duplicateType || this.duplicateCustomerRule
        })
        this.$message.success('重复客户已合并')
        await Promise.all([
          this.loadCustomers(),
          this.loadDuplicateCustomers()
        ])
      } catch (error) {
        this.$message.error('重复客户合并失败')
      } finally {
        this.mergingDuplicateCustomerValue = ''
      }
    },
    // 打开新增弹窗，联系人字段会随客户一起提交到后端 contactName。
    openCreateDialog() {
      this.editingCustomerId = null
      this.customerForm = {
        name: '',
        contactName: '',
        priority: 'normal',
        industry: '',
        region: '',
        companySize: '',
        customerType: '',
        lifecycleStage: '',
        source: '',
        lastDealAt: '',
        healthStatus: '',
        ownerUserId: null
      }
      this.customerDialogVisible = true
      this.restoreCustomerDraftIfPresent()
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
        industry: customer.industry || '',
        region: customer.region || '',
        companySize: customer.companySize || '',
        customerType: customer.customerType || '',
        lifecycleStage: customer.lifecycleStage || '',
        source: customer.source || '',
        lastDealAt: customer.lastDealAt || '',
        healthStatus: customer.healthStatus || '',
        ownerUserId: customer.ownerUserId || null
      }
      this.customerDialogVisible = true
      this.restoreCustomerDraftIfPresent()
      this.$nextTick(() => {
        if (this.$refs.customerForm) {
          this.$refs.customerForm.clearValidate()
        }
      })
    },
    // 保存客户时复用同一表单，新建和编辑都提交 contactName。
    async saveCustomer() {
      try {
        await this.$refs.customerForm.validate()
      } catch (error) {
        this.registerCustomerDraftFailure({
          response: { status: 422, data: { message: '必填字段缺失' } }
        })
        return
      }
      this.savingCustomer = true
      try {
        const payload = {
          name: this.customerForm.name,
          contactName: this.customerForm.contactName || null,
          priority: this.customerForm.priority || 'normal',
          industry: this.customerForm.industry || null,
          region: this.customerForm.region || null,
          companySize: this.customerForm.companySize || null,
          customerType: this.customerForm.customerType || null,
          lifecycleStage: this.customerForm.lifecycleStage || null,
          source: this.customerForm.source || null,
          lastDealAt: this.customerForm.lastDealAt || null,
          healthStatus: this.customerForm.healthStatus || null,
          ownerUserId: this.customerForm.ownerUserId
        }
        if (this.editingCustomerId) {
          await updateTenantCustomer(this.editingCustomerId, payload)
          this.$message.success('客户已更新')
        } else {
          await createTenantCustomer(payload)
          this.$message.success('客户已新增')
        }
        this.clearCustomerDraft()
        this.customerDialogVisible = false
        await this.loadCustomers()
      } catch (error) {
        this.registerCustomerDraftFailure(error)
        this.showPlanLimitError(error, this.editingCustomerId ? '客户更新失败' : '客户新增失败')
      } finally {
        this.savingCustomer = false
      }
    },
    // 打开客户转移弹窗，交接原因和接收人由独立接口提交，避免混入普通客户编辑。
    openTransferDialog(customer) {
      this.transferCustomerId = customer.id
      this.transferCustomerName = customer.name || ''
      this.transferForm = {
        toOwnerUserId: null,
        reason: ''
      }
      this.transferDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.transferActions) {
          this.$refs.transferActions.clearValidate()
        }
      })
    },
    // 提交客户转移后刷新列表和已打开的客户详情，让负责人历史及时进入客户 360 和时间线。
    async submitTransferCustomer() {
      if (!this.transferCustomerId) {
        this.$message.error('请先选择客户')
        return
      }
      this.transferringCustomer = true
      try {
        await transferTenantCustomer(this.transferCustomerId, this.transferForm)
        this.$message.success('客户已转移')
        this.transferDialogVisible = false
        await this.loadCustomers()
        if (this.customerDetail && this.customerDetail.id === this.transferCustomerId) {
          await this.showCustomerDetail({ id: this.transferCustomerId })
        }
      } catch (error) {
        this.showPlanLimitError(error, '客户转移失败')
      } finally {
        this.transferringCustomer = false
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
          this.customerBusinessRecords = []
          this.customerCommunications = []
          this.customerTickets = []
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
    // 读取当前租户客户详情；详情主数据和附属区块分开处理，避免辅助接口失败拖垮弹窗。
    async showCustomerDetail(customer) {
      let response
      try {
        response = await fetchTenantCustomerDetail(customer.id)
      } catch (error) {
        this.$message.error(this.extractErrorMessage(error, '客户详情加载失败'))
        return
      }
      this.customerDetail = response.data.data
      this.customerContacts = []
      this.customerBusinessRecords = []
      this.customerCommunications = []
      this.customerTickets = []
      this.customerSuccessVisits = []
      this.customerGroupSummary = {}
      this.customerHierarchy = {}
      this.customerRelationships = []
      this.contactRelationships = []
      this.customerTimeline = []
      this.objectSharingState.items = []
      this.objectSharingForm = { sharedUserId: null, permission: 'read' }
      this.resetObjectAttachmentState()
      this.timelineTypeFilter = 'all'
      this.resetContactForm()
      this.createVisitPlanForm = {
        plannedAt: '',
        purpose: ''
      }
      this.visitCheckinForm = {
        visitPlanId: null,
        locationText: '',
        remark: '',
        attachmentMeta: '[]'
      }
      this.restoreVisitDraftIfPresent('plan')
      this.restoreVisitDraftIfPresent('checkin')
      this.restoreCustomerFollowDraftIfPresent()
      this.detailDialogVisible = true
      Promise.allSettled([
        this.loadCustomerContacts(),
        this.loadCustomerBusinessRecords(),
        this.loadCustomerCommunications(),
        this.loadCustomerTickets(),
        this.loadCustomerSuccessVisits(),
        this.loadCustomerTimeline(),
        this.loadCustomerRelationships(),
        this.loadObjectSharings(),
        this.loadTenantMembersForSharing(),
        this.loadCustomerAttachmentLanes(true)
      ])
    },
    // 从线索转化后的连续动作进入时，按路由客户编号直接打开客户详情和联系人维护区。
    async openRouteCustomerDetail() {
      const customerId = this.$route.query.customerId
      if (!customerId) {
        return
      }
      await this.showCustomerDetail({ id: customerId })
    },
    // 加载当前租户成员作为协作候选，候选失败不影响客户详情查看。
    async loadTenantMembersForSharing() {
      if (this.tenantMembers.length) {
        return
      }
      try {
        const response = await fetchTenantMembers()
        this.tenantMembers = response.data.data || []
      } catch (error) {
        this.tenantMembers = []
      }
    },
    // 查询当前客户协作人，后端会按当前租户和对象编号过滤。
    async loadObjectSharings() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      this.objectSharingState.loading = true
      try {
        const response = await listTenantObjectSharings('customer', this.customerDetail.id)
        this.objectSharingState.items = response.data.data || []
      } catch (error) {
        this.objectSharingState.items = []
      } finally {
        this.objectSharingState.loading = false
      }
    },
    // 新增客户协作人，权限枚举只来自页面控件，后端再次校验成员租户归属。
    async submitObjectSharing() {
      if (!this.customerDetail || !this.customerDetail.id || !this.objectSharingForm.sharedUserId) {
        this.$message.warning('请选择协作成员')
        return
      }
      this.objectSharingState.saving = true
      try {
        await addTenantObjectSharing('customer', this.customerDetail.id, this.objectSharingForm)
        this.objectSharingForm = { sharedUserId: null, permission: 'read' }
        await this.loadObjectSharings()
        this.$message.success('协作人已添加')
      } catch (error) {
        this.$message.error(this.extractErrorMessage(error, '协作人添加失败'))
      } finally {
        this.objectSharingState.saving = false
      }
    },
    // 移除客户协作人，服务端保留停用记录和高风险审计。
    async removeObjectSharing(sharing) {
      if (!this.customerDetail || !this.customerDetail.id || !sharing || !sharing.id) {
        return
      }
      this.objectSharingState.removingId = sharing.id
      try {
        await removeTenantObjectSharing('customer', this.customerDetail.id, sharing.id)
        await this.loadObjectSharings()
        this.$message.success('协作人已移除')
      } catch (error) {
        this.$message.error(this.extractErrorMessage(error, '协作人移除失败'))
      } finally {
        this.objectSharingState.removingId = null
      }
    },
    sharingMemberName(userId) {
      const member = this.tenantMembers.find(item => String(item.userId || item.id) === String(userId))
      return member ? (member.displayName || member.username || member.name || `成员 ${userId}`) : `成员 ${userId}`
    },
    sharingPermissionLabel(permission) {
      return { read: '只读', follow: '跟进', edit: '编辑' }[permission] || permission || '-'
    },
    // 加载客户集团层级、关系图谱和联系人决策链，详情页只展示当前客户范围内的站内关系。
    async loadCustomerRelationships() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      try {
        const [groupSummaryResponse, hierarchyResponse, relationshipResponse, contactRelationshipResponse] = await Promise.all([
          fetchTenantCustomerGroupSummary(this.customerDetail.id),
          fetchTenantCustomerHierarchy(this.customerDetail.id),
          fetchTenantCustomerRelationships(this.customerDetail.id),
          fetchTenantContactRelationships(this.customerDetail.id)
        ])
        this.customerGroupSummary = groupSummaryResponse.data.data || {}
        this.customerHierarchy = hierarchyResponse.data.data || {}
        this.customerRelationships = relationshipResponse.data.data || []
        this.contactRelationships = contactRelationshipResponse.data.data || []
      } catch (error) {
        this.customerGroupSummary = {}
        this.customerHierarchy = {}
        this.customerRelationships = []
        this.contactRelationships = []
      }
    },
    // 清空业务资料状态，避免切换客户后展示上一位客户的附件列表或上传错误。
    resetObjectAttachmentState() {
      Object.keys(this.objectAttachmentState).forEach(type => {
        this.objectAttachmentState[type] = { items: [], loading: false, uploading: false, deletingId: null }
      })
      this.attachmentUploadTarget = { objectType: 'customer', objectId: null }
      this.attachmentUploadError = ''
      if (this.$refs.attachmentFileInput) {
        this.$refs.attachmentFileInput.value = ''
      }
    },
    // 客户详情打开后批量加载客户、首个合同、首个工单和拜访资料附件。
    async loadCustomerAttachmentLanes(silent) {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      await Promise.all([
        this.loadObjectAttachments('customer', this.customerDetail.id, silent),
        this.loadObjectAttachments('contract', this.attachmentObjectId('contract'), silent),
        this.loadObjectAttachments('ticket', this.attachmentObjectId('ticket'), silent),
        this.loadObjectAttachments('visit_checkin', this.attachmentObjectId('visit_checkin'), silent),
        this.loadObjectAttachments('visit_result', this.attachmentObjectId('visit_result'), silent)
      ])
    },
    // 按对象类型解析详情页当前可展示的业务对象编号，没有对象时跳过接口请求。
    attachmentObjectId(objectType) {
      if (!this.customerDetail) {
        return null
      }
      if (objectType === 'customer') {
        return this.customerDetail.id
      }
      if (objectType === 'contract') {
        const contract = (this.customerDetail.contracts || [])[0]
        return contract ? contract.id : null
      }
      if (objectType === 'ticket') {
        const ticket = (this.customerTickets || this.customerDetail.tickets || [])[0]
        return ticket ? ticket.id : null
      }
      if (objectType === 'visit_checkin') {
        const visit = (this.customerDetail.visitCheckins || this.customerDetail.successVisits || [])[0]
        return visit ? visit.id : null
      }
      if (objectType === 'visit_result') {
        const visit = (this.customerDetail.successVisits || [])[0]
        return visit ? visit.id : null
      }
      return null
    },
    // 查询任意业务对象附件，服务端负责按租户、对象和当前角色重新鉴权。
    async loadObjectAttachments(objectType, objectId, silent) {
      if (!objectId || !this.objectAttachmentState[objectType]) {
        return
      }
      this.objectAttachmentState[objectType].loading = true
      try {
        const response = await fetchTenantAttachments(objectType, objectId)
        this.objectAttachmentState[objectType].items = response.data.data || []
        if (objectType === 'customer' && this.customerDetail) {
          this.$set(this.customerDetail, 'attachments', this.objectAttachmentState[objectType].items)
        }
      } catch (error) {
        this.objectAttachmentState[objectType].items = []
        if (!silent) {
          this.$message.error('附件列表加载失败')
        }
      } finally {
        this.objectAttachmentState[objectType].loading = false
      }
    },
    // 打开浏览器原生文件选择器，文件路径不会进入前端状态或上传参数。
    triggerObjectAttachmentPicker(objectType, objectId) {
      if (!objectId || !this.objectAttachmentState[objectType]) {
        this.attachmentUploadError = '请先选择可上传的业务对象'
        return
      }
      this.attachmentUploadError = ''
      this.attachmentUploadTarget = { objectType, objectId }
      if (this.$refs.attachmentFileInput) {
        this.$refs.attachmentFileInput.click()
      }
    },
    // 文件选择后立即上传 multipart 文件流，避免把二进制内容序列化进 JSON。
    async handleObjectAttachmentFileChange(event) {
      const file = event && event.target && event.target.files ? event.target.files[0] : null
      if (!file) {
        return
      }
      const target = this.attachmentUploadTarget || {}
      await this.submitObjectAttachmentUpload(target.objectType, target.objectId, file)
      event.target.value = ''
    },
    // 上传业务资料，服务端负责生成内部存储键并执行对象范围鉴权。
    async submitObjectAttachmentUpload(objectType, objectId) {
      const file = arguments[2]
      if (!objectId || !this.objectAttachmentState[objectType]) {
        this.attachmentUploadError = '请先选择可上传的业务对象'
        return
      }
      if (!file || !file.name) {
        this.attachmentUploadError = '请选择要上传的文件'
        return
      }
      const contentType = file.type || this.inferAttachmentContentType(file.name)
      if (!contentType) {
        this.attachmentUploadError = '无法识别文件类型，请选择 PDF、图片、Word、Excel 或文本文件'
        return
      }
      this.attachmentUploadError = ''
      this.objectAttachmentState[objectType].uploading = true
      try {
        await uploadTenantAttachment(objectType, objectId, {
          file
        })
        this.$message.success('附件已上传')
        await this.loadObjectAttachments(objectType, objectId)
      } catch (error) {
        this.attachmentUploadError = buildPlanLimitMessageFromError(error, '附件上传失败')
      } finally {
        this.objectAttachmentState[objectType].uploading = false
      }
    },
    // 部分浏览器对 Office 文件不返回 MIME 类型，按后端白名单扩展名补齐。
    inferAttachmentContentType(fileName) {
      const extension = String(fileName || '').split('.').pop().toLowerCase()
      const types = {
        pdf: 'application/pdf',
        jpg: 'image/jpeg',
        jpeg: 'image/jpeg',
        png: 'image/png',
        txt: 'text/plain',
        doc: 'application/msword',
        docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
        xls: 'application/vnd.ms-excel',
        xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
      }
      return types[extension] || ''
    },
    // 下载业务资料时直接消费后端二进制响应，不使用公开静态地址。
    async downloadObjectAttachment(objectType, objectId, attachment) {
      if (!objectId || !attachment || !attachment.id) {
        return
      }
      try {
        const response = await downloadTenantAttachment(objectType, objectId, attachment.id)
        this.downloadAttachmentBlob(attachment.fileName || 'attachment.bin', response.data)
      } catch (error) {
        this.$message.error('附件下载失败')
      }
    },
    // 删除业务资料只触发后端软删除，物理文件由后端清理服务按保留期处理。
    async deleteObjectAttachment(objectType, objectId, attachment) {
      if (!objectId || !attachment || !attachment.id) {
        return
      }
      this.objectAttachmentState[objectType].deletingId = attachment.id
      try {
        await deleteTenantAttachment(objectType, objectId, attachment.id)
        this.$message.success('附件已删除')
        await this.loadObjectAttachments(objectType, objectId)
      } catch (error) {
        this.$message.error('附件删除失败')
      } finally {
        this.objectAttachmentState[objectType].deletingId = null
      }
    },
    // 将后端二进制响应转为浏览器下载，避免页面展示文件路径。
    downloadAttachmentBlob(fileName, blob) {
      const payload = blob instanceof Blob ? blob : new Blob([blob || ''])
      const link = document.createElement('a')
      const url = window.URL.createObjectURL(payload)
      link.href = url
      link.download = fileName
      link.click()
      window.URL.revokeObjectURL(url)
    },
    // 附件大小以短格式展示，移动端下减少文件行宽度压力。
    formatAttachmentSize(fileSize) {
      const size = Number(fileSize || 0)
      if (size >= 1024 * 1024) {
        return `${(size / 1024 / 1024).toFixed(1)} MB`
      }
      if (size >= 1024) {
        return `${(size / 1024).toFixed(1)} KB`
      }
      return `${size} B`
    },
    // 预览客户关系导入内容，错误行先停留在前端便于下载。
    async previewRelationshipImport() {
      this.relationshipImportLoading = true
      try {
        const response = await previewTenantCustomerRelationshipImport(this.relationshipImportForm.content)
        const result = response.data.data || {}
        this.relationshipImportErrors = result.errorRows || []
        this.$message.info(`可导入 ${result.validCount || 0} 行，错误 ${result.errorCount || 0} 行`)
      } catch (error) {
        this.$message.error('关系导入预览失败')
      } finally {
        this.relationshipImportLoading = false
      }
    },
    // 确认导入客户关系，成功后刷新集团层级和关系图谱。
    async submitRelationshipImport() {
      this.relationshipImportLoading = true
      try {
        await importTenantCustomerRelationships(this.relationshipImportForm.content)
        this.$message.success('客户关系已导入')
        await this.loadCustomerRelationships()
      } catch (error) {
        this.$message.error('客户关系导入失败')
      } finally {
        this.relationshipImportLoading = false
      }
    },
    // 下载客户关系导入错误行，错误内容由后端按预览口径重新生成。
    async downloadRelationshipImportErrors() {
      const response = await downloadTenantCustomerRelationshipImportErrors(this.relationshipImportForm.content)
      const data = response.data.data || {}
      downloadCsvFile(data.fileName || 'customer-relationship-import-errors.csv', data.content || '')
    },
    // 从客户详情创建拜访计划，计划归属由后端按当前客户和租户校验。
    async submitVisitPlan() {
      if (!this.customerDetail || !this.createVisitPlanForm.plannedAt || !this.createVisitPlanForm.purpose) {
        this.registerVisitPlanDraftFailure({
          response: { status: 422, data: { message: '拜访时间和目的不能为空' } }
        })
        this.$message.warning('请填写拜访时间和目的')
        return
      }
      this.visitPlanSaving = true
      try {
        await createTenantVisitPlan({
          customerId: this.customerDetail.id,
          plannedAt: this.createVisitPlanForm.plannedAt,
          purpose: this.createVisitPlanForm.purpose
        })
        this.clearVisitDraft('plan')
        this.$message.success('拜访计划已创建')
      } catch (error) {
        this.registerVisitPlanDraftFailure(error)
        this.$message.error(this.visitPlanDraftRetry.message)
      } finally {
        this.visitPlanSaving = false
      }
    },
    // 客户详情内快速签到，适合补录已到访记录。
    async submitVisitCheckin() {
      if (!this.customerDetail || !this.visitCheckinForm.locationText) {
        this.registerVisitCheckinDraftFailure({
          response: { status: 422, data: { message: '签到位置不能为空' } }
        })
        this.$message.warning('请填写签到位置')
        return
      }
      this.visitCheckinSaving = true
      try {
        await createTenantVisitCheckin({
          customerId: this.customerDetail.id,
          visitPlanId: this.visitCheckinForm.visitPlanId || this.customerDetail.id,
          locationText: this.visitCheckinForm.locationText,
          remark: this.visitCheckinForm.remark,
          attachmentMeta: this.visitCheckinForm.attachmentMeta
        })
        this.clearVisitDraft('checkin')
        this.$message.success('拜访签到已记录')
      } catch (error) {
        this.registerVisitCheckinDraftFailure(error)
        this.$message.error(this.visitCheckinDraftRetry.message)
      } finally {
        this.visitCheckinSaving = false
      }
    },
    // 一键跟进沿用客户沟通表单，避免在客户 360 中重复维护另一套跟进输入。
    openQuickFollowDialog() {
      this.quickFollowDialogVisible = true
      this.communicationForm = {
        communicationType: 'phone',
        content: '',
        communicatedAt: this.defaultCommunicationTime()
      }
      this.restoreCustomerFollowDraftIfPresent()
      this.$nextTick(() => {
        if (this.$refs.communicationFormRef) {
          this.$refs.communicationFormRef.clearValidate()
        }
      })
    },
    // 一键商机跳转到商机页并携带客户编号，商机页负责后续创建表单。
    openQuickOpportunityDialog() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      this.quickOpportunityDialogVisible = true
      this.$router.push({
        path: '/tenant/crm/opportunities',
        query: {
          createOpportunity: '1',
          customerId: this.customerDetail.id,
          customerName: this.customerDetail.name || ''
        }
      })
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
        downloadCsvFile(data.filename, data.content, 'tenant-customer-contacts.csv')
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
        decisionRole: '',
        decisionRelation: '',
        influenceLevel: '',
        keyContact: false,
        department: '',
        remark: '',
        primaryContact: false
      }
      this.communicationForm = {
        communicationType: 'phone',
        content: '',
        communicatedAt: this.defaultCommunicationTime()
      }
      this.resetBusinessRecordForm()
      this.$nextTick(() => {
        if (this.$refs.contactForm) {
          this.$refs.contactForm.clearValidate()
        }
      })
    },
    // 加载当前客户工单，独立请求便于详情弹窗内刷新服务风险状态。
    async loadCustomerTickets() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      this.ticketsLoading = true
      try {
        const response = await fetchTenantCustomerTickets(this.customerDetail.id)
        this.customerTickets = response.data.data || []
        this.$set(this.customerDetail, 'tickets', this.customerTickets)
      } catch (error) {
        this.customerTickets = []
        this.$message.error('工单列表加载失败')
      } finally {
        this.ticketsLoading = false
      }
    },
    // 加载客户成功回访记录，详情页只展示站内回访和满意度趋势。
    async loadCustomerSuccessVisits() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      this.successVisitsLoading = true
      try {
        const response = await fetchTenantCustomerSuccessVisits(this.customerDetail.id)
        this.customerSuccessVisits = response.data.data || []
        this.$set(this.customerDetail, 'successVisits', this.customerSuccessVisits)
      } catch (error) {
        this.customerSuccessVisits = []
        this.$message.error('回访列表加载失败')
      } finally {
        this.successVisitsLoading = false
      }
    },
    // 关闭客户工单仅改变站内状态，后端负责校验工单和当前租户的归属关系。
    async closeCustomerTicket(row) {
      this.ticketStatusUpdatingId = row.id
      try {
        await updateTenantTicketStatus(row.id, { status: 'closed', content: '客户详情关闭工单' })
        this.$message.success('工单已关闭')
        await this.loadCustomerTickets()
      } catch (error) {
        this.$message.error('工单关闭失败')
      } finally {
        this.ticketStatusUpdatingId = null
      }
    },
    // 重置业务记录表单，避免切换客户后沿用上一位客户的合同输入。
    resetBusinessRecordForm() {
      this.businessRecordForm = {
        recordName: '',
        amountCent: 0,
        recordStatus: 'active',
        startDate: '',
        endDate: '',
        opportunityId: null
      }
      this.$nextTick(() => {
        if (this.$refs.businessRecordFormRef) {
          this.$refs.businessRecordFormRef.clearValidate()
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
        decisionRole: contact.decisionRole || '',
        decisionRelation: contact.decisionRelation || '',
        influenceLevel: contact.influenceLevel || '',
        keyContact: Boolean(contact.keyContact),
        department: contact.department || '',
        remark: contact.remark || '',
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
        customer_lifecycle_changed: 'lifecycle',
        customer_merged: 'merge',
        customer_note: 'note',
        customer_communication: 'communication'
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
        customer_lifecycle_changed: 'warning',
        customer_merged: 'danger',
        customer_note: 'warning',
        customer_communication: 'primary'
      }
      return types[type] || 'info'
    },
    // 展示套餐限制或普通业务错误，容量和导出次数触达时给出升级方向。
    showPlanLimitError(error, fallback) {
      this.$message.error(buildPlanLimitMessageFromError(error, fallback))
    },
    // 提取后端业务错误，客户详情失败时给出可定位原因而不是固定兜底文案。
    extractErrorMessage(error, fallback) {
      return (error && error.response && error.response.data && error.response.data.message) || fallback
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
    // 汇总客户画像关键字段，详情页和后续客户 360 分区可复用同一展示口径。
    customerProfileSummary(customer) {
      if (!customer) {
        return '-'
      }
      return [
        customer.industry,
        customer.region,
        customer.companySize,
        this.customerTypeLabel(customer.customerType),
        this.customerLifecycleLabel(customer.lifecycleStage),
        this.customerHealthLabel(customer.healthStatus)
      ].filter(item => item && item !== '-').join(' · ') || '-'
    },
    customerTypeLabel(type) {
      const labels = {
        enterprise: '企业客户',
        strategic: '战略客户',
        channel: '渠道客户',
        individual: '个人客户'
      }
      return labels[type] || '-'
    },
    customerLifecycleLabel(stage) {
      const labels = {
        prospect: '潜在客户',
        active: '活跃客户',
        dormant: '沉默客户',
        risk: '流失风险',
        lost: '已流失',
        won: '已成交客户'
      }
      return labels[stage] || '-'
    },
    customerHealthLabel(status) {
      const labels = {
        healthy: '健康',
        watch: '关注',
        risk: '风险',
        unknown: '未知'
      }
      return labels[status] || '-'
    },
    customerHealthTagType(status) {
      if (status === 'healthy') {
        return 'success'
      }
      if (status === 'watch') {
        return 'warning'
      }
      if (status === 'risk') {
        return 'danger'
      }
      return 'info'
    },
    contactDecisionRoleLabel(role) {
      const labels = {
        decision_maker: '决策人',
        influencer: '影响人',
        user: '使用人',
        gatekeeper: '把关人'
      }
      return labels[role] || '-'
    },
    contactInfluenceLabel(level) {
      const labels = {
        high: '高',
        medium: '中',
        low: '低'
      }
      return labels[level] || '-'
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
    // 加载客户沟通记录，沟通记录同时由后端聚合进客户时间线。
    async loadCustomerCommunications() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      try {
        const response = await fetchTenantCustomerCommunications(this.customerDetail.id)
        this.customerCommunications = response.data.data || []
      } catch (error) {
        this.customerCommunications = []
        this.$message.error('沟通记录加载失败')
      }
    },
    // 加载当前客户业务记录，合同或服务记录只能来自当前租户当前客户。
    async loadCustomerBusinessRecords() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      try {
        const response = await fetchTenantCustomerBusinessRecords(this.customerDetail.id)
        this.customerBusinessRecords = response.data.data || []
      } catch (error) {
        this.customerBusinessRecords = []
        this.$message.error('业务记录加载失败')
      }
    },
    // 新增客户业务记录后刷新客户详情业务记录列表。
    async saveBusinessRecord() {
      if (!this.customerDetail || !this.customerDetail.id) {
        this.$message.error('请先选择客户')
        return
      }
      await this.$refs.businessRecordFormRef.validate()
      this.savingBusinessRecord = true
      try {
        await createTenantCustomerBusinessRecord(this.customerDetail.id, this.businessRecordForm)
        this.$message.success('业务记录已新增')
        this.resetBusinessRecordForm()
        await this.loadCustomerBusinessRecords()
      } catch (error) {
        this.showPlanLimitError(error, '业务记录新增失败')
      } finally {
        this.savingBusinessRecord = false
      }
    },
    // 新增客户沟通记录，客户、租户和记录人均由服务端登录态校验。
    async saveCommunication() {
      if (!this.customerDetail || !this.customerDetail.id) {
        return
      }
      try {
        await this.$refs.communicationFormRef.validate()
      } catch (error) {
        this.registerCustomerFollowDraftFailure({
          response: { status: 422, data: { message: '沟通内容或类型不能为空' } }
        })
        return
      }
      this.savingCommunication = true
      try {
        await createTenantCustomerCommunication(this.customerDetail.id, this.communicationForm)
        this.clearCustomerFollowDraft()
        this.$message.success('沟通记录已新增')
        this.communicationForm = {
          communicationType: 'phone',
          content: '',
          communicatedAt: this.defaultCommunicationTime()
        }
        await Promise.all([
          this.loadCustomerCommunications(),
          this.loadCustomerTimeline()
        ])
      } catch (error) {
        this.registerCustomerFollowDraftFailure(error)
        this.$message.error(this.customerFollowDraftRetry.message)
      } finally {
        this.savingCommunication = false
      }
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
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
    },
    communicationTypeLabel(type) {
      const labels = {
        phone: '电话',
        email: '邮件',
        meeting: '会议',
        im: 'IM',
        other: '其他'
      }
      return labels[type] || '其他'
    },
    // 工单状态文案保持与后端枚举一致，便于客户详情快速识别未关闭工单。
    ticketStatusText(status) {
      const labels = {
        open: '待处理',
        processing: '处理中',
        resolved: '已解决',
        closed: '已关闭'
      }
      return labels[status] || '待处理'
    },
    // 工单状态标签突出待处理和处理中记录，帮助销售优先处理服务风险。
    ticketStatusTagType(status) {
      if (status === 'resolved' || status === 'closed') {
        return 'success'
      }
      if (status === 'processing') {
        return 'warning'
      }
      return 'danger'
    },
    ticketPriorityText(priority) {
      const labels = {
        low: '低',
        normal: '普通',
        high: '高',
        urgent: '紧急'
      }
      return labels[priority] || '普通'
    },
    ticketPriorityTagType(priority) {
      if (priority === 'urgent') {
        return 'danger'
      }
      if (priority === 'high') {
        return 'warning'
      }
      return 'info'
    },
    defaultCommunicationTime() {
      return this.formatDateTimeValue(new Date())
    },
    formatDateTimeValue(date) {
      const pad = value => String(value).padStart(2, '0')
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
    }
  },
  computed: {
    customerDialogTitle() {
      return this.editingCustomerId ? '编辑客户' : '新增客户'
    },
    contactSubmitText() {
      return this.editingContactId ? '保存联系人' : '新增联系人'
    },
    importPreviewSummaryText() {
      const result = this.importPreviewResult || {}
      return `新增 ${result.newCount || 0} 条，冲突 ${result.conflictCount || 0} 条，错误 ${result.errorCount || 0} 条`
    },
    attachmentLanes() {
      return [
        { key: 'customer', label: '客户资料', objectId: this.attachmentObjectId('customer') },
        { key: 'contract', label: '合同资料', objectId: this.attachmentObjectId('contract') },
        { key: 'ticket', label: '工单资料', objectId: this.attachmentObjectId('ticket') },
        { key: 'visit_checkin', label: '拜访签到资料', objectId: this.attachmentObjectId('visit_checkin') },
        { key: 'visit_result', label: '拜访结果资料', objectId: this.attachmentObjectId('visit_result') }
      ]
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
/deep/ .customer-detail-drawer .el-drawer__body {
  overflow-y: auto;
  padding: 0 20px 24px;
}

/deep/ .customer-detail-drawer .el-drawer__header {
  margin-bottom: 12px;
  padding: 18px 20px 0;
}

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

.customer-360-panel {
  margin-top: 16px;
}

.customer-360-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 12px;
}

.customer-360-grid div,
.customer-360-section {
  padding: 10px 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.customer-360-grid span,
.customer-360-section span {
  display: block;
  color: #64748b;
  font-size: 12px;
}

.customer-360-grid strong {
  display: block;
  margin-top: 5px;
  color: #111827;
  font-size: 18px;
}

.customer-360-sections {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.customer-relationship-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin-top: 16px;
}

.customer-relationship-actions {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-top: 10px;
}

.attachment-workspace {
  margin-top: 16px;
}

.object-sharing-panel {
  margin-top: 12px;
}

.object-sharing-form {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
}

.sharing-permission-select {
  width: 96px;
}

.object-sharing-list {
  border: 1px solid #ebeef5;
  border-radius: 4px;
}

.object-sharing-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto auto;
  gap: 8px;
  align-items: center;
  padding: 8px 10px;
  border-bottom: 1px solid #ebeef5;
}

.object-sharing-row:last-child {
  border-bottom: 0;
}

.attachment-upload-bar {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.attachment-file-input {
  display: none;
}

.attachment-upload-hint {
  color: #64748b;
  font-size: 12px;
}

.attachment-error {
  margin-top: 8px;
}

.attachment-lanes {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 10px;
}

.attachment-lane {
  min-width: 0;
  padding: 10px 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.attachment-lane-head,
.attachment-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.attachment-list {
  display: grid;
  gap: 8px;
}

.attachment-row {
  min-height: 32px;
  font-size: 12px;
  color: #64748b;
}

.attachment-row-name {
  min-width: 0;
  flex: 1;
  color: #111827;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.attachment-empty {
  color: #94a3b8;
  font-size: 12px;
}

.customer-360-section strong {
  display: block;
  margin-bottom: 5px;
  color: #111827;
  font-size: 13px;
}

.communication-panel {
  margin-top: 16px;
}

.communication-form {
  margin-top: 12px;
}

.search-input {
  width: 240px;
}

.pagination {
  margin-top: 16px;
  text-align: right;
}

.duplicate-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.duplicate-rule-select {
  width: 180px;
}

.duplicate-customer-tag {
  margin: 0 6px 6px 0;
}

.customer-tag {
  margin: 0 6px 6px 0;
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

.import-clean-actions {
  margin-top: 12px;
}

.danger-action {
  color: #f56c6c;
}

.empty-action-panel {
  display: grid;
  gap: 8px;
  justify-items: start;
  margin-top: 12px;
  padding: 14px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.empty-action-panel span {
  color: #64748b;
  font-size: 13px;
}

.mobile-safe-break {
  overflow-wrap: anywhere;
}

.mobile-draft-alert {
  margin-top: 8px;
}

::v-deep .mobile-customer-dialog {
  max-width: calc(100vw - 24px);
}

@media (max-width: 720px) {
  /deep/ .customer-detail-drawer {
    width: 92vw !important;
  }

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

  .duplicate-toolbar,
  .contact-actions,
  .customer-relationship-actions,
  .object-sharing-form,
  .panel-actions {
    align-items: stretch;
    flex-direction: column;
  }

  .duplicate-toolbar .el-button,
  .duplicate-rule-select,
  .contact-actions .el-button,
  .customer-relationship-actions .el-button,
  .customer-relationship-actions .el-input,
  .customer-relationship-actions .el-date-editor,
  .object-sharing-form .el-button,
  .object-sharing-form .el-select,
  .panel-actions .el-button {
    width: 100%;
    margin-left: 0;
  }

  .customer-360-grid,
  .customer-360-sections,
  .customer-relationship-grid {
    grid-template-columns: 1fr;
  }

  .mobile-visit-plan-actions,
  .mobile-visit-checkin-actions,
  .mobile-customer-follow-actions {
    width: 100%;
  }

  .mobile-visit-plan-actions .el-input,
  .mobile-visit-plan-actions .el-date-editor,
  .mobile-visit-checkin-actions .el-input,
  .mobile-customer-follow-actions .el-button {
    width: 100%;
  }

  .mobile-customer-timeline-panel .el-timeline {
    padding-left: 4px;
  }

  .mobile-customer-timeline-panel .timeline-title,
  .mobile-customer-timeline-panel .timeline-detail {
    overflow-wrap: anywhere;
  }

  .panel-title {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }

  .timeline-filter {
    max-width: 100%;
  }

  .attachment-upload-bar,
  .attachment-lanes {
    grid-template-columns: 1fr;
  }

  .attachment-row {
    align-items: flex-start;
    flex-direction: column;
  }

  ::v-deep .mobile-customer-dialog {
    width: calc(100vw - 24px) !important;
    margin-top: 8vh !important;
  }

  ::v-deep .mobile-customer-dialog .el-dialog__body {
    max-height: 68vh;
    overflow-y: auto;
    padding: 14px;
  }

  ::v-deep .mobile-customer-dialog .el-dialog__footer {
    padding: 10px 14px 14px;
  }

  ::v-deep .mobile-customer-dialog .el-dialog__footer .el-button {
    width: 100%;
    margin: 0 0 8px;
  }

  ::v-deep .mobile-customer-dialog .el-dialog__footer .el-button:last-child {
    margin-bottom: 0;
  }
}
</style>
