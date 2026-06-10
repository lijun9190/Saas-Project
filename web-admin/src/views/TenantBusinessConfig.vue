<template>
  <section class="business-config-page">
    <div class="page-header">
      <div>
        <h1>业务配置中心</h1>
        <p>当前企业的字典、阶段、字段显示和业务规则配置</p>
      </div>
      <el-button icon="el-icon-refresh" :loading="loading" @click="loadAll">刷新</el-button>
    </div>
    <section class="initialization-panel">
      <div>
        <h2>初始化状态</h2>
        <p>
          模板版本：{{ initializationStatus.templateVersion || initializationTemplate.templateVersion || '-' }}
          · 创建 {{ initializationStatus.createdCount || 0 }} 项
          · 跳过 {{ initializationStatus.skippedCount || 0 }} 项
        </p>
      </div>
      <div class="initialization-actions">
        <el-tag size="small" :type="initializationStatusTagType">{{ initializationStatusText }}</el-tag>
        <el-button size="small" icon="el-icon-refresh" :loading="initializationLoading" @click="loadInitializationSummary">刷新状态</el-button>
        <el-button size="small" type="primary" :loading="initializationLoading" @click="applyInitialization">应用默认模板</el-button>
      </div>
    </section>

    <section class="business-config-overview">
      <div class="section-title">
        <h2>业务化配置</h2>
        <el-tag size="small" type="success">安全边界</el-tag>
      </div>
      <div class="metadata-grid">
        <article v-for="group in metadataGroups" :key="group.configCategory" class="metadata-item">
          <div>
            <h3>{{ group.displayName }}</h3>
            <p>{{ group.description }}</p>
          </div>
          <div class="metadata-fields">
            <el-tag v-for="field in group.fields" :key="field.fieldCode" size="mini" type="info">
              {{ field.displayName }} · {{ field.inputType }}
            </el-tag>
          </div>
          <small>{{ group.impactScope }}</small>
        </article>
      </div>
      <div class="security-line">
        <span>allowSql：{{ securityText(metadataSecurity.allowSql) }}</span>
        <span>脚本：{{ securityText(metadataSecurity.allowScript) }}</span>
        <span>动态字段：{{ securityText(metadataSecurity.allowDynamicDbField) }}</span>
      </div>
    </section>

    <el-tabs v-model="activeTab" @tab-click="loadAll">
      <el-tab-pane label="业务规则" name="rules">
        <section class="config-section">
          <div class="section-title">
            <h2>基础配置</h2>
            <el-tag size="small" type="info">{{ selectedCategoryText }}</el-tag>
          </div>
          <div class="toolbar-line">
            <el-select v-model="configCategory" size="small" @change="loadBusinessConfigs">
              <el-option label="业务规则" value="business_rule" />
              <el-option label="集成配置" value="integration" />
            </el-select>
          </div>
          <el-table :data="businessConfigs" size="small" border>
            <el-table-column prop="configKey" label="配置键" min-width="180" />
            <el-table-column prop="configValue" label="配置值" min-width="220">
              <template slot-scope="{ row }">
                <el-input v-model="row.configValue" size="mini" :disabled="row.readonly" />
              </template>
            </el-table-column>
            <el-table-column label="启用" width="90">
              <template slot-scope="{ row }">
                <el-switch v-model="row.enabled" :disabled="row.readonly" />
              </template>
            </el-table-column>
            <el-table-column prop="version" label="版本" width="80" />
            <el-table-column prop="source" label="来源" width="100">
              <template slot-scope="{ row }">
                <el-tag size="mini" :type="row.source === 'platform' ? 'info' : 'success'">
                  {{ row.source === 'platform' ? '平台默认' : '租户覆盖' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="230">
              <template slot-scope="{ row }">
                <el-button type="text" size="mini" :disabled="row.readonly" @click="saveBusinessConfig(row)">保存</el-button>
                <el-button type="text" size="mini" @click="showConfigHistory(row)">历史</el-button>
                <el-button type="text" size="mini" @click="restoreConfig(row)">恢复默认</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="impact-warning">恢复默认值会影响当前租户后续表单、筛选、报表或自动化判断，并写入配置审计。</div>
        </section>
        <section class="config-section">
          <div class="section-title">
            <h2>受控业务规则</h2>
            <el-button icon="el-icon-refresh" size="small" @click="loadBusinessRules">刷新</el-button>
          </div>
          <el-table :data="businessRules" size="small" border>
            <el-table-column prop="ruleKey" label="规则键" min-width="180" />
            <el-table-column prop="ruleValue" label="规则值" width="140">
              <template slot-scope="{ row }">
                <el-input v-model="row.ruleValue" size="mini" />
              </template>
            </el-table-column>
            <el-table-column prop="defaultValue" label="默认值" width="100" />
            <el-table-column prop="minValue" label="最小值" width="100" />
            <el-table-column prop="maxValue" label="最大值" width="100" />
            <el-table-column prop="description" label="说明" min-width="220" />
            <el-table-column prop="source" label="来源" width="100">
              <template slot-scope="{ row }">
                <el-tag size="mini" :type="row.source === 'platform' ? 'info' : 'success'">
                  {{ row.source === 'platform' ? '平台默认' : '租户覆盖' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90">
              <template slot-scope="{ row }">
                <el-button type="text" size="mini" @click="saveBusinessRule(row)">保存</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="impact-warning">业务规则只影响后续计算、新建目标和后续上传，不改写历史审计或历史业务记录。</div>
        </section>
      </el-tab-pane>

      <el-tab-pane label="字典配置" name="dictionary">
        <section class="config-section">
          <div class="section-title">
            <h2>字典配置</h2>
            <el-button type="primary" size="small" icon="el-icon-plus" @click="addDictionaryItem">新增</el-button>
          </div>
          <div class="toolbar-line">
            <el-select v-model="dictionaryType" size="small" @change="loadDictionaryConfigs">
              <el-option label="客户等级" value="customer_level" />
              <el-option label="客户来源" value="customer_source" />
              <el-option label="合同类型" value="contract_type" />
              <el-option label="工单类型" value="ticket_type" />
              <el-option label="拜访类型" value="visit_type" />
              <el-option label="标签分类" value="tag_category" />
            </el-select>
          </div>
          <el-table :data="dictionaryItems" size="small" border>
            <el-table-column prop="itemCode" label="编码" min-width="140" />
            <el-table-column prop="itemName" label="名称" min-width="160" />
            <el-table-column prop="sortOrder" label="排序" width="90" />
            <el-table-column label="启用" width="90">
              <template slot-scope="{ row }">
                <el-switch v-model="row.enabled" :disabled="row.readonly" @change="changeDictionaryStatus(row)" />
              </template>
            </el-table-column>
            <el-table-column label="内置" width="90">
              <template slot-scope="{ row }">
                <el-tag size="mini" :type="row.builtIn ? 'info' : 'success'">{{ row.builtIn ? '是' : '否' }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
        </section>
      </el-tab-pane>

      <el-tab-pane label="阶段配置" name="stage">
        <section class="config-section">
          <div class="section-title">
            <h2>阶段配置</h2>
            <el-button type="primary" size="small" icon="el-icon-plus" @click="addStage">新增</el-button>
          </div>
          <div class="toolbar-line">
            <el-select v-model="stageGroup" size="small" @change="loadStageConfigs">
              <el-option label="商机阶段" value="opportunity_stage" />
              <el-option label="客户生命周期" value="customer_lifecycle" />
              <el-option label="工单状态" value="ticket_status" />
              <el-option label="合同状态" value="contract_status" />
            </el-select>
          </div>
          <el-table :data="stageItems" size="small" border>
            <el-table-column prop="stageCode" label="编码" min-width="140" />
            <el-table-column prop="stageName" label="名称" min-width="160" />
            <el-table-column prop="stageType" label="类型" width="100" />
            <el-table-column prop="sortOrder" label="排序" width="90" />
            <el-table-column label="默认" width="90">
              <template slot-scope="{ row }">
                <el-tag size="mini" :type="row.defaultStage ? 'warning' : 'info'">{{ row.defaultStage ? '默认' : '-' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="启用" width="90">
              <template slot-scope="{ row }">
                <el-switch v-model="row.enabled" :disabled="row.readonly" @change="changeStageStatus(row)" />
              </template>
            </el-table-column>
          </el-table>
          <div class="impact-warning">停用默认阶段前会由服务端检查有效流程依赖，避免破坏当前业务流转。</div>
        </section>
      </el-tab-pane>

      <el-tab-pane label="字段显示" name="fields">
        <section class="config-section">
          <div class="section-title">
            <h2>字段显示</h2>
            <el-button type="primary" size="small" icon="el-icon-check" @click="saveFieldConfigs">保存</el-button>
          </div>
          <div class="toolbar-line">
            <el-select v-model="objectType" size="small" @change="loadFieldConfigs">
              <el-option label="客户" value="customer" />
              <el-option label="线索" value="lead" />
              <el-option label="商机" value="opportunity" />
              <el-option label="合同" value="contract" />
              <el-option label="工单" value="ticket" />
            </el-select>
            <el-radio-group v-model="fieldScope" size="small">
              <el-radio-button label="tenant">租户</el-radio-button>
              <el-radio-button label="user">用户视图</el-radio-button>
            </el-radio-group>
          </div>
          <el-table :data="fieldConfigs" size="small" border>
            <el-table-column prop="fieldCode" label="字段编码" min-width="150" />
            <el-table-column prop="displayName" label="显示名称" min-width="150" />
            <el-table-column label="显示" width="90">
              <template slot-scope="{ row }">
                <el-switch v-model="row.visible" />
              </template>
            </el-table-column>
            <el-table-column label="敏感" width="90">
              <template slot-scope="{ row }">
                <el-tag size="mini" :type="row.sensitive ? 'danger' : 'info'">{{ row.sensitive ? '是' : '否' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="sortOrder" label="排序" width="100">
              <template slot-scope="{ row }">
                <el-input-number v-model="row.sortOrder" size="mini" :min="0" :step="10" controls-position="right" />
              </template>
            </el-table-column>
          </el-table>

          <div class="section-title sub-section-title">
            <h2>表单规则</h2>
            <el-button type="primary" size="small" icon="el-icon-plus" @click="addFormRule">新增规则</el-button>
          </div>
          <div class="toolbar-line">
            <el-select v-model="formRuleType" size="small">
              <el-option label="必填" value="required" />
              <el-option label="只读提示" value="readonly" />
            </el-select>
          </div>
          <el-table :data="fieldRules" size="small" border>
            <el-table-column prop="fieldCode" label="字段编码" min-width="150" />
            <el-table-column prop="ruleType" label="规则" width="120">
              <template slot-scope="{ row }">
                <el-tag size="mini" :type="row.ruleType === 'required' ? 'danger' : 'info'">
                  {{ row.ruleType === 'required' ? '必填' : '只读' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="conditionStatus" label="状态条件" min-width="120" />
            <el-table-column prop="conditionStage" label="阶段条件" min-width="120" />
            <el-table-column prop="conditionRole" label="角色条件" min-width="120" />
          </el-table>
          <div class="impact-warning">表单规则只提供必填校验和只读提示，字段编码仍由后端白名单控制。</div>
        </section>
      </el-tab-pane>

      <el-tab-pane label="编号规则" name="numbering">
        <section class="config-section">
          <div class="section-title">
            <h2>编号规则</h2>
            <el-button icon="el-icon-refresh" size="small" @click="loadNumberingRules">刷新</el-button>
          </div>
          <el-table :data="numberingRules" size="small" border>
            <el-table-column prop="objectType" label="对象" width="120">
              <template slot-scope="{ row }">{{ objectTypeName(row.objectType) }}</template>
            </el-table-column>
            <el-table-column prop="prefix" label="前缀" min-width="130">
              <template slot-scope="{ row }">
                <el-input v-model="row.prefix" size="mini" />
              </template>
            </el-table-column>
            <el-table-column prop="datePattern" label="日期片段" width="150">
              <template slot-scope="{ row }">
                <el-select v-model="row.datePattern" size="mini">
                  <el-option label="年月日" value="yyyyMMdd" />
                  <el-option label="年月" value="yyyyMM" />
                  <el-option label="年" value="yyyy" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column prop="sequenceValue" label="当前序列" width="130">
              <template slot-scope="{ row }">
                <el-input-number v-model="row.sequenceValue" size="mini" :min="0" :step="1" controls-position="right" />
              </template>
            </el-table-column>
            <el-table-column prop="minWidth" label="最小位数" width="130">
              <template slot-scope="{ row }">
                <el-input-number v-model="row.minWidth" size="mini" :min="2" :max="12" controls-position="right" />
              </template>
            </el-table-column>
            <el-table-column label="启用" width="90">
              <template slot-scope="{ row }">
                <el-switch v-model="row.enabled" />
              </template>
            </el-table-column>
            <el-table-column prop="source" label="来源" width="100">
              <template slot-scope="{ row }">
                <el-tag size="mini" :type="row.source === 'platform' ? 'info' : 'success'">
                  {{ row.source === 'platform' ? '平台默认' : '租户覆盖' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90">
              <template slot-scope="{ row }">
                <el-button type="text" size="mini" @click="saveNumberingRule(row)">保存</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="impact-warning">编号规则只影响后续新建客户、合同、工单和拜访计划，历史编号不会被改写。</div>
        </section>
      </el-tab-pane>
    </el-tabs>

    <el-dialog title="配置历史" :visible.sync="historyDialogVisible" width="760px">
      <div v-if="historyTarget" class="history-target">
        <span>{{ historyTarget.configCategory }}</span>
        <strong>{{ historyTarget.configKey }}</strong>
      </div>
      <div v-if="impactScope" class="impact-warning">影响范围：{{ impactScope }}</div>
      <el-table v-loading="historyLoading" :data="configHistoryRows" size="small" border>
        <el-table-column prop="changeType" label="变更类型" width="110" />
        <el-table-column prop="beforeValue" label="变更前" min-width="140" />
        <el-table-column prop="afterValue" label="变更后" min-width="140" />
        <el-table-column prop="reason" label="原因" min-width="150" />
        <el-table-column prop="actorUserId" label="操作人" width="100" />
        <el-table-column prop="createdAt" label="时间" width="170" />
      </el-table>
      <span slot="footer">
        <el-button @click="historyDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  applyTenantInitialization,
  fetchTenantConfigHistory,
  fetchTenantConfigImpact,
  fetchTenantBusinessConfigs,
  fetchTenantBusinessConfigMetadata,
  fetchTenantBusinessRules,
  fetchTenantDictionaryConfigs,
  fetchTenantFieldConfigs,
  fetchTenantFieldRules,
  fetchTenantInitializationStatus,
  fetchTenantInitializationTemplate,
  fetchTenantNumberingRules,
  fetchTenantStageConfigs,
  restoreTenantBusinessConfigDefault,
  saveTenantBusinessConfig,
  saveTenantBusinessRule,
  saveTenantDictionaryConfig,
  saveTenantFieldRule,
  saveTenantListFieldConfigs,
  saveTenantNumberingRule,
  saveTenantStageConfig,
  updateTenantDictionaryConfigStatus,
  updateTenantStageConfigStatus
} from '../api/tenant'

export default {
  name: 'TenantBusinessConfig',
  data() {
    return {
      loading: false,
      activeTab: 'rules',
      configCategory: 'business_rule',
      dictionaryType: 'customer_level',
      stageGroup: 'opportunity_stage',
      objectType: 'customer',
      fieldScope: 'tenant',
      formRuleType: 'required',
      initializationLoading: false,
      initializationStatus: {},
      initializationTemplate: {},
      historyDialogVisible: false,
      historyLoading: false,
      historyTarget: null,
      impactScope: '',
      metadataGroups: [],
      metadataSecurity: {},
      businessConfigs: [],
      businessRules: [],
      dictionaryItems: [],
      stageItems: [],
      fieldConfigs: [],
      fieldRules: [],
      configHistoryRows: [],
      numberingRules: []
    }
  },
  computed: {
    selectedCategoryText() {
      return this.configCategory === 'integration' ? '集成配置' : '业务规则'
    },
    initializationStatusText() {
      const status = this.initializationStatus.status || 'pending'
      if (status === 'success') return '已初始化'
      if (status === 'failed') return '初始化失败'
      return '待初始化'
    },
    initializationStatusTagType() {
      const status = this.initializationStatus.status || 'pending'
      if (status === 'success') return 'success'
      if (status === 'failed') return 'danger'
      return 'warning'
    }
  },
  created() {
    this.loadBusinessConfigMetadata()
    this.loadInitializationSummary()
    this.loadAll()
  },
  methods: {
    // 加载业务化配置元数据，页面使用显示名、inputType 和影响范围组织配置入口。
    async loadBusinessConfigMetadata() {
      try {
        const response = await fetchTenantBusinessConfigMetadata()
        const metadata = response.data.data || {}
        this.metadataGroups = metadata.groups || []
        this.metadataSecurity = metadata.security || {}
      } catch (error) {
        this.metadataGroups = []
        this.metadataSecurity = {}
      }
    },
    // 按当前选中的页签加载配置中心数据，避免无关配置阻塞页面。
    async loadAll() {
      if (this.activeTab === 'rules') {
        await this.loadBusinessConfigs()
        await this.loadBusinessRules()
      } else if (this.activeTab === 'dictionary') {
        await this.loadDictionaryConfigs()
      } else if (this.activeTab === 'stage') {
        await this.loadStageConfigs()
      } else if (this.activeTab === 'numbering') {
        await this.loadNumberingRules()
      } else {
        await this.loadFieldConfigs()
      }
    },
    // 加载初始化状态和平台默认模板摘要，供租户侧查看继承结果。
    async loadInitializationSummary() {
      this.initializationLoading = true
      try {
        const [statusResponse, templateResponse] = await Promise.all([
          fetchTenantInitializationStatus(),
          fetchTenantInitializationTemplate()
        ])
        this.initializationStatus = statusResponse.data.data || {}
        this.initializationTemplate = templateResponse.data.data || {}
      } catch (error) {
        this.initializationStatus = { status: 'pending' }
        this.initializationTemplate = {}
        this.$message.error('初始化状态加载失败')
      } finally {
        this.initializationLoading = false
      }
    },
    // 手动应用平台默认模板，后端会幂等跳过已有租户覆盖配置。
    async applyInitialization() {
      try {
        await this.$confirm('将应用平台默认模板，已有租户覆盖配置不会被改写。', '应用默认模板', { type: 'warning' })
        const response = await applyTenantInitialization({
          reason: '配置中心手动应用默认模板'
        })
        this.initializationStatus = response.data.data || {}
        this.$message.success('默认模板已应用')
        await this.loadAll()
      } catch (error) {
        if (error !== 'cancel') {
          this.$message.error('默认模板应用失败')
        }
      }
    },
    // 加载基础配置，服务端会返回平台默认和租户覆盖结果。
    async loadBusinessConfigs() {
      this.loading = true
      try {
        const response = await fetchTenantBusinessConfigs({ category: this.configCategory })
        this.businessConfigs = response.data.data || []
      } catch (error) {
        this.businessConfigs = []
        this.$message.error('基础配置加载失败')
      } finally {
        this.loading = false
      }
    },
    // 加载受控业务规则，服务端会返回默认值、范围和业务说明。
    async loadBusinessRules() {
      this.loading = true
      try {
        const response = await fetchTenantBusinessRules()
        this.businessRules = response.data.data || []
      } catch (error) {
        this.businessRules = []
        this.$message.error('业务规则加载失败')
      } finally {
        this.loading = false
      }
    },
    // 保存受控业务规则，后端会执行范围校验。
    async saveBusinessRule(row) {
      try {
        await saveTenantBusinessRule({
          ruleKey: row.ruleKey,
          ruleValue: row.ruleValue
        })
        this.$message.success('业务规则已保存')
        await this.loadBusinessRules()
      } catch (error) {
        this.$message.error('业务规则保存失败')
      }
    },
    // 保存当前租户覆盖配置。
    async saveBusinessConfig(row) {
      try {
        await saveTenantBusinessConfig({
          configCategory: row.configCategory,
          configKey: row.configKey,
          configValue: row.configValue,
          enabled: row.enabled
        })
        this.$message.success('配置已保存')
        await this.loadBusinessConfigs()
      } catch (error) {
        this.$message.error('配置保存失败')
      }
    },
    // 查看单项配置历史和影响范围，历史按租户和配置键过滤。
    async showConfigHistory(row) {
      this.historyTarget = row
      this.historyDialogVisible = true
      this.historyLoading = true
      this.configHistoryRows = []
      this.impactScope = ''
      try {
        const params = {
          configCategory: row.configCategory,
          configKey: row.configKey
        }
        const [historyResponse, impactResponse] = await Promise.all([
          fetchTenantConfigHistory(params),
          fetchTenantConfigImpact(params)
        ])
        this.configHistoryRows = historyResponse.data.data || []
        const impact = impactResponse.data.data || {}
        this.impactScope = impact.impactScope || ''
      } catch (error) {
        this.$message.error('配置历史加载失败')
      } finally {
        this.historyLoading = false
      }
    },
    // 恢复单项配置默认值，确认前展示影响范围并写入历史和审计。
    async restoreConfig(row) {
      try {
        const impactResponse = await fetchTenantConfigImpact({
          configCategory: row.configCategory,
          configKey: row.configKey
        })
        const impact = impactResponse.data.data || {}
        await this.$confirm(`恢复默认值后，${impact.impactScope || '会影响当前租户后续配置读取'}。`, '恢复默认值', { type: 'warning' })
        await restoreTenantBusinessConfigDefault({
          configCategory: row.configCategory,
          configKey: row.configKey,
          reason: '配置中心恢复默认值'
        })
        this.$message.success('已恢复默认值')
        await this.loadBusinessConfigs()
      } catch (error) {
        if (error !== 'cancel') {
          this.$message.error('恢复默认值失败')
        }
      }
    },
    // 加载字典配置，缺失时由后端回退默认项。
    async loadDictionaryConfigs() {
      this.loading = true
      try {
        const response = await fetchTenantDictionaryConfigs({ dictionaryType: this.dictionaryType })
        this.dictionaryItems = response.data.data || []
      } catch (error) {
        this.dictionaryItems = []
        this.$message.error('字典配置加载失败')
      } finally {
        this.loading = false
      }
    },
    // 新增一个当前字典类型下的租户字典项。
    async addDictionaryItem() {
      const nextIndex = this.dictionaryItems.length + 1
      try {
        await saveTenantDictionaryConfig({
          dictionaryType: this.dictionaryType,
          itemCode: `custom_${nextIndex}`,
          itemName: `自定义项${nextIndex}`,
          sortOrder: nextIndex * 10,
          enabled: true
        })
        await this.loadDictionaryConfigs()
      } catch (error) {
        this.$message.error('新增字典项失败')
      }
    },
    // 切换字典项启停状态，后端采用停用语义保留引用历史。
    async changeDictionaryStatus(row) {
      try {
        await updateTenantDictionaryConfigStatus(row.itemCode, {
          dictionaryType: row.dictionaryType,
          enabled: row.enabled
        })
      } catch (error) {
        this.$message.error('字典状态更新失败')
        await this.loadDictionaryConfigs()
      }
    },
    // 加载阶段配置。
    async loadStageConfigs() {
      this.loading = true
      try {
        const response = await fetchTenantStageConfigs({ stageGroup: this.stageGroup })
        this.stageItems = response.data.data || []
      } catch (error) {
        this.stageItems = []
        this.$message.error('阶段配置加载失败')
      } finally {
        this.loading = false
      }
    },
    // 新增当前阶段组的租户阶段。
    async addStage() {
      const nextIndex = this.stageItems.length + 1
      try {
        await saveTenantStageConfig({
          stageGroup: this.stageGroup,
          stageCode: `custom_${nextIndex}`,
          stageName: `自定义阶段${nextIndex}`,
          stageType: 'open',
          sortOrder: nextIndex * 10,
          defaultStage: false,
          enabled: true
        })
        await this.loadStageConfigs()
      } catch (error) {
        this.$message.error('新增阶段失败')
      }
    },
    // 切换阶段启停状态。
    async changeStageStatus(row) {
      try {
        await updateTenantStageConfigStatus(row.stageCode, {
          stageGroup: row.stageGroup,
          enabled: row.enabled,
          activeDependencyCount: row.defaultStage ? 1 : 0
        })
      } catch (error) {
        this.$message.error('阶段状态更新失败')
        await this.loadStageConfigs()
      }
    },
    // 加载字段显示配置。
    async loadFieldConfigs() {
      this.loading = true
      try {
        const [fieldResponse, ruleResponse] = await Promise.all([
          fetchTenantFieldConfigs({ objectType: this.objectType }),
          fetchTenantFieldRules({ objectType: this.objectType })
        ])
        const response = fieldResponse
        this.fieldConfigs = response.data.data || []
        this.fieldRules = ruleResponse.data.data || []
      } catch (error) {
        this.fieldConfigs = []
        this.fieldRules = []
        this.$message.error('字段配置加载失败')
      } finally {
        this.loading = false
      }
    },
    // 保存字段显隐和排序配置，后端白名单会阻断未知字段。
    async saveFieldConfigs() {
      try {
        await saveTenantListFieldConfigs({
          objectType: this.objectType,
          scope: this.fieldScope,
          fields: this.fieldConfigs.map(field => ({
            fieldCode: field.fieldCode,
            displayName: field.displayName,
            visible: field.visible,
            sortOrder: field.sortOrder
          }))
        })
        this.$message.success('字段配置已保存')
        await this.loadFieldConfigs()
      } catch (error) {
        this.$message.error('字段配置保存失败')
      }
    },
    // 新增表单必填或只读提示规则，规则落库前由后端执行字段白名单和关键字段保护。
    async addFormRule() {
      const field = this.fieldConfigs.find(item => item.visible !== false) || this.fieldConfigs[0]
      if (!field) {
        this.$message.error('请先加载字段配置')
        return
      }
      try {
        await saveTenantFieldRule({
          objectType: this.objectType,
          ruleType: this.formRuleType,
          fieldCode: field.fieldCode,
          ruleConfig: this.formRuleType === 'required'
            ? JSON.stringify({ required: true, message: `${field.displayName}不能为空` })
            : JSON.stringify({ readonly: true })
        })
        this.$message.success('表单规则已保存')
        await this.loadFieldConfigs()
      } catch (error) {
        this.$message.error('表单规则保存失败')
      }
    },
    // 加载当前租户自动编号规则，默认规则由后端合并后返回。
    async loadNumberingRules() {
      this.loading = true
      try {
        const response = await fetchTenantNumberingRules()
        this.numberingRules = response.data.data || []
      } catch (error) {
        this.numberingRules = []
        this.$message.error('编号规则加载失败')
      } finally {
        this.loading = false
      }
    },
    // 保存单个对象的自动编号规则，后端负责白名单和序列位数校验。
    async saveNumberingRule(row) {
      try {
        await saveTenantNumberingRule({
          objectType: row.objectType,
          prefix: row.prefix,
          datePattern: row.datePattern,
          sequenceValue: row.sequenceValue,
          minWidth: row.minWidth,
          enabled: row.enabled
        })
        this.$message.success('编号规则已保存')
        await this.loadNumberingRules()
      } catch (error) {
        this.$message.error('编号规则保存失败')
      }
    },
    // 转换编号对象展示名，避免模板里堆叠条件判断。
    objectTypeName(objectType) {
      const names = {
        customer: '客户',
        contract: '合同',
        ticket: '工单',
        visit_plan: '拜访计划'
      }
      return names[objectType] || objectType
    },
    // 将安全能力布尔值转为明确状态，配置中心不提供 SQL、脚本或动态数据库字段能力。
    securityText(value) {
      return value ? '允许' : '禁止'
    }
  }
}
</script>

<style scoped>
.business-config-page {
  padding: 24px;
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.page-header h1,
.section-title h2 {
  margin: 0;
}

.page-header p {
  margin: 6px 0 0;
  color: #64748b;
}

.initialization-panel {
  align-items: center;
  border: 1px solid #e2e8f0;
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  padding: 14px 16px;
}

.initialization-panel h2 {
  font-size: 16px;
  margin: 0;
}

.initialization-panel p {
  color: #64748b;
  font-size: 13px;
  margin: 6px 0 0;
}

.initialization-actions {
  align-items: center;
  display: flex;
  gap: 8px;
}

.business-config-overview {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  margin-bottom: 16px;
  padding: 16px;
}

.metadata-grid {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.metadata-item {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  min-height: 160px;
  padding: 12px;
}

.metadata-item h3 {
  color: #0f172a;
  font-size: 15px;
  margin: 0 0 6px;
}

.metadata-item p {
  color: #64748b;
  line-height: 1.5;
  margin: 0;
}

.metadata-item small {
  color: #475569;
  display: block;
  line-height: 1.5;
  margin-top: 10px;
}

.metadata-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.security-line {
  color: #475569;
  display: flex;
  font-size: 13px;
  gap: 16px;
  margin-top: 12px;
}

.config-section {
  padding-top: 12px;
}

.section-title,
.toolbar-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.toolbar-line {
  justify-content: flex-start;
}

.impact-warning {
  margin-top: 10px;
  color: #92400e;
  font-size: 13px;
  line-height: 20px;
}

.sub-section-title {
  margin-top: 20px;
}

.history-target {
  align-items: center;
  color: #475569;
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

@media (max-width: 768px) {
  .business-config-page {
    padding: 16px;
  }

  .page-header,
  .initialization-panel,
  .initialization-actions,
  .section-title,
  .security-line,
  .toolbar-line {
    align-items: stretch;
    flex-direction: column;
  }

  .metadata-grid {
    grid-template-columns: 1fr;
  }
}
</style>
