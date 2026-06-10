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

test('Vue 开发服务器响应声明浏览器安全头', () => {
  const source = readProjectFile('web-admin/vue.config.js')
  ;[
    'Content-Security-Policy',
    "default-src 'self'",
    "connect-src 'self' http://localhost:* http://127.0.0.1:* ws://localhost:* ws://127.0.0.1:*",
    'X-Frame-Options',
    'DENY',
    'X-Content-Type-Options',
    'nosniff',
    'Referrer-Policy',
    'strict-origin-when-cross-origin'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})

test('生产 Nginx 静态资源配置返回页面安全头', () => {
  const source = readProjectFile('deploy/nginx/web-admin-security-headers.conf')
  ;[
    'add_header Content-Security-Policy',
    "default-src 'self'",
    "frame-ancestors 'none'",
    'add_header X-Frame-Options "DENY" always',
    'add_header X-Content-Type-Options "nosniff" always',
    'add_header Referrer-Policy "strict-origin-when-cross-origin" always',
    'location /',
    'try_files $uri $uri/ /index.html'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})
