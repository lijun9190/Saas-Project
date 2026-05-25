<template>
  <section class="tenant-dashboard">
    <div class="dashboard-hero">
      <div class="hero-copy">
        <p class="eyebrow">企业工作台</p>
        <h1>{{ tenant.name }}</h1>
        <p class="hero-subtitle">
          从套餐、成员和客户容量快速判断企业当前运营状态，核心业务动作继续进入销售工作台处理。
        </p>
        <div class="hero-actions">
          <el-button type="primary" icon="el-icon-plus" @click="openMembersPage">邀请成员</el-button>
          <el-button icon="el-icon-s-data" @click="openSalesWorkbench">销售工作台</el-button>
        </div>
      </div>
      <div class="hero-visual" aria-label="企业经营概览图">
        <div class="visual-panel main-panel">
          <span>客户容量</span>
          <strong>{{ customerUsageRateText }}</strong>
          <em>{{ tenant.customerUsage }} / {{ tenant.customerLimit || '-' }}</em>
        </div>
        <div class="visual-bars">
          <span
            v-for="bar in overviewBars"
            :key="bar.label"
            :style="{ height: bar.height + '%' }"
          ></span>
        </div>
        <div class="visual-panel small-panel">
          <span>成员</span>
          <strong>{{ tenant.members }}</strong>
        </div>
      </div>
    </div>

    <el-alert
      v-if="featureLocked"
      class="feature-alert"
      title="当前套餐未开通数据看板"
      description="套餐权益仍由服务端强制校验，升级后可查看企业工作台摘要。"
      type="warning"
      :closable="false"
      show-icon
    />

    <div v-else v-loading="loading" class="dashboard-body">
      <div class="metric-grid dashboard-metrics">
        <div class="metric plan-metric">
          <span>当前套餐</span>
          <strong>{{ tenant.plan }}</strong>
          <em>{{ planOperationText }}</em>
        </div>
        <div class="metric">
          <span>成员数</span>
          <strong>{{ tenant.members }}</strong>
          <em>{{ memberOperationText }}</em>
        </div>
        <div class="metric">
          <span>客户容量</span>
          <strong>{{ tenant.customerUsage }} / {{ tenant.customerLimit || '-' }}</strong>
          <em>{{ capacityOperationText }}</em>
        </div>
      </div>

      <div class="dashboard-layout">
        <section class="dashboard-section capacity-section">
          <div class="section-head">
            <div>
              <p class="eyebrow">容量监控</p>
              <h2>客户容量使用情况</h2>
            </div>
            <el-tag :type="capacityTagType" size="medium">{{ capacityStatusText }}</el-tag>
          </div>
          <div class="capacity-content">
            <div class="capacity-ring" :style="{ background: capacityRingStyle }">
              <div>
                <strong>{{ customerUsageRateText }}</strong>
                <span>已使用</span>
              </div>
            </div>
            <div class="capacity-detail">
              <div class="progress-row">
                <span>已使用客户</span>
                <strong>{{ tenant.customerUsage }}</strong>
              </div>
              <el-progress :percentage="customerUsageRate" :stroke-width="12" :color="capacityColor" />
              <div class="progress-row muted">
                <span>剩余容量</span>
                <strong>{{ remainingCustomerCapacity }}</strong>
              </div>
              <p>
                {{ capacityAdvice }}
              </p>
            </div>
          </div>
        </section>

        <section class="dashboard-section chart-section">
          <div class="section-head">
            <div>
              <p class="eyebrow">经营扫描</p>
              <h2>关键状态柱状图</h2>
            </div>
          </div>
          <div class="bar-chart" aria-label="企业关键状态柱状图">
            <div v-for="bar in overviewBars" :key="bar.label" class="bar-item">
              <div class="bar-track">
                <span :style="{ height: bar.height + '%', background: bar.color }"></span>
              </div>
              <strong>{{ bar.value }}</strong>
              <em>{{ bar.label }}</em>
            </div>
          </div>
        </section>
      </div>

      <div class="dashboard-layout secondary-layout">
        <section class="dashboard-section">
          <div class="section-head">
            <div>
              <p class="eyebrow">套餐权益</p>
              <h2>当前企业可用能力</h2>
            </div>
          </div>
          <div class="entitlement-list">
            <div v-for="item in entitlementCards" :key="item.label" class="entitlement-item">
              <i :class="item.icon"></i>
              <div>
                <strong>{{ item.label }}</strong>
                <span>{{ item.text }}</span>
              </div>
            </div>
          </div>
        </section>

        <section class="dashboard-section">
          <div class="section-head">
            <div>
              <p class="eyebrow">运营提醒</p>
              <h2>下一步建议</h2>
            </div>
          </div>
          <div class="action-list">
            <button
              v-for="action in operationActions"
              :key="action.title"
              type="button"
              class="action-item"
              @click="action.handler"
            >
              <span :class="['action-dot', action.level]"></span>
              <div>
                <strong>{{ action.title }}</strong>
                <em>{{ action.text }}</em>
              </div>
              <i class="el-icon-arrow-right"></i>
            </button>
          </div>
        </section>
      </div>
    </div>
  </section>
