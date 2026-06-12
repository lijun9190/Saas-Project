const assert = require('assert')
const fs = require('fs')
const path = require('path')

const tests = []

// 注册同步行为测试，统一在文件末尾执行并输出稳定结果。
function test(name, fn) {
  tests.push({ name, fn })
}

// 构造内存 localStorage，测试直接观察草稿命名空间的读写和清理。
function createLocalStorage(initialValues = {}) {
  const data = Object.assign({}, initialValues)
  return {
    getItem(key) {
      return Object.prototype.hasOwnProperty.call(data, key) ? data[key] : null
    },
    setItem(key, value) {
      data[key] = String(value)
    },
    removeItem(key) {
      delete data[key]
    }
  }
}

// 加载真实草稿模块源码，保留导出函数实现并注入可控浏览器存储。
function loadDraftStorage(localStorage) {
  global.window = { localStorage }
  const sourcePath = path.resolve(__dirname, '../src/utils/mobileDraftStorage.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/export const /g, 'const ')
    .replace(/export function /g, 'function ')
  const exportedNames = [
    'MOBILE_DRAFT_STORAGE_KEY',
    'MOBILE_DRAFT_TTL_MS',
    'MOBILE_DRAFT_MAX_ENTRIES',
    'MOBILE_DRAFT_MAX_BYTES',
    'buildMobileDraftKey',
    'saveMobileFormDraft',
    'restoreMobileFormDraft',
    'discardMobileFormDraft',
    'clearMobileFormDraftsForIdentity',
    'clearMobileFormDraftsForStoredIdentity',
    'sanitizeDraftPayload'
  ]
  return new Function('window', 'TextEncoder', `${source}\nreturn { ${exportedNames.join(', ')} }`)(
    global.window,
    global.TextEncoder
  )
}

// 创建完整身份作用域，便于各测试只调整业务对象或账号编号。
function scope(tenantId, userId, objectId = 'new') {
  return { tenantId, userId, objectType: 'lead', objectId, sourcePage: '/tenant/crm/leads' }
}

test('草稿按租户和账号隔离并清理指定身份', () => {
  const localStorage = createLocalStorage()
  const storage = loadDraftStorage(localStorage)
  storage.saveMobileFormDraft(scope(88, 10), { name: '账号甲草稿' })
  storage.saveMobileFormDraft(scope(88, 20), { name: '账号乙草稿' })

  assert.strictEqual(storage.restoreMobileFormDraft(scope(88, 10)).payload.name, '账号甲草稿')
  assert.strictEqual(storage.clearMobileFormDraftsForIdentity({ tenantId: 88, userId: 10 }), 1)
  assert.strictEqual(storage.restoreMobileFormDraft(scope(88, 10)), null)
  assert.strictEqual(storage.restoreMobileFormDraft(scope(88, 20)).payload.name, '账号乙草稿')
})

test('草稿缺少真实身份时拒绝写入共享默认桶', () => {
  const localStorage = createLocalStorage()
  const storage = loadDraftStorage(localStorage)

  assert.strictEqual(storage.saveMobileFormDraft(scope(null, null), { name: '不应保存' }), null)
  assert.strictEqual(storage.restoreMobileFormDraft(scope(null, null)), null)
  assert.strictEqual(localStorage.getItem(storage.MOBILE_DRAFT_STORAGE_KEY), null)
})

test('会话失效按本地用户摘要清理当前身份且保留其他账号', () => {
  const localStorage = createLocalStorage()
  const storage = loadDraftStorage(localStorage)
  storage.saveMobileFormDraft(scope(88, 10), { name: '当前账号' })
  storage.saveMobileFormDraft(scope(88, 20), { name: '其他账号' })
  localStorage.setItem('saas_user', JSON.stringify({ tenantId: 88, userId: 10 }))

  assert.strictEqual(storage.clearMobileFormDraftsForStoredIdentity(), 1)
  assert.strictEqual(storage.restoreMobileFormDraft(scope(88, 10)), null)
  assert.strictEqual(storage.restoreMobileFormDraft(scope(88, 20)).payload.name, '其他账号')
})

test('草稿读取自动清理过期记录和损坏 JSON', () => {
  const localStorage = createLocalStorage()
  const storage = loadDraftStorage(localStorage)
  const expiredKey = storage.buildMobileDraftKey(scope(88, 10))
  localStorage.setItem(storage.MOBILE_DRAFT_STORAGE_KEY, JSON.stringify({
    [expiredKey]: {
      scope: scope(88, 10),
      payload: { name: '过期草稿' },
      savedAt: new Date(Date.now() - storage.MOBILE_DRAFT_TTL_MS - 1).toISOString()
    }
  }))

  assert.strictEqual(storage.restoreMobileFormDraft(scope(88, 10)), null)
  assert.strictEqual(localStorage.getItem(storage.MOBILE_DRAFT_STORAGE_KEY), null)

  localStorage.setItem(storage.MOBILE_DRAFT_STORAGE_KEY, '{broken')
  assert.strictEqual(storage.restoreMobileFormDraft(scope(88, 10)), null)
  assert.strictEqual(localStorage.getItem(storage.MOBILE_DRAFT_STORAGE_KEY), null)
})

test('草稿数量和总容量保持在上限内并优先保留最新记录', () => {
  const localStorage = createLocalStorage()
  const storage = loadDraftStorage(localStorage)
  for (let index = 0; index < storage.MOBILE_DRAFT_MAX_ENTRIES + 5; index += 1) {
    storage.saveMobileFormDraft(scope(88, 10, index), { name: `草稿-${index}` })
  }
  const storedDrafts = JSON.parse(localStorage.getItem(storage.MOBILE_DRAFT_STORAGE_KEY))
  assert.strictEqual(Object.keys(storedDrafts).length, storage.MOBILE_DRAFT_MAX_ENTRIES)

  storage.saveMobileFormDraft(scope(88, 10, 'large'), { content: '中'.repeat(storage.MOBILE_DRAFT_MAX_BYTES) })
  const limitedDrafts = JSON.parse(localStorage.getItem(storage.MOBILE_DRAFT_STORAGE_KEY))
  assert(Buffer.byteLength(JSON.stringify(limitedDrafts), 'utf8') <= storage.MOBILE_DRAFT_MAX_BYTES)
  assert.strictEqual(storage.restoreMobileFormDraft(scope(88, 10, 'large')), null)
})

test('草稿保存递归剔除敏感字段和本机路径', () => {
  const localStorage = createLocalStorage()
  const storage = loadDraftStorage(localStorage)
  storage.saveMobileFormDraft(scope(88, 10), {
    name: '安全草稿',
    password: 'not-stored',
    nested: { apiKey: 'not-stored', attachmentPath: 'C:\\private\\file.txt' }
  })

  const payload = storage.restoreMobileFormDraft(scope(88, 10)).payload
  assert.deepStrictEqual(payload, {
    name: '安全草稿',
    nested: { attachmentPath: '[REDACTED_PATH]' }
  })
})

test('销售工作台不再维护固定共享草稿键', () => {
  const sourcePath = path.resolve(__dirname, '../src/views/SalesWorkbench.vue')
  const source = fs.readFileSync(sourcePath, 'utf8')

  assert(!source.includes('saas-mobile-drafts'))
  assert(!source.includes('mobileDrafts'))
})

for (const item of tests) {
  try {
    item.fn()
    console.log(`PASS ${item.name}`)
  } catch (error) {
    console.error(`FAIL ${item.name}`)
    throw error
  }
}
