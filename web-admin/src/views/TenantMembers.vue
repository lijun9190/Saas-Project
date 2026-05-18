<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">租户后台</p>
        <h1>成员管理</h1>
      </div>
      <el-button v-if="canUseTenantButton('member.invite')" type="primary">邀请成员</el-button>
    </div>
    <el-table :data="members" stripe>
      <el-table-column prop="name" label="姓名" />
      <el-table-column prop="email" label="邮箱" />
      <el-table-column prop="roleCode" label="角色" />
      <el-table-column prop="status" label="状态" />
      <el-table-column label="操作" width="180">
        <template slot-scope="{ row }">
          <el-button
            v-if="canUseTenantButton('member.status')"
            type="text"
            size="small"
          >
            {{ row.status === 'active' ? '停用' : '启用' }}
          </el-button>
          <el-button
            v-if="canUseTenantButton('member.role')"
            type="text"
            size="small"
          >
            调整角色
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script>
import { fetchTenantMembers } from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'

export default {
  name: 'TenantMembers',
  data() {
    return { members: [] }
  },
  async created() {
    await this.loadMembers()
  },
  methods: {
    // 按服务端按钮权限摘要控制成员操作入口，真正的成员变更仍由后端 RBAC 拦截。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions
      )
    },
    // 加载当前租户成员，成员数据必须来自当前 tenant_id 边界。
    async loadMembers() {
      const response = await fetchTenantMembers()
      this.members = response.data.data
    }
  }
}
</script>