</template>

<script>
import { fetchTenantDashboard } from '../api/tenant'

export default {
  name: 'Dashboard',
  data() {
    return {
      loading: false,
      featureLocked: false,
      tenant: {
        name: '-',
        plan: '-',
        members: 0,
        customerUsage: 0,
        customerLimit: 0
      }
    }
  },
  computed: {
    // 计算客户容量使用率，低占用时保留最小可见进度，避免真实客户数被误读为 0。
    customerUsageRate() {
      if (!this.tenant.customerLimit) {
        return 0
      }
      const rate = (this.tenant.customerUsage / this.tenant.customerLimit) * 100
      if (this.tenant.customerUsage > 0 && rate < 1) {
        return 1
      }
      return Math.min(100, Math.round(rate))
    },
    // 展示客户容量使用率，真实占比低于 1% 时使用小于号表达。
    customerUsageRateText() {
      if (!this.tenant.customerLimit) {
        return '0%'
      }
      const rate = (this.tenant.customerUsage / this.tenant.customerLimit) * 100
      if (this.tenant.customerUsage > 0 && rate < 1) {
        return '<1%'
      }
      return `${this.customerUsageRate}%`
    },
    // 计算客户剩余容量，给容量提醒和进度条展示使用。
    remainingCustomerCapacity() {
      if (!this.tenant.customerLimit) {
        return '-'
      }
      return Math.max(this.tenant.customerLimit - this.tenant.customerUsage, 0)
    },
    // 根据容量压力返回进度条颜色，让运营风险在页面扫描时更醒目。
    capacityColor() {
      if (this.customerUsageRate >= 90) {
        return '#dc2626'
      }
      if (this.customerUsageRate >= 70) {
        return '#d97706'
      }
      return '#2563eb'
    },
    // 生成环形容量图背景，使用真实容量摘要派生占比。
    capacityRingStyle() {
      return `conic-gradient(${this.capacityColor} 0 ${this.customerUsageRate}%, #e2e8f0 ${this.customerUsageRate}% 100%)`
    },
    // 根据容量压力返回标签类型，保持 Element UI 状态语义一致。
    capacityTagType() {
      if (this.customerUsageRate >= 90) {
        return 'danger'
      }
      if (this.customerUsageRate >= 70) {
        return 'warning'
      }
      return 'success'
    },
    // 展示客户容量风险状态。
    capacityStatusText() {
      if (!this.tenant.customerLimit) {
        return '暂无容量'
      }
      if (this.customerUsageRate >= 90) {
        return '容量紧张'
      }
      if (this.customerUsageRate >= 70) {
        return '持续关注'
      }
      return '容量健康'
    },
    // 根据套餐名称给出运营侧说明，不改变任何服务端权益判断。
    planOperationText() {
      return this.tenant.plan && this.tenant.plan !== '-' ? '套餐权益由服务端校验' : '等待套餐信息'
    },
    // 根据成员数给出团队配置提示。
    memberOperationText() {
      if (this.tenant.members <= 0) {
        return '请先邀请团队成员'
      }
      if (this.tenant.members < 3) {
        return '适合小团队试用'
      }
      return '团队已具备协作基础'
    },
    // 根据客户容量给出简短容量提示。
    capacityOperationText() {
      if (!this.tenant.customerLimit) {
        return '暂无容量上限'
      }
      return `${this.customerUsageRateText} 已使用`
    },
    // 生成客户容量建议，提醒用户进入对应业务页处理。
    capacityAdvice() {
      if (!this.tenant.customerLimit) {
        return '当前接口未返回容量上限，请在套餐订阅中核对企业套餐。'
      }
      if (this.customerUsageRate >= 90) {
        return '客户容量接近上限，建议先清理无效客户或进入套餐订阅评估升级。'
      }
      if (this.customerUsageRate >= 70) {
        return '客户容量进入关注区间，建议持续观察新增客户速度。'
      }
      return '客户容量充足，可以继续推进线索转化和客户沉淀。'
    },
    // 使用现有摘要字段派生柱状图，避免引入静态演示业务数据。
    overviewBars() {
      const customerUsage = this.tenant.customerUsage || 0
      const remaining = this.tenant.customerLimit ? Math.max(this.tenant.customerLimit - customerUsage, 0) : 0
      const memberLoad = this.tenant.members ? Math.round(customerUsage / this.tenant.members) : 0
      return [
        { label: '客户占用', value: customerUsage, height: this.scaleBar(customerUsage), color: '#2563eb' },
        { label: '剩余容量', value: remaining, height: this.scaleBar(remaining), color: '#0f766e' },
        { label: '成员数量', value: this.tenant.members || 0, height: this.scaleBar(this.tenant.members || 0), color: '#7c3aed' },
        { label: '人均客户', value: memberLoad, height: this.scaleBar(memberLoad), color: '#ea580c' }
      ]
    },
    // 汇总当前套餐下可被用户理解的工作台能力。
    entitlementCards() {
      return [
        {
          icon: 'el-icon-office-building',
          label: '企业资料',
          text: '企业名称、租户状态和套餐归属由后端当前登录态返回。'
        },
        {
          icon: 'el-icon-user',
          label: '成员协作',
          text: `当前已有 ${this.tenant.members || 0} 名成员，可进入成员管理继续邀请或调整角色。`
        },
        {
          icon: 'el-icon-pie-chart',
          label: '数据看板',
          text: '企业工作台摘要需要当前套餐开通后才展示。'
        }
      ]
    },
    // 生成运营建议列表，所有跳转都进入已有租户后台页面。
    operationActions() {
      return [
        {
          level: this.tenant.members > 0 ? 'ok' : 'warn',
          title: '完善团队配置',
          text: this.tenant.members > 0 ? '检查成员角色和权限是否匹配当前销售流程。' : '邀请成员后才能形成可协作的销售团队。',
          handler: this.openMembersPage
        },
        {
          level: this.customerUsageRate >= 70 ? 'warn' : 'ok',
          title: '关注客户容量',
          text: this.capacityAdvice,
          handler: this.openBillingPage
        },
        {
          level: 'info',
          title: '进入销售动作',
          text: '处理线索、客户、商机和跟进任务请进入销售工作台。',
          handler: this.openSalesWorkbench
        }
      ]
    }
  },
  async created() {
    await this.loadTenant()
  },
  methods: {
    // 加载当前租户看板摘要，用于工作台展示套餐和使用量，未开通看板时展示升级提示。
    async loadTenant() {
      this.loading = true
      this.featureLocked = false
      try {
        const response = await fetchTenantDashboard()
        const data = response.data.data
        this.tenant = {
          name: data.name,
          plan: data.planName,
          members: data.memberCount,
          customerUsage: data.customerUsage,
          customerLimit: data.customerLimit
        }
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        if (message === '当前套餐未开通该功能') {
          this.featureLocked = true
        } else if (message === '企业已停用，请联系平台运营') {
          return
        } else {
          this.$message.error(message || '工作台加载失败')
        }
      } finally {
        this.loading = false
      }
    },
    // 将指标值压缩到柱状图可读范围，避免极小值不可见或大容量撑破图表。
    scaleBar(value) {
      if (!value) {
        return 12
      }
      const max = Math.max(this.tenant.customerLimit || 0, this.tenant.customerUsage || 0, this.tenant.members || 0, 1)
      return Math.max(18, Math.min(100, Math.round((value / max) * 100)))
    },
    // 跳转成员管理，邀请和角色调整仍由成员页承接。
    openMembersPage() {
      this.$router.push('/tenant/members')
    },
    // 跳转销售工作台，客户和商机动作不在企业首页重复实现。
    openSalesWorkbench() {
      this.$router.push('/tenant/crm/sales-workbench')
    },
    // 跳转套餐订阅页，用于容量紧张时评估套餐。
    openBillingPage() {
      this.$router.push('/tenant/billing')
    }
  }
}
</script>

