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

test('npm registry 策略固定镜像源并解释 lockfile 来源', () => {
  const npmrc = readProjectFile('web-admin/.npmrc')
  const plan = readProjectFile('docs/npm-registry-strategy.md')
  const lockfile = readProjectFile('web-admin/package-lock.json')

  assert(npmrc.includes('registry=https://registry.npmmirror.com/'))
  assert(lockfile.includes('registry.npmmirror.com'))
  ;[
    '团队正式 registry 策略',
    'registry.npmmirror.com',
    'web-admin/.npmrc',
    'package-lock.json',
    'npm ci',
    'npm audit',
    'CI'
  ].forEach(keyword => {
    assert(plan.includes(keyword), `missing ${keyword}`)
  })
})

test('npm registry 策略不记录私有 registry 凭据', () => {
  const combined = [
    readProjectFile('web-admin/.npmrc'),
    readProjectFile('docs/npm-registry-strategy.md')
  ].join('\n').toLowerCase()

  ;['_auth', 'authToken'.toLowerCase(), 'password', 'passwd', 'secret', 'token=', 'apikey', 'api_key'].forEach(keyword => {
    assert(!combined.includes(keyword), `sensitive keyword leaked: ${keyword}`)
  })
})
