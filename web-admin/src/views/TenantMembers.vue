<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">租户后台</p>
        <h1>成员管理</h1>
      </div>
      <el-button type="primary">邀请成员</el-button>
    </div>
    <el-table :data="members" stripe>
      <el-table-column prop="name" label="姓名" />
      <el-table-column prop="email" label="邮箱" />
      <el-table-column prop="roleCode" label="角色" />
      <el-table-column prop="status" label="状态" />
    </el-table>
  </section>
</template>

<script>
import { fetchTenantMembers } from '../api/tenant'

export default {
  name: 'TenantMembers',
  data() {
    return { members: [] }
  },
  async created() {
    await this.loadMembers()
  },
  methods: {
    // 加载当前租户成员，成员数据必须来自当前 tenant_id 边界。
    async loadMembers() {
      const response = await fetchTenantMembers()
      this.members = response.data.data
    }
  }
}
</script>