<style scoped>
.tenant-dashboard {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.dashboard-hero {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 420px;
  gap: 32px;
  min-height: 260px;
  padding: 34px;
  overflow: hidden;
  color: #ffffff;
  background: linear-gradient(135deg, #0f172a 0%, #155e75 58%, #0f766e 100%);
  border-radius: 8px;
}

.dashboard-hero::after {
  content: "";
  position: absolute;
  inset: auto -90px -120px auto;
  width: 360px;
  height: 360px;
  background: rgba(255, 255, 255, 0.12);
  transform: rotate(18deg);
}

.hero-copy {
  position: relative;
  z-index: 1;
  max-width: 580px;
}

.dashboard-hero .eyebrow {
  color: #bae6fd;
}

.dashboard-hero h1 {
  margin: 6px 0 10px;
  font-size: 38px;
  line-height: 1.18;
  letter-spacing: 0;
}

.hero-subtitle {
  max-width: 520px;
  margin: 0;
  color: #dbeafe;
  font-size: 15px;
  line-height: 1.8;
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 28px;
}

.hero-visual {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: 1fr 120px;
  grid-template-rows: 1fr auto;
  gap: 14px;
  min-height: 190px;
}

.visual-panel {
  border: 1px solid rgba(255, 255, 255, 0.22);
  background: rgba(15, 23, 42, 0.32);
  backdrop-filter: blur(16px);
  border-radius: 8px;
}

.main-panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 24px;
}

.main-panel span,
.small-panel span {
  color: #bfdbfe;
  font-size: 13px;
}

.main-panel strong {
  margin-top: 8px;
  font-size: 58px;
  line-height: 1;
}

.main-panel em,
.small-panel em {
  margin-top: 10px;
  color: #e0f2fe;
  font-style: normal;
}

.small-panel {
  grid-column: 1 / 3;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
}

.small-panel strong {
  font-size: 28px;
}

.visual-bars {
  display: flex;
  align-items: end;
  justify-content: center;
  gap: 10px;
  min-height: 130px;
  padding: 18px 16px;
  border: 1px solid rgba(255, 255, 255, 0.18);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.12);
}

