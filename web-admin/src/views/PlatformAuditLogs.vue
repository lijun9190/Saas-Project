<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>审计日志</h1>
      </div>
    </div>
    <el-table :data="logs" stripe>
      <el-table-column prop="tenantName" label="企业" />
      <el-table-column prop="actor" label="操作者" />
      <el-table-column prop="action" label="动作" />
      <el-table-column prop="detail" label="详情" />
    </el-table>
  </section>
</template>

<script>
import { fetchPlatformAuditLogs } from '../api/platform'

export default {
  name: 'PlatformAuditLogs',
  data() {
    return { logs: [] }
  },
  async created() {
    await this.loadLogs()
  },
  methods: {
    // 加载平台审计日志，支撑跨租户运营动作追踪。
    async loadLogs() {
      const response = await fetchPlatformAuditLogs()
      this.logs = response.data.data
    }
  }
}
</script>
