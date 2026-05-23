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
          @click="openOpportunityDialog"
        >新增商机</el-button>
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
      <div class="metric-grid">
        <div class="metric">
          <span>当前套餐</span>
          <strong>{{ summary.planName || '-' }}</strong>
        </div>
        <div class="metric">
          <span>推进中商机</span>
          <strong>{{ summary.openCount || 0 }}</strong>
        </div>
        <div class="metric">
          <span>预计成交金额</span>
          <strong>{{ formatMoney(summary.openAmountCent) }}</strong>
        </div>
      </div>

      <el-alert
        v-if="summary.professionalAnalytics === false"
        class="workbench-alert"
        title="基础版已开放商机、漏斗和今日跟进；专业版可查看团队排行、逾期风险和赢单金额。"
        type="info"
        :closable="false"
        show-icon
      />

      <div class="workbench-grid">
        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>销售漏斗</strong>
            <span>按商机阶段统计数量和金额。</span>
          </div>
          <div class="funnel-list">
            <div v-for="stage in summary.stageStats" :key="stage.stage" class="funnel-row">
              <div>
                <strong>{{ stage.stageName }}</strong>
                <span>{{ stage.count }} 个商机</span>
              </div>
              <em>{{ formatMoney(stage.amountCent) }}</em>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>预计收入摘要</strong>
            <span>按本月预计成交、阶段加权和逾期预计成交评估收入质量。</span>
          </div>
          <div class="expected-revenue-grid">
            <div>
              <span>本月预计</span>
              <strong>{{ formatMoney((summary.expectedRevenue || {}).monthExpectedAmountCent) }}</strong>
              <em>{{ (summary.expectedRevenue || {}).monthExpectedCount || 0 }} 个商机</em>
            </div>
            <div>
              <span>阶段加权</span>
              <strong>{{ formatMoney((summary.expectedRevenue || {}).weightedExpectedAmountCent) }}</strong>
              <em>按阶段概率粗算</em>
            </div>
            <div>
              <span>逾期预计</span>
              <strong>{{ formatMoney((summary.expectedRevenue || {}).overdueExpectedAmountCent) }}</strong>
              <em>{{ (summary.expectedRevenue || {}).overdueExpectedCount || 0 }} 个逾期</em>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>预计收入趋势</strong>
            <span>按未来 7 天预计成交日期汇总推进中商机。</span>
          </div>
          <el-table :data="summary.expectedRevenueTrend || []" size="small" empty-text="暂无预计收入趋势">
            <el-table-column prop="date" label="日期" min-width="120" />
            <el-table-column label="预计金额" min-width="120">
              <template slot-scope="{ row }">{{ formatMoney(row.amountCent) }}</template>
            </el-table-column>
            <el-table-column prop="count" label="商机数" width="90" />
          </el-table>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>目标达成</strong>
            <span>按本月赢单金额和月度销售目标计算，预警基于当前可见成员。</span>
          </div>
          <div class="goal-grid">
            <div>
              <span>月度目标</span>
              <strong>{{ formatMoney((summary.salesGoal || {}).monthlyGoalAmountCent) }}</strong>
            </div>
            <div>
              <span>本月赢单</span>
              <strong>{{ formatMoney((summary.salesGoal || {}).monthWonAmountCent) }}</strong>
            </div>
            <div>
              <span>达成率</span>
              <strong>{{ formatRate((summary.salesGoal || {}).attainmentRate) }}</strong>
            </div>
            <div>
              <span>目标缺口</span>
              <strong>{{ formatMoney((summary.salesGoal || {}).gapAmountCent) }}</strong>
              <em>{{ goalStatusText((summary.salesGoal || {}).goalStatus) }}</em>
            </div>
            <div>
              <span>低于目标成员</span>
              <strong>{{ (summary.targetWarningSummary || {}).behindCount || 0 }}</strong>
              <em>{{ targetWarningLevelText((summary.targetWarningSummary || {}).warningLevel) }}</em>
            </div>
            <div>
              <span>未配置个人目标</span>
              <strong>{{ (summary.targetWarningSummary || {}).unconfiguredCount || 0 }}</strong>
              <em>{{ (summary.targetWarningSummary || {}).memberCount || 0 }} 人可见</em>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>成员目标拆解</strong>
            <span>目标维护后按个人目标统计，未配置成员继续使用平均拆解。</span>
            <div class="setting-inline target-maintenance">
              <el-date-picker
                v-model="memberTargetForm.targetMonth"
                type="month"
                size="mini"
                value-format="yyyy-MM"
                placeholder="目标月份"
              />
              <el-button
                size="mini"
                type="primary"
                :loading="memberTargetSaving"
                @click="saveMemberSalesTargets"
              >目标维护</el-button>
            </div>
          </div>
          <el-table :data="summary.memberGoalBreakdown || []" size="small" empty-text="暂无成员目标">
            <el-table-column prop="ownerName" label="成员" min-width="100" />
            <el-table-column label="目标" min-width="150">
              <template slot-scope="{ row }">
                <el-input-number
                  v-model="memberTargetForm.amounts[row.ownerUserId]"
                  size="mini"
                  :min="0"
                  :step="1000"
                  controls-position="right"
                  class="target-input"
                />
                <el-tag v-if="row.personalTargetConfigured" size="mini" type="success">个人</el-tag>
                <el-tag v-else size="mini">平均</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="赢单" min-width="110">
              <template slot-scope="{ row }">{{ formatMoney(row.monthWonAmountCent) }}</template>
            </el-table-column>
            <el-table-column label="达成率" width="90">
              <template slot-scope="{ row }">{{ formatRate(row.attainmentRate) }}</template>
            </el-table-column>
            <el-table-column label="缺口" min-width="110">
              <template slot-scope="{ row }">{{ formatMoney(row.gapAmountCent) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template slot-scope="{ row }">{{ goalStatusText(row.goalStatus) }}</template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>重点客户摘要</strong>
            <span>按客户优先级识别应优先推进的客户。</span>
          </div>
          <div class="priority-summary">
            <div>
              <span>重点客户</span>
              <strong>{{ (summary.priorityCustomerSummary || {}).vipCount || 0 }}</strong>
            </div>
            <div>
              <span>高优先级</span>
              <strong>{{ (summary.priorityCustomerSummary || {}).highCount || 0 }}</strong>
            </div>
            <div>
              <span>待优先推进</span>
              <strong>{{ (summary.priorityCustomerSummary || {}).priorityCount || 0 }}</strong>
            </div>
          </div>
          <el-table :data="(summary.priorityCustomerSummary || {}).vipCustomers || []" size="small" empty-text="暂无重点客户">
            <el-table-column prop="name" label="客户" min-width="130" />
            <el-table-column prop="owner" label="负责人" width="110" />
            <el-table-column prop="activityStatusName" label="活跃度" width="110" />
          </el-table>
        </el-card>

        <el-card shadow="never" class="workbench-card wide-card">
          <div slot="header" class="card-head">
            <strong>重点客户视图</strong>
            <span>集中查看高优先级和重点客户的跟进状态与商机机会。</span>
            <el-button
              size="mini"
              type="primary"
              :loading="priorityCustomerTaskCreating"
              @click="createPriorityCustomerTasks"
            >生成重点客户跟进</el-button>
          </div>
          <el-table :data="priorityCustomers" size="small" empty-text="暂无重点客户">
            <el-table-column prop="name" label="客户" min-width="130" />
            <el-table-column prop="priorityName" label="优先级" width="100" />
            <el-table-column prop="owner" label="负责人" width="100" />
            <el-table-column label="客户评分" width="120">
              <template slot-scope="{ row }">
                <el-tag size="mini" :type="customerScoreTagType(row.customerScore)">
                  {{ row.customerScore || 0 }} · {{ row.customerScoreLevel || '普通维护' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="activityStatusName" label="活跃度" width="110" />
            <el-table-column prop="unfollowedDays" label="未跟进天数" width="110" />
            <el-table-column label="推进中商机" width="110">
              <template slot-scope="{ row }">{{ row.openOpportunityCount || 0 }} 个</template>
            </el-table-column>
            <el-table-column label="商机金额" width="120">
              <template slot-scope="{ row }">{{ formatMoney(row.openOpportunityAmountCent) }}</template>
            </el-table-column>
            <el-table-column prop="nearestExpectedCloseDate" label="最近预计成交" width="120" />
            <el-table-column label="操作" width="90">
              <template slot-scope="{ row }">
                <el-button type="text" size="mini" @click="openStaleCustomer(row)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never" class="workbench-card wide-card">
          <div slot="header" class="card-head">
            <strong>自动化执行记录</strong>
            <span>查看系统生成客户跟进任务的创建和跳过情况。</span>
          </div>
          <el-table :data="automationExecutionLogs" size="small" empty-text="暂无自动化执行记录">
            <el-table-column prop="ruleName" label="规则" min-width="160" />
            <el-table-column prop="status" label="状态" width="90" />
            <el-table-column prop="createdCount" label="创建" width="80" />
            <el-table-column prop="skippedCount" label="跳过" width="80" />
            <el-table-column prop="detail" label="说明" min-width="160" />
            <el-table-column prop="executedAt" label="执行时间" min-width="150" />
          </el-table>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>CRM 风险摘要</strong>
            <span>汇总沉默客户、资料缺口和逾期预计成交。</span>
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
              <span>高评分客户</span>
              <strong>{{ (summary.crmRiskSummary || {}).highScoreCustomerCount || 0 }}</strong>
            </div>
            <div>
              <span>平均评分</span>
              <strong>{{ (summary.crmRiskSummary || {}).averageCustomerScore || 0 }}</strong>
            </div>
            <div>
              <span>逾期预计金额</span>
              <strong>{{ formatMoney((summary.crmRiskSummary || {}).overdueExpectedAmountCent) }}</strong>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>今日跟进</strong>
            <span>包含今天应处理和已逾期的独立跟进任务。</span>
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
          <el-table :data="followTasks" size="small" :empty-text="followTaskEmptyText">
            <el-table-column prop="title" label="任务" min-width="160" />
            <el-table-column prop="ownerName" label="负责人" width="110" />
            <el-table-column prop="priorityScore" label="优先级" width="150">
              <template slot-scope="scope">
                <el-tag :type="followTaskPriorityTagType(scope.row)" size="mini">
                  {{ followTaskPriorityText(scope.row) }}
                </el-tag>
                <span class="priority-reason">{{ followTaskPriorityReasons(scope.row) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="来源" width="110">
              <template slot-scope="scope">
                <el-tag :type="followTaskSourceTagType(scope.row)" size="mini">
                  {{ followTaskSourceText(scope.row) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="dueAt" label="截止时间" min-width="160" />
            <el-table-column label="状态" width="90">
              <template slot-scope="scope">
                <el-tag :type="followTaskTagType(scope.row)" size="mini">
                  {{ followTaskStatusText(scope.row) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="风险" width="90">
              <template slot-scope="scope">
                <el-tag :type="followTaskRiskTagType(scope.row)" size="mini">
                  {{ followTaskRiskText(scope.row) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="220">
              <template slot-scope="scope">
                <el-button
                  v-if="scope.row.status === 'pending'"
                  type="text"
                  size="mini"
                  @click="completeFollowTask(scope.row)"
                >完成</el-button>
                <el-button
                  v-if="scope.row.status === 'pending'"
                  type="text"
                  size="mini"
                  @click="openPostponeDialog(scope.row)"
                >延期</el-button>
                <el-button
                  v-if="scope.row.status === 'pending'"
                  type="text"
                  size="mini"
                  @click="closeFollowTask(scope.row)"
                >关闭</el-button>
                <el-button
                  v-if="scope.row.status === 'completed' || scope.row.status === 'closed'"
                  type="text"
                  size="mini"
                  @click="reopenFollowTask(scope.row)"
                >重开</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </div>

      <div v-if="summary.professionalAnalytics" class="workbench-grid">
        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>老板看板</strong>
            <span>专业版汇总团队过程、转化和输单原因。</span>
          </div>
          <div class="boss-metrics">
            <div>
              <span>今日新增线索</span>
              <strong>{{ bossDashboard.summary.todayNewLeadCount || 0 }}</strong>
            </div>
            <div>
              <span>今日已跟进</span>
              <strong>{{ bossDashboard.summary.todayFollowedCount || 0 }}</strong>
            </div>
            <div>
              <span>逾期未跟进</span>
              <strong>{{ bossDashboard.summary.overdueFollowCount || 0 }}</strong>
            </div>
            <div>
              <span>本月赢单</span>
              <strong>{{ formatMoney(bossDashboard.summary.monthWonAmountCent) }}</strong>
            </div>
          </div>
          <div class="conversion-strip">
            <div>
              <span>线索转客户</span>
              <strong>{{ formatRate(bossDashboard.conversionStats.leadToCustomerRate) }}</strong>
            </div>
            <div>
              <span>客户转商机</span>
              <strong>{{ formatRate(bossDashboard.conversionStats.customerToOpportunityRate) }}</strong>
            </div>
            <div>
              <span>赢单率</span>
              <strong>{{ formatRate(bossDashboard.conversionStats.winRate) }}</strong>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>成员排行</strong>
            <span>按当前可见范围展示线索、跟进、客户和商机贡献。</span>
          </div>
          <el-table :data="bossDashboard.memberRanking" size="small" empty-text="暂无成员排行">
            <el-table-column prop="ownerName" label="负责人" min-width="120" />
            <el-table-column prop="leadCount" label="线索" width="70" />
            <el-table-column prop="sevenDayLeadCount" label="7天线索" width="90" />
            <el-table-column prop="followCount" label="跟进" width="70" />
            <el-table-column prop="sevenDayFollowCount" label="7天跟进" width="90" />
            <el-table-column prop="customerNewCount" label="新增客户" width="90" />
            <el-table-column prop="sevenDayCustomerCount" label="7天客户" width="90" />
            <el-table-column label="赢单金额" min-width="110">
              <template slot-scope="scope">{{ formatMoney(scope.row.wonAmountCent) }}</template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never" class="workbench-card stale-customer-card">
          <div slot="header" class="card-head">
            <strong>长期未跟进客户</strong>
            <span>超过 {{ summary.staleCustomerThresholdDays || 30 }} 天未完成客户跟进的客户会进入提醒列表。</span>
            <div v-if="canUseTenantButton('crm.customer.manage')" class="setting-inline">
              <el-input-number
                v-model="crmSettingsForm.staleCustomerDays"
                size="mini"
                :min="7"
                :max="180"
                controls-position="right"
              />
              <el-input-number
                v-model="crmSettingsForm.monthlySalesGoalYuan"
                size="mini"
                :min="0"
                :step="1000"
                controls-position="right"
              />
              <el-input-number
                v-model="crmSettingsForm.dueSoonTaskHours"
                size="mini"
                :min="1"
                :max="168"
                controls-position="right"
              />
              <el-input-number
                v-model="crmSettingsForm.opportunityCloseReminderDays"
                size="mini"
                :min="1"
                :max="60"
                controls-position="right"
              />
              <el-input-number
                v-model="crmSettingsForm.customerPriorityScoreWeight"
                size="mini"
                :min="0"
                :max="100"
                controls-position="right"
              />
              <el-input-number
                v-model="crmSettingsForm.customerUnfollowedScoreWeight"
                size="mini"
                :min="0"
                :max="100"
                controls-position="right"
              />
              <el-input-number
                v-model="crmSettingsForm.customerOpportunityScoreWeight"
                size="mini"
                :min="0"
                :max="100"
                controls-position="right"
              />
              <el-button
                size="mini"
                :loading="crmSettingsSaving"
                @click="saveCrmSettings"
              >保存规则</el-button>
            </div>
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
          <div class="stale-summary">
            <span>待重新推进</span>
            <strong>{{ summary.staleCustomerCount || 0 }}</strong>
          </div>
          <el-table :data="summary.staleCustomers || []" size="small" empty-text="暂无长期未跟进客户">
            <el-table-column prop="name" label="客户" min-width="130" />
            <el-table-column prop="owner" label="负责人" width="110" />
            <el-table-column label="未跟进" width="100">
              <template slot-scope="{ row }">{{ row.unfollowedDays }} 天</template>
            </el-table-column>
            <el-table-column prop="activityStatusName" label="状态" width="110" />
            <el-table-column label="操作" width="90">
              <template slot-scope="{ row }">
                <el-button type="text" size="mini" @click="openStaleCustomer(row)">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </div>

      <el-card shadow="never" class="workbench-card">
        <div slot="header" class="card-head">
          <strong>最近 7 天销售趋势</strong>
          <span>按天汇总新增线索、完成跟进和新增客户。</span>
        </div>
        <el-table :data="summary.salesTrend || []" size="small" empty-text="暂无趋势数据">
          <el-table-column prop="date" label="日期" min-width="120" />
          <el-table-column prop="newLeadCount" label="新增线索" width="110" />
          <el-table-column prop="completedFollowCount" label="完成跟进" width="110" />
          <el-table-column prop="newCustomerCount" label="新增客户" width="110" />
        </el-table>
      </el-card>

      <div v-if="summary.professionalAnalytics" class="workbench-grid">
        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>来源转化</strong>
            <span>按线索来源查看渠道质量。</span>
          </div>
          <el-table :data="bossDashboard.conversionStats.sourceStats" size="small" empty-text="暂无来源统计">
            <el-table-column prop="source" label="来源" min-width="120" />
            <el-table-column prop="leadCount" label="线索" width="80" />
            <el-table-column prop="convertedLeadCount" label="转客户" width="90" />
            <el-table-column label="转化率" width="90">
              <template slot-scope="scope">{{ formatRate(scope.row.conversionRate) }}</template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>输单原因</strong>
            <span>按原因聚合输单数量和金额。</span>
          </div>
          <el-table :data="bossDashboard.lossReasonStats" size="small" empty-text="暂无输单原因">
            <el-table-column prop="reason" label="原因" min-width="120" />
            <el-table-column prop="lostCount" label="数量" width="80" />
            <el-table-column label="金额" min-width="110">
              <template slot-scope="scope">{{ formatMoney(scope.row.amountCent) }}</template>
            </el-table-column>
          </el-table>
        </el-card>
      </div>

      <el-card shadow="never" class="workbench-card">
        <div slot="header" class="card-head">
          <strong>商机列表</strong>
          <span>商机用于承载金额、阶段、预计成交和下次跟进。</span>
        </div>
        <el-form :inline="true" :model="opportunityFilters" size="small" class="opportunity-filters">
          <el-form-item label="阶段">
            <el-select v-model="opportunityFilters.stage" clearable placeholder="全部阶段">
              <el-option v-for="stage in stages" :key="stage.value" :label="stage.label" :value="stage.value" />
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
        <el-table :data="opportunities" stripe empty-text="暂无商机">
          <el-table-column prop="name" label="商机名称" min-width="160" />
          <el-table-column prop="stageName" label="阶段" width="110" />
          <el-table-column label="金额" width="120">
            <template slot-scope="scope">{{ formatMoney(scope.row.amountCent) }}</template>
          </el-table-column>
          <el-table-column prop="ownerName" label="负责人" width="110" />
          <el-table-column prop="expectedCloseDate" label="预计成交" width="130" />
          <el-table-column label="操作" width="180">
            <template slot-scope="scope">
              <el-button
                v-if="canUseTenantButton('crm.opportunity.stage')"
                type="text"
                size="mini"
                @click="openEditOpportunityDialog(scope.row)"
              >编辑</el-button>
              <el-select
                v-if="canUseTenantButton('crm.opportunity.stage')"
                v-model="scope.row.stage"
                size="mini"
                @change="stage => changeStage(scope.row, stage)"
              >
                <el-option v-for="stage in stages" :key="stage.value" :label="stage.label" :value="stage.value" />
              </el-select>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>

    <el-dialog :title="opportunityDialog.mode === 'edit' ? '编辑商机' : '新增商机'" :visible.sync="opportunityDialog.visible" width="460px">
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
        <el-form-item label="阶段" prop="stage">
          <el-select v-model="opportunityDialog.form.stage" class="full-field">
            <el-option v-for="stage in openStages" :key="stage.value" :label="stage.label" :value="stage.value" />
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
      <span slot="footer">
        <el-button @click="opportunityDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="opportunityDialog.submitting" @click="saveOpportunity">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="新增跟进任务" :visible.sync="followTaskDialog.visible" width="460px">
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
      :title="postponeDialog.task ? `延期任务：${postponeDialog.task.title}` : '延期任务'"
      :visible.sync="postponeDialog.visible"
      width="420px"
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
  createPriorityCustomerFollowTasks,
  createStaleCustomerFollowTasks,
  createTenantFollowTask,
  createTenantOpportunity,
  fetchTenantAutomationExecutionLogs,
  fetchTenantBossDashboardConversionStats,
  fetchTenantBossDashboardLossReasonStats,
  fetchTenantBossDashboardMemberRanking,
  fetchTenantBossDashboardSummary,
  fetchTenantCustomers,
  fetchTenantFollowTasks,
  fetchTenantMemberSalesTargets,
  fetchTenantMembers,
  fetchTenantOpportunities,
  fetchTenantPriorityCustomers,
  fetchTenantCrmSettings,
  fetchTenantSalesWorkbench,
  postponeTenantFollowTask,
  reopenTenantFollowTask,
  updateTenantCrmSettings,
  updateTenantMemberSalesTargets,
  updateTenantOpportunity,
  updateTenantOpportunityStage
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'
import { buildPlanLimitMessageFromError } from '../utils/planLimitMessages'

export default {
  name: 'SalesWorkbench',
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
        crmRiskSummary: {}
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
        amounts: {}
      },
      staleCustomerTaskCreating: false,
      priorityCustomerTaskCreating: false,
      priorityCustomers: [],
      automationExecutionLogs: [],
      bossDashboard: {
        summary: {},
        memberRanking: [],
        conversionStats: {
          sourceStats: [],
          stageStats: []
        },
        lossReasonStats: []
      },
      followTaskScope: 'today',
      followTaskScopes: [
        { label: '今日', value: 'today' },
        { label: '逾期', value: 'overdue' },
        { label: '待办', value: 'pending' },
        { label: '已完成', value: 'completed' },
        { label: '已关闭', value: 'closed' }
      ],
      followTasks: [],
      followTaskOwners: [],
      followTaskOwnerFilter: null,
      opportunityFilters: {
        stage: '',
        status: '',
        minAmountYuan: null,
        maxAmountYuan: null,
        expectedCloseRange: []
      },
      opportunities: [],
      customers: [],
      stages: [
        { label: '需求确认', value: 'qualified' },
        { label: '报价方案', value: 'proposal' },
        { label: '谈判推进', value: 'negotiation' },
        { label: '赢单', value: 'won' },
        { label: '输单', value: 'lost' }
      ],
      opportunityDialog: {
        visible: false,
        submitting: false,
        mode: 'create',
        editingId: null,
        form: {
          customerId: null,
          name: '',
          amountYuan: 0,
          stage: 'qualified',
          expectedCloseDate: '',
          nextFollowAt: ''
        }
      },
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
      postponeDialog: {
        visible: false,
        submitting: false,
        task: null,
        form: {
          dueAt: ''
        }
      },
      rules: {
        customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
        name: [{ required: true, message: '请输入商机名称', trigger: 'blur' }],
        amountYuan: [{ required: true, message: '请输入预计金额', trigger: 'change' }],
        stage: [{ required: true, message: '请选择阶段', trigger: 'change' }]
      },
      followTaskRules: {
        ownerUserId: [{ required: true, message: '请选择负责人', trigger: 'change' }],
        title: [{ required: true, message: '请输入任务标题', trigger: 'blur' }],
        dueAt: [{ required: true, message: '请选择截止时间', trigger: 'change' }]
      },
      postponeRules: {
        dueAt: [{ required: true, message: '请选择延期时间', trigger: 'change' }]
      }
    }
  },
  computed: {
    openStages() {
      return this.stages.filter(stage => stage.value !== 'won' && stage.value !== 'lost')
    },
    followTaskEmptyText() {
      const current = this.followTaskScopes.find(scope => scope.value === this.followTaskScope)
      return current ? `暂无${current.label}任务` : '暂无跟进任务'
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
        this.$store.state.tenantPermissions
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
        if (this.summary.professionalAnalytics) {
          await this.loadBossDashboard()
        } else {
          this.resetBossDashboard()
        }
        await this.loadOpportunities()
        await this.loadFollowTaskOwners()
        await this.loadFollowTasks()
        await this.loadPriorityCustomers()
        await this.loadAutomationExecutionLogs()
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
        targetMonth: this.memberTargetForm.targetMonth || this.currentTargetMonth()
      })
      const targets = response.data.data || []
      const amounts = Object.assign({}, this.memberTargetForm.amounts)
      targets.forEach(target => {
        amounts[target.ownerUserId] = Number(target.targetAmountCent || 0) / 100
      })
      this.memberTargetForm.amounts = amounts
    },
    // 仅专业版加载老板看板敏感统计，基础版和免费版只展示升级引导，不主动请求明细接口。
    async loadBossDashboard() {
      try {
        const [summaryResponse, rankingResponse, conversionResponse, lossReasonResponse] = await Promise.all([
          fetchTenantBossDashboardSummary(),
          fetchTenantBossDashboardMemberRanking(),
          fetchTenantBossDashboardConversionStats(),
          fetchTenantBossDashboardLossReasonStats()
        ])
        this.bossDashboard = {
          summary: summaryResponse.data.data || {},
          memberRanking: rankingResponse.data.data || [],
          conversionStats: Object.assign({ sourceStats: [], stageStats: [] }, conversionResponse.data.data || {}),
          lossReasonStats: lossReasonResponse.data.data || []
        }
      } catch (error) {
        this.resetBossDashboard()
        this.showPlanLimitError(error, '老板看板加载失败')
      }
    },
    // 清理老板看板明细，避免从专业版切换到低套餐时继续显示旧敏感统计。
    resetBossDashboard() {
      this.bossDashboard = {
        summary: {},
        memberRanking: [],
        conversionStats: {
          sourceStats: [],
          stageStats: []
        },
        lossReasonStats: []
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
    // 加载重点客户视图，后端按当前登录态租户和负责人范围过滤。
    async loadPriorityCustomers() {
      try {
        const response = await fetchTenantPriorityCustomers()
        this.priorityCustomers = response.data.data || []
      } catch (error) {
        this.priorityCustomers = []
      }
    },
    // 加载自动化执行记录，帮助销售确认系统任务生成结果。
    async loadAutomationExecutionLogs() {
      try {
        const response = await fetchTenantAutomationExecutionLogs()
        this.automationExecutionLogs = response.data.data || []
      } catch (error) {
        this.automationExecutionLogs = []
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
    // 按筛选条件加载商机列表，普通销售伪造负责人等范围扩展参数仍由后端忽略。
    async loadOpportunities() {
      try {
        const response = await fetchTenantOpportunities(this.buildOpportunityParams())
        this.opportunities = response.data.data || []
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.opportunities = []
        this.$message.error(message || '商机列表加载失败')
      }
    },
    buildOpportunityParams() {
      const filters = this.opportunityFilters
      const params = {}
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
      await this.loadOpportunities()
    },
    async resetOpportunityFilters() {
      this.opportunityFilters = {
        stage: '',
        status: '',
        minAmountYuan: null,
        maxAmountYuan: null,
        expectedCloseRange: []
      }
      await this.loadOpportunities()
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
    // 为当前可见重点客户生成待办，客户范围由后端决定，前端只刷新任务和执行记录。
    async createPriorityCustomerTasks() {
      this.priorityCustomerTaskCreating = true
      try {
        const response = await createPriorityCustomerFollowTasks()
        const result = response.data.data || {}
        this.$message.success(`已生成 ${result.createdCount || 0} 条重点客户跟进任务`)
        this.followTaskScope = 'pending'
        await this.loadWorkbench()
      } catch (error) {
        this.showPlanLimitError(error, '重点客户任务生成失败')
      } finally {
        this.priorityCustomerTaskCreating = false
      }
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
        stage: 'qualified',
        expectedCloseDate: '',
        nextFollowAt: ''
      }
      this.opportunityDialog.mode = 'create'
      this.opportunityDialog.editingId = null
      this.opportunityDialog.visible = true
      this.$nextTick(() => {
        if (this.$refs.opportunityForm) {
          this.$refs.opportunityForm.clearValidate()
        }
      })
    },
    // 从线索转客户连续动作进入时，自动打开商机弹窗并预选刚创建的客户。
    async openOpportunityDialogFromRoute() {
      if (this.$route.query.createOpportunity !== '1' || this.featureLocked) {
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
        stage: row.stage,
        expectedCloseDate: row.expectedCloseDate || '',
        nextFollowAt: row.nextFollowAt || ''
      }
      this.opportunityDialog.visible = true
      this.$nextTick(() => {
        if (this.$refs.opportunityForm) {
          this.$refs.opportunityForm.clearValidate()
        }
      })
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
      await this.$refs.opportunityForm.validate()
      this.opportunityDialog.submitting = true
      try {
        const form = this.opportunityDialog.form
        await createTenantOpportunity({
          customerId: form.customerId,
          name: form.name,
          amountCent: Math.round(Number(form.amountYuan || 0) * 100),
          stage: form.stage,
          expectedCloseDate: form.expectedCloseDate || null,
          nextFollowAt: form.nextFollowAt || null
        })
        this.$message.success('商机已创建')
        this.opportunityDialog.visible = false
        await this.loadWorkbench()
      } catch (error) {
        this.showPlanLimitError(error, '商机创建失败')
      } finally {
        this.opportunityDialog.submitting = false
      }
    },
    // 编辑商机只提交可变销售字段，客户和负责人归属由后端原记录控制。
    async updateOpportunity() {
      await this.$refs.opportunityForm.validate()
      this.opportunityDialog.submitting = true
      try {
        const form = this.opportunityDialog.form
        await updateTenantOpportunity(this.opportunityDialog.editingId, {
          name: form.name,
          amountCent: Math.round(Number(form.amountYuan || 0) * 100),
          stage: form.stage,
          expectedCloseDate: form.expectedCloseDate || null,
          nextFollowAt: form.nextFollowAt || null
        })
        this.$message.success('商机已更新')
        this.opportunityDialog.visible = false
        await this.loadWorkbench()
      } finally {
        this.opportunityDialog.submitting = false
      }
    },
    // 阶段推进会同步影响漏斗、赢单和输单统计。
    async changeStage(row, stage) {
      try {
        await updateTenantOpportunityStage(row.id, { stage })
        this.$message.success('商机阶段已更新')
        await this.loadWorkbench()
      } catch (error) {
        this.$message.error('商机阶段更新失败')
        await this.loadWorkbench()
      }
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
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 18px;
}

.workbench-card {
  border: 1px solid #e5e7eb;
}

.wide-card {
  grid-column: 1 / -1;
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

.opportunity-filters {
  margin-bottom: 12px;
  padding: 10px 0 2px;
  border-bottom: 1px solid #edf2f7;
}

.filter-separator {
  display: inline-block;
  margin: 0 6px;
  color: #64748b;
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
  gap: 14px;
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

.priority-reason {
  display: block;
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
  line-height: 1.3;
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
  padding: 14px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.risk-grid strong {
  display: block;
  margin-top: 8px;
  font-size: 24px;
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

@media (max-width: 960px) {
  .workbench-grid {
    grid-template-columns: 1fr;
  }

  .boss-metrics,
  .conversion-strip,
  .expected-revenue-grid,
  .goal-grid {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