.visual-bars span {
  width: 15px;
  min-height: 18px;
  border-radius: 999px 999px 2px 2px;
  background: #bfdbfe;
}

.feature-alert {
  margin-bottom: 0;
}

.dashboard-body {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.dashboard-metrics .metric {
  min-height: 116px;
}

.metric em {
  display: block;
  margin-top: 10px;
  color: #64748b;
  font-size: 13px;
  font-style: normal;
}

.plan-metric strong {
  color: #0f766e;
}

.dashboard-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(320px, 0.8fr);
  gap: 20px;
}

.secondary-layout {
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
}

.dashboard-section {
  padding: 22px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.section-head h2 {
  margin: 4px 0 0;
  font-size: 20px;
  line-height: 1.35;
}

.capacity-content {
  display: grid;
  grid-template-columns: 190px minmax(0, 1fr);
  gap: 26px;
  align-items: center;
}

.capacity-ring {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 176px;
  height: 176px;
  border-radius: 50%;
}

.capacity-ring > div {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 118px;
  height: 118px;
  background: #ffffff;
  border-radius: 50%;
}

.capacity-ring strong {
  color: #0f172a;
  font-size: 34px;
  line-height: 1;
}

.capacity-ring span {
  margin-top: 8px;
  color: #64748b;
  font-size: 13px;
}

.capacity-detail {
  min-width: 0;
}

.progress-row {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin: 12px 0;
  color: #334155;
  font-size: 14px;
}

.progress-row.muted {
  color: #64748b;
}

.capacity-detail p {
  margin: 16px 0 0;
  color: #475569;
  line-height: 1.7;
}

.bar-chart {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  min-height: 238px;
}

.bar-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 0;
}

