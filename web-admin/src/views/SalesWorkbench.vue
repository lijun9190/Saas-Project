<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 销售管理</p>
        <h1>销售工作台</h1>
      </div>
      <div class="page-actions">
        <el-button
          v-if="canUseTenantButton('crm.follow.manage') && !featureLocked"
          icon="el-icon-plus"
          @click="openFollowTaskDialog"
        >新增任务</el-button>
        <el-button
          v-if="canUseTenantButton('crm.opportunity.create') && !featureLocked"
          type="primary"
          icon="el-icon-plus"
          @click="openOpportunitiesPage"
        >新增商机</el-button>
        <el-button
          v-if="!featureLocked"
          icon="el-icon-data-analysis"
          @click="openReportsPage"
        >查看报表</el-button>
      </div>
    </div>

    <el-alert
      v-if="featureLocked"
      class="workbench-alert"
      title="当前套餐未开通销售工作台，升级到基础版后可使用销售漏斗、商机和跟进待办。"
      type="warning"
      :closable="false"
      show-icon
    />

    <div v-else v-loading="loading" class="workbench-body">
      <workbench-metric-strip
        class="mobile-workbench-metrics"
        :summary="summary"
        :notification-digest="notificationDigest"
        :format-money="formatMoney"
        @show-today="followTaskScope = 'today'; loadFollowTasks()"
        @open-opportunities="openOpportunitiesPage"
        @open-reports="openReportsPage"
      />

      <el-card shadow="never" class="workbench-card visit-card mobile-visit-card">
        <div slot="header" class="card-head">
          <strong>今日拜访</strong>
          <span>移动外勤计划和签到记录只保存在站内，不接入真实地图服务。</span>
        </div>
        <div v-if="todayVisitPlans.length" class="compact-follow-list">
          <div v-for="plan in todayVisitPlans.slice(0, 3)" :key="plan.id" class="compact-follow-item">
            <div class="follow-main">
              <div class="follow-title-row">
                <strong>{{ plan.purpose }}</strong>
                <span>{{ plan.plannedAt || '-' }}</span>
              </div>
              <em>客户 #{{ plan.customerId }} · {{ plan.visitStatus }}</em>
            </div>
            <el-button type="text" size="mini" @click="submitVisitCheckin(plan)">签到</el-button>
          </div>
        </div>
        <el-empty v-else description="暂无今日拜访" :image-size="80" />
      </el-card>

      <div class="digest-strip mobile-workbench-action-hub">
        <div class="digest-title">
          <strong>每日待办摘要</strong>
          <span>今日任务、逾期任务、重点客户和停滞商机</span>
        </div>
        <div class="digest-metrics">
          <button type="button" @click="followTaskScope = 'today'; loadFollowTasks()">
            <span>今日任务</span>
            <strong>{{ notificationDigest.todayTaskCount || 0 }}</strong>
          </button>
          <button type="button" @click="followTaskScope = 'overdue'; loadFollowTasks()">
            <span>逾期任务</span>
            <strong>{{ notificationDigest.overdueTaskCount || 0 }}</strong>
          </button>
          <button type="button" @click="openPriorityCustomersPage">
            <span>重点客户</span>
            <strong>{{ notificationDigest.priorityCustomerCount || 0 }}</strong>
          </button>
          <button type="button" @click="openReportsPage">
            <span>停滞商机</span>
            <strong>{{ notificationDigest.staleOpportunityCount || 0 }}</strong>
          </button>
        </div>
        <el-button size="mini" icon="el-icon-bell" @click="openNotificationsPage">通知中心</el-button>
      </div>

      <el-card shadow="never" class="workbench-card activity-workspace-card">
        <div slot="header" class="activity-head">
          <div>
            <strong>统一行动队列</strong>
            <span>今日、逾期和未来 7 天站内活动</span>
          </div>
          <div>
            <strong>站内日历</strong>
            <span>{{ activityCalendarRange.startDate || '-' }} 至 {{ activityCalendarRange.endDate || '-' }}</span>
          </div>
          <el-button size="mini" icon="el-icon-refresh" @click="refreshActivityWorkspace">刷新</el-button>
        </div>
        <div class="activity-workspace">
          <div class="action-queue-panel mobile-action-queue">
            <section
              v-for="group in actionQueueGroups"
              :key="group.key"
              class="action-queue-group"
              :class="group.tone"
            >
              <div class="action-queue-group-head">
                <strong>{{ group.label }}</strong>
                <span>{{ group.items.length }}</span>
              </div>
              <div v-if="group.items.length" class="activity-list">
                <button
                  v-for="action in group.items"
                  :key="group.key + '-' + action.id"
                  type="button"
                  class="activity-list-item"
                  @click="openActivityObject(action)"
                >
                  <span>{{ action.title || '未命名活动' }}</span>
                  <em>{{ activityActionTime(action) }} · {{ activityMeta(action) }}</em>
                </button>
              </div>
              <el-empty v-else :description="'暂无' + group.label" :image-size="64" />
            </section>
          </div>
          <div class="activity-calendar-panel">
            <div v-if="visibleActivityCalendarEvents.length" class="calendar-list mobile-calendar-list">
              <button
                v-for="event in visibleActivityCalendarEvents"
                :key="event.id"
                type="button"
                class="calendar-list-item"
                @click="openActivityObject(event)"
              >
                <time>{{ activityCalendarDate(event) }}</time>
                <div>
                  <span>{{ event.title || '未命名活动' }}</span>
                  <em>{{ activityActionTime(event) }} · {{ activityMeta(event) }}</em>
                </div>
                <el-tag :type="activityStatusTagType(event)" size="mini">{{ activityStatusText(event) }}</el-tag>
              </button>
            </div>
            <el-empty v-else description="暂无站内日历" :image-size="80" />
          </div>
        </div>
        <div class="activity-template-panel">
          <div class="activity-template-head">
            <div>
              <strong>活动模板</strong>
              <span>模板快速创建和重复任务都会生成站内活动</span>
            </div>
          </div>
          <div v-if="activityTemplates.length" class="activity-template-grid">
            <article
              v-for="template in activityTemplates"
              :key="template.code"
              class="activity-template-item"
            >
              <div>
                <strong>{{ template.name }}</strong>
                <span>{{ template.description || template.defaultContent }}</span>
              </div>
              <div class="activity-template-actions mobile-template-actions">
                <el-button
                  size="mini"
                  type="primary"
                  plain
                  @click="openTemplateQuickCreate(template)"
                >模板快速创建</el-button>
                <el-button
                  size="mini"
                  @click="openRepeatTaskDialog(template)"
                >重复任务</el-button>
              </div>
            </article>
          </div>
          <el-empty v-else description="暂无活动模板" :image-size="80" />
        </div>
      </el-card>

      <el-alert
        v-if="summary.professionalAnalytics === false"
        class="workbench-alert"
        title="基础版已开放商机、漏斗和今日跟进；专业版可查看团队排行、逾期风险和赢单金额。"
        type="info"
        :closable="false"
        show-icon
      />

      <div v-if="!loading && !(summary.openCount > 0) && !followTasks.length" class="workbench-empty-guide">
        <strong>从客户和商机开始搭建销售工作台</strong>
        <span>新增客户、商机和跟进任务后，这里会汇总今日行动、风险提醒和预测达成。</span>
        <div>
          <el-button size="small" @click="openCustomersPage">进入客户管理</el-button>
          <el-button type="primary" size="small" @click="openOpportunitiesPage">新增商机</el-button>
        </div>
      </div>

      <div class="workbench-grid">
        <el-card shadow="never" class="workbench-card action-card">
          <div slot="header" class="card-head">
            <strong>今日跟进</strong>
            <span>只展示当前筛选下最需要处理的前 5 条任务，完整客户和商机信息进入独立页面处理。</span>
            <el-radio-group v-model="followTaskScope" size="mini" @change="loadFollowTasks">
              <el-radio-button
                v-for="scope in followTaskScopes"
                :key="scope.value"
                :label="scope.value"
              >{{ scope.label }}</el-radio-button>
            </el-radio-group>
            <el-select
              v-model="followTaskOwnerFilter"
              clearable
              filterable
              size="mini"
              class="follow-owner-filter"
              placeholder="按负责人筛选"
              @change="loadFollowTasks"
            >
              <el-option
                v-for="member in followTaskOwners"
                :key="member.userId"
                :label="member.name"
                :value="member.userId"
              />
            </el-select>
          </div>
          <div v-if="visibleFollowTasks.length" class="compact-follow-list">
            <div
              v-for="task in visibleFollowTasks"
              :key="task.id"
              class="compact-follow-item"
              :class="{ overdue: task.overdue && task.status === 'pending' }"
            >
              <span
                class="follow-status-dot"
                :class="{ overdue: task.overdue && task.status === 'pending' }"
              ></span>
              <div class="follow-main">
                <div class="follow-title-row">
                  <strong>{{ task.title }}</strong>
                  <span>{{ task.ownerName || '-' }} · {{ task.dueAt || '-' }}</span>
                </div>
                <em>{{ followTaskPriorityReasons(task) }}</em>
              </div>
              <div class="follow-state-cell">
                <el-tag :type="followTaskTagType(task)" size="mini">{{ followTaskStatusText(task) }}</el-tag>
                <div class="follow-tags">
                  <el-tag :type="followTaskPriorityTagType(task)" size="mini">{{ followTaskPriorityText(task) }}</el-tag>
                  <el-tag :type="followTaskSourceTagType(task)" size="mini">{{ followTaskSourceText(task) }}</el-tag>
                </div>
              </div>
              <div class="follow-actions">
                <el-button
                  v-if="task.status === 'pending'"
                  type="text"
                  size="mini"
                  @click="completeFollowTask(task)"
                >完成</el-button>
                <el-button
                  v-if="task.status === 'pending'"
                  type="text"
                  size="mini"
                  @click="openPostponeDialog(task)"
                >延期</el-button>
                <el-button
                  v-if="task.status === 'pending'"
                  type="text"
                  size="mini"
                  @click="closeFollowTask(task)"
                >关闭</el-button>
                <el-button
                  v-if="task.status === 'completed' || task.status === 'closed'"
                  type="text"
                  size="mini"
                  @click="reopenFollowTask(task)"
                >重开</el-button>
              </div>
            </div>
          </div>
          <el-empty v-else :description="followTaskEmptyText" :image-size="80" />
          <div v-if="followTasks.length > visibleFollowTasks.length" class="compact-more">
            当前筛选还有 {{ followTasks.length - visibleFollowTasks.length }} 条任务未展示，请切换筛选或进入对应客户、商机页处理。
          </div>
        </el-card>

        <el-card v-if="summary.professionalAnalytics" shadow="never" class="workbench-card customer-action-card">
          <div slot="header" class="card-head">
            <strong>客户提醒</strong>
            <span>长期未跟进客户和重点客户只保留摘要，完整列表进入客户页。</span>
            <el-button
              size="mini"
              type="primary"
              :loading="staleCustomerTaskCreating"
              :disabled="!(summary.staleCustomerCount > 0)"
              @click="createStaleCustomerTasks"
            >
              生成跟进任务
            </el-button>
          </div>
          <div class="priority-summary">
            <div>
              <span>长期未跟进客户</span>
              <strong>{{ summary.staleCustomerCount || 0 }}</strong>
            </div>
            <div>
              <span>重点客户</span>
              <strong>{{ (summary.priorityCustomerSummary || {}).vipCount || 0 }}</strong>
            </div>
            <div>
              <span>待优先推进</span>
              <strong>{{ (summary.priorityCustomerSummary || {}).priorityCount || 0 }}</strong>
            </div>
          </div>
          <div class="mini-list">
            <button
              v-for="row in visibleStaleCustomers"
              :key="row.id"
              type="button"
              class="mini-list-item"
              @click="openStaleCustomer(row)"
            >
              <span>{{ row.name }}</span>
              <em>{{ row.owner || '-' }} · {{ row.unfollowedDays }} 天未跟进 · {{ row.activityStatusName || '长期未跟进' }}</em>
            </button>
            <span v-if="!visibleStaleCustomers.length" class="mini-empty">暂无长期未跟进客户</span>
          </div>
          <div class="card-actions">
            <el-button size="mini" @click="openCustomersPage">进入客户管理</el-button>
            <el-button size="mini" @click="openPriorityCustomersPage">进入重点客户</el-button>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card renewal-action-card">
          <div slot="header" class="card-head">
            <strong>合同续约</strong>
            <span>即将到期合同进入工作台提醒，可一键生成续约任务或续约商机。</span>
            <el-button
              size="mini"
              type="primary"
              :loading="renewalTaskCreating"
              :disabled="!visibleExpiringContracts.length"
              @click="createContractRenewalTasks"
            >生成续约任务</el-button>
          </div>
          <div class="mini-list">
            <button
              v-for="row in visibleExpiringContracts"
              :key="row.id"
              type="button"
              class="mini-list-item"
              @click="createRenewalOpportunity(row)"
            >
              <span>{{ row.contractName || row.contractNo || '未命名合同' }}</span>
              <em>{{ row.customerName || '-' }} · {{ row.endDate || '-' }} 到期 · 生成续约商机</em>
            </button>
            <span v-if="!visibleExpiringContracts.length" class="mini-empty">暂无即将到期合同</span>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card opportunity-action-card">
          <div slot="header" class="card-head">
            <strong>商机推进</strong>
            <span>完整商机列表、筛选、编辑和阶段推进已拆到商机管理页。</span>
          </div>
          <div class="action-panel">
            <div>
              <span>推进中商机</span>
              <strong>{{ summary.openCount || 0 }}</strong>
            </div>
            <div>
              <span>预计成交金额</span>
              <strong>{{ formatMoney(summary.openAmountCent) }}</strong>
            </div>
            <el-button type="primary" icon="el-icon-s-order" @click="openOpportunitiesPage">进入商机管理</el-button>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>销售漏斗</strong>
            <span>按当前企业销售流程阶段展示商机数量和金额。</span>
          </div>
          <div class="funnel-list">
            <div v-for="stage in summary.stageStats" :key="stage.stage" class="funnel-row">
              <div>
                <span>{{ stage.stageName }}</span>
                <em>{{ stage.count || 0 }} 个商机 · {{ formatRate(stage.winProbability) }}</em>
              </div>
              <strong>{{ formatMoney(stage.amountCent) }}</strong>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card risk-action-card">
          <div slot="header" class="card-head">
            <strong>CRM 风险摘要</strong>
            <span>只保留需决策的风险指标，明细进入报表中心。</span>
          </div>
          <div class="risk-grid">
            <div>
              <span>风险等级</span>
              <strong>{{ riskLevelText((summary.crmRiskSummary || {}).riskLevel) }}</strong>
            </div>
            <div>
              <span>无联系人客户</span>
              <strong>{{ (summary.crmRiskSummary || {}).noContactCustomerCount || 0 }}</strong>
            </div>
            <div>
              <span>逾期预计商机</span>
              <strong>{{ (summary.crmRiskSummary || {}).overdueExpectedOpportunityCount || 0 }}</strong>
            </div>
            <div>
              <span>逾期预计金额</span>
              <strong>{{ formatMoney((summary.crmRiskSummary || {}).overdueExpectedAmountCent) }}</strong>
            </div>
            <div>
              <span>停滞商机</span>
              <strong>{{ summary.stagnantOpportunityCount || 0 }}</strong>
            </div>
          </div>
          <div class="mini-list stagnant-opportunity-list">
            <button
              v-for="row in visibleStagnantOpportunities"
              :key="row.id"
              type="button"
              class="mini-list-item"
              @click="openStagnantOpportunity(row)"
            >
              <span>{{ row.name }}</span>
              <em>{{ row.stageName || row.stage }} · 已停留 {{ row.stayDays || 0 }} 天 / 建议 {{ row.stayLimitDays || 0 }} 天</em>
            </button>
            <span v-if="!visibleStagnantOpportunities.length" class="mini-empty">暂无停滞商机</span>
          </div>
          <div class="ticket-risk-block">
            <strong>工单 SLA</strong>
            <div class="mini-list">
              <button
                v-for="row in visibleTicketRiskRows"
                :key="row.id"
                type="button"
                class="mini-list-item"
                @click="openTicketCustomer(row)"
              >
                <span>{{ row.title || '未命名工单' }}</span>
                <em>{{ row.customerName || '-' }} · {{ row.resolveDueAt || '-' }} · {{ ticketRiskText(row) }}</em>
              </button>
              <span v-if="!visibleTicketRiskRows.length" class="mini-empty">暂无工单 SLA 风险</span>
            </div>
          </div>
          <div class="card-actions">
            <el-button size="mini" icon="el-icon-data-analysis" @click="openReportsPage">进入报表中心</el-button>
            <el-button size="mini" icon="el-icon-s-order" @click="openOpportunitiesPage">进入商机管理</el-button>
          </div>
        </el-card>
      </div>
    </div>

    <el-dialog title="新增跟进任务" :visible.sync="followTaskDialog.visible" width="460px" custom-class="mobile-workbench-dialog mobile-follow-task-dialog">
      <el-form ref="followTaskForm" :model="followTaskDialog.form" :rules="followTaskRules" label-width="100px">
        <el-form-item label="负责人" prop="ownerUserId">
          <el-select v-model="followTaskDialog.form.ownerUserId" class="full-field" placeholder="请选择负责人">
            <el-option
              v-for="member in followTaskOwners"
              :key="member.userId"
              :label="member.name"
              :value="member.userId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="任务标题" prop="title">
          <el-input v-model.trim="followTaskDialog.form.title" maxlength="120" placeholder="例如：联系客户确认报价" />
        </el-form-item>
        <el-form-item label="截止时间" prop="dueAt">
          <el-date-picker
            v-model="followTaskDialog.form.dueAt"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            class="full-field"
            placeholder="选择跟进时间"
          />
        </el-form-item>
        <el-form-item label="任务说明">
          <el-input
            v-model="followTaskDialog.form.content"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="补充客户背景、沟通目标或注意事项"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="followTaskDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="followTaskDialog.submitting" @click="saveFollowTask">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog
      :title="templateQuickCreate.template ? `模板快速创建：${templateQuickCreate.template.name}` : '模板快速创建'"
      :visible.sync="templateQuickCreate.visible"
      width="520px"
      custom-class="mobile-workbench-dialog mobile-template-create-dialog"
    >
      <el-form
        ref="templateQuickCreateForm"
        :model="templateQuickCreate.form"
        :rules="templateQuickRules"
        label-width="100px"
      >
        <el-form-item label="负责人" prop="ownerUserId">
          <tenant-member-select v-model="templateQuickCreate.form.ownerUserId" scope="assignable" />
        </el-form-item>
        <el-form-item label="对象类型" prop="objectType">
          <el-select
            v-model="templateQuickCreate.form.objectType"
            class="full-field"
            @change="templateQuickCreate.form.objectId = null"
          >
            <el-option
              v-for="option in templateObjectTypeOptions(templateQuickCreate.template)"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="关联对象" prop="objectId">
          <tenant-crm-object-select
            v-model="templateQuickCreate.form.objectId"
            :object-type="templateQuickCreate.form.objectType"
            :owner-user-id="templateQuickCreate.form.ownerUserId"
            placeholder="请选择关联对象"
          />
        </el-form-item>
        <el-form-item label="截止时间" prop="dueAt">
          <el-date-picker
            v-model="templateQuickCreate.form.dueAt"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            class="full-field"
            placeholder="选择活动时间"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="templateQuickCreate.visible = false">取消</el-button>
        <el-button type="primary" :loading="templateQuickCreate.submitting" @click="saveTemplateQuickCreate">创建活动</el-button>
      </span>
    </el-dialog>

    <el-dialog
      :title="repeatTaskDialog.template ? `重复任务：${repeatTaskDialog.template.name}` : '重复任务'"
      :visible.sync="repeatTaskDialog.visible"
      width="620px"
      custom-class="mobile-workbench-dialog mobile-repeat-task-dialog"
    >
      <el-form
        ref="repeatTaskForm"
        :model="repeatTaskDialog.form"
        :rules="repeatTaskRules"
        label-width="100px"
      >
        <el-form-item label="负责人" prop="ownerUserId">
          <tenant-member-select v-model="repeatTaskDialog.form.ownerUserId" scope="assignable" />
        </el-form-item>
        <el-form-item label="对象类型" prop="objectType">
          <el-select
            v-model="repeatTaskDialog.form.objectType"
            class="full-field"
            @change="repeatTaskDialog.form.objectId = null"
          >
            <el-option
              v-for="option in templateObjectTypeOptions(repeatTaskDialog.template)"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="关联对象" prop="objectId">
          <tenant-crm-object-select
            v-model="repeatTaskDialog.form.objectId"
            :object-type="repeatTaskDialog.form.objectType"
            :owner-user-id="repeatTaskDialog.form.ownerUserId"
            placeholder="请选择关联对象"
          />
        </el-form-item>
        <div class="repeat-task-fields">
          <el-form-item label="重复类型" prop="repeatType">
            <el-select v-model="repeatTaskDialog.form.repeatType" class="full-field">
              <el-option label="每日" value="daily" />
              <el-option label="每周" value="weekly" />
              <el-option label="每月" value="monthly" />
            </el-select>
          </el-form-item>
          <el-form-item label="开始日期" prop="startDate">
            <el-date-picker
              v-model="repeatTaskDialog.form.startDate"
              type="date"
              value-format="yyyy-MM-dd"
              class="full-field"
              placeholder="选择开始日期"
            />
          </el-form-item>
          <el-form-item label="重复次数" prop="occurrences">
            <el-input-number
              v-model="repeatTaskDialog.form.occurrences"
              :min="1"
              :max="31"
              controls-position="right"
              class="full-field"
            />
          </el-form-item>
          <el-form-item label="提醒时间" prop="dueTime">
            <el-time-picker
              v-model="repeatTaskDialog.form.dueTime"
              value-format="HH:mm"
              format="HH:mm"
              class="full-field"
              placeholder="选择时间"
            />
          </el-form-item>
        </div>
      </el-form>
      <div v-if="repeatTaskDialog.previewItems.length" class="repeat-preview-list mobile-repeat-preview-list">
        <div
          v-for="item in repeatTaskDialog.previewItems.slice(0, 5)"
          :key="item.sourceEventKey"
          class="repeat-preview-item"
        >
          <span>{{ item.dueAt || item.repeatDate }}</span>
          <el-tag :type="item.duplicated ? 'info' : 'success'" size="mini">
            {{ item.duplicated ? '已存在' : '可生成' }}
          </el-tag>
        </div>
      </div>
      <span slot="footer">
        <el-button @click="repeatTaskDialog.visible = false">取消</el-button>
        <el-button :loading="repeatTaskDialog.previewing" @click="previewTemplateRepeatTasks">预览</el-button>
        <el-button type="primary" :loading="repeatTaskDialog.submitting" @click="generateTemplateRepeatTasks">生成重复任务</el-button>
      </span>
    </el-dialog>

    <el-dialog
      :title="postponeDialog.task ? `延期任务：${postponeDialog.task.title}` : '延期任务'"
      :visible.sync="postponeDialog.visible"
      width="420px"
      custom-class="mobile-workbench-dialog"
    >
      <el-form ref="postponeForm" :model="postponeDialog.form" :rules="postponeRules" label-width="88px">
        <el-form-item label="延期时间" prop="dueAt">
          <el-date-picker
            v-model="postponeDialog.form.dueAt"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            class="full-field"
            placeholder="选择新的跟进时间"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="postponeDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="postponeDialog.submitting" @click="savePostponeTask">确认延期</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  closeTenantFollowTask,
  completeTenantFollowTask,
  createTenantActivityFromTemplate,
  createTenantContractRenewalTasks,
  createStaleCustomerFollowTasks,
  createTenantFollowTask,
  createTenantVisitCheckin,
  createTenantRenewalOpportunity,
  fetchTenantActivityActionQueue,
  fetchTenantActivityCalendar,
  fetchTenantActivityTemplates,
  fetchTenantFollowTasks,
  fetchTenantMemberSalesTargets,
  fetchTenantMembers,
  fetchTenantNotificationDigest,
  fetchTenantCrmSettings,
  fetchTenantSalesWorkbench,
  fetchTenantTodayVisitPlans,
  generateTenantActivityRepeat,
  postponeTenantFollowTask,
  previewTenantActivityRepeat,
  reopenTenantFollowTask,
  updateTenantCrmSettings,
  updateTenantMemberSalesTargets
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'
import { buildPlanLimitMessageFromError } from '../utils/planLimitMessages'
import TenantCrmObjectSelect from '../components/crm/TenantCrmObjectSelect.vue'
import TenantMemberSelect from '../components/crm/TenantMemberSelect.vue'
import WorkbenchMetricStrip from './sales-workbench/WorkbenchMetricStrip.vue'

