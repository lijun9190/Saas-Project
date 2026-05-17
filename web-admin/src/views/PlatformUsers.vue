<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>用户管理</h1>
      </div>
    </div>
    <el-table :data="users" stripe>
      <el-table-column prop="name" label="姓名" />
      <el-table-column prop="email" label="邮箱" />
      <el-table-column prop="userType" label="账号类型" />
      <el-table-column prop="roleCode" label="角色" />
    </el-table>
  </section>
</template>

<script>
import { fetchPlatformUsers } from '../api/platform'

export default {
  name: 'PlatformUsers',
  data() {
    return { users: [] }
  },
  async created() {
    await this.loadUsers()
  },
  methods: {
    // 加载平台用户列表，接口不会返回密码摘要等敏感字段。
    async loadUsers() {
      const response = await fetchPlatformUsers()
      this.users = response.data.data
    }
  }
}
</script>
