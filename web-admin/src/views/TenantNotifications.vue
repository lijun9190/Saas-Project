<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">消息提醒</p>
        <h1>通知中心</h1>
      </div>
      <div class="page-actions">
        <el-radio-group v-model="readStatus" size="small" @change="loadNotifications">
          <el-radio-button label="">全部</el-radio-button>
          <el-radio-button label="unread">未读</el-radio-button>
          <el-radio-button label="read">已读</el-radio-button>
        </el-radio-group>
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadNotifications">刷新</el-button>
      </div>
    </div>

    <div v-loading="loading" class="notification-body">
      <div class="notification-summary">
        <span>未读通知</span>
        <strong>{{ unreadCount || 0 }}</strong>
      </div>
      <div v-if="records.length" class="notification-list">
        <button
          v-for="item in records"
          :key="item.id"
          type="button"
          class="notification-item"
          :class="{ unread: item.readStatus === 'unread' }"
          @click="openNotificationSource(item)"
        >
          <span class="notification-dot"></span>
          <div>
            <strong>{{ item.title }}</strong>
            <em>{{ item.content || sourceText(item) }}</em>
            <small>{{ sourceText(item) }} · {{ item.createdAt || '-' }}</small>
          </div>
          <el-button
            v-if="item.readStatus === 'unread'"
            type="text"
            size="mini"
            @click.stop="markRead(item)"
          >标记已读</el-button>
        </button>
      </div>
      <el-empty v-else description="暂无通知" />
    </div>
  </section>
</template>

<script>
import { fetchTenantNotifications, markTenantNotificationRead } from '../api/tenant'

export default {
  name: 'TenantNotifications',
  data() {
    return {
      loading: false,
      readStatus: '',
      unreadCount: 0,
      records: []
    }
  },
  created() {
    this.loadNotifications()
  },
  methods: {
    // 加载当前用户通知，readStatus 只作为本人通知列表内的筛选条件。
    async loadNotifications() {
      this.loading = true
      try {
        const response = await fetchTenantNotifications({
          readStatus: this.readStatus || undefined
        })
        const data = response.data.data || {}
        this.records = data.records || []
        this.unreadCount = data.unreadCount || 0
      } catch (error) {
        this.records = []
        this.unreadCount = 0
        this.$message.error('通知加载失败')
      } finally {
        this.loading = false
      }
    },
    // 标记当前通知已读，服务端会按当前租户和当前接收人限制更新范围。
    async markRead(item) {
      await markTenantNotificationRead(item.id)
      this.$message.success('已标记已读')
      await this.loadNotifications()
    },
    // 根据通知来源跳转到对应业务页面，无法识别的来源留在通知中心。
    openNotificationSource(item) {
      const sourceType = item.sourceType
      if (sourceType === 'lead') {
        this.$router.push({ path: '/tenant/crm/leads', query: { leadId: item.sourceId } })
        return
      }
      if (sourceType === 'customer') {
        this.$router.push({ path: '/tenant/crm/customers', query: { customerId: item.sourceId } })
        return
      }
      if (sourceType === 'opportunity') {
        this.$router.push({ path: '/tenant/crm/opportunities', query: { opportunityId: item.sourceId } })
        return
      }
      if (sourceType === 'follow_task') {
        this.$router.push({ path: '/tenant/crm/sales-workbench', query: { taskId: item.sourceId } })
      }
    },
    sourceText(item) {
      const labels = {
        lead: '线索',
        customer: '客户',
        opportunity: '商机',
        follow_task: '跟进任务'
      }
      return labels[item.sourceType] || '系统通知'
    }
  }
}
</script>

<style scoped>
.notification-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.notification-summary {
  width: 180px;
  padding: 14px 16px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.notification-summary span {
  display: block;
  color: #64748b;
  font-size: 12px;
}

.notification-summary strong {
  display: block;
  margin-top: 6px;
  color: #111827;
  font-size: 24px;
}

.notification-list {
  overflow: hidden;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.notification-item {
  display: grid;
  grid-template-columns: 8px minmax(0, 1fr) 86px;
  gap: 12px;
  align-items: center;
  width: 100%;
  min-height: 72px;
  padding: 12px 16px;
  text-align: left;
  background: #ffffff;
  border: 0;
  border-bottom: 1px solid #e5e7eb;
  cursor: pointer;
}

.notification-item:last-child {
  border-bottom: 0;
}

.notification-item.unread {
  background: #f8fafc;
}

.notification-dot {
  width: 6px;
  height: 36px;
  background: #cbd5e1;
  border-radius: 999px;
}

.notification-item.unread .notification-dot {
  background: #2563eb;
}

.notification-item strong,
.notification-item em,
.notification-item small {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.notification-item strong {
  color: #111827;
  font-size: 14px;
}

.notification-item em,
.notification-item small {
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
  font-style: normal;
}
</style>
