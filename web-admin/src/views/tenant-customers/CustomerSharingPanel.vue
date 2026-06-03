<template>
  <div v-if="customerDetail" class="object-sharing-panel">
    <div class="section-title">协作人</div>
    <div class="object-sharing-form">
      <el-select v-model="sharedUserId" size="small" filterable placeholder="选择成员">
        <el-option
          v-for="member in tenantMembers"
          :key="member.userId || member.id"
          :label="member.displayName || member.username || member.name || ('成员 ' + (member.userId || member.id))"
          :value="member.userId || member.id"
        />
      </el-select>
      <el-select v-model="permission" size="small" class="sharing-permission-select">
        <el-option label="只读" value="read" />
        <el-option label="跟进" value="follow" />
        <el-option label="编辑" value="edit" />
      </el-select>
      <el-button size="small" type="primary" :loading="objectSharingState.saving" @click="$emit('submit')">添加</el-button>
      <el-button size="small" icon="el-icon-refresh" :loading="objectSharingState.loading" @click="$emit('refresh')">刷新</el-button>
    </div>
    <div v-if="objectSharingState.items.length" class="object-sharing-list">
      <div v-for="sharing in objectSharingState.items" :key="sharing.id" class="object-sharing-row">
        <span>{{ sharingMemberName(sharing.sharedUserId) }}</span>
        <el-tag size="mini">{{ sharingPermissionLabel(sharing.permission) }}</el-tag>
        <el-button
          size="mini"
          type="text"
          class="danger-action"
          :loading="objectSharingState.removingId === sharing.id"
          @click="$emit('remove', sharing)"
        >移除</el-button>
      </div>
    </div>
    <div v-else class="attachment-empty">暂无协作人</div>
  </div>
</template>

<script>
export default {
  name: 'CustomerSharingPanel',
  props: {
    customerDetail: {
      type: Object,
      default: null
    },
    objectSharingForm: {
      type: Object,
      required: true
    },
    objectSharingState: {
      type: Object,
      required: true
    },
    tenantMembers: {
      type: Array,
      required: true
    },
    sharingMemberName: {
      type: Function,
      required: true
    },
    sharingPermissionLabel: {
      type: Function,
      required: true
    }
  },
  computed: {
    // 协作人表单字段由父页面持有，子组件只负责输入和事件上报。
    sharedUserId: {
      get() {
        return this.objectSharingForm.sharedUserId
      },
      set(value) {
        this.$emit('update-form', { key: 'sharedUserId', value })
      }
    },
    permission: {
      get() {
        return this.objectSharingForm.permission
      },
      set(value) {
        this.$emit('update-form', { key: 'permission', value })
      }
    }
  }
}
</script>
