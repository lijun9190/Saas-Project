<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>租户管理</h1>
      </div>
      <el-button type="primary" @click="createTenant">新增演示租户</el-button>
    </div>
    <el-table :data="tenants" stripe>
      <el-table-column prop="name" label="企业" />
      <el-table-column prop="planName" label="套餐" />
      <el-table-column prop="status" label="状态" />
      <el-table-column prop="usage" label="客户使用量" />
    </el-table>
  </section>
</template>

<script>
import { createPlatformTenant, fetchPlatformTenants } from '../api/platform'

export default {
  name: 'PlatformTenants',
  data() {
    return { tenants: [] }
  },
  async created() {
    await this.loadTenants()
  },
  methods: {
    // 加载平台租户列表，只有平台角色可以访问该接口。
    async loadTenants() {
      const response = await fetchPlatformTenants()
      this.tenants = response.data.data
    },
    // 创建演示租户，模拟平台运营新增企业客户。
    async createTenant() {
      await createPlatformTenant({
        name: `演示租户${this.tenants.length + 1}`,
        planCode: 'basic'
      })
      await this.loadTenants()
    }
  }
}
</script>
