<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 商机推进</p>
        <h1>商机管理</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-back" @click="openSalesWorkbench">返回工作台</el-button>
        <el-button icon="el-icon-refresh" :loading="loading || kanbanLoading" @click="loadCurrentView">刷新</el-button>
        <el-button type="primary" icon="el-icon-plus" @click="openOpportunityDialog">新增商机</el-button>
      </div>
    </div>

    <el-card shadow="never" class="opportunity-card">
      <div slot="header" class="card-head">
        <div class="card-title">
          <strong>{{ viewMode === 'kanban' ? '商机看板' : '商机列表' }}</strong>
          <span>商机用于承载金额、阶段、预计成交和下次跟进。</span>
        </div>
        <el-radio-group v-model="viewMode" size="mini" @change="onViewModeChange">
          <el-radio-button label="list">列表</el-radio-button>
          <el-radio-button label="kanban">看板</el-radio-button>
        </el-radio-group>
      </div>
      <el-form :inline="true" :model="opportunityFilters" size="small" class="opportunity-filters">
        <el-form-item label="管道">
          <el-select v-model="opportunityFilters.pipelineCode" clearable placeholder="全部管道" @change="onFilterPipelineChange">
            <el-option v-for="pipeline in pipelines" :key="pipeline.pipelineCode" :label="pipeline.pipelineName" :value="pipeline.pipelineCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="阶段">
          <el-select v-model="opportunityFilters.stage" clearable placeholder="全部阶段">
            <el-option v-for="stage in filterStages" :key="stage.value" :label="stage.label" :value="stage.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="opportunityFilters.status" clearable placeholder="全部状态">
            <el-option label="推进中" value="open" />
            <el-option label="赢单" value="won" />
            <el-option label="输单" value="lost" />
          </el-select>
        </el-form-item>
        <el-form-item label="金额">
          <el-input-number v-model="opportunityFilters.minAmountYuan" :min="0" :step="1000" placeholder="最低" />
          <span class="filter-separator">-</span>
          <el-input-number v-model="opportunityFilters.maxAmountYuan" :min="0" :step="1000" placeholder="最高" />
        </el-form-item>
        <el-form-item label="预计成交">
          <el-date-picker
            v-model="opportunityFilters.expectedCloseRange"
            type="daterange"
            value-format="yyyy-MM-dd"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="applyOpportunityFilters">筛选</el-button>
          <el-button @click="resetOpportunityFilters">重置</el-button>
        </el-form-item>
      </el-form>
      <div v-if="viewMode === 'list'" class="mobile-opportunity-actions">
        <el-button size="mini" :disabled="!selectedOpportunities.length" @click="openBulkAssignDialog">批量分配</el-button>
        <el-button size="mini" :disabled="!selectedOpportunities.length" @click="openBulkStageDialog">批量改阶段</el-button>
        <el-button size="mini" :disabled="!selectedOpportunities.length" @click="openBulkInvalidDialog">关闭无效</el-button>
      </div>
      <el-table
        v-if="viewMode === 'list'"
        class="opportunity-table-desktop"
        v-loading="loading"
        :data="opportunities"
        stripe
        empty-text="暂无商机"
        @selection-change="selectedOpportunities = $event"
      >
        <el-table-column type="selection" width="44" />
        <el-table-column prop="name" label="商机名称" min-width="160" />
        <el-table-column label="管道" width="120">
          <template slot-scope="scope">{{ pipelineName(scope.row.pipelineCode) }}</template>
        </el-table-column>
        <el-table-column prop="stageName" label="阶段" width="110" />
        <el-table-column label="关闭复盘" min-width="180">
          <template slot-scope="scope">
            <div v-if="scope.row.closeType" class="close-review-cell">
              <strong>{{ closeTypeName(scope.row.closeType) }}</strong>
              <span>{{ scope.row.closeReason || scope.row.lossReason || '未填写原因' }}</span>
            </div>
            <span v-else class="muted-text">-</span>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="120">
          <template slot-scope="scope">{{ formatMoney(scope.row.amountCent) }}</template>
        </el-table-column>
        <el-table-column prop="ownerName" label="负责人" width="110" />
        <el-table-column prop="expectedCloseDate" label="预计成交" width="130" />
        <el-table-column label="操作" width="300">
          <template slot-scope="scope">
            <el-button type="text" size="mini" @click="openEditOpportunityDialog(scope.row)">编辑</el-button>
            <el-button type="text" size="mini" @click="openQuickFollowDialog(scope.row)">跟进</el-button>
            <el-button type="text" size="mini" @click="openSalesPlaybook(scope.row, 'opportunity', 'stage')">内容助手</el-button>
            <el-button type="text" size="mini" @click="openLineItems(scope.row)">产品明细</el-button>
            <el-button type="text" size="mini" @click="openQuotes(scope.row)">报价单</el-button>
            <el-button type="text" size="mini" @click="generateContract(scope.row)">生成合同</el-button>
            <el-select
              v-model="scope.row.stage"
              size="mini"
              @change="stage => openStageAdvanceDialog(scope.row, stage)"
            >
              <el-option v-for="stage in pipelineStages(scope.row.pipelineCode)" :key="stage.value" :label="stage.label" :value="stage.value" />
            </el-select>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="viewMode === 'list' && opportunities.length" v-loading="loading" class="mobile-opportunity-list">
        <article v-for="opportunity in opportunities" :key="opportunity.id" class="mobile-opportunity-card">
          <div class="mobile-opportunity-card__head">
            <div>
              <strong>{{ opportunity.name }}</strong>
              <span>{{ pipelineName(opportunity.pipelineCode) }} · {{ opportunity.ownerName || '未分配' }}</span>
            </div>
            <el-tag size="small" :type="opportunity.status === 'open' ? 'success' : 'info'">
              {{ opportunity.stageName || opportunity.stage || '-' }}
            </el-tag>
          </div>
          <div class="mobile-opportunity-card__meta">
            <span>{{ formatMoney(opportunity.amountCent) }}</span>
            <span>预计 {{ opportunity.expectedCloseDate || '-' }}</span>
            <span>跟进 {{ formatDateTime(opportunity.nextFollowAt) }}</span>
          </div>
          <div v-if="opportunity.closeType" class="mobile-opportunity-card__review">
            {{ closeTypeName(opportunity.closeType) }} · {{ opportunity.closeReason || opportunity.lossReason || '未填写原因' }}
          </div>
          <div class="mobile-opportunity-bottom-actions">
            <el-button size="mini" @click="openEditOpportunityDialog(opportunity)">编辑</el-button>
            <el-button type="primary" size="mini" @click="openQuickFollowDialog(opportunity)">跟进</el-button>
            <el-button size="mini" @click="openSalesPlaybook(opportunity, 'opportunity', 'stage')">内容</el-button>
            <el-button size="mini" @click="openLineItems(opportunity)">产品</el-button>
            <el-button size="mini" @click="openQuotes(opportunity)">报价</el-button>
            <el-button size="mini" @click="generateContract(opportunity)">合同</el-button>
            <el-select
              v-model="opportunity.stage"
              size="mini"
              class="mobile-opportunity-stage-select"
              @change="stage => openStageAdvanceDialog(opportunity, stage)"
            >
              <el-option v-for="stage in pipelineStages(opportunity.pipelineCode)" :key="stage.value" :label="stage.label" :value="stage.value" />
            </el-select>
          </div>
        </article>
      </div>
      <div v-else v-loading="kanbanLoading" class="opportunity-kanban">
        <div class="kanban-summary">
          <span>{{ kanbanTotalText }}</span>
        </div>
        <div v-for="pipeline in kanbanPipelines" :key="pipeline.pipelineCode" class="kanban-pipeline">
          <div class="kanban-pipeline-head">
            <strong>{{ pipeline.pipelineName }}</strong>
          </div>
          <div class="kanban-stages">
            <section v-for="stage in pipeline.stages" :key="`${pipeline.pipelineCode}-${stage.stageCode}`" class="kanban-stage">
              <div class="kanban-stage-head">
                <strong>{{ stage.stageName }}</strong>
                <span>{{ stage.count || 0 }} 单 · {{ formatMoney(stage.amountCent) }}</span>
              </div>
              <div class="kanban-cards">
                <article v-for="card in stage.cards" :key="card.id" class="opportunity-kanban-card">
                  <div class="kanban-card-title">
                    <strong>{{ card.name }}</strong>
                    <el-tag size="mini" :type="card.status === 'open' ? 'success' : 'info'">{{ card.stageName }}</el-tag>
                  </div>
                  <div class="kanban-card-main">
                    <span>{{ formatMoney(card.amountCent) }}</span>
                    <span>{{ card.ownerName }}</span>
                  </div>
                  <div class="kanban-card-grid">
                    <span>预计成交</span>
                    <strong>{{ card.expectedCloseDate || '未填写' }}</strong>
                    <span>停滞天数</span>
                    <strong>{{ card.stalledDays || 0 }} 天</strong>
                    <span>下次跟进</span>
                    <strong>{{ formatDateTime(card.nextFollowAt) }}</strong>
                    <span>最近跟进</span>
                    <strong>{{ formatDateTime(card.lastFollowAt) }}</strong>
                    <span v-if="card.closeType">关闭复盘</span>
                    <strong v-if="card.closeType">{{ card.closeReason || card.lossReason || '未填写原因' }}</strong>
                  </div>
                  <div class="kanban-card-actions">
                    <el-button type="text" size="mini" @click="openEditOpportunityDialog(card)">编辑</el-button>
                    <el-button type="text" size="mini" @click="openQuickFollowDialog(card)">跟进</el-button>
                  </div>
                </article>
                <div v-if="!stage.cards || !stage.cards.length" class="kanban-stage-empty">暂无商机</div>
              </div>
            </section>
          </div>
        </div>
      </div>
      <div v-if="isCurrentViewEmpty" class="opportunity-empty-state empty-action-panel">
        <strong>先建立第一条销售商机</strong>
        <span>商机会承载金额、产品明细、报价、合同和阶段推进过程。</span>
        <el-button type="primary" size="small" icon="el-icon-plus" @click="openOpportunityDialog">新增商机</el-button>
      </div>
    </el-card>

    <el-dialog :title="opportunityDialog.mode === 'edit' ? '编辑商机' : '新增商机'" :visible.sync="opportunityDialog.visible" width="460px" custom-class="mobile-opportunity-dialog">
      <el-form ref="opportunityForm" :model="opportunityDialog.form" :rules="rules" label-width="100px">
        <el-form-item label="客户" prop="customerId">
          <el-select
            v-model="opportunityDialog.form.customerId"
            :disabled="opportunityDialog.mode === 'edit'"
            filterable
            class="full-field"
            placeholder="选择客户"
          >
            <el-option v-for="customer in customers" :key="customer.id" :label="customer.name" :value="customer.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="商机名称" prop="name">
          <el-input v-model.trim="opportunityDialog.form.name" maxlength="128" placeholder="例如：年度 CRM 采购" />
        </el-form-item>
        <el-form-item label="预计金额" prop="amountYuan">
          <el-input-number v-model="opportunityDialog.form.amountYuan" :min="0" :step="1000" class="full-field" />
        </el-form-item>
        <el-form-item label="销售管道" prop="pipelineCode">
          <el-select v-model="opportunityDialog.form.pipelineCode" class="full-field" @change="onDialogPipelineChange">
            <el-option v-for="pipeline in pipelines" :key="pipeline.pipelineCode" :label="pipeline.pipelineName" :value="pipeline.pipelineCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="阶段" prop="stage">
          <el-select v-model="opportunityDialog.form.stage" class="full-field">
            <el-option v-for="stage in dialogOpenStages" :key="stage.value" :label="stage.label" :value="stage.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="预计成交日">
          <el-date-picker v-model="opportunityDialog.form.expectedCloseDate" value-format="yyyy-MM-dd" class="full-field" />
        </el-form-item>
        <el-form-item label="下次跟进">
          <el-date-picker
            v-model="opportunityDialog.form.nextFollowAt"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            class="full-field"
          />
        </el-form-item>
      </el-form>
      <el-alert
        v-if="opportunityDraftRetry.visible"
        class="mobile-draft-alert mobile-safe-break"
        title="冲突提示"
        :description="opportunityDraftRetry.message"
        type="warning"
        show-icon
        :closable="false"
      />
      <span slot="footer" class="mobile-draft-footer-actions">
        <el-button @click="saveOpportunityDraftManually">暂存草稿</el-button>
        <el-button @click="discardOpportunityDraft">放弃草稿</el-button>
        <el-button v-if="opportunityDraftRetry.visible" type="warning" @click="retrySubmitOpportunityDraft">重试提交</el-button>
        <el-button type="primary" :loading="opportunityDialog.submitting" @click="saveOpportunity">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="推进阶段" :visible.sync="stageAdvanceDialog.visible" width="420px" custom-class="mobile-opportunity-dialog">
      <el-form label-width="100px">
        <el-form-item label="目标阶段">
          <el-input :value="stageAdvanceDialog.stageName" disabled />
        </el-form-item>
        <el-form-item v-if="requiredStageFields.includes('lossReason') && !isClosedStage(stageAdvanceDialog.row && stageAdvanceDialog.row.pipelineCode, stageAdvanceDialog.stage)" label="输单原因">
          <el-input v-model.trim="stageAdvanceDialog.form.lossReason" maxlength="255" />
        </el-form-item>
        <template v-if="isClosedStage(stageAdvanceDialog.row && stageAdvanceDialog.row.pipelineCode, stageAdvanceDialog.stage)">
          <el-form-item :label="isWonStage(stageAdvanceDialog.row && stageAdvanceDialog.row.pipelineCode, stageAdvanceDialog.stage) ? '赢单原因' : '关闭原因'">
            <el-input v-model.trim="stageAdvanceDialog.form.closeReason" maxlength="255" />
          </el-form-item>
          <el-form-item label="相关竞品">
            <el-input v-model.trim="stageAdvanceDialog.form.closeCompetitor" maxlength="128" />
          </el-form-item>
          <el-form-item :label="isWonStage(stageAdvanceDialog.row && stageAdvanceDialog.row.pipelineCode, stageAdvanceDialog.stage) ? '赢单复盘' : '关闭复盘'">
            <el-input v-model.trim="stageAdvanceDialog.form.closeReview" type="textarea" maxlength="500" />
          </el-form-item>
          <el-form-item label="下一步动作">
            <el-input v-model.trim="stageAdvanceDialog.form.closeNextStep" type="textarea" maxlength="500" />
          </el-form-item>
        </template>
        <el-form-item v-if="requiredStageFields.includes('expectedCloseDate')" label="预计成交日">
          <el-date-picker v-model="stageAdvanceDialog.form.expectedCloseDate" value-format="yyyy-MM-dd" class="full-field" />
        </el-form-item>
        <el-form-item v-if="requiredStageFields.includes('nextFollowAt')" label="下次跟进">
          <el-date-picker
            v-model="stageAdvanceDialog.form.nextFollowAt"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            class="full-field"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="cancelStageAdvance">取消</el-button>
        <el-button type="primary" :loading="stageAdvanceDialog.submitting" @click="submitStageAdvance">确认</el-button>
      </span>
    </el-dialog>

    <el-dialog title="批量处理商机" :visible.sync="bulkOperationDialog.visible" width="420px" custom-class="mobile-opportunity-dialog">
      <el-form label-width="100px">
        <el-form-item v-if="bulkOperationDialog.mode === 'assign'" label="负责人">
          <el-select v-model="bulkOperationDialog.form.ownerUserId" class="full-field" filterable placeholder="请选择负责人">
            <el-option v-for="member in tenantMembers" :key="member.userId" :label="member.name" :value="member.userId" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="bulkOperationDialog.mode === 'stage'" label="阶段">
          <el-select v-model="bulkOperationDialog.form.stage" class="full-field" placeholder="请选择阶段">
            <el-option v-for="stage in bulkStageOptions" :key="stage.value" :label="stage.label" :value="stage.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="bulkOperationDialog.mode !== 'assign' && bulkRequiredStageFields.includes('lossReason') && !isBulkClosedStage" label="输单原因">
          <el-input v-model.trim="bulkOperationDialog.form.lossReason" maxlength="255" placeholder="例如：价格过高" />
        </el-form-item>
        <template v-if="bulkOperationDialog.mode !== 'assign' && isBulkClosedStage">
          <el-form-item :label="isBulkWonStage ? '赢单原因' : '关闭原因'">
            <el-input v-model.trim="bulkOperationDialog.form.closeReason" maxlength="255" />
          </el-form-item>
          <el-form-item label="相关竞品">
            <el-input v-model.trim="bulkOperationDialog.form.closeCompetitor" maxlength="128" />
          </el-form-item>
          <el-form-item :label="isBulkWonStage ? '赢单复盘' : '关闭复盘'">
            <el-input v-model.trim="bulkOperationDialog.form.closeReview" type="textarea" maxlength="500" />
          </el-form-item>
          <el-form-item label="下一步动作">
            <el-input v-model.trim="bulkOperationDialog.form.closeNextStep" type="textarea" maxlength="500" />
          </el-form-item>
        </template>
        <el-form-item v-if="bulkOperationDialog.mode === 'stage' && bulkRequiredStageFields.includes('expectedCloseDate')" label="预计成交日">
          <el-date-picker v-model="bulkOperationDialog.form.expectedCloseDate" value-format="yyyy-MM-dd" class="full-field" />
        </el-form-item>
        <el-form-item v-if="bulkOperationDialog.mode === 'stage' && bulkRequiredStageFields.includes('nextFollowAt')" label="下次跟进">
          <el-date-picker
            v-model="bulkOperationDialog.form.nextFollowAt"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            class="full-field"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="bulkOperationDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="bulkOperationDialog.submitting" @click="submitBulkOperation">确认</el-button>
      </span>
    </el-dialog>

    <el-dialog title="快捷跟进" :visible.sync="quickFollowDialog.visible" width="420px" custom-class="mobile-opportunity-dialog mobile-quick-follow-dialog">
      <el-form ref="quickFollowForm" :model="quickFollowDialog.form" label-width="100px" class="mobile-opportunity-follow-form">
        <el-form-item label="任务标题">
          <el-input v-model.trim="quickFollowDialog.form.title" maxlength="120" />
        </el-form-item>
        <el-form-item label="跟进时间">
          <el-date-picker v-model="quickFollowDialog.form.dueAt" type="datetime" value-format="yyyy-MM-ddTHH:mm:ss" class="full-field" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model.trim="quickFollowDialog.form.content" type="textarea" maxlength="500" />
        </el-form-item>
      </el-form>
      <el-alert
        v-if="opportunityFollowDraftRetry.visible"
        class="mobile-draft-alert mobile-safe-break"
        title="冲突提示"
        :description="opportunityFollowDraftRetry.message"
        type="warning"
        show-icon
        :closable="false"
      />
      <span slot="footer" class="mobile-draft-footer-actions">
        <el-button @click="saveOpportunityFollowDraftManually">暂存草稿</el-button>
        <el-button @click="discardOpportunityFollowDraft">放弃草稿</el-button>
        <el-button v-if="opportunityFollowDraftRetry.visible" type="warning" @click="retrySubmitOpportunityFollowDraft">重试提交</el-button>
        <el-button type="primary" :loading="quickFollowDialog.submitting" @click="submitQuickFollow">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="报价版本" :visible.sync="quoteDialog.visible" width="760px" custom-class="mobile-opportunity-dialog">
      <el-table :data="quoteDialog.quotes" size="small" empty-text="暂无报价">
        <el-table-column prop="quoteName" label="报价单" min-width="150" />
        <el-table-column label="报价版本" width="90">
          <template slot-scope="{ row }">V{{ row.versionNo || 1 }}</template>
        </el-table-column>
        <el-table-column label="金额" width="110">
          <template slot-scope="{ row }">{{ formatMoney(row.totalAmountCent) }}</template>
        </el-table-column>
        <el-table-column prop="validUntil" label="有效期" width="110" />
        <el-table-column prop="discountReason" label="折扣原因" min-width="140" />
        <el-table-column label="审批状态" width="110">
          <template slot-scope="{ row }">{{ approvalStatusText(row) }}</template>
        </el-table-column>
        <el-table-column label="触发原因" min-width="130">
          <template slot-scope="{ row }">{{ approvalTriggerText(row) }}</template>
        </el-table-column>
        <el-table-column label="状态历史" min-width="120">
          <template slot-scope="{ row }">{{ quoteStatusHistoryText(row) }}</template>
        </el-table-column>
        <el-table-column label="内容" width="90">
          <template slot-scope="{ row }">
            <el-button type="text" size="mini" @click="openSalesPlaybook(row, 'quote', 'quote')">说明</el-button>
          </template>
        </el-table-column>
      </el-table>
      <span slot="footer">
        <el-button @click="quoteDialog.visible = false">关闭</el-button>
        <el-button type="primary" :loading="quoteDialog.loading" @click="reviseCurrentQuote">复制修订</el-button>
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
  bulkAssignTenantOpportunities,
  bulkChangeTenantOpportunityStage,
  bulkCloseInvalidTenantOpportunities,
  createTenantContractFromOpportunity,
  createTenantFollowTask,
  createTenantOpportunity,
  createTenantQuoteFromOpportunity,
  fetchTenantCustomers,
  fetchTenantOpportunityKanban,
  fetchTenantOpportunityLineItems,
  fetchTenantOpportunities,
  fetchTenantQuotes,
  fetchTenantSalesProcess,
  fetchTenantMembers,
  reviseTenantQuote,
  saveTenantOpportunityLineItems,
  updateTenantOpportunity,
  updateTenantOpportunityStage,
  updateTenantQuoteStatus
} from '../api/tenant'
import { discardMobileFormDraft, restoreMobileFormDraft, saveMobileFormDraft } from '../utils/mobileDraftStorage'
import { buildMobileDraftRetryState } from '../utils/mobileDraftRetry'
import { buildPlanLimitMessageFromError } from '../utils/planLimitMessages'
import SalesPlaybookAssistant from '../components/crm/SalesPlaybookAssistant.vue'