export default {
  name: 'SalesWorkbench',
  components: {
    TenantCrmObjectSelect,
    TenantMemberSelect,
    WorkbenchMetricStrip
  },
  data() {
    return {
      loading: false,
      featureLocked: false,
      summary: {
        stageStats: [],
        todayFollows: [],
        ownerStats: [],
        expectedRevenue: {},
        expectedRevenueTrend: [],
        salesGoal: {},
        memberGoalBreakdown: [],
        priorityCustomerSummary: {},
        crmRiskSummary: {},
        stagnantOpportunities: [],
        expiringContracts: [],
        ticketRiskRows: []
      },
      notificationDigest: {},
      todayVisitPlans: [],
      activityQueue: {
        todayActions: [],
        overdueActions: [],
        futureActions: [],
        totalPendingCount: 0
      },
      activityCalendarEvents: [],
      activityCalendarRange: {
        startDate: '',
        endDate: ''
      },
      activityTemplates: [],
      mobileDrafts: {
        visitResult: '',
        followRecord: '',
        customerNote: ''
      },
      crmSettingsSaving: false,
      crmSettingsForm: {
        staleCustomerDays: 30,
        monthlySalesGoalYuan: 0,
        dueSoonTaskHours: 24,
        opportunityCloseReminderDays: 7,
        customerPriorityScoreWeight: 65,
        customerUnfollowedScoreWeight: 20,
        customerOpportunityScoreWeight: 35
      },
      memberTargetSaving: false,
      memberTargetForm: {
        targetMonth: '',
        targetPeriodType: 'month',
        targetPeriodKey: '',
        amounts: {}
      },
      staleCustomerTaskCreating: false,
      renewalTaskCreating: false,
      renewalOpportunityCreatingId: null,
      followTaskScope: 'today',
      followTaskScopes: [
        { label: '今日', value: 'today' },
        { label: '逾期', value: 'overdue' },
        { label: '待办', value: 'pending' },
        { label: '已完成', value: 'completed' },
        { label: '已关闭', value: 'closed' }
      ],
      followTasks: [],
      targetPeriodTypes: [
        { label: '月度', value: 'month' },
        { label: '季度', value: 'quarter' },
        { label: '年度', value: 'year' }
      ],
      followTaskOwners: [],
      followTaskOwnerFilter: null,
      followTaskDialog: {
        visible: false,
        submitting: false,
        form: {
          ownerUserId: null,
          title: '',
          dueAt: '',
          content: ''
        }
      },
      templateQuickCreate: {
        visible: false,
        submitting: false,
        template: null,
        form: {
          ownerUserId: null,
          objectType: 'customer',
          objectId: null,
          dueAt: ''
        }
      },
      repeatTaskDialog: {
        visible: false,
        submitting: false,
        previewing: false,
        template: null,
        previewItems: [],
        form: {
          ownerUserId: null,
          objectType: 'customer',
          objectId: null,
          repeatType: 'weekly',
          startDate: '',
          occurrences: 3,
          dueTime: '09:00'
        }
      },
      postponeDialog: {
        visible: false,
        submitting: false,
        task: null,
        form: {
          dueAt: ''
        }
      },
      followTaskRules: {
        ownerUserId: [{ required: true, message: '请选择负责人', trigger: 'change' }],
        title: [{ required: true, message: '请输入任务标题', trigger: 'blur' }],
        dueAt: [{ required: true, message: '请选择截止时间', trigger: 'change' }]
      },
      templateQuickRules: {
        ownerUserId: [{ required: true, message: '请选择负责人', trigger: 'change' }],
        objectType: [{ required: true, message: '请选择对象类型', trigger: 'change' }],
        objectId: [{ required: true, message: '请选择关联对象', trigger: 'change' }],
        dueAt: [{ required: true, message: '请选择截止时间', trigger: 'change' }]
      },
      repeatTaskRules: {
        ownerUserId: [{ required: true, message: '请选择负责人', trigger: 'change' }],
        objectType: [{ required: true, message: '请选择对象类型', trigger: 'change' }],
        objectId: [{ required: true, message: '请选择关联对象', trigger: 'change' }],
        repeatType: [{ required: true, message: '请选择重复类型', trigger: 'change' }],
        startDate: [{ required: true, message: '请选择开始日期', trigger: 'change' }],
        occurrences: [{ required: true, message: '请输入重复次数', trigger: 'change' }],
        dueTime: [{ required: true, message: '请选择提醒时间', trigger: 'change' }]
      },
      postponeRules: {
        dueAt: [{ required: true, message: '请选择延期时间', trigger: 'change' }]
      }
    }
  },
  computed: {
    followTaskEmptyText() {
      const current = this.followTaskScopes.find(scope => scope.value === this.followTaskScope)
      return current ? `暂无${current.label}任务` : '暂无跟进任务'
    },
    visibleFollowTasks() {
      return (this.followTasks || []).slice(0, 5)
    },
    actionQueueGroups() {
      const queue = this.activityQueue || {}
      return [
        { key: 'overdue', label: '逾期活动', tone: 'danger', items: queue.overdueActions || [] },
        { key: 'today', label: '今日行动', tone: 'primary', items: queue.todayActions || [] },
        { key: 'future', label: '未来日程', tone: 'success', items: queue.futureActions || [] }
      ]
    },
    visibleActivityCalendarEvents() {
      return (this.activityCalendarEvents || []).slice(0, 8)
    },
    visibleStaleCustomers() {
      return (this.summary.staleCustomers || []).slice(0, 3)
    },
    visibleStagnantOpportunities() {
      return (this.summary.stagnantOpportunities || []).slice(0, 3)
    },
    visibleExpiringContracts() {
      return (this.summary.expiringContracts || []).slice(0, 3)
    },
    visibleTicketRiskRows() {
      return (this.summary.ticketRiskRows || []).slice(0, 3)
    }
  },
  async created() {
    await this.loadWorkbench()
    await this.openOpportunityDialogFromRoute()
  },
  methods: {
    // 按服务端按钮权限摘要控制商机操作入口，实际写入仍由后端权限和套餐校验兜底。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions,
        this.$store.state.tenantCommercialEntitlements
      )
    },
    // 加载销售工作台和商机列表，免费版返回套餐锁定提示。
    async loadWorkbench() {
      this.loading = true
      this.featureLocked = false
      try {
        const summaryResponse = await fetchTenantSalesWorkbench()
        this.summary = summaryResponse.data.data || {}
        this.syncCrmSettingsForm(this.summary)
        this.syncMemberTargetForm(this.summary.memberGoalBreakdown || [])
        await this.loadFollowTaskOwners()
        await this.loadFollowTasks()
        await this.loadNotificationDigest()
        await this.loadTodayVisitPlans()
        await this.loadActivityQueue()
        await this.loadActivityCalendar()
        await this.loadActivityTemplates()
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        if (message === '当前套餐未开通销售工作台') {
          this.featureLocked = true
          return
        }
        this.showPlanLimitError(error, '销售工作台加载失败')
      } finally {
        this.loading = false
      }
    },
    // 用工作台成员拆解结果初始化目标维护表单，目标月份默认当前月。
    syncMemberTargetForm(rows) {
      const amounts = {}
      ;(rows || []).forEach(row => {
        amounts[row.ownerUserId] = Number(row.monthlyGoalAmountCent || 0) / 100
      })
      this.memberTargetForm = {
        targetMonth: this.memberTargetForm.targetMonth || this.currentTargetMonth(),
        targetPeriodType: this.memberTargetForm.targetPeriodType || 'month',
        targetPeriodKey: this.memberTargetForm.targetPeriodKey || this.currentTargetMonth(),
        amounts
      }
    },
    // 保存成员月度销售目标，前端只提交成员和金额，租户边界由后端登录态控制。
    async saveMemberSalesTargets() {
      const rows = this.summary.memberGoalBreakdown || []
      this.memberTargetSaving = true
      try {
        await updateTenantMemberSalesTargets({
          targetMonth: this.memberTargetForm.targetMonth || this.currentTargetMonth(),
          targetPeriodType: this.memberTargetForm.targetPeriodType || 'month',
          targetPeriodKey: this.memberTargetPeriodKey(),
          targets: rows.map(row => ({
            ownerUserId: row.ownerUserId,
            targetAmountCent: Math.round(Number(this.memberTargetForm.amounts[row.ownerUserId] || 0) * 100)
          }))
        })
        this.$message.success('成员销售目标已保存')
        await this.loadWorkbench()
      } catch (error) {
        this.showPlanLimitError(error, '成员销售目标保存失败')
      } finally {
        this.memberTargetSaving = false
      }
    },
    // 用工作台返回值同步规则表单，避免额外请求阻塞首屏展示。
    syncCrmSettingsForm(summary) {
      const salesGoal = summary.salesGoal || {}
      this.crmSettingsForm = {
        staleCustomerDays: summary.staleCustomerThresholdDays || 30,
        monthlySalesGoalYuan: Number(salesGoal.monthlyGoalAmountCent || 0) / 100,
        dueSoonTaskHours: summary.dueSoonTaskHours || 24,
        opportunityCloseReminderDays: summary.opportunityCloseReminderDays || 7,
        customerPriorityScoreWeight: summary.customerPriorityScoreWeight || 65,
        customerUnfollowedScoreWeight: summary.customerUnfollowedScoreWeight || 20,
        customerOpportunityScoreWeight: summary.customerOpportunityScoreWeight || 35
      }
    },
    // 保存 CRM 提醒阈值和月度销售目标，租户范围由后端登录态决定。
    async saveCrmSettings() {
      this.crmSettingsSaving = true
      try {
        const response = await updateTenantCrmSettings({
          staleCustomerDays: this.crmSettingsForm.staleCustomerDays,
          monthlySalesGoalCent: Math.round(Number(this.crmSettingsForm.monthlySalesGoalYuan || 0) * 100),
          dueSoonTaskHours: this.crmSettingsForm.dueSoonTaskHours,
          opportunityCloseReminderDays: this.crmSettingsForm.opportunityCloseReminderDays,
          customerPriorityScoreWeight: this.crmSettingsForm.customerPriorityScoreWeight,
          customerUnfollowedScoreWeight: this.crmSettingsForm.customerUnfollowedScoreWeight,
          customerOpportunityScoreWeight: this.crmSettingsForm.customerOpportunityScoreWeight
        })
        const settings = response.data.data || {}
        this.crmSettingsForm.staleCustomerDays = settings.staleCustomerDays || 30
        this.crmSettingsForm.monthlySalesGoalYuan = Number(settings.monthlySalesGoalCent || 0) / 100
        this.crmSettingsForm.dueSoonTaskHours = settings.dueSoonTaskHours || 24
        this.crmSettingsForm.opportunityCloseReminderDays = settings.opportunityCloseReminderDays || 7
        this.crmSettingsForm.customerPriorityScoreWeight = settings.customerPriorityScoreWeight || 65
        this.crmSettingsForm.customerUnfollowedScoreWeight = settings.customerUnfollowedScoreWeight || 20
        this.crmSettingsForm.customerOpportunityScoreWeight = settings.customerOpportunityScoreWeight || 35
        this.$message.success('CRM 规则已保存')
        await this.loadWorkbench()
      } catch (error) {
        this.showPlanLimitError(error, 'CRM 规则保存失败')
      } finally {
        this.crmSettingsSaving = false
      }
    },
    // 独立读取 CRM 设置，给后续设置页复用；当前工作台首屏优先使用摘要内的设置值。
    async loadCrmSettings() {
      const response = await fetchTenantCrmSettings()
      const settings = response.data.data || {}
      this.crmSettingsForm = {
        staleCustomerDays: settings.staleCustomerDays || 30,
        monthlySalesGoalYuan: Number(settings.monthlySalesGoalCent || 0) / 100,
        dueSoonTaskHours: settings.dueSoonTaskHours || 24,
        opportunityCloseReminderDays: settings.opportunityCloseReminderDays || 7,
        customerPriorityScoreWeight: settings.customerPriorityScoreWeight || 65,
        customerUnfollowedScoreWeight: settings.customerUnfollowedScoreWeight || 20,
        customerOpportunityScoreWeight: settings.customerOpportunityScoreWeight || 35
      }
    },
    // 独立读取成员目标，供后续设置页或月份切换复用。
    async loadMemberSalesTargets() {
      const response = await fetchTenantMemberSalesTargets({
        targetMonth: this.memberTargetForm.targetMonth || this.currentTargetMonth(),
        targetPeriodType: this.memberTargetForm.targetPeriodType || 'month',
        targetPeriodKey: this.memberTargetPeriodKey()
      })
      const targets = response.data.data || []
      const amounts = Object.assign({}, this.memberTargetForm.amounts)
      targets.forEach(target => {
        amounts[target.ownerUserId] = Number(target.targetAmountCent || 0) / 100
      })
      this.memberTargetForm.amounts = amounts
    },
    // 加载今日拜访计划，移动端工作台用来展示外勤行程。
    async loadTodayVisitPlans() {
      try {
        const response = await fetchTenantTodayVisitPlans()
        this.todayVisitPlans = response.data.data || []
      } catch (error) {
        this.todayVisitPlans = []
      }
    },
    // 加载统一行动队列，后端按当前用户租户和负责人范围过滤逾期、今日和未来活动。
    async loadActivityQueue() {
      try {
        const response = await fetchTenantActivityActionQueue()
        const queue = response.data.data || {}
        this.activityQueue = {
          todayActions: queue.todayActions || [],
          overdueActions: queue.overdueActions || [],
          futureActions: queue.futureActions || [],
          totalPendingCount: queue.totalPendingCount || 0
        }
      } catch (error) {
        this.activityQueue = {
          todayActions: [],
          overdueActions: [],
          futureActions: [],
          totalPendingCount: 0
        }
      }
    },
    // 加载站内活动日历，日期窗口仅用于筛选，不能替代服务端租户和负责人权限收敛。
    async loadActivityCalendar() {
      if (!this.activityCalendarRange.startDate || !this.activityCalendarRange.endDate) {
        this.activityCalendarRange = this.defaultActivityCalendarRange()
      }
      try {
        const response = await fetchTenantActivityCalendar(this.activityCalendarRange)
        this.activityCalendarEvents = response.data.data || []
      } catch (error) {
        this.activityCalendarEvents = []
      }
    },
    // 刷新活动工作区，完成任务或切换日期后保持队列和日历同步。
    async refreshActivityWorkspace() {
      await this.loadActivityQueue()
      await this.loadActivityCalendar()
    },
    // 加载站内活动模板，模板只作为快捷创建入口，具体权限仍由服务端校验。
    async loadActivityTemplates() {
      try {
        const response = await fetchTenantActivityTemplates()
        this.activityTemplates = response.data.data || []
      } catch (error) {
        this.activityTemplates = []
      }
    },
    templateObjectTypeOptions(template) {
      const labels = {
        customer: '客户',
        lead: '线索',
        opportunity: '商机'
      }
      const types = (template && template.allowedObjectTypes && template.allowedObjectTypes.length)
        ? template.allowedObjectTypes
        : ['customer']
      return types.map(type => ({
        value: type,
        label: labels[type] || type
      }))
    },
    defaultTemplateObjectType(template) {
      const options = this.templateObjectTypeOptions(template)
      return options.length ? options[0].value : 'customer'
    },
    defaultTemplateOwnerUserId() {
      if (this.followTaskOwnerFilter) {
        return this.followTaskOwnerFilter
      }
      return this.followTaskOwners.length ? this.followTaskOwners[0].userId : null
    },
    // 打开模板快速创建弹窗，使用选择器选择负责人和对象，避免手填内部编号。
    async openTemplateQuickCreate(template) {
      await this.loadFollowTaskOwners()
      this.templateQuickCreate.template = template
      this.templateQuickCreate.form = {
        ownerUserId: this.defaultTemplateOwnerUserId(),
        objectType: this.defaultTemplateObjectType(template),
        objectId: null,
        dueAt: this.defaultFollowTaskDueAt()
      }
      this.templateQuickCreate.visible = true
      this.$nextTick(() => {
        if (this.$refs.templateQuickCreateForm) {
          this.$refs.templateQuickCreateForm.clearValidate()
        }
      })
    },
    templateActivityPayload(form) {
      return {
        ownerUserId: form.ownerUserId,
        objectType: form.objectType,
        objectId: form.objectId,
        dueAt: form.dueAt,
        repeatType: form.repeatType,
        startDate: form.startDate,
        occurrences: form.occurrences,
        dueTime: form.dueTime
      }
    },
    // 保存模板活动，后端会按当前租户、负责人范围和对象读取权限再次校验。
    async saveTemplateQuickCreate() {
      await this.$refs.templateQuickCreateForm.validate()
      if (!this.templateQuickCreate.template) {
        return
      }
      this.templateQuickCreate.submitting = true
      try {
        await createTenantActivityFromTemplate(
          this.templateQuickCreate.template.code,
          this.templateActivityPayload(this.templateQuickCreate.form)
        )
        this.$message.success('活动已创建')
        this.templateQuickCreate.visible = false
        await this.refreshActivityWorkspace()
      } catch (error) {
        this.showPlanLimitError(error, '模板活动创建失败')
      } finally {
        this.templateQuickCreate.submitting = false
      }
    },
    // 打开重复任务弹窗，重复周期参数会在后端生成幂等键防止重复创建。
    async openRepeatTaskDialog(template) {
      await this.loadFollowTaskOwners()
      this.repeatTaskDialog.template = template
      this.repeatTaskDialog.previewItems = []
      this.repeatTaskDialog.form = {
        ownerUserId: this.defaultTemplateOwnerUserId(),
        objectType: this.defaultTemplateObjectType(template),
        objectId: null,
        repeatType: 'weekly',
        startDate: this.formatDateValue(new Date()),
        occurrences: 3,
        dueTime: '09:00'
      }
      this.repeatTaskDialog.visible = true
      this.$nextTick(() => {
        if (this.$refs.repeatTaskForm) {
          this.$refs.repeatTaskForm.clearValidate()
        }
      })
    },
    // 预览重复任务，帮助销售在生成前看到哪些周期会被重复保护跳过。
    async previewTemplateRepeatTasks() {
      await this.$refs.repeatTaskForm.validate()
      if (!this.repeatTaskDialog.template) {
        return
      }
      this.repeatTaskDialog.previewing = true
      try {
        const response = await previewTenantActivityRepeat(
          this.repeatTaskDialog.template.code,
          this.templateActivityPayload(this.repeatTaskDialog.form)
        )
        const result = response.data.data || {}
        this.repeatTaskDialog.previewItems = result.items || []
      } catch (error) {
        this.showPlanLimitError(error, '重复任务预览失败')
      } finally {
        this.repeatTaskDialog.previewing = false
      }
    },
    // 生成重复任务，服务端会跳过同租户、模板、对象、负责人和周期已存在的活动。
    async generateTemplateRepeatTasks() {
      await this.$refs.repeatTaskForm.validate()
      if (!this.repeatTaskDialog.template) {
        return
      }
      this.repeatTaskDialog.submitting = true
      try {
        const response = await generateTenantActivityRepeat(
          this.repeatTaskDialog.template.code,
          this.templateActivityPayload(this.repeatTaskDialog.form)
        )
        const result = response.data.data || {}
        this.repeatTaskDialog.previewItems = result.items || []
        this.$message.success(`已生成 ${result.createdCount || 0} 条重复任务，跳过 ${result.skippedCount || 0} 条`)
        this.repeatTaskDialog.visible = false
        await this.refreshActivityWorkspace()
      } catch (error) {
        this.showPlanLimitError(error, '重复任务生成失败')
      } finally {
        this.repeatTaskDialog.submitting = false
      }
    },
    // 在工作台快速签到，位置先使用文本占位，完整信息可在客户详情补充。
    async submitVisitCheckin(plan) {
      try {
        await createTenantVisitCheckin({
          visitPlanId: plan.id,
          customerId: plan.customerId,
          locationText: '客户现场',
          remark: '销售工作台快速签到',
          attachmentMeta: '[]'
        })
        this.$message.success('拜访签到已记录')
        await this.loadTodayVisitPlans()
      } catch (error) {
        this.showPlanLimitError(error, '拜访签到失败')
      }
    },
    // 保存移动端离线草稿，仅保存业务文本，不保存登录凭据或敏感认证信息。
    saveMobileDraft(type, content) {
      const nextDrafts = Object.assign({}, this.mobileDrafts, { [type]: content || '' })
      this.mobileDrafts = nextDrafts
      localStorage.setItem('saas-mobile-drafts', JSON.stringify(nextDrafts))
    },
    // 恢复本地草稿，网络恢复或用户确认后再提交到服务端。
    restoreMobileDraft() {
      try {
        const raw = localStorage.getItem('saas-mobile-drafts')
        if (raw) {
          this.mobileDrafts = Object.assign({}, this.mobileDrafts, JSON.parse(raw))
        }
      } catch (error) {
        this.mobileDrafts = { visitResult: '', followRecord: '', customerNote: '' }
      }
    },
    // 计算成员目标当前周期键，月度沿用 targetMonth，季度和年度使用服务端约定的周期键。
    memberTargetPeriodKey() {
      if (this.memberTargetForm.targetPeriodType === 'quarter' || this.memberTargetForm.targetPeriodType === 'year') {
        return this.memberTargetForm.targetPeriodKey || this.currentTargetMonth().slice(0, 4)
      }
      return this.memberTargetForm.targetMonth || this.currentTargetMonth()
    },
    // 跳转报表中心查看漏斗、收入趋势、目标达成和老板看板，工作台只保留今日行动入口。
    openReportsPage() {
      this.$router.push({
        path: '/tenant/crm/reports'
      })
    },
    // 加载当前用户每日待办摘要，摘要只用于工作台入口，不触发外部消息发送。
    async loadNotificationDigest() {
      try {
        const response = await fetchTenantNotificationDigest()
        this.notificationDigest = response.data.data || {}
      } catch (error) {
        this.notificationDigest = {}
      }
    },
    // 加载任务负责人筛选选项，筛选只作为查询条件，后端仍按当前角色收敛可见范围。
    async loadFollowTaskOwners() {
      try {
        const response = await fetchTenantMembers()
        this.followTaskOwners = (response.data.data || []).filter(member => member.userId && member.status === 'active')
      } catch (error) {
        this.followTaskOwners = []
      }
    },
    // 组装跟进任务筛选参数，避免空负责人条件影响普通销售的默认待办视图。
    buildFollowTaskParams() {
      const params = { scope: this.followTaskScope }
      if (this.followTaskOwnerFilter) {
        params.ownerUserId = this.followTaskOwnerFilter
      }
      return params
    },
    // 按当前范围加载跟进任务，租户、负责人和状态边界由后端统一收敛。
    async loadFollowTasks() {
      try {
        const response = await fetchTenantFollowTasks(this.buildFollowTaskParams())
        this.followTasks = response.data.data || []
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.followTasks = []
        this.$message.error(message || '跟进任务加载失败')
      }
    },
    // 打开手动任务弹窗时读取当前租户成员，负责人归属最终仍由后端按租户校验。
    async openFollowTaskDialog() {
      await this.loadFollowTaskOwners()
      if (!this.followTaskOwners.length) {
        this.$message.error('成员列表加载失败')
      }
      this.followTaskDialog.form = {
        ownerUserId: this.followTaskOwners.length ? this.followTaskOwners[0].userId : null,
        title: '',
        dueAt: this.defaultFollowTaskDueAt(),
        content: ''
      }
      this.followTaskDialog.visible = true
      this.$nextTick(() => {
        if (this.$refs.followTaskForm) {
          this.$refs.followTaskForm.clearValidate()
        }
      })
    },
    // 保存手动跟进任务，租户、权限和负责人有效性由服务端统一校验。
    async saveFollowTask() {
      await this.$refs.followTaskForm.validate()
      this.followTaskDialog.submitting = true
      try {
        const form = this.followTaskDialog.form
        await createTenantFollowTask({
          ownerUserId: form.ownerUserId,
          title: form.title,
          content: form.content || null,
          dueAt: form.dueAt,
          sourceType: 'manual'
        })
        this.$message.success('跟进任务已创建')
        this.followTaskDialog.visible = false
        this.followTaskScope = 'pending'
        this.followTaskOwnerFilter = form.ownerUserId
        await this.loadWorkbench()
      } catch (error) {
        this.showPlanLimitError(error, '跟进任务创建失败')
      } finally {
        this.followTaskDialog.submitting = false
      }
    },
    // 从长期未跟进提醒进入客户详情，帮助销售直接补联系人、备注或继续推进客户。
    openStaleCustomer(row) {
      this.$router.push({
        path: '/tenant/crm/customers',
        query: {
          customerId: row.id
        }
      })
    },
    // 从停滞风险摘要进入商机管理，后端仍按当前登录态校验可见范围。
    openStagnantOpportunity(row) {
      this.$router.push({
        path: '/tenant/crm/opportunities',
        query: {
          opportunityId: row.id,
          status: 'open'
        }
      })
    },
    // 工作台只保留客户提醒摘要，完整筛选、联系人和跟进记录交给客户管理页承接。
    openCustomersPage() {
      this.$router.push({
        path: '/tenant/crm/customers'
      })
    },
    // 从工单 SLA 风险跳转客户页，客户页负责按 query 展示具体客户上下文。
    openTicketCustomer(row) {
      this.$router.push({
        path: '/tenant/crm/customers',
        query: {
          customerId: row.customerId,
          ticketId: row.id
        }
      })
    },
    // 将工单 SLA 风险映射为工作台短文案，不承诺外部触达或自动同步能力。
    ticketRiskText(row) {
      if (row.riskLevel === 'overdue') {
        return '已超时'
      }
      if (row.riskLevel === 'due_soon') {
        return '临近截止'
      }
      return '需关注'
    },
    // 基于服务端长期未跟进客户提醒生成待办，前端不传客户编号，避免绕过租户和负责人范围。
    async createStaleCustomerTasks() {
      this.staleCustomerTaskCreating = true
      try {
        const response = await createStaleCustomerFollowTasks()
        const result = response.data.data || {}
        this.$message.success(`已生成 ${result.createdCount || 0} 条跟进任务`)
        this.followTaskScope = 'pending'
        await this.loadWorkbench()
      } catch (error) {
        this.showPlanLimitError(error, '长期未跟进客户任务生成失败')
      } finally {
        this.staleCustomerTaskCreating = false
      }
    },
    // 为即将到期合同批量生成续约任务，合同范围完全由服务端工作台口径决定。
    async createContractRenewalTasks() {
      this.renewalTaskCreating = true
      try {
        const response = await createTenantContractRenewalTasks()
        const result = response.data.data || {}
        this.$message.success(`已生成 ${result.createdCount || 0} 条续约任务`)
        this.followTaskScope = 'pending'
        await this.loadWorkbench()
      } catch (error) {
        this.showPlanLimitError(error, '合同续约任务生成失败')
      } finally {
        this.renewalTaskCreating = false
      }
    },
    // 从单个到期合同生成续约商机，客户、金额和负责人由后端从合同快照继承。
    async createRenewalOpportunity(row) {
      if (!row || !row.id || this.renewalOpportunityCreatingId) {
        return
      }
      this.renewalOpportunityCreatingId = row.id
      try {
        await createTenantRenewalOpportunity(row.id)
        this.$message.success('续约商机已生成')
        await this.loadWorkbench()
      } catch (error) {
        this.showPlanLimitError(error, '生成续约商机失败')
      } finally {
        this.renewalOpportunityCreatingId = null
      }
    },
    // 从工作台摘要进入重点客户独立页，完整列表和自动化记录不再挤在行动首页。
    openPriorityCustomersPage() {
      this.$router.push({
        path: '/tenant/crm/priority-customers'
      })
    },
    // 进入通知中心查看站内通知列表和未读消息。
    openNotificationsPage() {
      this.$router.push({
        path: '/tenant/notifications'
      })
    },
    // 从活动行进入对应 CRM 对象，未知对象保持当前页不跳转。
    openActivityObject(row) {
      const objectType = row.primaryObjectType
      const objectId = row.primaryObjectId
      if (!objectType || !objectId) {
        return
      }
      const routeMap = {
        customer: { path: '/tenant/crm/customers', queryKey: 'customerId' },
        lead: { path: '/tenant/crm/leads', queryKey: 'leadId' },
        opportunity: { path: '/tenant/crm/opportunities', queryKey: 'opportunityId' }
      }
      const target = routeMap[objectType]
      if (!target) {
        return
      }
      this.$router.push({
        path: target.path,
        query: {
          [target.queryKey]: objectId
        }
      })
    },
    // 从旧工作台商机入口进入时转交给商机管理页，保持转客户后的连续动作不失效。
    async openOpportunityDialogFromRoute() {
      if (this.$route.query.createOpportunity !== '1' || this.featureLocked) {
        return
      }
      this.$router.replace({
        path: '/tenant/crm/opportunities',
        query: this.$route.query
      })
    },
    // 进入商机管理页处理筛选、新增、编辑和阶段推进，工作台只保留行动摘要。
    openOpportunitiesPage() {
      this.$router.push({
        path: '/tenant/crm/opportunities'
      })
    },
    // 销售完成今日任务后立即刷新工作台，保证逾期与待办统计同步更新。
    async completeFollowTask(task) {
      try {
        await completeTenantFollowTask(task.id)
        this.$message.success('任务已完成')
        await this.loadWorkbench()
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || '任务完成失败')
      }
    },
    // 打开延期弹窗时默认顺延一天，销售可按实际沟通安排调整到具体时间。
    openPostponeDialog(task) {
      this.postponeDialog.task = task
      this.postponeDialog.form = {
        dueAt: this.nextDayFollowTime(task.dueAt)
      }
      this.postponeDialog.visible = true
      this.$nextTick(() => {
        if (this.$refs.postponeForm) {
          this.$refs.postponeForm.clearValidate()
        }
      })
    },
    // 保存自定义延期时间，服务端按任务租户和负责人权限再次校验可操作范围。
    async savePostponeTask() {
      await this.$refs.postponeForm.validate()
      if (!this.postponeDialog.task) {
        return
      }
      this.postponeDialog.submitting = true
      try {
        await postponeTenantFollowTask(this.postponeDialog.task.id, {
          dueAt: this.postponeDialog.form.dueAt
        })
        this.$message.success('任务已延期')
        this.postponeDialog.visible = false
        await this.loadWorkbench()
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || '任务延期失败')
      } finally {
        this.postponeDialog.submitting = false
      }
    },
    // 关闭任务只影响任务状态，不修改来源线索、客户或商机。
    async closeFollowTask(task) {
      try {
        await closeTenantFollowTask(task.id)
        this.$message.success('任务已关闭')
        await this.loadWorkbench()
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || '任务关闭失败')
      }
    },
    // 重开任务后回到 pending，方便从已完成或已关闭视图重新拉回待办。
    async reopenFollowTask(task) {
      try {
        await reopenTenantFollowTask(task.id)
        this.$message.success('任务已重开')
        await this.loadWorkbench()
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || '任务重开失败')
      }
    },
    followTaskTagType(task) {
      if (task.status === 'completed') {
        return 'success'
      }
      if (task.status === 'closed') {
        return 'info'
      }
      return task.overdue ? 'danger' : 'warning'
    },
    followTaskStatusText(task) {
      if (task.status === 'completed') {
        return '已完成'
      }
      if (task.status === 'closed') {
        return '已关闭'
      }
      return task.overdue ? '已逾期' : '待跟进'
    },
    followTaskSourceText(task) {
      const labels = {
        lead: '线索',
        customer: '客户',
        opportunity: '商机',
        manual: '手动'
      }
      return labels[task.sourceType] || '其他'
    },
    followTaskSourceTagType(task) {
      const types = {
        lead: 'primary',
        customer: 'success',
        opportunity: 'warning',
        manual: 'info'
      }
      return types[task.sourceType] || 'info'
    },
    followTaskRiskText(task) {
      if (task.status === 'completed') {
        return '已完成'
      }
      if (task.status === 'closed') {
        return '已关闭'
      }
      return task.overdue ? '逾期' : '正常'
    },
    followTaskRiskTagType(task) {
      if (task.status === 'completed' || task.status === 'closed') {
        return 'info'
      }
      return task.overdue ? 'danger' : 'success'
    },
    followTaskPriorityText(task) {
      return task.priorityName || '普通'
    },
    followTaskPriorityTagType(task) {
      const types = {
        urgent: 'danger',
        high: 'warning',
        medium: 'success',
        normal: 'info'
      }
      return types[task.priorityLevel] || 'info'
    },
    followTaskPriorityReasons(task) {
      const reasons = task.priorityReasons || []
      return reasons.length ? reasons.join('、') : '按截止时间'
    },
    activityActionTime(row) {
      return row.actionAt || row.startAt || row.dueAt || row.occurredAt || '-'
    },
    activityMeta(row) {
      const typeName = row.activityTypeName || '站内活动'
      const objectName = row.primaryObjectTypeName || '活动'
      const objectId = row.primaryObjectId || '-'
      return `${typeName} · ${objectName} #${objectId}`
    },
    activityCalendarDate(row) {
      const value = this.activityActionTime(row)
      return value && value !== '-' ? String(value).slice(0, 10) : '-'
    },
    activityStatusText(row) {
      const status = row.activityStatus || row.status
      if (status === 'completed') {
        return '已完成'
      }
      if (status === 'closed') {
        return '已关闭'
      }
      if (status === 'cancelled') {
        return '已取消'
      }
      return '待处理'
    },
    activityStatusTagType(row) {
      const status = row.activityStatus || row.status
      if (status === 'completed') {
        return 'success'
      }
      if (status === 'closed' || status === 'cancelled') {
        return 'info'
      }
      return 'warning'
    },
    defaultActivityCalendarRange() {
      const start = new Date()
      const end = new Date(start)
      end.setDate(start.getDate() + 7)
      return {
        startDate: this.formatDateValue(start),
        endDate: this.formatDateValue(end)
      }
    },
    nextDayFollowTime(value) {
      const base = value ? new Date(value) : new Date()
      const safeBase = Number.isNaN(base.getTime()) ? new Date() : base
      safeBase.setDate(safeBase.getDate() + 1)
      if (safeBase.getHours() === 0 && safeBase.getMinutes() === 0) {
        safeBase.setHours(9, 0, 0, 0)
      }
      return this.formatDateTimeValue(safeBase)
    },
    defaultFollowTaskDueAt() {
      const value = new Date()
      value.setHours(18, 0, 0, 0)
      return this.formatDateTimeValue(value)
    },
    formatDateTimeValue(date) {
      const pad = value => String(value).padStart(2, '0')
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
    },
    formatDateValue(date) {
      const pad = value => String(value).padStart(2, '0')
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
    },
    currentTargetMonth() {
      const value = new Date()
      const month = String(value.getMonth() + 1).padStart(2, '0')
      return `${value.getFullYear()}-${month}`
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
    },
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
    formatRate(value) {
      return `${Number(value || 0)}%`
    },
    riskLevelText(value) {
      const labels = {
        high: '高',
        medium: '中',
        low: '低'
      }
      return labels[value] || '低'
    },
    goalStatusText(value) {
      const labels = {
        achieved: '已达成',
        near: '接近达成',
        behind: '低于目标',
        notConfigured: '未配置目标'
      }
      return labels[value] || '未配置目标'
    },
    targetWarningLevelText(value) {
      const labels = {
        high: '需重点关注',
        medium: '接近目标',
        low: '目标健康'
      }
      return labels[value] || '目标健康'
    },
    // 展示套餐限制或普通业务错误，高级报表触达时提示升级到专业版。
    showPlanLimitError(error, fallback) {
      this.$message.error(buildPlanLimitMessageFromError(error, fallback))
    }
  }
}
</script>

