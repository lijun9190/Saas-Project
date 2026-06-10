const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', '..', relativePath), 'utf8')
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

test('前端安全扫描脚本覆盖 XSS 高风险模式和受控下载例外', () => {
  const source = readProjectFile('web-admin/scripts/security-xss-scan.js')
  ;[
    'v-html',
    'innerHTML',
    'outerHTML',
    'insertAdjacentHTML',
    'document.write',
    'createElement',
    'eval call',
    'new Function',
    'remote http resource',
    'URL.createObjectURL',
    'csvDownload.js'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})

test('前端 package scripts 固化 XSS 扫描和生产依赖审计入口', () => {
  const packageJson = JSON.parse(readProjectFile('web-admin/package.json'))

  assert.strictEqual(packageJson.scripts['security:xss'], 'node scripts/security-xss-scan.js')
  assert.strictEqual(packageJson.scripts['audit:prod'], 'npm audit --omit=dev --registry=https://registry.npmjs.org')
})

test('R7.2 审计记录说明当前前端入口和依赖边界', () => {
  const source = readProjectFile('docs/frontend-xss-dependency-audit.md')
  ;[
    'R7.2',
    'v-html',
    '动态脚本',
    '远程资源',
    'URL.createObjectURL',
    'npm audit --omit=dev',
    'Vue 2.7.16',
    'Element UI 2.15.14',
    'axios',
    'ReDoS',
    'npm audit fix --force',
    'Vue 3/Vite',
    '不读取凭据',
    '不发布或部署'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})