export default {
  name: 'TenantOpportunities',
  components: {
    SalesPlaybookAssistant
  },
  data() {
    return {
      salesPlaybook: { visible: false, objectType: 'opportunity', objectId: null, sceneType: 'stage' },
      loading: false,
      kanbanLoading: false,
      viewMode: 'list',
      opportunityFilters: {
        stage: '',
        status: '',
        pipelineCode: '',
        minAmountYuan: null,
        maxAmountYuan: null,
        expectedCloseRange: []
      },
      opportunities: [],
      opportunityKanban: {
        pipelines: [],
        totalCount: 0,
        totalAmountCent: 0
      },
      customers: [],
      tenantMembers: [],
      selectedOpportunities: [],
      quoteDialog: {
        visible: false,
        loading: false,
        opportunity: null,
        quotes: []
      },
      defaultPipelineCode: 'default',
      pipelines: [
        {
          pipelineCode: 'default',
          pipelineName: '默认销售流程',
          stages: [
            { label: '需求确认', value: 'qualified', stageType: 'open' },
            { label: '报价方案', value: 'proposal', stageType: 'open' },
            { label: '谈判推进', value: 'negotiation', stageType: 'open' },
            { label: '赢单', value: 'won', stageType: 'won' },
            { label: '输单', value: 'lost', stageType: 'lost', requiredFields: ['lossReason'] }
          ]
        }
      ],
      stages: [
        { label: '需求确认', value: 'qualified', stageType: 'open' },
        { label: '报价方案', value: 'proposal', stageType: 'open' },
        { label: '谈判推进', value: 'negotiation', stageType: 'open' },
        { label: '赢单', value: 'won', stageType: 'won' },
        { label: '输单', value: 'lost', stageType: 'lost', requiredFields: ['lossReason'] }
      ],
      stageAdvanceDialog: {
        visible: false,
        submitting: false,
        row: null,
        stage: '',
        stageName: '',
        form: {
          lossReason: '',
          lostCompetitor: '',
          lostReview: '',
          lostNextStep: '',
          closeReason: '',
          closeCompetitor: '',
          closeReview: '',
          closeNextStep: '',
          expectedCloseDate: '',
          nextFollowAt: ''
        }
      },
      opportunityDialog: {
        visible: false,
        submitting: false,
        mode: 'create',
        editingId: null,
        form: {
          customerId: null,
          name: '',
          amountYuan: 0,
          pipelineCode: 'default',
          stage: 'qualified',
          expectedCloseDate: '',
          nextFollowAt: ''
        }
      },
      opportunityDraftRetry: {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      },
      bulkOperationDialog: {
        visible: false,
        submitting: false,
        mode: '',
        form: {
          ownerUserId: null,
          stage: '',
          lossReason: '无效商机',
          lostCompetitor: '',
          lostReview: '',
          lostNextStep: '',
          closeReason: '',
          closeCompetitor: '',
          closeReview: '',
          closeNextStep: '',
          expectedCloseDate: '',
          nextFollowAt: ''
        }
      },
      quickFollowDialog: {
        visible: false,
        submitting: false,
        row: null,
        form: {
          title: '',
          dueAt: '',
          content: ''
        }
      },
      opportunityFollowDraftRetry: {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      },
      rules: {
        customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
        name: [{ required: true, message: '请输入商机名称', trigger: 'blur' }],
        amountYuan: [{ required: true, message: '请输入预计金额', trigger: 'change' }],
        stage: [{ required: true, message: '请选择阶段', trigger: 'change' }]
      }
    }
  },
  computed: {
    openStages() {
      return this.stages.filter(stage => stage.stageType === 'open')
    },
    bulkPipelineCode() {
      const row = this.selectedOpportunities[0]
      return row && row.pipelineCode ? row.pipelineCode : this.defaultPipelineCode
    },
    bulkStageOptions() {
      return this.pipelineStages(this.bulkPipelineCode)
    },
    bulkTargetStageDefinition() {
      if (this.bulkOperationDialog.mode === 'invalid') {
        return this.stageDefinition(this.bulkPipelineCode, 'lost') || { value: 'lost', stageType: 'lost', requiredFields: ['lossReason'] }
      }
      return this.stageDefinition(this.bulkPipelineCode, this.bulkOperationDialog.form.stage)
    },
    bulkRequiredStageFields() {
      const stage = this.bulkTargetStageDefinition
      return stage && Array.isArray(stage.requiredFields) ? stage.requiredFields : []
    },
    isBulkLostStage() {
      const stage = this.bulkTargetStageDefinition
      return stage && stage.stageType === 'lost'
    },
    isBulkWonStage() {
      const stage = this.bulkTargetStageDefinition
      return stage && stage.stageType === 'won'
    },
    isBulkClosedStage() {
      const stage = this.bulkTargetStageDefinition
      return stage && (stage.stageType === 'won' || stage.stageType === 'lost')
    },
    filterStages() {
      return this.opportunityFilters.pipelineCode
        ? this.pipelineStages(this.opportunityFilters.pipelineCode)
        : this.stages
    },
    dialogOpenStages() {
      return this.pipelineStages(this.opportunityDialog.form.pipelineCode)
        .filter(stage => stage.stageType === 'open')
    },
    requiredStageFields() {
      const stage = this.stageDefinition(this.stageAdvanceDialog.row && this.stageAdvanceDialog.row.pipelineCode,
        this.stageAdvanceDialog.stage)
      return stage && Array.isArray(stage.requiredFields) ? stage.requiredFields : []
    },
    kanbanPipelines() {
      return Array.isArray(this.opportunityKanban.pipelines) ? this.opportunityKanban.pipelines : []
    },
    kanbanTotalText() {
      return `${this.opportunityKanban.totalCount || 0} 单 · ${this.formatMoney(this.opportunityKanban.totalAmountCent)}`
    },
    isCurrentViewEmpty() {
      if (this.viewMode === 'kanban') {
        return !this.kanbanLoading && !this.kanbanPipelines.some(pipeline =>
          (pipeline.stages || []).some(stage => stage.cards && stage.cards.length)
        )
      }
      return !this.loading && !this.opportunities.length
    }
  },
  async created() {
    await this.loadSalesProcess()
    await this.loadCurrentView()
    await this.openOpportunityDialogFromRoute()
  },
  methods: {
    // 从商机、报价或合同链路打开内容助手，场景由当前业务动作决定。
    openSalesPlaybook(row, objectType, sceneType) {
      this.salesPlaybook = {
        visible: true,
        objectType,
        objectId: row.id,
        sceneType
      }
    },
    // 构造商机页移动端草稿公共作用域，按租户、用户、对象和页面隔离本地草稿。
    mobileDraftBaseScope(objectType, objectId) {
      const user = (this.$store && this.$store.state && this.$store.state.user) || {}
      const tenant = (this.$store && this.$store.state && this.$store.state.tenant) || {}
      return {
        tenantId: user.tenantId || tenant.id || tenant.name || 'tenant',
        userId: user.userId || user.id || user.username || 'user',
        objectType,
        objectId: objectId || 'new',
        sourcePage: this.$route ? this.$route.path : 'tenant-opportunities'
      }
    },
    // 生成商机编辑草稿作用域，新增商机和既有商机互不覆盖。
    opportunityDraftScope() {
      return this.mobileDraftBaseScope('opportunity', this.opportunityDialog.editingId || 'new')
    },
    // 打开商机表单时恢复本机草稿，仍保留服务端或路由预设字段作为默认值。
    restoreOpportunityDraftIfPresent() {
      const draft = restoreMobileFormDraft(this.opportunityDraftScope())
      if (draft && draft.payload) {
        this.opportunityDialog.form = Object.assign({}, this.opportunityDialog.form, draft.payload)
        this.$message.info('已恢复本机商机草稿')
      }
    },
    // 商机表单校验或提交失败时保存草稿，便于移动端稍后继续填写。
    saveOpportunityDraft() {
      saveMobileFormDraft(this.opportunityDraftScope(), this.opportunityDialog.form)
    },
    // 用户主动暂存商机草稿时保留弹窗状态，便于继续补充金额和阶段。
    saveOpportunityDraftManually() {
      this.saveOpportunityDraft()
      this.$message.success('商机草稿已暂存')
    },
    // 商机保存成功后清理对应草稿，避免旧内容覆盖下一次打开。
    clearOpportunityDraft() {
      discardMobileFormDraft(this.opportunityDraftScope())
      this.opportunityDraftRetry = {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      }
    },
    // 用户放弃商机草稿时清理本地记录并关闭商机弹窗。
    discardOpportunityDraft() {
      this.clearOpportunityDraft()
      this.opportunityDialog.visible = false
      this.$message.info('商机草稿已放弃')
    },
    // 记录商机提交失败状态，给出权限、冲突或必填字段提示。
    registerOpportunityDraftFailure(error) {
      this.saveOpportunityDraft()
      this.opportunityDraftRetry = buildMobileDraftRetryState(error, '商机提交失败，草稿已保留')
    },
    // 重试商机草稿提交时复用原保存入口，由服务端重新校验权限和对象状态。
    retrySubmitOpportunityDraft() {
      this.opportunityDraftRetry.visible = false
      this.saveOpportunity()
    },
    // 生成商机快捷跟进草稿作用域，按商机编号隔离不同跟进任务。
    opportunityFollowDraftScope() {
      const row = this.quickFollowDialog.row || {}
      return this.mobileDraftBaseScope('opportunity-follow', row.id || 'new')
    },
    // 打开快捷跟进弹窗时恢复未提交任务内容。
    restoreOpportunityFollowDraftIfPresent() {
      const draft = restoreMobileFormDraft(this.opportunityFollowDraftScope())
      if (draft && draft.payload) {
        this.quickFollowDialog.form = Object.assign({}, this.quickFollowDialog.form, draft.payload)
        this.$message.info('已恢复本机商机跟进草稿')
      }
    },
    // 快捷跟进提交失败时保存草稿，等待后续重试流程处理。
    saveOpportunityFollowDraft() {
      saveMobileFormDraft(this.opportunityFollowDraftScope(), this.quickFollowDialog.form)
    },
    // 用户主动暂存商机跟进草稿时保留当前商机上下文。
    saveOpportunityFollowDraftManually() {
      this.saveOpportunityFollowDraft()
      this.$message.success('商机跟进草稿已暂存')
    },
    // 快捷跟进提交成功后清理当前商机草稿。
    clearOpportunityFollowDraft() {
      discardMobileFormDraft(this.opportunityFollowDraftScope())
      this.opportunityFollowDraftRetry = {
        visible: false,
        status: '',
        message: '',
        failedAt: ''
      }
    },
    // 用户放弃商机跟进草稿时关闭快捷跟进弹窗。
    discardOpportunityFollowDraft() {
      this.clearOpportunityFollowDraft()
      this.quickFollowDialog.visible = false
      this.$message.info('商机跟进草稿已放弃')
    },
    // 记录商机快捷跟进提交失败状态，保留当前任务标题和说明。
    registerOpportunityFollowDraftFailure(error) {
      this.saveOpportunityFollowDraft()
      this.opportunityFollowDraftRetry = buildMobileDraftRetryState(error, '商机跟进提交失败，草稿已保留')
    },
    // 重试商机快捷跟进时复用原接口，服务端重新校验商机状态和权限。
    retrySubmitOpportunityFollowDraft() {
      this.opportunityFollowDraftRetry.visible = false
      this.submitQuickFollow()
    },
    // 加载租户销售流程配置，商机筛选、新建和阶段推进都使用同一阶段来源。
    async loadSalesProcess() {
      try {
        const response = await fetchTenantSalesProcess()
        const process = response.data.data || {}
        this.defaultPipelineCode = process.defaultPipelineCode || 'default'
        const pipelines = Array.isArray(process.pipelines) ? process.pipelines : []
        if (pipelines.length) {
          this.pipelines = pipelines.map(pipeline => ({
            pipelineCode: pipeline.pipelineCode,
            pipelineName: pipeline.pipelineName,
            stages: (pipeline.stages || []).map(stage => ({
              label: stage.stageName,
              value: stage.stageCode,
              stageType: stage.stageType || 'open',
              requiredFields: Array.isArray(stage.requiredFields) ? stage.requiredFields : []
            }))
          }))
        }
        const stages = Array.isArray(process.stages) ? process.stages : []
        if (stages.length) {
          this.stages = stages.map(stage => ({
            label: stage.stageName,
            value: stage.stageCode,
            stageType: stage.stageType || 'open',
            requiredFields: Array.isArray(stage.requiredFields) ? stage.requiredFields : []
          }))
        }
      } catch (error) {
        this.$message.error('销售流程配置加载失败')
      }
    },
    // 按筛选条件加载商机列表，普通销售伪造负责人等范围扩展参数仍由后端忽略。
    async loadOpportunities() {
      this.loading = true
      try {
        const response = await fetchTenantOpportunities(this.buildOpportunityParams())
        this.opportunities = response.data.data || []
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.opportunities = []
        this.$message.error(message || '商机列表加载失败')
      } finally {
        this.loading = false
      }
    },
    // 加载商机看板，后端按同一筛选参数聚合管道和阶段卡片。
    async loadOpportunityKanban() {
      this.kanbanLoading = true
      try {
        const response = await fetchTenantOpportunityKanban(this.buildOpportunityParams())
        this.opportunityKanban = response.data.data || { pipelines: [], totalCount: 0, totalAmountCent: 0 }
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.opportunityKanban = { pipelines: [], totalCount: 0, totalAmountCent: 0 }
        this.$message.error(message || '商机看板加载失败')
      } finally {
        this.kanbanLoading = false
      }
    },
    async loadCurrentView() {
      if (this.viewMode === 'kanban') {
        await this.loadOpportunityKanban()
        return
      }
      await this.loadOpportunities()
    },
    // 加载租户可用成员，批量分配只展示后端仍会二次校验的候选负责人。
    async loadTenantMembers() {
      if (this.tenantMembers.length) {
        return
      }
      try {
        const response = await fetchTenantMembers()
        this.tenantMembers = (response.data.data || []).filter(member => member.userId && member.status === 'active')
      } catch (error) {
        this.tenantMembers = []
      }
    },
    // 组装商机查询参数，只提交实际填写的筛选项，租户和负责人范围由后端决定。
    buildOpportunityParams() {
      const filters = this.opportunityFilters
      const params = {}
      if (filters.pipelineCode) {
        params.pipelineCode = filters.pipelineCode
      }
      if (filters.stage) {
        params.stage = filters.stage
      }
      if (filters.status) {
        params.status = filters.status
      }
      if (filters.minAmountYuan !== null && filters.minAmountYuan !== undefined) {
        params.minAmountCent = Math.round(Number(filters.minAmountYuan || 0) * 100)
      }
      if (filters.maxAmountYuan !== null && filters.maxAmountYuan !== undefined) {
        params.maxAmountCent = Math.round(Number(filters.maxAmountYuan || 0) * 100)
      }
      if (filters.expectedCloseRange && filters.expectedCloseRange.length === 2) {
        params.expectedCloseStart = filters.expectedCloseRange[0]
        params.expectedCloseEnd = filters.expectedCloseRange[1]
      }
      return params
    },
    async applyOpportunityFilters() {
      await this.loadCurrentView()
    },
    async resetOpportunityFilters() {
      this.opportunityFilters = {
        stage: '',
        status: '',
        pipelineCode: '',
        minAmountYuan: null,
        maxAmountYuan: null,
        expectedCloseRange: []
      }
      await this.loadCurrentView()
    },
    selectedOpportunityIds() {
      return this.selectedOpportunities.map(row => row.id).filter(Boolean)
    },
    async openBulkAssignDialog() {
      await this.loadTenantMembers()
      this.bulkOperationDialog = {
        visible: true,
        submitting: false,
        mode: 'assign',
        form: {
          ownerUserId: this.tenantMembers.length ? this.tenantMembers[0].userId : null,
          stage: '',
          lossReason: '无效商机',
          lostCompetitor: '',
          lostReview: '',
          lostNextStep: '',
          closeReason: '',
          closeCompetitor: '',
          closeReview: '',
          closeNextStep: '',
          expectedCloseDate: '',
          nextFollowAt: ''
        }
      }
    },
    openBulkStageDialog() {
      const stages = this.bulkStageOptions
      const defaultStage = stages.length ? stages[0].value : this.defaultOpenStage(this.bulkPipelineCode)
      this.bulkOperationDialog = {
        visible: true,
        submitting: false,
        mode: 'stage',
        form: {
          ownerUserId: null,
          stage: defaultStage,
          lossReason: '',
          lostCompetitor: '',
          lostReview: '',
          lostNextStep: '',
          closeReason: '',
          closeCompetitor: '',
          closeReview: '',
          closeNextStep: '',
          expectedCloseDate: '',
          nextFollowAt: ''
        }
      }
    },
    openBulkInvalidDialog() {
      this.bulkOperationDialog = {
        visible: true,
        submitting: false,
        mode: 'invalid',
        form: {
          ownerUserId: null,
          stage: '',
          lossReason: '无效商机',
          lostCompetitor: '',
          lostReview: '',
          lostNextStep: '',
          closeReason: '无效商机',
          closeCompetitor: '',
          closeReview: '',
          closeNextStep: '',
          expectedCloseDate: '',
          nextFollowAt: ''
        }
      }
    },
    // 提交商机批量操作，只提交选中编号和动作参数，租户、权限和数据范围由后端逐条判断。
    async submitBulkOperation() {
      const opportunityIds = this.selectedOpportunityIds()
      if (!opportunityIds.length) {
        this.$message.error('请选择商机')
        return
      }
      const form = this.bulkOperationDialog.form
      if (!this.validateBulkStageAdmission(form)) {
        return
      }
      this.bulkOperationDialog.submitting = true
      try {
        if (this.bulkOperationDialog.mode === 'assign') {
          await bulkAssignTenantOpportunities({ opportunityIds, ownerUserId: form.ownerUserId })
        } else if (this.bulkOperationDialog.mode === 'stage') {
          await bulkChangeTenantOpportunityStage({
            opportunityIds,
            stage: form.stage,
            lossReason: this.isBulkLostStage ? (form.lossReason || form.closeReason || null) : null,
            lostCompetitor: this.isBulkLostStage ? (form.lostCompetitor || form.closeCompetitor || null) : null,
            lostReview: this.isBulkLostStage ? (form.lostReview || form.closeReview || null) : null,
            lostNextStep: this.isBulkLostStage ? (form.lostNextStep || form.closeNextStep || null) : null,
            closeReason: form.closeReason || form.lossReason || null,
            closeCompetitor: form.closeCompetitor || form.lostCompetitor || null,
            closeReview: form.closeReview || form.lostReview || null,
            closeNextStep: form.closeNextStep || form.lostNextStep || null,
            expectedCloseDate: form.expectedCloseDate || null,
            nextFollowAt: form.nextFollowAt || null
          })
        } else {
          await bulkCloseInvalidTenantOpportunities({
            opportunityIds,
            lossReason: form.lossReason || '无效商机',
            lostCompetitor: form.lostCompetitor || form.closeCompetitor || null,
            lostReview: form.lostReview || form.closeReview || null,
            lostNextStep: form.lostNextStep || form.closeNextStep || null,
            closeReason: form.closeReason || form.lossReason || '无效商机',
            closeCompetitor: form.closeCompetitor || form.lostCompetitor || null,
            closeReview: form.closeReview || form.lostReview || null,
            closeNextStep: form.closeNextStep || form.lostNextStep || null
          })
        }
        this.$message.success('商机批量操作已提交')
        this.bulkOperationDialog.visible = false
        await this.loadCurrentView()
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || '商机批量操作失败')
      } finally {
        this.bulkOperationDialog.submitting = false
      }
    },
    // 批量阶段动作提交前按销售流程配置提示必填项，后端仍会逐条做最终准入校验。
    validateBulkStageAdmission(form) {
      if (this.bulkOperationDialog.mode === 'assign') {
        return true
      }
      if (this.bulkOperationDialog.mode === 'stage' && !form.stage) {
        this.$message.error('请选择阶段')
        return false
      }
      const closeReason = form.closeReason || form.lossReason
      if (this.bulkRequiredStageFields.includes('lossReason') && !closeReason) {
        this.$message.error('请填写输单原因')
        return false
      }
      if (this.isBulkClosedStage) {
        if (!closeReason) {
          this.$message.error(this.isBulkWonStage ? '请填写赢单原因' : '请填写关闭原因')
          return false
        }
        if (!form.closeCompetitor && !form.lostCompetitor) {
          this.$message.error('请填写相关竞品')
          return false
        }
        if ((!form.closeReview && !form.lostReview) || (!form.closeNextStep && !form.lostNextStep)) {
          this.$message.error(this.isBulkLostStage ? '请填写批量输单复盘说明和下一步建议' : '请填写批量关闭复盘说明和下一步动作')
          return false
        }
      }
      if (this.bulkRequiredStageFields.includes('expectedCloseDate') && !form.expectedCloseDate) {
        this.$message.error('请选择预计成交日')
        return false
      }
      if (this.bulkRequiredStageFields.includes('nextFollowAt') && !form.nextFollowAt) {
        this.$message.error('请选择下次跟进时间')
        return false
      }
      return true
    },
    // 切换管道筛选时清空阶段筛选，避免保留另一个管道下的阶段编码。
    onFilterPipelineChange() {
      this.opportunityFilters.stage = ''
    },
    // 打开新增商机弹窗前加载客户列表，客户范围仍由后端登录态限制。
    async openOpportunityDialog(preset = {}) {
      try {
        const response = await fetchTenantCustomers()
        this.customers = response.data.data || []
      } catch (error) {
        this.customers = []
        this.$message.error('客户列表加载失败')
      }
      this.opportunityDialog.form = {
        customerId: preset.customerId || null,
        name: preset.name || '',
        amountYuan: 0,
        pipelineCode: preset.pipelineCode || this.defaultPipelineCode,
        stage: this.defaultOpenStage(preset.pipelineCode || this.defaultPipelineCode),
        expectedCloseDate: '',
        nextFollowAt: ''
      }
      this.opportunityDialog.mode = 'create'
      this.opportunityDialog.editingId = null
      this.opportunityDialog.visible = true
      this.restoreOpportunityDraftIfPresent()
      this.$nextTick(() => {
        if (this.$refs.opportunityForm) {
          this.$refs.opportunityForm.clearValidate()
        }
      })
    },
    // 从线索转客户连续动作进入时，自动打开商机弹窗并预选刚创建的客户。
    async openOpportunityDialogFromRoute() {
      if (this.$route.query.createOpportunity !== '1') {
        return
      }
      const customerId = this.$route.query.customerId ? Number(this.$route.query.customerId) : null
      const customerName = this.$route.query.customerName || ''
      await this.openOpportunityDialog({
        customerId,
        name: customerName ? `${customerName} 商机` : ''
      })
    },
    // 打开编辑弹窗时保留原客户归属，只允许改销售推进字段。
    async openEditOpportunityDialog(row) {
      if (!this.customers.length) {
        try {
          const response = await fetchTenantCustomers()
          this.customers = response.data.data || []
        } catch (error) {
          this.customers = []
        }
      }
      this.opportunityDialog.mode = 'edit'
      this.opportunityDialog.editingId = row.id
      this.opportunityDialog.form = {
        customerId: row.customerId,
        name: row.name,
        amountYuan: Number(row.amountCent || 0) / 100,
        pipelineCode: row.pipelineCode || this.defaultPipelineCode,
        stage: row.stage,
        expectedCloseDate: row.expectedCloseDate || '',
        nextFollowAt: row.nextFollowAt || ''
      }
      this.opportunityDialog.visible = true
      this.restoreOpportunityDraftIfPresent()
      this.$nextTick(() => {
        if (this.$refs.opportunityForm) {
          this.$refs.opportunityForm.clearValidate()
        }
      })
    },
    // 打开商机快捷跟进任务弹窗，默认把商机作为任务来源写入，便于工作台继续追踪。
    openQuickFollowDialog(row) {
      this.quickFollowDialog = {
        visible: true,
        submitting: false,
        row,
        form: {
          title: `跟进商机：${row.name}`,
          dueAt: row.nextFollowAt || '',
          content: ''
        }
      }
      this.restoreOpportunityFollowDraftIfPresent()
    },
    // 保存商机快捷跟进任务，任务负责人沿用商机负责人，租户边界由后端登录态确认。
    async submitQuickFollow() {
      const row = this.quickFollowDialog.row
      if (!row) {
        this.registerOpportunityFollowDraftFailure({
          response: { status: 409, data: { message: '商机对象已变化' } }
        })
        return
      }
      this.quickFollowDialog.submitting = true
      try {
        await createTenantFollowTask({
          ownerUserId: row.ownerUserId,
          sourceType: 'opportunity',
          sourceId: row.id,
          title: this.quickFollowDialog.form.title || `跟进商机：${row.name}`,
          dueAt: this.quickFollowDialog.form.dueAt || row.nextFollowAt || null,
          content: this.quickFollowDialog.form.content || null
        })
        this.clearOpportunityFollowDraft()
        this.$message.success('跟进任务已创建')
        this.quickFollowDialog.visible = false
      } catch (error) {
        this.registerOpportunityFollowDraftFailure(error)
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || this.opportunityFollowDraftRetry.message)
      } finally {
        this.quickFollowDialog.submitting = false
      }
    },
    async saveOpportunity() {
      if (this.opportunityDialog.mode === 'edit') {
        await this.updateOpportunity()
        return
      }
      await this.createOpportunity()
    },
    // 创建商机时前端只提交业务字段，租户、负责人权限和套餐由后端判断。
    async createOpportunity() {
      try {
        await this.$refs.opportunityForm.validate()
      } catch (error) {
        this.registerOpportunityDraftFailure({
          response: { status: 422, data: { message: '必填字段缺失' } }
        })
        return
      }
      this.opportunityDialog.submitting = true
      try {
        const form = this.opportunityDialog.form
        await createTenantOpportunity({
          customerId: form.customerId,
          name: form.name,
          amountCent: Math.round(Number(form.amountYuan || 0) * 100),
          pipelineCode: form.pipelineCode,
          stage: form.stage,
          expectedCloseDate: form.expectedCloseDate || null,
          nextFollowAt: form.nextFollowAt || null
        })
        this.clearOpportunityDraft()
        this.$message.success('商机已创建')
        this.opportunityDialog.visible = false
        await this.loadCurrentView()
      } catch (error) {
        this.registerOpportunityDraftFailure(error)
        this.showPlanLimitError(error, '商机创建失败')
      } finally {
        this.opportunityDialog.submitting = false
      }
    },
    // 编辑商机只提交可变销售字段，客户和负责人归属由后端原记录控制。
    async updateOpportunity() {
      try {
        await this.$refs.opportunityForm.validate()
      } catch (error) {
        this.registerOpportunityDraftFailure({
          response: { status: 422, data: { message: '必填字段缺失' } }
        })
        return
      }
      this.opportunityDialog.submitting = true
      try {
        const form = this.opportunityDialog.form
        await updateTenantOpportunity(this.opportunityDialog.editingId, {
          name: form.name,
          amountCent: Math.round(Number(form.amountYuan || 0) * 100),
          pipelineCode: form.pipelineCode,
          stage: form.stage,
          expectedCloseDate: form.expectedCloseDate || null,
          nextFollowAt: form.nextFollowAt || null
        })
        this.clearOpportunityDraft()
        this.$message.success('商机已更新')
        this.opportunityDialog.visible = false
        await this.loadCurrentView()
      } catch (error) {
        this.registerOpportunityDraftFailure(error)
        this.$message.error(this.opportunityDraftRetry.message)
      } finally {
        this.opportunityDialog.submitting = false
      }
    },
    // 阶段推进会同步影响漏斗、赢单和输单统计，报表中心后续刷新可看到新结果。
    openStageAdvanceDialog(row, stage) {
      const definition = this.stageDefinition(row.pipelineCode, stage)
      this.stageAdvanceDialog = {
        visible: true,
        submitting: false,
        row,
        stage,
        stageName: definition ? definition.label : stage,
        form: {
          lossReason: row.lossReason || '',
          lostCompetitor: row.lostCompetitor || '',
          lostReview: row.lostReview || '',
          lostNextStep: row.lostNextStep || '',
          closeReason: row.closeReason || row.lossReason || '',
          closeCompetitor: row.closeCompetitor || row.lostCompetitor || '',
          closeReview: row.closeReview || row.lostReview || '',
          closeNextStep: row.closeNextStep || row.lostNextStep || '',
          expectedCloseDate: row.expectedCloseDate || '',
          nextFollowAt: row.nextFollowAt || ''
        }
      }
    },
    cancelStageAdvance() {
      this.stageAdvanceDialog.visible = false
      this.loadCurrentView()
    },
    async submitStageAdvance() {
      const fields = this.requiredStageFields
      const form = this.stageAdvanceDialog.form
      const closeReason = form.closeReason || form.lossReason
      if (fields.includes('lossReason') && !closeReason) {
        this.$message.error('请填写输单原因')
        return
      }
      if (this.isClosedStage(this.stageAdvanceDialog.row && this.stageAdvanceDialog.row.pipelineCode,
        this.stageAdvanceDialog.stage)) {
        if (!closeReason) {
          this.$message.error(this.isWonStage(this.stageAdvanceDialog.row && this.stageAdvanceDialog.row.pipelineCode,
            this.stageAdvanceDialog.stage) ? '请填写赢单原因' : '请填写关闭原因')
          return
        }
        if (!form.closeCompetitor && !form.lostCompetitor) {
          this.$message.error('请填写相关竞品')
          return
        }
        if ((!form.closeReview && !form.lostReview) || (!form.closeNextStep && !form.lostNextStep)) {
          this.$message.error(this.isLostStage(this.stageAdvanceDialog.row && this.stageAdvanceDialog.row.pipelineCode,
            this.stageAdvanceDialog.stage) ? '请填写输单复盘说明和下一步建议' : '请填写关闭复盘说明和下一步动作')
          return
        }
      }
      if (fields.includes('expectedCloseDate') && !form.expectedCloseDate) {
        this.$message.error('请选择预计成交日')
        return
      }
      if (fields.includes('nextFollowAt') && !form.nextFollowAt) {
        this.$message.error('请选择下次跟进时间')
        return
      }
      await this.changeStage(this.stageAdvanceDialog.row, this.stageAdvanceDialog.stage, form)
    },
    async changeStage(row, stage, form = {}) {
      this.stageAdvanceDialog.submitting = true
      try {
        const isLost = this.isLostStage(row && row.pipelineCode, stage)
        await updateTenantOpportunityStage(row.id, {
          stage,
          lossReason: isLost ? (form.lossReason || form.closeReason || null) : null,
          lostCompetitor: isLost ? (form.lostCompetitor || form.closeCompetitor || null) : null,
          lostReview: isLost ? (form.lostReview || form.closeReview || null) : null,
          lostNextStep: isLost ? (form.lostNextStep || form.closeNextStep || null) : null,
          closeReason: form.closeReason || form.lossReason || null,
          closeCompetitor: form.closeCompetitor || form.lostCompetitor || null,
          closeReview: form.closeReview || form.lostReview || null,
          closeNextStep: form.closeNextStep || form.lostNextStep || null,
          expectedCloseDate: form.expectedCloseDate || null,
          nextFollowAt: form.nextFollowAt || null
        })
        this.$message.success('商机阶段已更新')
        this.stageAdvanceDialog.visible = false
        await this.loadCurrentView()
      } catch (error) {
        this.$message.error('商机阶段更新失败')
        await this.loadCurrentView()
      } finally {
        this.stageAdvanceDialog.submitting = false
      }
    },
    // 打开产品明细入口时先读取现有明细，后续可在详情弹窗中扩展编辑表格。
    async openLineItems(row) {
      try {
        const response = await fetchTenantOpportunityLineItems(row.id)
        const items = response.data.data || []
        if (items.length) {
          await saveTenantOpportunityLineItems(row.id, items)
        }
        this.$message.info('产品明细已加载')
      } catch (error) {
        this.$message.error('产品明细加载失败')
      }
    },
    // 打开报价单入口时读取商机报价，并在无报价时生成一张草稿。
    async openQuotes(row) {
      try {
        const response = await fetchTenantQuotes(row.id)
        let quotes = response.data.data || []
        if (!quotes.length) {
          const created = await createTenantQuoteFromOpportunity(row.id, {
            quoteName: `${row.name}报价单`,
            validUntil: row.expectedCloseDate || null,
            discountReason: '标准报价'
          })
          quotes = [created.data.data || {}]
        } else if (quotes[0].quoteStatus === 'draft') {
          const submitResult = await updateTenantQuoteStatus(quotes[0].id, 'submitted')
          quotes[0] = Object.assign({}, quotes[0], submitResult.data.data || {})
        } else {
          await reviseTenantQuote(quotes[0].id, {
            quoteName: `${row.name}报价单 V${Number(quotes[0].versionNo || 1) + 1}`,
            validUntil: row.expectedCloseDate || null,
            discountReason: quotes[0].discountReason || '复制修订'
          })
          const latest = await fetchTenantQuotes(row.id)
          quotes = latest.data.data || []
        }
        this.quoteDialog = {
          visible: true,
          loading: false,
          opportunity: row,
          quotes
        }
        this.$message.info('报价单已加载')
      } catch (error) {
        this.$message.error('报价单处理失败')
      }
    },
    // 基于当前报价列表中最新报价复制修订，后端保留来源明细快照并递增版本号。
    async reviseCurrentQuote() {
      const quotes = this.quoteDialog.quotes || []
      if (!quotes.length) {
        return
      }
      this.quoteDialog.loading = true
      try {
        const latest = quotes[0]
        await reviseTenantQuote(latest.id, {
          quoteName: `${latest.quoteName || '报价单'} 修订`,
          validUntil: latest.validUntil || null,
          discountReason: latest.discountReason || '复制修订'
        })
        const response = await fetchTenantQuotes(this.quoteDialog.opportunity.id)
        this.quoteDialog.quotes = response.data.data || []
        this.$message.success('报价复制修订已创建')
      } catch (error) {
        this.$message.error('报价复制修订失败')
      } finally {
        this.quoteDialog.loading = false
      }
    },
    // 从赢单商机生成合同，合同编号先按商机编号派生，后端仍会校验赢单状态。
    async generateContract(row) {
      try {
        const response = await createTenantContractFromOpportunity(row.id, {
          contractNo: `HT-${row.id}`,
          contractName: `${row.name}合同`,
          changeReason: '赢单生成合同',
          attachmentTemplateCode: 'standard_service_contract'
        })
        this.$message.success('合同已生成')
        const contract = response.data && response.data.data
        if (contract && contract.id) {
          this.openSalesPlaybook(contract, 'contract', 'renewal')
        }
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || '合同生成失败')
      }
    },
    // 返回销售工作台查看今日任务、风险摘要和行动入口。
    openSalesWorkbench() {
      this.$router.push({
        path: '/tenant/crm/sales-workbench'
      })
    },
    async onViewModeChange() {
      await this.loadCurrentView()
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
    },
    formatDateTime(value) {
      if (!value) {
        return '暂无'
      }
      return String(value).replace('T', ' ').slice(0, 16)
    },
    quoteStatusHistoryText(row) {
      const history = row.statusHistory || []
      return history.length ? `${history.length} 条` : (row.quoteStatus || 'draft')
    },
    // 审批状态来自后端提交结果，前端只负责展示，不能自行判定折扣是否通过。
    approvalStatusText(row) {
      const status = row.approvalStatus || ''
      const labels = {
        pending: '待审批',
        approved: '已通过',
        rejected: '已拒绝',
        auto_approved: '自动通过'
      }
      return labels[status] || (row.quoteStatus === 'confirmed' ? '已确认' : '暂无')
    },
    // 展示后端规则触发原因，避免销售误以为前端折扣输入可绕过审批。
    approvalTriggerText(row) {
      const reason = row.approvalTriggerReason || ''
      const labels = {
        quote_discount_threshold: '折扣触发',
        auto_approved: '未达阈值',
        approval_rule_missing: '规则缺失'
      }
      return labels[reason] || '暂无'
    },
    // 选择第一个推进中阶段作为新建商机默认阶段，避免租户改名或改编码后仍写入旧硬编码阶段。
    defaultOpenStage(pipelineCode = this.defaultPipelineCode) {
      const stages = this.pipelineStages(pipelineCode)
      const stage = stages.find(item => item.stageType === 'open') || stages[0]
      return stage ? stage.value : 'qualified'
    },
    // 根据管道编码返回阶段列表，旧数据管道为空时使用默认管道。
    pipelineStages(pipelineCode) {
      const effectiveCode = pipelineCode || this.defaultPipelineCode
      const pipeline = this.pipelines.find(item => item.pipelineCode === effectiveCode)
      return pipeline && pipeline.stages && pipeline.stages.length ? pipeline.stages : this.stages
    },
    // 查找管道内阶段定义，阶段推进弹窗按配置决定需要补充哪些字段。
    stageDefinition(pipelineCode, stageCode) {
      return this.pipelineStages(pipelineCode).find(stage => stage.value === stageCode)
    },
    // 判断目标阶段是否为输单语义，前端据此要求补充完整复盘字段。
    isLostStage(pipelineCode, stageCode) {
      const definition = this.stageDefinition(pipelineCode, stageCode)
      return definition && definition.stageType === 'lost'
    },
    // 判断目标阶段是否为赢单语义，前端据此展示赢单复盘字段。
    isWonStage(pipelineCode, stageCode) {
      const definition = this.stageDefinition(pipelineCode, stageCode)
      return definition && definition.stageType === 'won'
    },
    // 判断目标阶段是否为关闭语义，赢单、输单都需要填写结构化关闭复盘。
    isClosedStage(pipelineCode, stageCode) {
      const definition = this.stageDefinition(pipelineCode, stageCode)
      return definition && (definition.stageType === 'won' || definition.stageType === 'lost')
    },
    // 关闭类型中文展示，列表和看板复用同一口径。
    closeTypeName(closeType) {
      const names = { won: '赢单', lost: '输单', invalid: '无效关闭' }
      return names[closeType] || '关闭'
    },
    // 根据管道编码返回展示名称，旧数据管道为空时使用默认管道名称。
    pipelineName(pipelineCode) {
      const effectiveCode = pipelineCode || this.defaultPipelineCode
      const pipeline = this.pipelines.find(item => item.pipelineCode === effectiveCode)
      return pipeline ? pipeline.pipelineName : '默认销售流程'
    },
    // 切换商机管道时重置阶段，避免把旧管道阶段提交到新管道。
    onDialogPipelineChange(pipelineCode) {
      this.opportunityDialog.form.stage = this.defaultOpenStage(pipelineCode)
    },
    // 展示套餐限制或普通业务错误，新增和编辑失败都用统一提示。
    showPlanLimitError(error, fallback) {
      this.$message.error(buildPlanLimitMessageFromError(error, fallback))
    }
  }
}
</script>