<style scoped>
.workbench-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.workbench-alert {
  margin-bottom: 16px;
}

.workbench-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
}

.digest-strip {
  display: grid;
  grid-template-columns: minmax(180px, 260px) minmax(0, 1fr) auto;
  gap: 14px;
  align-items: center;
  padding: 14px 16px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.digest-title {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.digest-title strong {
  color: #111827;
}

.digest-title span,
.digest-metrics span {
  color: #64748b;
  font-size: 12px;
}

.digest-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}

.digest-metrics button {
  padding: 10px 12px;
  text-align: left;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  cursor: pointer;
}

.digest-metrics strong {
  display: block;
  margin-top: 4px;
  color: #111827;
  font-size: 20px;
}

.workbench-card {
  border: 1px solid #e5e7eb;
}

.action-card {
  grid-column: 1 / -1;
}

.wide-card {
  grid-column: 1 / -1;
}

.activity-workspace-card {
  width: 100%;
}

.activity-head {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) auto;
  gap: 16px;
  align-items: center;
}

.activity-head div {
  min-width: 0;
}

.activity-head strong,
.activity-head span {
  display: block;
}

.activity-head strong {
  color: #111827;
}

.activity-head span {
  overflow: hidden;
  color: #64748b;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.activity-workspace {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(320px, 0.85fr);
  gap: 16px;
  align-items: start;
}

