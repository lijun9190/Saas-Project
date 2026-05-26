const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

test('平台用户 API 提供操作历史查询和导出方法并透传筛选参数', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformUserOperationHistory(userId, params = {})'))
  assert(source.includes('request.get(`/api/platform/users/${userId}/operation-history`, { params })'))
  assert(source.includes('export function exportPlatformUserOperationHistory(userId, params = {})'))
  assert(source.includes('request.get(`/api/platform/users/${userId}/operation-history/export`, { params })'))
})

test('平台用户页提供操作历史入口、筛选控件和弹窗', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('fetchPlatformUserOperationHistory'))
  assert(source.includes('exportPlatformUserOperationHistory'))
  assert(source.includes('操作历史'))
  assert(source.includes('historyDialogVisible'))
  assert(source.includes('historyLoading'))
  assert(source.includes('historyExportLoading'))
  assert(source.includes('historyFilters'))
  assert(source.includes('openOperationHistoryDialog'))
  assert(source.includes('loadOperationHistory'))
  assert(source.includes('resetOperationHistoryFilters'))
  assert(source.includes('exportOperationHistory'))
  assert(source.includes('@closed="resetOperationHistory"'))
  assert(source.includes('placeholder="动作筛选"'))
  assert(source.includes('type="datetimerange"'))
  assert(source.includes('value-format="yyyy-MM-dd HH:mm:ss"'))
  assert(source.includes('创建账号'))
  assert(source.includes('重置密码'))
  assert(source.includes('调整角色'))
  assert(source.includes('启停用'))
  assert(source.includes('批量启停用'))
  assert(source.includes('查询'))
  assert(source.includes('重置'))
  assert(source.includes('导出'))
})

test('平台用户操作历史弹窗展示目标用户和审计字段', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('historyTargetName'))
  assert(source.includes('historyTargetEmail'))
  assert(source.includes('动作标签'))
  assert(source.includes('详情'))
  assert(source.includes('操作者'))
  assert(source.includes('时间'))
  assert(source.includes('prop="actionLabel"'))
  assert(source.includes('prop="detail"'))
  assert(source.includes('prop="actor"'))
  assert(source.includes('prop="createdAt"'))
  assert(source.includes('empty-text="暂无操作记录"'))
})

test('平台用户操作历史关闭后清理状态且不展示敏感字段', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('this.historyRecords = []'))
  assert(source.includes('this.historyTarget = null'))
  assert(source.includes('this.historyFilters = createDefaultHistoryFilters()'))
  assert(source.includes('resetOperationHistory'))
  assert(!source.includes('passwordHash'))
  assert(!source.includes('passwordDigest'))
  assert(!source.includes('token'))
  assert(!source.includes('secret'))
})

test('平台用户操作历史按动作和时间范围传参并使用后端内容导出 CSV', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')
  const csvDownloadSource = readProjectFile('src/utils/csvDownload.js')

  assert(source.includes('buildHistoryParams'))
  assert(source.includes('action: this.historyFilters.action || undefined'))
  assert(source.includes('startTime: range[0] || undefined'))
  assert(source.includes('endTime: range[1] || undefined'))
  assert(source.includes('fetchPlatformUserOperationHistory(this.historyTarget.userId, this.buildHistoryParams())'))
  assert(source.includes('exportPlatformUserOperationHistory(this.historyTarget.userId, this.buildHistoryParams())'))
  assert(source.includes("import { downloadCsvFile } from '../utils/csvDownload'"))
  assert(source.includes("downloadCsvFile(exportResult.filename, exportResult.content, 'platform-user-operation-history.csv')"))
  assert(csvDownloadSource.includes('window.URL.createObjectURL'))
  assert(csvDownloadSource.includes("link.download = filename || fallbackFilename || 'export.csv'"))
  assert(source.includes('已导出'))
})