<style scoped>
.opportunity-card {
  border: 1px solid #e5e7eb;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}

.card-title {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.card-title span {
  color: #64748b;
  font-size: 13px;
}

.opportunity-filters {
  margin-bottom: 12px;
  padding: 10px 0 2px;
  border-bottom: 1px solid #edf2f7;
}

.mobile-opportunity-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.mobile-opportunity-list {
  display: none;
}

.mobile-opportunity-card {
  display: grid;
  gap: 10px;
  padding: 12px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.mobile-opportunity-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.mobile-opportunity-card__head div {
  min-width: 0;
}

.mobile-opportunity-card__head strong,
.mobile-opportunity-card__head span,
.mobile-opportunity-card__meta span {
  display: block;
}

.mobile-opportunity-card__head strong {
  overflow-wrap: anywhere;
  color: #111827;
  font-size: 15px;
}

.mobile-opportunity-card__head span,
.mobile-opportunity-card__meta,
.mobile-opportunity-card__review {
  color: #64748b;
  font-size: 12px;
}

.mobile-opportunity-card__meta {
  display: grid;
  gap: 6px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.mobile-opportunity-card__review {
  overflow-wrap: anywhere;
}

.mobile-opportunity-bottom-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.mobile-opportunity-bottom-actions .el-button {
  flex: 1 1 64px;
  min-height: 30px;
  margin-left: 0;
}

.mobile-opportunity-stage-select {
  flex: 1 1 100%;
}

.mobile-safe-break {
  overflow-wrap: anywhere;
}

.mobile-draft-alert {
  margin-top: 8px;
}

::v-deep .mobile-opportunity-dialog {
  max-width: calc(100vw - 24px);
}

.filter-separator {
  display: inline-block;
  margin: 0 6px;
  color: #64748b;
}

.full-field {
  width: 100%;
}

.close-review-cell {
  display: grid;
  gap: 3px;
  line-height: 1.35;
}

.close-review-cell strong {
  color: #1f2937;
  font-weight: 600;
}

.close-review-cell span,
.muted-text {
  color: #64748b;
  font-size: 12px;
}

.opportunity-kanban {
  min-height: 220px;
}

.kanban-summary {
  margin-bottom: 10px;
  color: #475569;
  font-size: 13px;
}

.kanban-pipeline + .kanban-pipeline {
  margin-top: 18px;
}

.kanban-pipeline-head {
  margin-bottom: 10px;
  color: #111827;
}

.kanban-stages {
  display: grid;
  grid-auto-columns: minmax(240px, 1fr);
  grid-auto-flow: column;
  gap: 12px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.kanban-stage {
  min-width: 240px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.kanban-stage-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 44px;
  padding: 10px 12px;
  border-bottom: 1px solid #e5e7eb;
}

.kanban-stage-head span {
  flex-shrink: 0;
  color: #64748b;
  font-size: 12px;
}

.kanban-cards {
  display: grid;
  gap: 10px;
  padding: 10px;
}

.opportunity-kanban-card {
  display: grid;
  gap: 10px;
  padding: 10px;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
}

.kanban-card-title,
.kanban-card-main,
.kanban-card-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.kanban-card-title strong {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kanban-card-main {
  color: #334155;
  font-size: 13px;
}

.kanban-card-grid {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr);
  gap: 6px 8px;
  font-size: 12px;
}

.kanban-card-grid span {
  color: #64748b;
}

.kanban-card-grid strong {
  min-width: 0;
  color: #1f2937;
  font-weight: 500;
  overflow-wrap: anywhere;
}

.kanban-stage-empty {
  padding: 16px 8px;
  color: #94a3b8;
  text-align: center;
  font-size: 13px;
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

@media (max-width: 720px) {
  .page-head,
  .page-actions,
  .opportunity-filters {
    display: block;
  }

  .page-actions .el-button,
  .mobile-opportunity-actions .el-button {
    width: 100%;
    margin: 0 0 8px;
  }

  .opportunity-card {
    overflow-x: auto;
  }

  .opportunity-table-desktop {
    display: none;
  }

  .mobile-opportunity-list {
    display: grid;
    gap: 10px;
  }

  .card-head,
  .kanban-card-title,
  .kanban-card-main,
  .kanban-card-actions {
    align-items: stretch;
    flex-direction: column;
  }

  .opportunity-filters .el-form-item,
  .opportunity-filters .el-select,
  .opportunity-filters .el-input-number,
  .opportunity-filters .el-date-editor {
    width: 100%;
  }

  .mobile-opportunity-card__meta {
    grid-template-columns: 1fr;
  }

  .mobile-opportunity-follow-form ::v-deep .el-form-item__label {
    float: none;
    display: block;
    width: auto !important;
    text-align: left;
  }

  .mobile-opportunity-follow-form ::v-deep .el-form-item__content {
    margin-left: 0 !important;
  }

  ::v-deep .mobile-opportunity-dialog {
    width: calc(100vw - 24px) !important;
    margin-top: 8vh !important;
  }

  ::v-deep .mobile-opportunity-dialog .el-dialog__body {
    max-height: 68vh;
    overflow-y: auto;
    padding: 14px;
  }

  ::v-deep .mobile-opportunity-dialog .el-dialog__footer {
    padding: 10px 14px 14px;
  }

  ::v-deep .mobile-opportunity-dialog .el-dialog__footer .el-button {
    width: 100%;
    margin: 0 0 8px;
  }

  ::v-deep .mobile-opportunity-dialog .el-dialog__footer .el-button:last-child {
    margin-bottom: 0;
  }
}
</style>
