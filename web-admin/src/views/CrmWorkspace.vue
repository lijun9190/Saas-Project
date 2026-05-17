<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 工作区</p>
        <h1>客户与线索</h1>
      </div>
      <el-button type="primary">新增线索</el-button>
    </div>

    <el-table :data="leads" stripe>
      <el-table-column prop="name" label="线索名称" />
      <el-table-column prop="source" label="来源" />
      <el-table-column prop="owner" label="负责人" />
      <el-table-column prop="status" label="状态" />
      <el-table-column label="操作" width="160">
        <template>
          <el-button type="text">转客户</el-button>
          <el-button type="text">跟进</el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script>
export default {
  name: 'CrmWorkspace',
  data() {
    return {
      leads: [
        { name: '海风制造', source: '官网表单', owner: '林一', status: '新线索' },
        { name: '云杉贸易', source: '展会', owner: '销售A', status: '跟进中' }
      ]
    }
  }
}
</script>