.bar-track {
  display: flex;
  align-items: end;
  justify-content: center;
  width: 100%;
  height: 154px;
  padding: 10px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
}

.bar-track span {
  display: block;
  width: 34px;
  min-height: 16px;
  border-radius: 8px 8px 3px 3px;
  transition: height 0.2s ease;
}

.bar-item strong {
  margin-top: 12px;
  color: #0f172a;
  font-size: 18px;
}

.bar-item em {
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
  font-style: normal;
  text-align: center;
}

.entitlement-list {
  display: grid;
  gap: 14px;
}

.entitlement-item {
  display: grid;
  grid-template-columns: 38px minmax(0, 1fr);
  gap: 12px;
  align-items: start;
  padding: 14px 0;
  border-bottom: 1px solid #edf2f7;
}

.entitlement-item:last-child {
  border-bottom: none;
}

.entitlement-item i {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  color: #0f766e;
  background: #ccfbf1;
  border-radius: 8px;
  font-size: 18px;
}

.entitlement-item strong {
  display: block;
  color: #0f172a;
  font-size: 15px;
}

.entitlement-item span {
  display: block;
  margin-top: 5px;
  color: #64748b;
  line-height: 1.6;
}

.action-list {
  display: grid;
  gap: 12px;
}

.action-item {
  display: grid;
  grid-template-columns: 12px minmax(0, 1fr) 18px;
  gap: 12px;
  align-items: center;
  width: 100%;
  padding: 16px;
  text-align: left;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  cursor: pointer;
}

.action-item:hover {
  border-color: #93c5fd;
  background: #eff6ff;
}

.action-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}

.action-dot.ok {
  background: #16a34a;
}

.action-dot.warn {
  background: #f59e0b;
}

.action-dot.info {
  background: #2563eb;
}

.action-item strong {
  display: block;
  color: #0f172a;
  font-size: 15px;
}

.action-item em {
  display: block;
  margin-top: 5px;
  color: #64748b;
  font-style: normal;
  line-height: 1.5;
}

.action-item i {
  color: #94a3b8;
}

@media (max-width: 1080px) {
  .dashboard-hero,
  .dashboard-layout,
  .secondary-layout {
    grid-template-columns: 1fr;
  }

  .hero-visual {
    max-width: 520px;
  }
}

@media (max-width: 760px) {
  .dashboard-hero {
    padding: 24px;
  }

  .dashboard-hero h1 {
    font-size: 30px;
  }

  .hero-visual,
  .capacity-content,
  .bar-chart {
    grid-template-columns: 1fr;
  }

  .visual-bars {
    display: none;
  }

  .small-panel {
    grid-column: auto;
  }

  .capacity-ring {
    width: 150px;
    height: 150px;
    margin: 0 auto;
  }

  .capacity-ring > div {
    width: 104px;
    height: 104px;
  }
}
</style>
