<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 工作区</p>
        <h1>线索管理</h1>
      </div>
      <lead-filter-toolbar
        :filters="filters"
        :owners="owners"
        :lead-view-scope.sync="leadViewScope"
        :selected-leads="selectedLeads"
        :exporting="exporting"
        :importing="importDialog.importing"
        :auto-assigning="autoAssigning"
        :can-use-tenant-button="canUseTenantButton"
        @update-filter="updateLeadFilter"
        @search="searchLeads"
        @export="exportLeads"
        @open-import="openImportDialog"
        @create="openCreateDialog"
        @batch-assign="openBatchAssignDialog"
        @auto-assign="submitAutoAssignLeads"
      />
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
        <div class="quality-title">
          <span>重复线索</span>
          <el-button type="text" :loading="duplicateDialog.loading" @click="openDuplicateDialog">查看疑似重复</el-button>
        </div>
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
      <div class="quality-section">
        <div class="quality-title">成员负载</div>
        <div v-if="ownerLoads.ownerLoads.length" class="owner-load-list">
          <div v-for="item in ownerLoads.ownerLoads" :key="item.ownerUserId" class="owner-load-item">
            <span>{{ item.ownerName }}</span>
            <strong>{{ item.leadCount }}</strong>
            <em>待办 {{ item.pendingLeadTaskCount || 0 }} / 逾期 {{ item.overdueLeadTaskCount || 0 }}</em>
          </div>
        </div>
        <span v-else class="quality-empty">暂无成员负载</span>
        <div class="owner-load-unassigned">未分配 {{ ownerLoads.unassignedCount }}</div>
      </div>
    </div>
    <el-table class="lead-table-desktop" :data="leads" stripe v-loading="loading" @selection-change="handleLeadSelectionChange">
      <el-table-column type="selection" width="48" />
      <el-table-column prop="name" label="线索名称" />
      <el-table-column prop="source" label="来源" />
      <el-table-column prop="phone" label="电话" min-width="120">
        <template slot-scope="scope">{{ scope.row.phone || '-' }}</template>
      </el-table-column>
      <el-table-column prop="email" label="邮箱" min-width="160">
        <template slot-scope="scope">{{ scope.row.email || '-' }}</template>
      </el-table-column>
      <el-table-column prop="campaign" label="Campaign" min-width="150">
        <template slot-scope="scope">{{ scope.row.campaign || campaignOptionLabel(scope.row.campaignId) || '-' }}</template>
      </el-table-column>
      <el-table-column prop="nurtureStage" label="培育阶段" width="110">
        <template slot-scope="scope">
          <el-tag size="small" :type="nurtureStageTagType(scope.row.nurtureStage)">
            {{ nurtureStageLabel(scope.row.nurtureStage) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="leadScore" label="线索评分" width="100">
        <template slot-scope="scope">{{ formatLeadScore(scope.row.leadScore) }}</template>
      </el-table-column>
      <el-table-column prop="slaDeadlineAt" label="SLA 截止" min-width="150">
        <template slot-scope="scope">{{ scope.row.slaDeadlineAt || '-' }}</template>
      </el-table-column>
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
          <el-button type="text" @click="openLeadDetail(scope.row)">详情</el-button>
          <el-button type="text" @click="openEditDialog(scope.row)">编辑</el-button>
          <el-button type="text" @click="openFollowDialog(scope.row)">跟进</el-button>
          <el-button type="text" @click="openSalesPlaybook(scope.row)">内容助手</el-button>
          <el-button
            v-if="scope.row.status === 'new'"
            type="text"
            @click="markLeadFollowing(scope.row)"
          >标记跟进中</el-button>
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
    <div v-if="leads.length" v-loading="loading" class="mobile-lead-list">
      <article v-for="lead in leads" :key="lead.id" class="mobile-lead-card">
        <div class="mobile-lead-card__head">
          <div>
            <strong>{{ lead.name }}</strong>
            <span>{{ lead.source || '-' }} · {{ lead.owner || lead.ownerUserId || '未分配' }}</span>
          </div>
          <el-tag size="small" :type="nurtureStageTagType(lead.nurtureStage)">
            {{ nurtureStageLabel(lead.nurtureStage) }}
          </el-tag>
        </div>
        <div class="mobile-lead-card__meta">
          <span>评分 {{ formatLeadScore(lead.leadScore) }}</span>
          <span>{{ lead.lastFollowAt || '未跟进' }}</span>
          <span>{{ formatUnfollowedDays(lead) }}</span>
        </div>
        <div class="mobile-lead-card__contact">
          <span>{{ lead.phone || '无电话' }}</span>
          <span>{{ lead.email || '无邮箱' }}</span>
        </div>
        <div class="mobile-lead-bottom-actions">
          <el-button size="mini" @click="openLeadDetail(lead)">详情</el-button>
          <el-button size="mini" @click="openEditDialog(lead)">编辑</el-button>
          <el-button type="primary" size="mini" @click="openFollowDialog(lead)">跟进</el-button>
          <el-button size="mini" @click="openSalesPlaybook(lead)">内容</el-button>
          <el-button
            v-if="lead.status === 'new'"
            size="mini"
            @click="markLeadFollowing(lead)"
          >跟进中</el-button>
          <el-button v-if="canUseTenantButton('crm.lead.assign')" size="mini" @click="openAssignDialog(lead)">分配</el-button>
          <el-button
            v-if="canUseTenantButton('crm.lead.convert')"
            size="mini"
            :disabled="lead.status === 'converted'"
            @click="openConvertDialog(lead)"
          >转客户</el-button>
        </div>
      </article>
    </div>
    <div v-if="!loading && !leads.length" class="lead-empty-state empty-action-panel">
      <strong>先导入或新增第一批线索</strong>
      <span>线索池可用于分配、跟进、转客户和来源转化分析。</span>
      <div>
        <el-button size="small" icon="el-icon-upload2" @click="openImportDialog">导入线索</el-button>
        <el-button type="primary" size="small" icon="el-icon-plus" @click="openCreateDialog">新增线索</el-button>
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
    <el-dialog :title="leadDialogTitle" :visible.sync="leadDialog.visible" width="520px" custom-class="mobile-lead-dialog">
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
        <el-form-item label="手机号" prop="phone">
          <el-input v-model.trim="leadDialog.form.phone" maxlength="32" placeholder="选填，用于后续重复识别" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model.trim="leadDialog.form.email" maxlength="128" placeholder="选填，用于后续重复识别" />
        </el-form-item>
        <el-form-item label="Campaign">
          <el-select
            v-model="leadDialog.form.campaignId"
            class="dialog-select"
            filterable
            clearable
            placeholder="请选择站内 Campaign"
            @visible-change="visible => visible && loadCampaignOptions()"
          >
            <el-option
              v-for="campaign in campaignOptions"
              :key="campaign.id"
              :label="campaignOptionLabel(campaign.id)"
              :value="campaign.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="培育阶段">
          <el-select v-model="leadDialog.form.nurtureStage" class="dialog-select" placeholder="请选择培育阶段">
            <el-option label="新线索" value="new" />
            <el-option label="培育中" value="nurturing" />
            <el-option label="已合格" value="qualified" />
            <el-option label="无效" value="invalid" />
          </el-select>
        </el-form-item>
        <el-form-item label="线索评分">
          <el-input-number v-model="leadDialog.form.leadScore" class="dialog-select" :min="0" :max="100" controls-position="right" />
        </el-form-item>
        <el-form-item label="SLA 截止">
          <el-date-picker
            v-model="leadDialog.form.slaDeadlineAt"
            class="dialog-select"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            placeholder="选择 SLA 截止时间"
          />
        </el-form-item>
        <el-form-item label="首次响应">
          <el-date-picker
            v-model="leadDialog.form.firstResponseAt"
            class="dialog-select"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            placeholder="选择首次响应时间"
          />
        </el-form-item>
        <el-form-item v-if="isInvalidLeadStage" label="无效原因">
          <el-input v-model.trim="leadDialog.form.invalidReason" maxlength="160" placeholder="请输入无效原因" />
        </el-form-item>
      </el-form>
      <el-alert
        v-if="leadDraftRetry.visible"
        class="mobile-draft-alert mobile-safe-break"
        title="冲突提示"
        :description="leadDraftRetry.message"
        type="warning"
        show-icon
        :closable="false"
      />
      <span slot="footer" class="mobile-draft-footer-actions">
        <el-button @click="saveLeadDraftManually">暂存草稿</el-button>
        <el-button @click="discardLeadDraft">放弃草稿</el-button>
        <el-button v-if="leadDraftRetry.visible" type="warning" @click="retrySubmitLeadDraft">重试提交</el-button>
        <el-button type="primary" :loading="leadDialog.saving" @click="saveLead">保存</el-button>
      </span>
    </el-dialog>
    <el-dialog title="导入线索" :visible.sync="importDialog.visible" width="560px" custom-class="mobile-lead-dialog">
      <el-alert
        class="import-tip"
        type="info"
        :closable="false"
        show-icon
        title="CSV 表头支持 name,source,phone,email,campaignId,nurtureStage,leadScore,slaDeadlineAt,firstResponseAt,invalidReason；旧 name,source 文件仍可导入。"
      />
      <el-input
        v-model="importDialog.content"
        class="import-textarea"
        type="textarea"
        :rows="8"
        @input="markImportPreviewDirty"
        placeholder="name,source,phone,email,campaignId,nurtureStage,leadScore&#10;上海样例客户,官网表单,13800000000,lead@example.com,501,nurturing,72"
      />
      <div class="import-field-mapping">
        <div class="import-summary__title">字段映射</div>
        <div class="import-field-mapping__grid">
          <el-input
            v-for="field in importFieldMappings"
            :key="field.key"
            v-model.trim="importDialog.fieldMapping[field.key]"
            size="small"
            :placeholder="field.placeholder"
            @input="markImportPreviewDirty"
          >
            <template slot="prepend">{{ field.label }}</template>
          </el-input>
        </div>
      </div>
      <div v-if="importDialog.summary" class="import-summary">
        <div class="import-summary__title">导入清洗摘要</div>
        <div class="import-summary__stats">
          <div><span>新增</span><strong>{{ importDialog.summary.createdCount }}</strong></div>
          <div><span>疑似重复</span><strong>{{ importDialog.summary.duplicateNameCount }}</strong></div>
          <div><span>冲突</span><strong>{{ importDialog.summary.conflictCount }}</strong></div>
          <div><span>冲突跳过</span><strong>{{ importDialog.summary.skippedConflictCount }}</strong></div>
          <div><span>跳过</span><strong>{{ importDialog.summary.skippedCount }}</strong></div>
          <div><span>错误</span><strong>{{ importDialog.summary.errorCount }}</strong></div>
        </div>
        <div v-if="importDialog.summary.recognizedFields.length" class="import-field-tags">
          <span>识别字段</span>
          <el-tag
            v-for="field in importDialog.summary.recognizedFields"
            :key="`recognized-${field}`"
            size="mini"
            type="success"
          >{{ importFieldLabel(field) }}</el-tag>
        </div>
        <div v-if="importDialog.summary.conflictFields.length" class="import-field-tags">
          <span>冲突字段</span>
          <el-tag
            v-for="field in importDialog.summary.conflictFields"
            :key="`conflict-${field}`"
            size="mini"
            type="danger"
          >{{ importFieldLabel(field) }}</el-tag>
        </div>
        <el-checkbox
          v-if="importDialog.summary.conflictCount"
          v-model="importDialog.skipConflictRows"
          class="import-skip-conflicts"
        >跳过冲突行</el-checkbox>
        <div v-if="importDialog.summary.conflictGroups.length" class="import-conflicts">
          <div class="import-summary__title">导入冲突处理</div>
          <div
            v-for="group in importDialog.summary.conflictGroups"
            :key="`${group.conflictType}-${group.duplicateKey}`"
            class="import-duplicate-item"
          >
            <span>{{ duplicateReasonLabel(group.conflictType) }}：{{ group.duplicateKey }}</span>
            <small>{{ importConflictActionText(group) }}</small>
          </div>
        </div>
        <div v-if="importDialog.summary.duplicateGroups.length" class="import-duplicates">
          <div
            v-for="group in importDialog.summary.duplicateGroups"
            :key="group.duplicateKey"
            class="import-duplicate-item"
          >
            <span>{{ group.duplicateKey }}</span>
            <small>历史 {{ group.existingCount }} 条，本批 {{ group.importedCount }} 条</small>
          </div>
        </div>
      </div>
      <span slot="footer">
        <el-button @click="importDialog.visible = false">关闭</el-button>
        <el-button :loading="importDialog.previewing" @click="previewImportLeads">预览导入</el-button>
        <el-button
          type="primary"
          :loading="importDialog.importing"
          :disabled="!importDialog.previewed"
          @click="confirmImportLeads"
        >确认导入</el-button>
      </span>
    </el-dialog>
    <el-dialog title="疑似重复线索" :visible.sync="duplicateDialog.visible" width="860px" custom-class="duplicate-dialog mobile-lead-dialog">
      <el-alert
        class="duplicate-tip"
        type="warning"
        :closable="false"
        show-icon
        title="系统会按线索名称、手机号和邮箱识别疑似重复；租户和负责人范围由后端登录态决定。"
      />
      <div class="duplicate-rule-bar">
        <span>识别规则</span>
        <el-select
          v-model="duplicateDialog.selectedRule"
          size="small"
          class="duplicate-rule-select"
          @change="loadLeadDuplicates"
        >
          <el-option
            v-for="option in duplicateRuleOptions"
            :key="option.value"
            :label="option.label"
            :value="option.value"
          />
        </el-select>
      </div>
      <div v-loading="duplicateDialog.loading">
        <el-alert
          v-if="duplicateDialog.error"
          class="duplicate-tip"
          type="error"
          :closable="false"
          show-icon
          :title="duplicateDialog.error"
        />
        <el-empty v-else-if="!duplicateDialog.groups.length" description="暂无疑似重复线索" />
        <div v-else class="duplicate-groups">
          <div v-for="group in duplicateDialog.groups" :key="`${group.duplicateType}-${group.duplicateKey}`" class="duplicate-group">
            <div class="duplicate-group__header">
              <div>
                <strong>{{ group.duplicateKey }}</strong>
                <span>共 {{ group.count }} 条</span>
              </div>
              <div class="duplicate-merge-actions">
                <el-tag type="warning" size="small">重复原因：{{ duplicateReasonLabel(group.duplicateType) }}</el-tag>
                <el-button
                  v-if="canUseTenantButton('crm.lead.create')"
                  type="primary"
                  size="mini"
                  :loading="duplicateDialog.merging && duplicateDialog.mergingKey === group.duplicateKey"
                  :disabled="duplicateDialog.loading || duplicateDialog.merging"
                  @click="submitMergeDuplicateLeads(group)"
                >合并所选</el-button>
              </div>
            </div>
            <el-table :data="group.leads" size="small" border>
              <el-table-column label="主线索" width="90" align="center">
                <template slot-scope="scope">
                  <el-radio v-model="group.masterLeadId" :label="scope.row.id">&nbsp;</el-radio>
                </template>
              </el-table-column>
              <el-table-column prop="id" label="线索编号" width="90" />
              <el-table-column prop="name" label="线索名称" min-width="130" />
              <el-table-column prop="source" label="来源" min-width="110" />
              <el-table-column prop="phone" label="电话" min-width="120">
                <template slot-scope="scope">{{ scope.row.phone || '-' }}</template>
              </el-table-column>
              <el-table-column prop="email" label="邮箱" min-width="160">
                <template slot-scope="scope">{{ scope.row.email || '-' }}</template>
              </el-table-column>
              <el-table-column prop="ownerUserId" label="负责人" width="90" />
              <el-table-column prop="status" label="状态" width="90" />
              <el-table-column prop="lastFollowAt" label="最近跟进" min-width="150">
                <template slot-scope="scope">{{ scope.row.lastFollowAt || '未跟进' }}</template>
              </el-table-column>
              <el-table-column prop="unfollowedDays" label="未跟进天数" width="120">
                <template slot-scope="scope">{{ formatUnfollowedDays(scope.row) }}</template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </div>
      <span slot="footer">
        <el-button @click="duplicateDialog.visible = false">关闭</el-button>
        <el-button type="primary" :loading="duplicateDialog.loading" @click="loadLeadDuplicates">刷新</el-button>
      </span>
    </el-dialog>
    <el-dialog
      :title="assignDialog.mode === 'batch' ? `批量分配 ${selectedLeads.length} 条线索` : (assignDialog.lead ? `分配线索：${assignDialog.lead.name}` : '分配线索')"
      :visible.sync="assignDialog.visible"
      width="420px"
      custom-class="mobile-lead-dialog"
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
      custom-class="mobile-lead-dialog"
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
      custom-class="follow-dialog mobile-lead-dialog"
    >
      <div v-loading="followDialog.loading" class="mobile-follow-dialog-body">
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
          <el-form-item label="下次跟进">
            <el-date-picker
              v-model="followDialog.form.nextFollowAt"
              class="next-follow-picker"
              type="datetime"
              value-format="yyyy-MM-ddTHH:mm:ss"
              placeholder="选择下次跟进时间"
            />
          </el-form-item>
        </el-form>
      </div>
      <el-alert
        v-if="followDraftRetry.visible"
        class="mobile-draft-alert mobile-safe-break"
        title="冲突提示"
        :description="followDraftRetry.message"
        type="warning"
        show-icon
        :closable="false"
      />
      <span slot="footer" class="mobile-follow-form-actions mobile-draft-footer-actions">
        <el-button @click="saveFollowDraftManually">暂存草稿</el-button>
        <el-button @click="discardFollowDraft">放弃草稿</el-button>
        <el-button v-if="followDraftRetry.visible" type="warning" @click="retrySubmitFollowDraft">重试提交</el-button>
        <el-button type="primary" :loading="followDialog.submitting" @click="submitFollowRecord">保存跟进</el-button>
      </span>
    </el-dialog>
    <el-drawer
      class="lead-detail-drawer"
      title="线索详情"
      :visible.sync="leadDetail.visible"
      size="min(420px, 92vw)"
      custom-class="lead-detail-drawer mobile-lead-detail-drawer"
    >
      <div v-if="leadDetail.lead" class="lead-detail-content">
        <div class="lead-detail-title">
          <h2>{{ leadDetail.lead.name }}</h2>
          <el-tag size="small" :type="nurtureStageTagType(leadDetail.lead.nurtureStage)">
            {{ nurtureStageLabel(leadDetail.lead.nurtureStage) }}
          </el-tag>
        </div>
        <el-descriptions :column="1" size="small" border>
          <el-descriptions-item label="来源">{{ leadDetail.lead.source || '-' }}</el-descriptions-item>
          <el-descriptions-item label="Campaign">{{ leadDetail.lead.campaign || campaignOptionLabel(leadDetail.lead.campaignId) || '-' }}</el-descriptions-item>
          <el-descriptions-item label="Campaign ID">{{ leadDetail.lead.campaignId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="线索评分">{{ formatLeadScore(leadDetail.lead.leadScore) }}</el-descriptions-item>
          <el-descriptions-item label="SLA 截止">{{ leadDetail.lead.slaDeadlineAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="首次响应">{{ leadDetail.lead.firstResponseAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="无效原因">{{ leadDetail.lead.invalidReason || '-' }}</el-descriptions-item>
          <el-descriptions-item label="负责人">{{ leadDetail.lead.ownerUserId || leadDetail.lead.owner || '-' }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ leadDetail.lead.status || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div class="drawer-actions">
          <el-button size="small" @click="openEditDialog(leadDetail.lead)">编辑</el-button>
          <el-button type="primary" size="small" @click="openFollowDialog(leadDetail.lead)">跟进</el-button>
        </div>
      </div>
      <el-empty v-else description="请选择线索" />
    </el-drawer>
    <el-dialog
      title="客户已创建"
      :visible.sync="convertNextDialog.visible"
      width="420px"
      custom-class="mobile-lead-dialog"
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
    <sales-playbook-assistant
      :visible.sync="salesPlaybook.visible"
      :object-type="salesPlaybook.objectType"
      :object-id="salesPlaybook.objectId"
      :scene-type="salesPlaybook.sceneType"
    />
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
  fetchTenantLeadDuplicates,
  fetchTenantLeadQualitySummary,
  fetchTenantLeadFollowRecords,
  fetchTenantLeadOwnerLoads,
  fetchTenantLeadsPage,
  fetchTenantMembers,
  fetchTenantCampaignOptions,
  importTenantLeads,
  mergeTenantLeads,
  previewTenantLeadImport,
  updateTenantLead
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'
import { downloadCsvFile } from '../utils/csvDownload'
import { discardMobileFormDraft, restoreMobileFormDraft, saveMobileFormDraft } from '../utils/mobileDraftStorage'
import { buildMobileDraftRetryState } from '../utils/mobileDraftRetry'
import { buildPlanLimitMessageFromError } from '../utils/planLimitMessages'
import LeadFilterToolbar from './tenant-leads/LeadFilterToolbar.vue'
import SalesPlaybookAssistant from '../components/crm/SalesPlaybookAssistant.vue'

export default {
  name: 'TenantLeads',
  components: {
    LeadFilterToolbar,
    SalesPlaybookAssistant
  },
  data() {
    return {
      leads: [],
      salesPlaybook: { visible: false, objectType: 'lead', objectId: null, sceneType: 'stage' },
      owners: [],
      campaignOptions: [],
      selectedLeads: [],
      qualitySummary: {
        totalCount: 0,
        sourceStats: [],
        duplicateNameGroups: []
      },
      ownerLoads: {
        assignedCount: 0,
        unassignedCount: 0,
        ownerLoads: []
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
        mode: 'create',
        form: {
          name: '',
          source: '手动录入',
          phone: '',
          email: '',
          campaignId: null,
          nurtureStage: 'new',
          leadScore: 0,
          slaDeadlineAt: '',
          firstResponseAt: '',
          invalidReason: ''
        }
      },
      leadDraftRetry: {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      },
      leadDetail: {
        visible: false,
        lead: null
      },
      importDialog: {
        visible: false,
        previewing: false,
        importing: false,
        previewed: false,
        skipConflictRows: false,
        content: '',
        fieldMapping: {
          name: '',
          source: '',
          phone: '',
          email: '',
          channel: '',
          campaign: '',
          utmSource: '',
          utmMedium: '',
          utmCampaign: '',
          utmContent: '',
          utmTerm: '',
          campaignId: '',
          nurtureStage: '',
          leadScore: '',
          slaDeadlineAt: '',
          firstResponseAt: '',
          invalidReason: ''
        },
        summary: null
      },
      duplicateDialog: {
        visible: false,
        loading: false,
        merging: false,
        mergingKey: '',
        error: '',
        selectedRule: 'all',
        supportedTypes: [],
        groups: []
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
          content: '',
          nextFollowAt: ''
        }
      },
      followDraftRetry: {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      },
      exporting: false,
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
    await Promise.all([
      this.loadOwners(),
      this.loadCampaignOptions(),
      this.loadLeads(),
      this.loadLeadQualitySummary(),
      this.loadOwnerLoads()
    ])
  },
  computed: {
    leadDialogTitle() {
      return this.leadDialog.mode === 'edit' ? '编辑线索' : '新增线索'
    },
    isInvalidLeadStage() {
      return this.leadDialog.form.nurtureStage === 'invalid'
    },
    importFieldMappings() {
      return [
        { key: 'name', label: '线索名称', placeholder: '例如：公司' },
        { key: 'source', label: '来源', placeholder: '例如：渠道' },
        { key: 'phone', label: '手机号', placeholder: '例如：电话' },
        { key: 'email', label: '邮箱', placeholder: '例如：邮箱地址' },
        { key: 'channel', label: '渠道', placeholder: '例如：渠道类型' },
        { key: 'campaign', label: '活动', placeholder: '例如：市场活动' },
        { key: 'utmSource', label: 'UTM Source', placeholder: '例如：广告来源' },
        { key: 'utmMedium', label: 'UTM Medium', placeholder: '例如：媒介' },
        { key: 'utmCampaign', label: 'UTM Campaign', placeholder: '例如：活动参数' },
        { key: 'utmContent', label: 'UTM Content', placeholder: '例如：创意内容' },
        { key: 'utmTerm', label: 'UTM Term', placeholder: '例如：关键词' },
        { key: 'campaignId', label: 'Campaign ID', placeholder: '例如：活动ID' },
        { key: 'nurtureStage', label: '培育阶段', placeholder: '例如：阶段' },
        { key: 'leadScore', label: '评分', placeholder: '例如：线索评分' },
        { key: 'slaDeadlineAt', label: 'SLA 截止', placeholder: '例如：SLA截止' },
        { key: 'firstResponseAt', label: '首次响应', placeholder: '例如：首次响应' },
        { key: 'invalidReason', label: '无效原因', placeholder: '例如：无效原因' }
      ]
    },
    duplicateRuleOptions() {
      return [
        { value: 'all', label: '全部基础规则' },
        { value: 'name', label: '名称重复' },
        { value: 'phone', label: '手机号重复' },
        { value: 'email', label: '邮箱重复' },
        { value: 'name_phone', label: '名称 + 手机号组合重复' },
        { value: 'name_email', label: '名称 + 邮箱组合重复' },
        { value: 'name_phone_email', label: '名称 + 手机号 + 邮箱组合重复' }
      ]
    }
  },
  methods: {
    // 在线索培育和跟进场景打开内容助手，推荐仍由后端对象权限收敛。
    openSalesPlaybook(lead) {
      this.salesPlaybook = {
        visible: true,
        objectType: 'lead',
        objectId: lead.id,
        sceneType: 'stage'
      }
    },
    // 按服务端按钮权限摘要控制线索页操作入口，摘要未加载时保留入口以避免首屏闪烁。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions,
        this.$store.state.tenantCommercialEntitlements
      )
    },
    // 构造离线草稿公共作用域，按租户、用户、对象和页面隔离手机端临时输入。
    mobileDraftBaseScope(objectType, objectId) {
      const user = (this.$store && this.$store.state && this.$store.state.user) || {}
      const tenant = (this.$store && this.$store.state && this.$store.state.tenant) || {}
      return {
        tenantId: user.tenantId || tenant.id || tenant.name || 'tenant',
        userId: user.userId || user.id || user.username || 'user',
        objectType,
        objectId: objectId || 'new',
        sourcePage: this.$route ? this.$route.path : 'tenant-leads'
      }
    },
    // 生成线索表单草稿作用域，新增和编辑线索互不覆盖。
    leadDraftScope() {
      return this.mobileDraftBaseScope('lead', this.leadDialog.form.id || 'new')
    },
    // 打开线索表单时恢复本机未提交草稿，保留后端返回字段作为默认值。
    restoreLeadDraftIfPresent() {
      const draft = restoreMobileFormDraft(this.leadDraftScope())
      if (draft && draft.payload) {
        this.leadDialog.form = Object.assign({}, this.leadDialog.form, draft.payload)
        this.$message.info('已恢复本机线索草稿')
      }
    },
    // 表单校验或提交失败时保存线索草稿，便于手机端重新打开继续填写。
    saveLeadDraft() {
      saveMobileFormDraft(this.leadDraftScope(), this.leadDialog.form)
    },
    // 用户主动暂存线索草稿时给出明确反馈，但不关闭当前弹窗。
    saveLeadDraftManually() {
      this.saveLeadDraft()
      this.$message.success('线索草稿已暂存')
    },
    // 线索提交成功后清理对应草稿，避免旧内容再次覆盖新表单。
    clearLeadDraft() {
      discardMobileFormDraft(this.leadDraftScope())
      this.leadDraftRetry = {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      }
    },
    // 用户放弃线索草稿时同时关闭弹窗，避免旧草稿再次恢复。
    discardLeadDraft() {
      this.clearLeadDraft()
      this.leadDialog.visible = false
      this.$message.info('线索草稿已放弃')
    },
    // 记录线索提交失败状态，保留草稿并展示权限、冲突或必填校验提示。
    registerLeadDraftFailure(error) {
      this.saveLeadDraft()
      this.leadDraftRetry = buildMobileDraftRetryState(error, '线索提交失败，草稿已保留')
    },
    // 重试线索草稿提交时仍走原保存入口，由后端重新校验租户、权限和对象状态。
    retrySubmitLeadDraft() {
      this.leadDraftRetry.visible = false
      this.saveLead()
    },
    // 生成线索跟进草稿作用域，按线索编号隔离不同客户沟通内容。
    followDraftScope() {
      const lead = this.followDialog.lead || {}
      return this.mobileDraftBaseScope('lead-follow', lead.id || 'new')
    },
    // 打开线索跟进弹窗时恢复未提交跟进内容。
    restoreFollowDraftIfPresent() {
      const draft = restoreMobileFormDraft(this.followDraftScope())
      if (draft && draft.payload) {
        this.followDialog.form = Object.assign({}, this.followDialog.form, draft.payload)
        this.$message.info('已恢复本机跟进草稿')
      }
    },
    // 跟进内容为空或提交中断时保存草稿，避免移动端切走页面后丢失输入。
    saveFollowDraft() {
      saveMobileFormDraft(this.followDraftScope(), this.followDialog.form)
    },
    // 用户主动暂存线索跟进草稿时保留弹窗上下文，方便继续查看历史记录。
    saveFollowDraftManually() {
      this.saveFollowDraft()
      this.$message.success('跟进草稿已暂存')
    },
    // 跟进保存成功后清理当前线索草稿。
    clearFollowDraft() {
      discardMobileFormDraft(this.followDraftScope())
      this.followDraftRetry = {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      }
    },
    // 用户放弃线索跟进草稿时关闭跟进弹窗。
    discardFollowDraft() {
      this.clearFollowDraft()
      this.followDialog.visible = false
      this.$message.info('跟进草稿已放弃')
    },
    // 记录线索跟进提交失败状态，让用户可以直接重试或放弃草稿。
    registerFollowDraftFailure(error) {
      this.saveFollowDraft()
      this.followDraftRetry = buildMobileDraftRetryState(error, '跟进提交失败，草稿已保留')
    },
    // 重试线索跟进提交时复用原接口，由服务端重新校验线索状态和必填内容。
    retrySubmitFollowDraft() {
      this.followDraftRetry.visible = false
      this.submitFollowRecord()
    },
    // 线索筛选对象由父页面维护，子组件只回传字段变更。
    updateLeadFilter({ key, value }) {
      this.filters = {
        ...this.filters,
        [key]: value
      }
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
    // 加载当前用户可见的启用 Campaign，线索新增和编辑只能选择后端受控选项。
    async loadCampaignOptions() {
      try {
        const response = await fetchTenantCampaignOptions()
        this.campaignOptions = response.data.data || []
      } catch (error) {
        this.campaignOptions = []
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
    // 读取团队成员线索负载，分配后刷新该摘要，帮助主管判断后续线索应分给谁。
    async loadOwnerLoads() {
      try {
        const response = await fetchTenantLeadOwnerLoads()
        const data = response.data.data || {}
        this.ownerLoads = {
          assignedCount: data.assignedCount || 0,
          unassignedCount: data.unassignedCount || 0,
          ownerLoads: data.ownerLoads || []
        }
      } catch (error) {
        this.ownerLoads = {
          assignedCount: 0,
          unassignedCount: 0,
          ownerLoads: []
        }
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
      await this.loadLeads()
    },
    // 导出当前租户线索列表，后端会按登录态租户和套餐权益决定导出范围。
    async exportLeads() {
      this.exporting = true
      try {
        const response = await exportTenantLeads()
        const data = response.data.data
        downloadCsvFile(data.filename, data.content, 'tenant-leads.csv')
        this.$message.success(`已导出 ${data.count} 条线索`)
      } catch (error) {
        this.showPlanLimitError(error, '线索导出失败')
      } finally {
        this.exporting = false
      }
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
    // 打开导入弹窗时保留上次摘要，方便主管连续导入后对比清洗结果。
    openImportDialog() {
      this.importDialog.visible = true
      if (!this.importDialog.content) {
        this.importDialog.content = 'name,source\n'
      }
    },
    // CSV 内容变化后让旧预览失效，避免用户改完内容后跳过新的清洗确认。
    markImportPreviewDirty() {
      this.importDialog.previewed = false
      this.importDialog.skipConflictRows = false
    },
    // 预览线索 CSV 时只读取清洗摘要，不执行容量占用、落库或导入审计。
    async previewImportLeads() {
      const content = this.importDialog.content.trim()
      if (!content) {
        this.$message.warning('请输入线索 CSV 内容')
        return
      }
      this.importDialog.previewing = true
      try {
        const response = await previewTenantLeadImport(content, {
          fieldMapping: this.buildImportFieldMapping()
        })
        const data = response.data.data || {}
        this.importDialog.summary = this.normalizeImportSummary(data.summary)
        this.importDialog.previewed = true
        this.$message.success(`已预览 ${data.previewCount || this.importDialog.summary.createdCount} 条线索`)
      } catch (error) {
        this.importDialog.previewed = false
        this.showPlanLimitError(error, '线索导入预览失败，请检查 CSV 内容')
      } finally {
        this.importDialog.previewing = false
      }
    },
    // 保留旧方法名给现有入口和测试引用，实际确认导入走独立方法。
    async submitImportLeads() {
      await this.confirmImportLeads()
    },
    // 确认导入时才写入线索，导入后的租户、负责人、重复统计全部以后端结果为准。
    async confirmImportLeads() {
      const content = this.importDialog.content.trim()
      if (!content) {
        this.$message.warning('请输入线索 CSV 内容')
        return
      }
      if (!this.importDialog.previewed) {
        this.$message.warning('请先预览导入结果')
        return
      }
      this.importDialog.importing = true
      try {
        const response = await importTenantLeads(content, {
          skipConflictRows: this.importDialog.skipConflictRows,
          fieldMapping: this.buildImportFieldMapping()
        })
        const data = response.data.data || {}
        this.importDialog.summary = this.normalizeImportSummary(data.summary)
        this.importDialog.previewed = false
        this.$message.success(`已导入 ${data.count || this.importDialog.summary.createdCount} 条线索`)
        await this.loadLeadQualitySummary()
        await this.loadOwnerLoads()
        await this.searchLeads()
      } catch (error) {
        this.showPlanLimitError(error, '线索导入失败，请检查 CSV 内容')
      } finally {
        this.importDialog.importing = false
      }
    },
    // 统一导入摘要默认值，避免旧后端或空响应导致页面字段访问报错。
    normalizeImportSummary(summary = {}) {
      return {
        createdCount: summary.createdCount || 0,
        duplicateNameCount: summary.duplicateNameCount || 0,
        duplicatePhoneCount: summary.duplicatePhoneCount || 0,
        duplicateEmailCount: summary.duplicateEmailCount || 0,
        conflictCount: summary.conflictCount || 0,
        conflictGroups: summary.conflictGroups || [],
        skippedCount: summary.skippedCount || 0,
        skippedConflictCount: summary.skippedConflictCount || 0,
        errorCount: summary.errorCount || 0,
        recognizedFields: summary.recognizedFields || [],
        conflictFields: summary.conflictFields || [],
        duplicateGroups: summary.duplicateGroups || []
      }
    },
    // 汇总导入字段映射，只提交用户填写的列名，空映射时继续兼容旧表头自动识别。
    buildImportFieldMapping() {
      const mapping = {}
      Object.keys(this.importDialog.fieldMapping).forEach(key => {
        const header = this.importDialog.fieldMapping[key]
        if (header && header.trim()) {
          mapping[key] = header.trim()
        }
      })
      return Object.keys(mapping).length ? mapping : undefined
    },
    // 将导入字段编码转换为页面可读名称，避免把 UTM 内部字段直接暴露给销售。
    importFieldLabel(field) {
      const found = this.importFieldMappings.find(item => item.key === field)
      return found ? found.label : field
    },
    // 打开重复线索弹窗时立即读取后端检测结果，前端不拼装租户或负责人条件。
    async openDuplicateDialog() {
      this.duplicateDialog.visible = true
      await this.loadLeadDuplicates()
    },
    // 读取疑似重复线索详情，后端会按当前登录态收敛普通销售和主管的可见范围。
    async loadLeadDuplicates() {
      this.duplicateDialog.loading = true
      try {
        this.duplicateDialog.error = ''
        const response = await fetchTenantLeadDuplicates({
          duplicateRule: this.duplicateDialog.selectedRule
        })
        const data = response.data.data || {}
        this.duplicateDialog.supportedTypes = data.supportedTypes || []
        this.duplicateDialog.selectedRule = data.selectedRule || this.duplicateDialog.selectedRule
        this.duplicateDialog.groups = this.normalizeDuplicateGroups(data.duplicateGroups || [])
      } catch (error) {
        this.duplicateDialog.supportedTypes = []
        this.duplicateDialog.groups = []
        this.duplicateDialog.error = '疑似重复线索加载失败，请稍后重试'
      } finally {
        this.duplicateDialog.loading = false
      }
    },
    // 为每个重复分组补默认主线索，默认保留组内第一条线索，减少主管确认成本。
    normalizeDuplicateGroups(groups) {
      return groups.map(group => {
        const leads = group.leads || []
        return {
          ...group,
          leads,
          masterLeadId: leads.length ? leads[0].id : ''
        }
      })
    },
    // 按后端返回的重复类型展示中文原因，避免手机号/邮箱重复仍显示为名称重复。
    duplicateReasonLabel(type) {
      if (type === 'phone') {
        return '手机号重复'
      }
      if (type === 'email') {
        return '邮箱重复'
      }
      if (type === 'name_phone') {
        return '名称 + 手机号组合重复'
      }
      if (type === 'name_email') {
        return '名称 + 邮箱组合重复'
      }
      if (type === 'name_phone_email') {
        return '名称 + 手机号 + 邮箱组合重复'
      }
      return '名称重复'
    },
    // 按后端建议动作展示冲突处理方向，前端只解释结果，不自行扩大合并范围。
    importConflictActionText(group) {
      const source = group.conflictLevel === 'existing' ? '与历史线索冲突' : '本批内部重复'
      const action = group.suggestedAction === 'manual_merge' ? '建议导入后合并' : '建议跳过重复行'
      return `${source}，历史 ${group.existingCount || 0} 条，本批 ${group.importedCount || 0} 条，${action}`
    },
    // 合并前二次确认，前端只提交线索编号，租户、负责人和审计均由后端控制。
    async submitMergeDuplicateLeads(group) {
      if (!group || !group.masterLeadId) {
        this.$message.warning('请选择保留的主线索')
        return
      }
      const mergedLeadIds = (group.leads || [])
        .filter(lead => lead.id !== group.masterLeadId)
        .map(lead => lead.id)
      if (!mergedLeadIds.length) {
        this.$message.warning('至少需要选择一条被合并线索')
        return
      }
      try {
        await this.$confirm(
          `系统会按${this.duplicateReasonLabel(group.duplicateType)}合并，保留主线索 ${group.masterLeadId}，迁移跟进记录并移除 ${mergedLeadIds.length} 条被合并线索。`,
          '确认合并重复线索',
          {
            type: 'warning',
            confirmButtonText: '确认合并',
            cancelButtonText: '取消'
          }
        )
      } catch (error) {
        return
      }
      this.duplicateDialog.merging = true
      this.duplicateDialog.mergingKey = group.duplicateKey
      try {
        const response = await mergeTenantLeads({
          masterLeadId: group.masterLeadId,
          mergedLeadIds,
          duplicateType: group.duplicateType || 'name'
        })
        const data = response.data.data || {}
        this.$message.success(`已合并 ${data.mergedCount || mergedLeadIds.length} 条重复线索`)
        this.duplicateDialog.error = ''
        await Promise.all([
          this.loadLeadDuplicates(),
          this.loadLeadQualitySummary(),
          this.loadLeads(),
          this.loadOwnerLoads()
        ])
      } catch (error) {
        const message = error && error.response && error.response.data && error.response.data.message
          ? error.response.data.message
          : '重复线索合并失败，请稍后重试'
        this.duplicateDialog.error = message
        this.$message.error(message)
      } finally {
        this.duplicateDialog.merging = false
        this.duplicateDialog.mergingKey = ''
      }
    },
    // 打开新增线索弹窗时重置表单，线索归属只由后端登录态决定。
    openCreateDialog() {
      this.leadDialog.visible = true
      this.leadDialog.mode = 'create'
      this.leadDialog.form = {
        name: '',
        source: '手动录入',
        phone: '',
        email: '',
        campaignId: null,
        nurtureStage: 'new',
        leadScore: 0,
        slaDeadlineAt: '',
        firstResponseAt: '',
        invalidReason: ''
      }
      this.loadCampaignOptions()
      this.restoreLeadDraftIfPresent()
      this.$nextTick(() => {
        if (this.$refs.leadForm) {
          this.$refs.leadForm.clearValidate()
        }
      })
    },
    // 打开编辑线索弹窗，保留当前培育字段，提交时仍由后端校验 Campaign 和阶段白名单。
    openEditDialog(lead) {
      this.leadDialog.visible = true
      this.leadDialog.mode = 'edit'
      this.leadDialog.form = {
        id: lead.id,
        name: lead.name || '',
        source: lead.source || '手动录入',
        phone: lead.phone || '',
        email: lead.email || '',
        campaignId: lead.campaignId || null,
        nurtureStage: lead.nurtureStage || 'new',
        leadScore: lead.leadScore === undefined || lead.leadScore === null ? 0 : lead.leadScore,
        slaDeadlineAt: lead.slaDeadlineAt || '',
        firstResponseAt: lead.firstResponseAt || '',
        invalidReason: lead.invalidReason || ''
      }
      this.loadCampaignOptions()
      this.restoreLeadDraftIfPresent()
      this.$nextTick(() => {
        if (this.$refs.leadForm) {
          this.$refs.leadForm.clearValidate()
        }
      })
    },
    // 保存新线索时只提交业务字段，不允许前端指定租户或负责人。
    async saveLead() {
      const valid = await this.validateForm('leadForm')
      if (!valid) {
        this.registerLeadDraftFailure({
          response: { status: 422, data: { message: '必填字段缺失' } }
        })
        return
      }
      this.leadDialog.saving = true
      try {
        if (this.leadDialog.mode === 'edit') {
          const response = await updateTenantLead(this.leadDialog.form.id, this.saveLeadPayload())
          this.refreshLeadDetail(response.data.data)
          this.$message.success('线索已更新')
        } else {
          await createTenantLead(this.saveLeadPayload())
          this.$message.success('线索已新增')
        }
        this.clearLeadDraft()
        this.leadDialog.visible = false
        await this.loadLeadQualitySummary()
        await this.loadOwnerLoads()
        await this.searchLeads()
      } catch (error) {
        this.registerLeadDraftFailure(error)
        if (this.leadDialog.mode === 'edit') {
          this.showPlanLimitError(error, '线索更新失败')
        } else {
          this.showPlanLimitError(error, '线索新增失败')
        }
      } finally {
        this.leadDialog.saving = false
      }
    },
    // 构造新增或编辑线索载荷，租户、负责人和 Campaign 名称仍由后端决定。
    saveLeadPayload() {
      return {
        name: this.leadDialog.form.name,
        source: this.leadDialog.form.source,
        phone: this.leadDialog.form.phone,
        email: this.leadDialog.form.email,
        campaignId: this.leadDialog.form.campaignId || null,
        nurtureStage: this.leadDialog.form.nurtureStage || 'new',
        leadScore: this.leadDialog.form.leadScore === undefined || this.leadDialog.form.leadScore === null
          ? 0
          : this.leadDialog.form.leadScore,
        slaDeadlineAt: this.leadDialog.form.slaDeadlineAt || null,
        firstResponseAt: this.leadDialog.form.firstResponseAt || null,
        invalidReason: this.leadDialog.form.invalidReason || null
      }
    },
    // 打开线索详情抽屉，详情数据使用当前列表中后端返回的受控字段。
    openLeadDetail(lead) {
      this.leadDetail.visible = true
      this.leadDetail.lead = lead
    },
    // 编辑保存后同步详情抽屉里的当前线索，避免用户看到旧培育字段。
    refreshLeadDetail(updated) {
      if (!updated || !this.leadDetail.lead || String(this.leadDetail.lead.id) !== String(updated.id)) {
        return
      }
      this.leadDetail.lead = {
        ...this.leadDetail.lead,
        ...updated
      }
    },
    // 将新线索切到跟进中，后端会在当前租户和负责人范围内自动生成线索待办。
    async markLeadFollowing(lead) {
      try {
        await updateTenantLead(lead.id, {
          name: lead.name,
          source: lead.source,
          phone: lead.phone,
          email: lead.email,
          status: 'following'
        })
        this.$message.success('线索已标记为跟进中')
        await Promise.all([
          this.loadLeads(),
          this.loadLeadQualitySummary()
        ])
      } catch (error) {
        this.showPlanLimitError(error, '线索状态更新失败')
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
        await Promise.all([this.loadLeads(), this.loadOwnerLoads()])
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
        await Promise.all([this.loadLeads(), this.loadOwnerLoads()])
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
        await Promise.all([this.loadLeads(), this.loadOwnerLoads()])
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
      } catch (error) {
        this.showPlanLimitError(error, '线索转客户失败')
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
    // 展示套餐限制或普通业务错误，容量和高级权益触达时给出升级方向。
    showPlanLimitError(error, fallback) {
      this.$message.error(buildPlanLimitMessageFromError(error, fallback))
    },
    // 打开线索跟进弹窗时实时读取当前线索记录，避免列表页携带过多历史数据。
    async openFollowDialog(lead) {
      this.followDialog.visible = true
      this.followDialog.lead = lead
      this.followDialog.records = []
      this.followDialog.form = {
        followType: 'note',
        content: '',
        nextFollowAt: ''
      }
      this.restoreFollowDraftIfPresent()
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
        this.registerFollowDraftFailure({
          response: { status: 422, data: { message: '跟进内容不能为空' } }
        })
        this.$message.warning('请输入跟进内容')
        return
      }
      this.followDialog.submitting = true
      try {
        const nextFollowAt = this.followDialog.form.nextFollowAt
        await createTenantLeadFollowRecord(this.followDialog.lead.id, {
          followType: this.followDialog.form.followType,
          content,
          nextFollowAt: nextFollowAt || undefined
        })
        this.$message.success(nextFollowAt ? '跟进记录已保存，待办已同步' : '跟进记录已保存')
        this.followDialog.form.content = ''
        this.followDialog.form.nextFollowAt = ''
        this.clearFollowDraft()
        await this.loadFollowRecords()
        await this.loadLeads()
      } catch (error) {
        this.registerFollowDraftFailure(error)
        this.$message.error(this.followDraftRetry.message)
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
    },
    campaignOptionLabel(campaignId) {
      const option = this.campaignOptions.find(item => String(item.id) === String(campaignId))
      if (!option) {
        return campaignId ? `Campaign ${campaignId}` : ''
      }
      return option.campaignName || option.campaignCode || `Campaign ${option.id}`
    },
    nurtureStageLabel(stage) {
      const labels = {
        new: '新线索',
        nurturing: '培育中',
        qualified: '已合格',
        invalid: '无效'
      }
      return labels[stage] || stage || '新线索'
    },
    nurtureStageTagType(stage) {
      if (stage === 'qualified') {
        return 'success'
      }
      if (stage === 'invalid') {
        return 'danger'
      }
      if (stage === 'nurturing') {
        return 'warning'
      }
      return 'info'
    },
    formatLeadScore(score) {
      if (score === null || score === undefined || score === '') {
        return '0'
      }
      return String(score)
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
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(0, 1fr);
  margin-bottom: 12px;
  padding: 12px;
}

.quality-section {
  min-width: 0;
}

.quality-title {
  align-items: center;
  color: #606266;
  display: flex;
  font-size: 13px;
  font-weight: 600;
  justify-content: space-between;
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

.owner-load-list {
  display: grid;
  gap: 8px;
}

.owner-load-item {
  align-items: center;
  display: flex;
  gap: 8px;
  justify-content: space-between;
}

.owner-load-item strong {
  color: #303133;
}

.owner-load-item em {
  color: #909399;
  font-size: 12px;
  font-style: normal;
}

.owner-load-unassigned {
  color: #909399;
  font-size: 12px;
  margin-top: 8px;
}

.dialog-select {
  width: 100%;
}

.import-tip,
.duplicate-tip {
  margin-bottom: 12px;
}

.import-textarea {
  margin-bottom: 12px;
}

.import-field-mapping {
  border: 1px solid #ebeef5;
  margin-bottom: 12px;
  padding: 12px;
}

.import-field-mapping__grid {
  display: grid;
  gap: 8px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.import-summary {
  border: 1px solid #ebeef5;
  padding: 12px;
}

.import-summary__title {
  color: #303133;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 10px;
}

.import-summary__stats {
  display: grid;
  gap: 8px;
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.import-summary__stats div {
  background: #f5f7fa;
  padding: 8px;
}

.import-summary__stats span,
.import-duplicate-item small {
  color: #909399;
  display: block;
  font-size: 12px;
}

.import-summary__stats strong {
  color: #303133;
  display: block;
  font-size: 18px;
  margin-top: 4px;
}

.import-field-tags {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.import-field-tags span {
  color: #606266;
  font-size: 12px;
}

.import-duplicates,
.import-conflicts {
  display: grid;
  gap: 8px;
  margin-top: 12px;
}

.import-duplicate-item {
  align-items: center;
  border-top: 1px solid #ebeef5;
  display: flex;
  justify-content: space-between;
  padding-top: 8px;
}

.duplicate-groups {
  display: grid;
  gap: 16px;
}

.duplicate-rule-bar {
  align-items: center;
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.duplicate-rule-bar span {
  color: #606266;
  font-size: 13px;
}

.duplicate-rule-select {
  width: 220px;
}

.duplicate-group {
  border: 1px solid #ebeef5;
  padding: 12px;
}

.duplicate-group__header {
  align-items: center;
  display: flex;
  justify-content: space-between;
  margin-bottom: 10px;
}

.duplicate-merge-actions {
  align-items: center;
  display: flex;
  gap: 10px;
}

.duplicate-group__header strong {
  color: #303133;
  margin-right: 8px;
}

.duplicate-group__header span {
  color: #909399;
  font-size: 13px;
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

.next-follow-picker {
  width: 100%;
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

::v-deep .follow-dialog {
  max-width: 560px;
}

.mobile-lead-list {
  display: none;
}

.mobile-lead-card {
  display: grid;
  gap: 10px;
  padding: 12px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.mobile-lead-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.mobile-lead-card__head div {
  min-width: 0;
}

.mobile-lead-card__head strong,
.mobile-lead-card__head span,
.mobile-lead-card__meta span,
.mobile-lead-card__contact span {
  display: block;
}

.mobile-lead-card__head strong {
  overflow-wrap: anywhere;
  color: #111827;
  font-size: 15px;
}

.mobile-lead-card__head span,
.mobile-lead-card__meta,
.mobile-lead-card__contact {
  color: #64748b;
  font-size: 12px;
}

.mobile-lead-card__meta,
.mobile-lead-card__contact {
  display: grid;
  gap: 6px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.mobile-lead-card__contact {
  grid-template-columns: 1fr;
}

.mobile-lead-bottom-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.mobile-lead-bottom-actions .el-button {
  flex: 1 1 68px;
  min-height: 30px;
  margin-left: 0;
}

.mobile-safe-break {
  overflow-wrap: anywhere;
}

.mobile-draft-alert {
  margin-top: 8px;
}

::v-deep .mobile-lead-dialog {
  max-width: calc(100vw - 24px);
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
  .duplicate-rule-select,
  .created-range-picker {
    width: 100%;
  }

  .lead-quality {
    grid-template-columns: 1fr;
  }

  .lead-table-desktop {
    display: none;
  }

  .mobile-lead-list {
    display: grid;
    gap: 10px;
  }

  .import-summary__stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .import-field-mapping__grid {
    grid-template-columns: 1fr;
  }

  .duplicate-group__header,
  .import-duplicate-item {
    align-items: flex-start;
    flex-direction: column;
    gap: 6px;
  }

  .pagination {
    text-align: left;
  }

  .lead-toolbar,
  .lead-toolbar .el-radio-group,
  .lead-toolbar .el-radio-button,
  .lead-toolbar .el-radio-button__inner {
    width: 100%;
  }

  .lead-toolbar .el-button {
    width: 100%;
    margin-left: 0;
  }

  .mobile-lead-card__meta {
    grid-template-columns: 1fr;
  }

  ::v-deep .mobile-lead-dialog {
    width: calc(100vw - 24px) !important;
    margin-top: 8vh !important;
  }

  ::v-deep .mobile-lead-dialog .el-dialog__body {
    max-height: 68vh;
    overflow-y: auto;
    padding: 14px;
  }

  ::v-deep .mobile-lead-dialog .el-dialog__footer {
    padding: 10px 14px 14px;
  }

  ::v-deep .mobile-lead-dialog .el-dialog__footer .el-button {
    width: 100%;
    margin: 0 0 8px;
  }

  ::v-deep .mobile-lead-dialog .el-dialog__footer .el-button:last-child {
    margin-bottom: 0;
  }

  ::v-deep .mobile-lead-detail-drawer {
    width: 92vw !important;
  }

  .mobile-follow-dialog-body {
    display: grid;
    gap: 10px;
  }

  .mobile-follow-dialog-body .follow-type-select,
  .mobile-follow-dialog-body .next-follow-picker {
    width: 100%;
  }

  .mobile-follow-form-actions {
    display: grid;
    grid-template-columns: 1fr;
    gap: 8px;
  }

  .mobile-follow-form-actions .el-button {
    width: 100%;
    margin-left: 0;
  }

  .drawer-actions {
    display: grid;
    grid-template-columns: 1fr;
    gap: 8px;
  }

  .drawer-actions .el-button {
    width: 100%;
    margin-left: 0;
  }
}
</style>