.action-queue-panel {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.action-queue-group {
  min-width: 0;
}

.action-queue-group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 28px;
  margin-bottom: 8px;
}

.action-queue-group-head strong {
  color: #111827;
  font-size: 14px;
}

.action-queue-group-head span {
  min-width: 26px;
  padding: 2px 7px;
  color: #475569;
  font-size: 12px;
  text-align: center;
  background: #f1f5f9;
  border-radius: 999px;
}

.action-queue-group.danger .action-queue-group-head span {
  color: #b91c1c;
  background: #fee2e2;
}

.action-queue-group.primary .action-queue-group-head span {
  color: #1d4ed8;
  background: #dbeafe;
}

.action-queue-group.success .action-queue-group-head span {
  color: #047857;
  background: #d1fae5;
}

.activity-list,
.calendar-list {
  overflow: hidden;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.activity-list-item,
.calendar-list-item {
  width: 100%;
  min-width: 0;
  padding: 9px 10px;
  text-align: left;
  background: #ffffff;
  border: none;
  cursor: pointer;
}

.activity-list-item + .activity-list-item,
.calendar-list-item + .calendar-list-item {
  border-top: 1px solid #e5e7eb;
}

.activity-list-item span,
.activity-list-item em,
.calendar-list-item span,
.calendar-list-item em {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.activity-list-item span,
.calendar-list-item span {
  color: #111827;
  font-size: 13px;
  font-weight: 600;
}

.activity-list-item em,
.calendar-list-item em {
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
  font-style: normal;
}

.calendar-list-item {
  display: grid;
  grid-template-columns: 86px minmax(0, 1fr) auto;
  gap: 10px;
  align-items: center;
}

.calendar-list-item time {
  color: #475569;
  font-size: 12px;
  white-space: nowrap;
}

.activity-template-panel {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid #edf2f7;
}

.activity-template-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.activity-template-head strong,
.activity-template-head span {
  display: block;
}

.activity-template-head strong {
  color: #111827;
}

.activity-template-head span {
  color: #64748b;
  font-size: 12px;
}

.activity-template-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
}

.activity-template-item {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  min-width: 0;
  min-height: 150px;
  padding: 12px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.activity-template-item strong,
.activity-template-item span {
  display: block;
}

.activity-template-item strong {
  overflow: hidden;
  color: #111827;
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.activity-template-item span {
  display: -webkit-box;
  overflow: hidden;
  margin-top: 6px;
  color: #64748b;
  font-size: 12px;
  line-height: 1.5;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
}

.activity-template-actions {
  display: grid;
  grid-template-columns: 1fr;
  gap: 6px;
  margin-top: 12px;
}

.activity-template-actions .el-button {
  width: 100%;
  margin-left: 0;
}

.repeat-task-fields {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 12px;
}

.repeat-preview-list {
  overflow: hidden;
  margin-top: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.repeat-preview-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 38px;
  padding: 8px 10px;
}

.repeat-preview-item + .repeat-preview-item {
  border-top: 1px solid #e5e7eb;
}

.repeat-preview-item span {
  overflow: hidden;
  color: #475569;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-head {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.card-head .el-radio-group {
  margin-top: 4px;
}

.follow-owner-filter {
  width: 180px;
}

.card-head span {
  color: #64748b;
  font-size: 13px;
}

.funnel-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.funnel-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid #edf2f7;
}

.funnel-row:last-child {
  border-bottom: none;
}

.funnel-row div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.funnel-row span,
.risk-grid span {
  color: #64748b;
  font-size: 13px;
}

.funnel-row em {
  color: #111827;
  font-style: normal;
  font-weight: 600;
}

.expected-revenue-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.goal-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.expected-revenue-grid div {
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.goal-grid div {
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.expected-revenue-grid span,
.expected-revenue-grid em,
.goal-grid span,
.goal-grid em {
  display: block;
  color: #64748b;
  font-size: 12px;
  font-style: normal;
}

.expected-revenue-grid strong,
.goal-grid strong {
  display: block;
  margin: 6px 0;
  color: #111827;
  font-size: 18px;
}

.risk-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.priority-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 12px;
}

.priority-summary div {
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.priority-summary span {
  display: block;
  color: #64748b;
  font-size: 12px;
}

.priority-summary strong {
  display: block;
  margin-top: 6px;
  color: #111827;
  font-size: 20px;
}

.action-panel {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  align-items: center;
}

.opportunity-action-card .action-panel .el-button {
  width: 100%;
  grid-column: 1 / -1;
}

.action-panel div {
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.action-panel span {
  display: block;
  color: #64748b;
  font-size: 12px;
}

.action-panel strong {
  display: block;
  margin-top: 6px;
  color: #111827;
  font-size: 20px;
}

.priority-reason {
  display: block;
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
  line-height: 1.3;
}

.compact-follow-list {
  overflow: hidden;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.compact-follow-item {
  display: grid;
  grid-template-columns: 6px minmax(0, 1fr) auto 112px;
  gap: 12px;
  align-items: center;
  min-height: 48px;
  padding: 6px 12px;
  background: transparent;
}

.compact-follow-item + .compact-follow-item {
  border-top: 1px solid #e5e7eb;
}

.compact-follow-item.overdue {
  background: #fffbf7;
}

.follow-status-dot {
  width: 4px;
  height: 30px;
  background: #3b82f6;
  border-radius: 999px;
}

.follow-status-dot.overdue {
  background: #f97316;
}

.follow-main {
  min-width: 0;
}

.follow-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.follow-main span,
.follow-main em {
  display: block;
}

.follow-title-row strong {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  color: #111827;
  font-size: 14px;
  line-height: 1.25;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.follow-title-row span {
  flex: 0 0 auto;
  color: #64748b;
  font-size: 12px;
  font-style: normal;
  line-height: 1.25;
  white-space: nowrap;
}

.follow-main em {
  overflow: hidden;
  margin-top: 3px;
  color: #64748b;
  font-size: 12px;
  font-style: normal;
  line-height: 1.25;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.follow-state-cell,
.follow-tags,
.follow-actions,
.card-actions {
  display: flex;
  align-items: center;
}

.follow-state-cell {
  gap: 6px;
  justify-content: flex-start;
}

.follow-tags {
  flex-wrap: wrap;
  gap: 4px;
}

.follow-state-cell .el-tag,
.follow-tags .el-tag {
  height: 20px;
  line-height: 18px;
  padding: 0 5px;
}

.follow-actions {
  gap: 6px;
  justify-content: flex-end;
}

.follow-actions .el-button--mini {
  padding: 2px 0;
}

.compact-more {
  margin-top: 10px;
  color: #64748b;
  font-size: 12px;
}

.mini-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.mini-list-item {
  width: 100%;
  padding: 10px 12px;
  text-align: left;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  cursor: pointer;
}

.mini-list-item span,
.mini-list-item em {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mini-list-item span {
  color: #111827;
  font-weight: 600;
}

.mini-list-item em,
.mini-empty {
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
  font-style: normal;
}

.boss-metrics,
.conversion-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.conversion-strip {
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin-top: 14px;
}

.boss-metrics div,
.conversion-strip div {
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.boss-metrics span,
.conversion-strip span {
  display: block;
  margin-bottom: 6px;
  color: #64748b;
  font-size: 12px;
}

.boss-metrics strong,
.conversion-strip strong {
  color: #111827;
  font-size: 20px;
}

.risk-grid div {
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.risk-grid strong {
  display: block;
  margin-top: 6px;
  font-size: 20px;
}

.stale-summary {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 12px;
  padding: 12px;
  background: #fff7ed;
  border: 1px solid #fed7aa;
  border-radius: 6px;
}

.stale-summary span {
  color: #9a3412;
  font-size: 13px;
}

.stale-summary strong {
  color: #9a3412;
  font-size: 24px;
}

.mobile-priority-strip {
  display: none;
}

.mobile-priority-strip button {
  padding: 10px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  text-align: left;
}

.mobile-priority-strip span {
  display: block;
  color: #64748b;
  font-size: 12px;
}

.mobile-priority-strip strong {
  display: block;
  margin-top: 4px;
  color: #111827;
  font-size: 18px;
}

.workbench-empty-guide {
  display: grid;
  gap: 8px;
  justify-items: start;
  margin-bottom: 12px;
  padding: 14px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.workbench-empty-guide span {
  color: #64748b;
  font-size: 13px;
}

.setting-inline {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.target-maintenance {
  margin-top: 4px;
}

.target-input {
  width: 120px;
  margin-right: 6px;
}

.full-field {
  width: 100%;
}

::v-deep .mobile-workbench-dialog {
  max-width: calc(100vw - 24px);
}

@media (max-width: 960px) {
  .workbench-grid {
    grid-template-columns: 1fr;
  }

  .digest-strip,
  .digest-metrics {
    grid-template-columns: 1fr;
  }

  .compact-follow-item {
    grid-template-columns: 8px minmax(0, 1fr);
  }

  .follow-title-row {
    flex-wrap: wrap;
    gap: 4px 8px;
  }

  .follow-title-row span {
    flex: 1 0 100%;
  }

  .follow-state-cell,
  .follow-actions {
    grid-column: 2;
    justify-content: flex-start;
  }

  .boss-metrics,
  .conversion-strip,
  .expected-revenue-grid,
  .goal-grid,
  .action-panel,
  .activity-workspace,
  .action-queue-panel,
  .activity-template-grid {
    grid-template-columns: 1fr 1fr;
  }

  .opportunity-action-card .action-panel {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 720px) {
  .page-head,
  .page-actions,
  .digest-strip {
    display: block;
  }

  .workbench-body {
    gap: 12px;
  }

  .workbench-card ::v-deep .el-card__body {
    padding: 12px;
  }

  .page-actions .el-button {
    width: 100%;
    margin: 0 0 8px;
  }

  .metric-grid {
    grid-template-columns: 1fr;
  }

  .mobile-priority-strip {
    display: grid;
    grid-template-columns: 1fr;
    gap: 8px;
    margin-bottom: 12px;
  }

  .mobile-workbench-action-hub {
    padding: 12px;
  }

  .mobile-workbench-action-hub .digest-title,
  .mobile-workbench-action-hub .digest-metrics {
    margin-bottom: 10px;
  }

  .mobile-workbench-action-hub .el-button {
    width: 100%;
  }

  .mobile-action-queue {
    gap: 10px;
  }

  .digest-metrics,
  .boss-metrics,
  .conversion-strip,
  .expected-revenue-grid,
  .goal-grid,
  .action-panel,
  .activity-head,
  .activity-workspace,
  .action-queue-panel,
  .activity-template-grid,
  .repeat-task-fields,
  .calendar-list-item {
    grid-template-columns: 1fr;
  }

  .activity-head .el-button {
    width: 100%;
  }

  .card-head {
    gap: 8px;
  }

  .card-head .el-radio-group,
  .follow-owner-filter {
    width: 100%;
  }

  .card-head ::v-deep .el-radio-group,
  .card-head ::v-deep .el-radio-button,
  .card-head ::v-deep .el-radio-button__inner {
    width: 100%;
  }

  .compact-follow-item {
    gap: 8px;
    padding: 10px;
  }

  .follow-main em,
  .activity-list-item em,
  .mobile-calendar-list em,
  .mini-list-item em {
    white-space: normal;
  }

  .follow-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .follow-actions .el-button--mini {
    flex: 1 1 64px;
    min-height: 28px;
  }

  .mobile-calendar-list .calendar-list-item {
    gap: 6px;
    align-items: start;
  }

  .mobile-calendar-list .calendar-list-item time {
    white-space: normal;
  }

  .mobile-calendar-list .calendar-list-item .el-tag {
    justify-self: start;
  }

  .activity-template-item {
    min-height: 0;
  }

  .mobile-visit-card .compact-follow-item {
    grid-template-columns: minmax(0, 1fr);
  }

  .mobile-visit-card .compact-follow-item .el-button {
    width: 100%;
    min-height: 30px;
  }

  .mobile-template-actions {
    grid-template-columns: 1fr;
  }

  .mobile-template-actions .el-button {
    width: 100%;
    min-height: 32px;
    margin-left: 0;
  }

  .mobile-repeat-preview-list {
    max-height: 180px;
    overflow-y: auto;
  }

  ::v-deep .mobile-workbench-dialog {
    width: calc(100vw - 24px) !important;
    margin-top: 8vh !important;
  }

  ::v-deep .mobile-workbench-dialog .el-dialog__body {
    max-height: 68vh;
    overflow-y: auto;
    padding: 14px;
  }

  ::v-deep .mobile-workbench-dialog .el-dialog__footer {
    padding: 10px 14px 14px;
  }

  ::v-deep .mobile-workbench-dialog .el-dialog__footer .el-button {
    width: 100%;
    margin: 0 0 8px;
  }

  ::v-deep .mobile-workbench-dialog .el-dialog__footer .el-button:last-child {
    margin-bottom: 0;
  }
}
</style>
