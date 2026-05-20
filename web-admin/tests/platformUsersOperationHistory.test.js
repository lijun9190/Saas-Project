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

test('平台用户 API 提供操作历史方法并调用用户操作历史接口', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformUserOperationHistory(userId)'))
  assert(source.includes('request.get(`/api/platform/users/${userId}/operation-history`)'))
})

test('平台用户页提供操作历史入口和弹窗', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('fetchPlatformUserOperationHistory'))
  assert(source.includes('操作历史'))
  assert(source.includes('historyDialogVisible'))
  assert(source.includes('historyLoading'))
  assert(source.includes('openOperationHistoryDialog'))
  assert(source.includes('loadOperationHistory'))
  assert(source.includes('@closed="resetOperationHistory"'))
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
  assert(source.includes('prop="actorName"'))
  assert(source.includes('prop="createdAt"'))
  assert(source.includes('empty-text="暂无操作记录"'))
})

test('平台用户操作历史关闭后清理状态且不展示敏感字段', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('this.historyRecords = []'))
  assert(source.includes('this.historyTarget = null'))
  assert(source.includes('resetOperationHistory'))
  assert(!source.includes('passwordHash'))
  assert(!source.includes('passwordDigest'))
  assert(!source.includes('token'))
  assert(!source.includes('secret'))
})
