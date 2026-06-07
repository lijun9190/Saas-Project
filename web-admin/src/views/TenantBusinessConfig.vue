<template>
  <section class="business-config-page">
    <div class="page-header">
      <div>
        <h1>业务配置中心</h1>
        <p>当前企业的字典、阶段、字段显示和业务规则配置</p>
      </div>
      <el-button icon="el-icon-refresh" :loading="loading" @click="loadAll">刷新</el-button>
    </div>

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
            <el-table-column label="操作" width="170">
              <template slot-scope="{ row }">
                <el-button type="text" size="mini" :disabled="row.readonly" @click="saveBusinessConfig(row)">保存</el-button>
                <el-button type="text" size="mini" @click="restoreConfig(row)">恢复默认</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="impact-warning">恢复默认值会影响当前租户后续表单、筛选、报表或自动化判断，并写入配置审计。</div>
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
              <el-radio-button label="user">本人</el-radio-button>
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
        </section>
      </el-tab-pane>
    </el-tabs>
  </section>
</template>

<script>
import {
  fetchTenantBusinessConfigs,
  fetchTenantDictionaryConfigs,
  fetchTenantFieldConfigs,
  fetchTenantStageConfigs,
  restoreTenantBusinessConfigDefault,
  saveTenantBusinessConfig,
  saveTenantDictionaryConfig,
  saveTenantListFieldConfigs,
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
      businessConfigs: [],
      dictionaryItems: [],
      stageItems: [],
      fieldConfigs: []
    }
  },
  computed: {
    selectedCategoryText() {
      return this.configCategory === 'integration' ? '集成配置' : '业务规则'
    }
  },
  created() {
    this.loadAll()
  },
  methods: {
    // 按当前选中的页签加载配置中心数据，避免无关配置阻塞页面。
    async loadAll() {
      if (this.activeTab === 'rules') {
        await this.loadBusinessConfigs()
      } else if (this.activeTab === 'dictionary') {
        await this.loadDictionaryConfigs()
      } else if (this.activeTab === 'stage') {
        await this.loadStageConfigs()
      } else {
        await this.loadFieldConfigs()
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
    // 恢复单项配置默认值，操作影响由服务端审计记录。
    async restoreConfig(row) {
      try {
        await restoreTenantBusinessConfigDefault({
          configCategory: row.configCategory,
          configKey: row.configKey
        })
        this.$message.success('已恢复默认值')
        await this.loadBusinessConfigs()
      } catch (error) {
        this.$message.error('恢复默认值失败')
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
        const response = await fetchTenantFieldConfigs({ objectType: this.objectType })
        this.fieldConfigs = response.data.data || []
      } catch (error) {
        this.fieldConfigs = []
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

@media (max-width: 768px) {
  .business-config-page {
    padding: 16px;
  }

  .page-header,
  .section-title,
  .toolbar-line {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
