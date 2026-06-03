<template>
  <div>
    <div class="page-actions">
      <el-input
        v-model="keyword"
        class="search-input"
        clearable
        placeholder="搜索线索或来源"
        prefix-icon="el-icon-search"
        @clear="$emit('search')"
        @keyup.enter.native="$emit('search')"
      />
      <el-select
        v-model="status"
        class="status-select"
        clearable
        placeholder="线索状态"
        @change="$emit('search')"
        @clear="$emit('search')"
      >
        <el-option label="新线索" value="new" />
        <el-option label="跟进中" value="following" />
        <el-option label="已转化" value="converted" />
      </el-select>
      <el-select
        v-model="source"
        class="source-select"
        clearable
        placeholder="线索来源"
        @change="$emit('search')"
        @clear="$emit('search')"
      >
        <el-option label="官网表单" value="官网表单" />
        <el-option label="展会" value="展会" />
        <el-option label="手动录入" value="手动录入" />
        <el-option label="活动" value="活动" />
      </el-select>
      <el-select
        v-model="ownerUserId"
        class="owner-select"
        clearable
        placeholder="负责人"
        @change="$emit('search')"
        @clear="$emit('search')"
      >
        <el-option
          v-for="member in owners"
          :key="member.userId"
          :label="member.name"
          :value="member.userId"
        />
      </el-select>
      <el-button type="primary" icon="el-icon-search" @click="$emit('search')">搜索</el-button>
      <el-button v-if="canUseTenantButton('crm.customer.export')" :loading="exporting" @click="$emit('export')">导出线索</el-button>
      <el-button v-if="canUseTenantButton('crm.lead.create')" :loading="importing" @click="$emit('open-import')">导入线索</el-button>
      <el-button v-if="canUseTenantButton('crm.lead.create')" type="primary" @click="$emit('create')">新增线索</el-button>
    </div>
    <div class="lead-toolbar">
      <el-radio-group :value="leadViewScope" size="small" @input="$emit('update:lead-view-scope', $event)" @change="$emit('search')">
        <el-radio-button label="team">团队线索</el-radio-button>
        <el-radio-button label="mine">我的线索</el-radio-button>
        <el-radio-button label="unassigned">未分配线索</el-radio-button>
      </el-radio-group>
      <el-select
        v-model="followScope"
        class="follow-scope-select"
        clearable
        placeholder="跟进状态"
        size="small"
        @change="$emit('search')"
        @clear="$emit('search')"
      >
        <el-option label="未跟进" value="unfollowed" />
        <el-option label="逾期未跟进" value="overdue" />
      </el-select>
      <el-date-picker
        v-model="createdRange"
        class="created-range-picker"
        type="daterange"
        size="small"
        value-format="yyyy-MM-dd"
        start-placeholder="创建开始"
        end-placeholder="创建结束"
        @change="$emit('search')"
      />
      <el-button
        v-if="canUseTenantButton('crm.lead.assign')"
        size="small"
        type="primary"
        :disabled="selectedLeads.length === 0"
        @click="$emit('batch-assign')"
      >批量分配</el-button>
      <el-button
        v-if="canUseTenantButton('crm.lead.assign')"
        size="small"
        :loading="autoAssigning"
        :disabled="selectedLeads.length === 0"
        @click="$emit('auto-assign')"
      >自动分配</el-button>
    </div>
  </div>
</template>

<script>
export default {
  name: 'LeadFilterToolbar',
  props: {
    filters: {
      type: Object,
      required: true
    },
    owners: {
      type: Array,
      required: true
    },
    leadViewScope: {
      type: String,
      required: true
    },
    selectedLeads: {
      type: Array,
      required: true
    },
    exporting: {
      type: Boolean,
      default: false
    },
    importing: {
      type: Boolean,
      default: false
    },
    autoAssigning: {
      type: Boolean,
      default: false
    },
    canUseTenantButton: {
      type: Function,
      required: true
    }
  },
  computed: {
    // 线索筛选状态由父页面统一持有，子组件通过字段事件上报变更。
    keyword: {
      get() {
        return this.filters.keyword
      },
      set(value) {
        this.$emit('update-filter', { key: 'keyword', value })
      }
    },
    status: {
      get() {
        return this.filters.status
      },
      set(value) {
        this.$emit('update-filter', { key: 'status', value })
      }
    },
    source: {
      get() {
        return this.filters.source
      },
      set(value) {
        this.$emit('update-filter', { key: 'source', value })
      }
    },
    ownerUserId: {
      get() {
        return this.filters.ownerUserId
      },
      set(value) {
        this.$emit('update-filter', { key: 'ownerUserId', value })
      }
    },
    followScope: {
      get() {
        return this.filters.followScope
      },
      set(value) {
        this.$emit('update-filter', { key: 'followScope', value })
      }
    },
    createdRange: {
      get() {
        return this.filters.createdRange
      },
      set(value) {
        this.$emit('update-filter', { key: 'createdRange', value })
      }
    }
  }
}
</script>
