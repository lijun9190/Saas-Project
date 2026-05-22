<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>订单管理</h1>
      </div>
    </div>

    <el-card shadow="never" class="orders-card">
      <div class="toolbar">
        <div class="toolbar-filters">
          <el-select v-model="filters.status" clearable placeholder="订单状态" class="filter-item">
            <el-option label="全部状态" value="" />
            <el-option label="待支付" value="pending" />
            <el-option label="支付成功" value="paid" />
            <el-option label="支付失败" value="failed" />
            <el-option label="已关单" value="closed" />
          </el-select>
          <el-select v-model="filters.handlingStatus" clearable placeholder="处理状态" class="filter-item">
            <el-option label="全部处理状态" value="" />
            <el-option label="待处理" value="pending" />
            <el-option label="已处理" value="resolved" />
            <el-option label="已忽略" value="ignored" />
          </el-select>
          <el-button type="primary" :loading="loading" @click="loadOrders">查询</el-button>
          <el-button @click="showFailedOrders">只看异常订单</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
      </div>

      <el-table v-loading="loading" :data="orders" stripe>
        <el-table-column prop="orderNo" label="订单号" min-width="150" />
        <el-table-column prop="tenantName" label="企业" min-width="140" />
        <el-table-column prop="planName" label="套餐" width="120" />
        <el-table-column label="类型" width="90">
          <template slot-scope="{ row }">
            {{ orderTypeLabel(row.orderType) }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120">
          <template slot-scope="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="failureReason" label="失败原因" min-width="180" />
        <el-table-column label="处理状态" width="120">
          <template slot-scope="{ row }">
            <el-tag :type="handlingTagType(row.handlingStatus)" size="small">
              {{ handlingLabel(row.handlingStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="handlingNote" label="处理备注" min-width="220" />
        <el-table-column label="操作" width="160">
          <template slot-scope="{ row }">
            <el-button type="text" size="small" @click="openDetailDialog(row)">详情</el-button>
            <el-button
              v-if="row.status === 'failed'"
              type="text"
              size="small"
              @click="openHandlingDialog(row)"
            >
              处理
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog title="订单详情" :visible.sync="detailDialogVisible" width="760px">
      <div v-loading="detailLoading">
        <el-descriptions v-if="orderDetail" :column="2" border size="small">
          <el-descriptions-item label="订单号">{{ orderDetail.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="企业">{{ orderDetail.tenantName }}</el-descriptions-item>
          <el-descriptions-item label="套餐">{{ orderDetail.planName }}</el-descriptions-item>
          <el-descriptions-item label="订单类型">{{ orderTypeLabel(orderDetail.orderType) }}</el-descriptions-item>
          <el-descriptions-item label="渠道">{{ orderDetail.channel }}</el-descriptions-item>
          <el-descriptions-item label="金额（分）">{{ orderDetail.amountCent }}</el-descriptions-item>
          <el-descriptions-item label="订单状态">{{ statusLabel(orderDetail.status) }}</el-descriptions-item>
          <el-descriptions-item label="平台流水">{{ orderDetail.providerTradeNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="失败原因">{{ orderDetail.failureReason || '-' }}</el-descriptions-item>
          <el-descriptions-item label="处理状态">{{ handlingLabel(orderDetail.handlingStatus) }}</el-descriptions-item>
          <el-descriptions-item label="处理人">{{ orderDetail.handledByName || orderDetail.handledBy || '-' }}</el-descriptions-item>
          <el-descriptions-item label="处理时间">{{ orderDetail.handledAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="处理备注" :span="2">{{ orderDetail.handlingNote || '-' }}</el-descriptions-item>
        </el-descriptions>

        <h3 class="detail-title">处理时间线</h3>
        <el-table
          :data="orderDetail ? orderDetail.handlingTimeline : []"
          size="small"
          empty-text="暂无处理记录"
        >
          <el-table-column prop="createdAt" label="时间" min-width="150" />
          <el-table-column prop="actor" label="处理人" min-width="120" />
          <el-table-column label="处理结果" width="110">
            <template slot-scope="{ row }">
              <el-tag :type="handlingTagType(row.handlingStatus)" size="small">
                {{ handlingLabel(row.handlingStatus) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="handlingNote" label="处理说明" min-width="220" />
        </el-table>

        <h3 class="detail-title">支付回调轨迹</h3>
        <el-table
          :data="orderDetail ? orderDetail.paymentCallbacks : []"
          size="small"
          empty-text="暂无支付回调"
        >
          <el-table-column prop="callbackStatus" label="回调状态" width="100" />
          <el-table-column label="对账状态" width="110">
            <template slot-scope="{ row }">
              <el-tag :type="reconciliationStatusTagType(row.reconciliationStatus)" size="small">
                {{ reconciliationStatusLabel(row.reconciliationStatus) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="providerTradeNo" label="平台流水" min-width="150" />
          <el-table-column prop="callbackKey" label="回调唯一键" min-width="220" show-overflow-tooltip />
          <el-table-column prop="failureReason" label="失败原因" min-width="140" />
          <el-table-column prop="rawSource" label="来源" min-width="130" />
          <el-table-column prop="handledResult" label="处理结果" min-width="150" />
        </el-table>

        <h3 class="detail-title">退款轨迹</h3>
        <el-table
          :data="orderDetail ? orderDetail.refundRecords : []"
          size="small"
          empty-text="暂无退款记录"
        >
          <el-table-column prop="createdAt" label="时间" min-width="150" />
          <el-table-column prop="refundAmountCent" label="退款金额（分）" min-width="130" />
          <el-table-column label="退款状态" width="110">
            <template slot-scope="{ row }">
              <el-tag :type="refundStatusTagType(row.refundStatus)" size="small">
                {{ refundStatusLabel(row.refundStatus) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="reason" label="退款原因" min-width="180" />
          <el-table-column prop="operatorUserId" label="操作人ID" width="110" />
        </el-table>
      </div>
      <span slot="footer">
        <el-button @click="detailDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="处理异常订单" :visible.sync="dialogVisible" width="420px" @close="resetDialog">
      <el-form ref="handlingForm" :model="handlingForm" :rules="handlingRules" label-width="90px">
        <el-form-item label="订单号">
          <span>{{ handlingForm.orderNo || '-' }}</span>
        </el-form-item>
        <el-form-item label="处理结果" prop="handlingStatus">
          <el-radio-group v-model="handlingForm.handlingStatus">
            <el-radio label="resolved">已处理</el-radio>
            <el-radio label="ignored">已忽略</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="处理备注" prop="handlingNote">
          <el-input
            v-model.trim="handlingForm.handlingNote"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请输入处理说明"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitHandling">提交</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import { fetchPlatformOrderDetail, fetchPlatformOrders, updatePlatformOrderHandling } from '../api/platform'

function createDefaultFilters() {
  return {
    status: '',
    handlingStatus: ''
  }
}

function createDefaultHandlingForm() {
  return {
    orderNo: '',
    handlingStatus: 'resolved',
    handlingNote: ''
  }
}

export default {
  name: 'PlatformOrders',
  data() {
    return {
      loading: false,
      submitting: false,
      dialogVisible: false,
      detailDialogVisible: false,
      detailLoading: false,
      orderDetail: null,
      orders: [],
      filters: createDefaultFilters(),
      handlingForm: createDefaultHandlingForm(),
      handlingRules: {
        handlingStatus: [
          { required: true, message: '请选择处理结果', trigger: 'change' }
        ],
        handlingNote: [
          { required: true, message: '请输入处理备注', trigger: 'blur' }
        ]
      }
    }
  },
  async created() {
    await this.loadOrders()
  },
  methods: {
    // 加载平台订单列表，并按当前筛选条件查看失败订单与处理状态。
    async loadOrders() {
      this.loading = true
      try {
        const response = await fetchPlatformOrders({
          status: this.filters.status || undefined,
          handlingStatus: this.filters.handlingStatus || undefined
        })
        this.orders = response.data.data
      } finally {
        this.loading = false
      }
    },
    // 快速切换到失败订单视图，便于运营集中处理异常订单。
    async showFailedOrders() {
      this.filters.status = 'failed'
      await this.loadOrders()
    },
    // 重置订单筛选条件并重新查询全部订单。
    async resetFilters() {
      this.filters = createDefaultFilters()
      await this.loadOrders()
    },
    // 打开异常订单处理弹窗，并回填当前订单号与默认处理结果。
    openHandlingDialog(row) {
      this.handlingForm = {
        orderNo: row.orderNo,
        handlingStatus: row.handlingStatus === 'ignored' ? 'ignored' : 'resolved',
        handlingNote: row.handlingNote || ''
      }
      this.dialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.handlingForm) {
          this.$refs.handlingForm.clearValidate()
        }
      })
    },
    // 打开订单详情弹窗，详情包含支付回调和退款轨迹，用于排查异常订单与人工退款结果。
    async openDetailDialog(row) {
      this.detailDialogVisible = true
      this.detailLoading = true
      this.orderDetail = null
      try {
        const response = await fetchPlatformOrderDetail(row.orderNo)
        this.orderDetail = response.data.data
      } finally {
        this.detailLoading = false
      }
    },
    // 关闭弹窗时重置表单，避免上一次处理备注残留到下一笔订单。
    resetDialog() {
      this.handlingForm = createDefaultHandlingForm()
      if (this.$refs.handlingForm) {
        this.$refs.handlingForm.resetFields()
      }
    },
    // 提交异常订单处理结果，成功后刷新列表并关闭弹窗。
    submitHandling() {
      this.$refs.handlingForm.validate(async valid => {
        if (!valid) {
          return
        }
        this.submitting = true
        try {
          await updatePlatformOrderHandling(this.handlingForm.orderNo, {
            handlingStatus: this.handlingForm.handlingStatus,
            handlingNote: this.handlingForm.handlingNote
          })
          this.$message.success('异常订单处理状态已更新')
          this.dialogVisible = false
          await this.loadOrders()
        } finally {
          this.submitting = false
        }
      })
    },
    // 将订单主状态映射为平台后台更易读的状态文案。
    statusLabel(status) {
      if (status === 'paid') {
        return '支付成功'
      }
      if (status === 'failed') {
        return '支付失败'
      }
      if (status === 'closed') {
        return '已关单'
      }
      return '待支付'
    },
    // 根据订单主状态返回标签样式，突出异常订单。
    statusTagType(status) {
      if (status === 'paid') {
        return 'success'
      }
      if (status === 'failed') {
        return 'danger'
      }
      if (status === 'closed') {
        return 'info'
      }
      return 'warning'
    },
    // 将服务端订单类型映射为平台运营可读文案，便于区分新购、续费与升级差价。
    orderTypeLabel(orderType) {
      if (orderType === 'upgrade') {
        return '升级'
      }
      if (orderType === 'renewal') {
        return '续费'
      }
      return '新购'
    },
    // 将运营处理状态映射为更易读的文案。
    handlingLabel(status) {
      if (status === 'resolved') {
        return '已处理'
      }
      if (status === 'ignored') {
        return '已忽略'
      }
      return '待处理'
    },
    // 根据运营处理状态返回标签样式。
    handlingTagType(status) {
      if (status === 'resolved') {
        return 'success'
      }
      if (status === 'ignored') {
        return 'info'
      }
      return 'warning'
    },
    // 将退款记录状态转换为运营可读文案。
    refundStatusLabel(status) {
      if (status === 'succeeded') {
        return '退款成功'
      }
      if (status === 'failed') {
        return '退款失败'
      }
      if (status === 'approved') {
        return '审核通过'
      }
      if (status === 'rejected') {
        return '审核拒绝'
      }
      if (status === 'needs_info') {
        return '待补材料'
      }
      return status || '-'
    },
    // 根据退款记录状态返回标签样式，失败退款需要运营继续排查。
    refundStatusTagType(status) {
      if (status === 'succeeded') {
        return 'success'
      }
      if (status === 'failed') {
        return 'danger'
      }
      if (status === 'approved') {
        return 'success'
      }
      if (status === 'rejected') {
        return 'danger'
      }
      if (status === 'needs_info') {
        return 'warning'
      }
      return 'info'
    },
    // 将支付回调对账状态转换为平台运营可读文案，便于识别重复回调和终态冲突。
    reconciliationStatusLabel(status) {
      if (status === 'matched') {
        return '匹配'
      }
      if (status === 'duplicate') {
        return '重复'
      }
      if (status === 'conflict') {
        return '冲突'
      }
      return '待核对'
    },
    // 冲突回调需要优先排查，重复回调用普通提示即可。
    reconciliationStatusTagType(status) {
      if (status === 'matched') {
        return 'success'
      }
      if (status === 'duplicate') {
        return 'info'
      }
      if (status === 'conflict') {
        return 'danger'
      }
      return 'warning'
    }
  }
}
</script>

<style scoped>
.orders-card {
  border: 1px solid #e5e7eb;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}

.toolbar-filters {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
}

.filter-item {
  width: 150px;
}

.detail-title {
  margin: 18px 0 10px;
  font-size: 15px;
}
</style>
