const assert = require('assert')
const { downloadCsvFile } = require('../src/utils/csvDownload')

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

function withBrowserDownloadMocks(fn) {
  const originalBlob = global.Blob
  const originalWindow = global.window
  const originalDocument = global.document
  const clicks = []
  const createdBlobs = []
  const revokedUrls = []

  global.Blob = function MockBlob(parts, options) {
    this.parts = parts
    this.options = options
    createdBlobs.push(this)
  }
  global.window = {
    URL: {
      createObjectURL(blob) {
        assert.strictEqual(blob, createdBlobs[0])
        return 'blob:csv-download'
      },
      revokeObjectURL(url) {
        revokedUrls.push(url)
      }
    }
  }
  global.document = {
    createElement(tagName) {
      assert.strictEqual(tagName, 'a')
      return {
        href: '',
        download: '',
        click() {
          clicks.push({ href: this.href, download: this.download })
        }
      }
    }
  }

  try {
    fn({ clicks, createdBlobs, revokedUrls })
  } finally {
    global.Blob = originalBlob
    global.window = originalWindow
    global.document = originalDocument
  }
}

test('CSV 下载工具统一添加 BOM、默认文件名并释放临时地址', () => {
  withBrowserDownloadMocks(({ clicks, createdBlobs, revokedUrls }) => {
    downloadCsvFile(null, null, 'fallback.csv')

    assert.strictEqual(createdBlobs.length, 1)
    assert.deepStrictEqual(createdBlobs[0].parts, ['\uFEFF'])
    assert.deepStrictEqual(createdBlobs[0].options, { type: 'text/csv;charset=utf-8;' })
    assert.deepStrictEqual(clicks, [{ href: 'blob:csv-download', download: 'fallback.csv' }])
    assert.deepStrictEqual(revokedUrls, ['blob:csv-download'])
  })
})

test('经营和团队报表页面提供导出入口与指标口径说明', () => {
  const revenueSource = require('fs').readFileSync(require('path').join(__dirname, '../src/views/TenantRevenueReports.vue'), 'utf8')
  const teamSource = require('fs').readFileSync(require('path').join(__dirname, '../src/views/TenantTeamReports.vue'), 'utf8')
  const apiSource = require('fs').readFileSync(require('path').join(__dirname, '../src/api/tenant.js'), 'utf8')

  assert(revenueSource.includes('指标口径'))
  assert(revenueSource.includes('导出报表'))
  assert(revenueSource.includes('exportTenantReport'))
  assert(teamSource.includes('指标口径'))
  assert(teamSource.includes('导出报表'))
  assert(teamSource.includes('exportTenantReport'))
  assert(apiSource.includes('exportTenantReport'))
})
