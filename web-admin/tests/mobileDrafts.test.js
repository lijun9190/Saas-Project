const assert = require('assert')
const fs = require('fs')
const path = require('path')

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

test('销售工作台支持移动端离线草稿且不保存敏感 Token', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('mobileDrafts'))
  assert(source.includes('saveMobileDraft'))
  assert(source.includes('restoreMobileDraft'))
  assert(source.includes('localStorage'))
  assert(!source.includes('token'))
})
