<template>
  <el-dialog title="客户转移" :visible.sync="innerVisible" width="420px">
    <el-form ref="transferFormRef" :model="transferForm" :rules="transferRules" label-width="96px">
      <el-form-item label="客户">
        <span>{{ transferCustomerName || '-' }}</span>
      </el-form-item>
      <el-form-item label="接收人" prop="toOwnerUserId">
        <tenant-member-select v-model="toOwnerUserId" scope="assignable" />
      </el-form-item>
      <el-form-item label="转移原因" prop="reason">
        <el-input v-model.trim="reason" type="textarea" :rows="3" maxlength="255" />
      </el-form-item>
    </el-form>
    <span slot="footer" class="dialog-footer">
      <el-button @click="innerVisible = false">取消</el-button>
      <el-button type="primary" :loading="transferringCustomer" @click="submit">确认转移</el-button>
    </span>
  </el-dialog>
</template>

<script>
import TenantMemberSelect from '../../components/crm/TenantMemberSelect.vue'

export default {
  name: 'CustomerOwnershipActions',
  components: {
    TenantMemberSelect
  },
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    transferForm: {
      type: Object,
      required: true
    },
    transferRules: {
      type: Object,
      required: true
    },
    transferCustomerName: {
      type: String,
      default: ''
    },
    transferringCustomer: {
      type: Boolean,
      default: false
    }
  },
  computed: {
    // 转移弹窗的表单校验留在组件内，父页面继续负责提交和刷新客户详情。
    innerVisible: {
      get() {
        return this.visible
      },
      set(value) {
        this.$emit('update:visible', value)
      }
    },
    // 转移字段由父页面持有，组件只把输入变化回传。
    toOwnerUserId: {
      get() {
        return this.transferForm.toOwnerUserId
      },
      set(value) {
        this.$emit('update-form', { key: 'toOwnerUserId', value })
      }
    },
    reason: {
      get() {
        return this.transferForm.reason
      },
      set(value) {
        this.$emit('update-form', { key: 'reason', value })
      }
    }
  },
  methods: {
    submit() {
      this.$refs.transferFormRef.validate((valid) => {
        if (valid) {
          this.$emit('submit')
        }
      })
    },
    clearValidate() {
      this.$refs.transferFormRef.clearValidate()
    }
  }
}
</script>
