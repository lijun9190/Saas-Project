<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 成交配置</p>
        <h1>产品目录</h1>
      </div>
      <div class="page-actions">
        <el-select v-model="filters.status" clearable placeholder="全部状态" @change="loadProducts">
          <el-option label="启用" value="active" />
          <el-option label="停用" value="inactive" />
        </el-select>
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadProducts">刷新</el-button>
        <el-button type="primary" icon="el-icon-plus" @click="openCreateDialog">新增产品</el-button>
      </div>
    </div>

    <el-card shadow="never" class="catalog-card">
      <el-table v-loading="loading" :data="products" stripe empty-text="暂无产品">
        <el-table-column prop="name" label="产品名称" min-width="160" />
        <el-table-column prop="productCode" label="编码" width="140" />
        <el-table-column label="类型" width="100">
          <template slot-scope="{ row }">{{ row.productType === 'goods' ? '商品' : '服务' }}</template>
        </el-table-column>
        <el-table-column label="标准价" width="120">
          <template slot-scope="{ row }">{{ formatMoney(row.standardPriceCent) }}</template>
        </el-table-column>
        <el-table-column prop="unit" label="单位" width="90" />
        <el-table-column label="状态" width="100">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="row.status === 'active' ? 'success' : 'info'">
              {{ row.status === 'active' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="说明" min-width="180" />
        <el-table-column label="操作" width="120">
          <template slot-scope="{ row }">
            <el-button
              type="text"
              size="small"
              :loading="updatingProductId === row.id"
              @click="toggleProductStatus(row)"
            >{{ row.status === 'active' ? '停用' : '启用' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !products.length" class="product-empty-state empty-action-panel">
        <strong>先建立产品或服务目录</strong>
        <span>产品目录会被商机明细、报价单和合同记录复用。</span>
        <el-button type="primary" size="small" icon="el-icon-plus" @click="openCreateDialog">新增产品</el-button>
      </div>
    </el-card>

    <el-dialog title="新增产品" :visible.sync="productDialogVisible" width="460px">
      <el-form ref="productForm" :model="productForm" :rules="rules" label-width="92px">
        <el-form-item label="产品名称" prop="name">
          <el-input v-model.trim="productForm.name" maxlength="128" />
        </el-form-item>
        <el-form-item label="产品编码" prop="productCode">
          <el-input v-model.trim="productForm.productCode" maxlength="64" />
        </el-form-item>
        <el-form-item label="类型" prop="productType">
          <el-select v-model="productForm.productType" class="full-field">
            <el-option label="服务" value="service" />
            <el-option label="商品" value="goods" />
          </el-select>
        </el-form-item>
        <el-form-item label="标准价">
          <el-input-number v-model="productForm.standardPriceYuan" :min="0" :step="100" class="full-field" />
        </el-form-item>
        <el-form-item label="单位">
          <el-input v-model.trim="productForm.unit" maxlength="32" placeholder="如 套、年、个" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model.trim="productForm.description" type="textarea" maxlength="255" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="productDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingProduct" @click="saveProduct">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantProduct,
  fetchTenantProducts,
  updateTenantProductStatus
} from '../api/tenant'

export default {
  name: 'TenantProducts',
  data() {
    return {
      loading: false,
      savingProduct: false,
      updatingProductId: null,
      products: [],
      filters: {
        status: ''
      },
      productDialogVisible: false,
      productForm: {
        name: '',
        productCode: '',
        productType: 'service',
        standardPriceYuan: 0,
        unit: '套',
        description: ''
      },
      rules: {
        name: [{ required: true, message: '请输入产品名称', trigger: 'blur' }],
        productCode: [{ required: true, message: '请输入产品编码', trigger: 'blur' }],
        productType: [{ required: true, message: '请选择类型', trigger: 'change' }]
      }
    }
  },
  created() {
    this.loadProducts()
  },
  methods: {
    // 加载当前租户产品目录，前端筛选只提交状态，租户范围由后端决定。
    async loadProducts() {
      this.loading = true
      try {
        const response = await fetchTenantProducts({
          status: this.filters.status || undefined
        })
        this.products = response.data.data || []
      } catch (error) {
        this.products = []
        this.$message.error('产品目录加载失败')
      } finally {
        this.loading = false
      }
    },
    // 打开新增弹窗时重置表单，避免沿用上一条产品输入。
    openCreateDialog() {
      this.productForm = {
        name: '',
        productCode: '',
        productType: 'service',
        standardPriceYuan: 0,
        unit: '套',
        description: ''
      }
      this.productDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.productForm) {
          this.$refs.productForm.clearValidate()
        }
      })
    },
    // 保存产品时把元转换为分，后端继续校验价格非负和编码必填。
    async saveProduct() {
      await this.$refs.productForm.validate()
      this.savingProduct = true
      try {
        await createTenantProduct({
          name: this.productForm.name,
          productCode: this.productForm.productCode,
          productType: this.productForm.productType,
          standardPriceCent: Math.round(Number(this.productForm.standardPriceYuan || 0) * 100),
          unit: this.productForm.unit,
          description: this.productForm.description
        })
        this.productDialogVisible = false
        this.$message.success('产品已保存')
        await this.loadProducts()
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || '产品保存失败')
      } finally {
        this.savingProduct = false
      }
    },
    // 产品停用不删除历史引用，只控制后续商机明细可选范围。
    async toggleProductStatus(row) {
      this.updatingProductId = row.id
      try {
        await updateTenantProductStatus(row.id, {
          status: row.status === 'active' ? 'inactive' : 'active'
        })
        await this.loadProducts()
      } finally {
        this.updatingProductId = null
      }
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { maximumFractionDigits: 2 })} 元`
    }
  }
}
</script>

<style scoped>
.catalog-card {
  border: 1px solid #e5e7eb;
}

.full-field {
  width: 100%;
}

.empty-action-panel {
  display: grid;
  gap: 8px;
  justify-items: start;
  margin-top: 12px;
  padding: 14px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.empty-action-panel span {
  color: #64748b;
  font-size: 13px;
}
</style>
