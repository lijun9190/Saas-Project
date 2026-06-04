const assert = require('assert')
const fs = require('fs')
const path = require('path')

const projectRoot = path.resolve(__dirname, '..')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(projectRoot, relativePath), 'utf8')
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

function unique(values) {
  return Array.from(new Set(values))
}

function extractRoutePaths(routerSource) {
  return unique(Array.from(routerSource.matchAll(/path:\s*'([^']+)'/g)).map(match => match[1]))
}

function extractMethodNames(source) {
  return unique(Array.from(source.matchAll(/\n\s*(?:async\s+)?([A-Za-z_$][\w$]*)\s*\([^)]*\)\s*\{/g)).map(match => match[1]))
}

function extractLocalClickHandlers(source) {
  return unique(Array.from(source.matchAll(/@click(?:\.[\w]+)?="([^"]+)"/g))
    .map(match => match[1].trim())
    .filter(expression => expression && expression.indexOf('$') !== 0)
    .map(expression => {
      const match = expression.match(/^([A-Za-z_$][\w$]*)\s*(?:\(|$)/)
      return match ? match[1] : null
    })
    .filter(Boolean))
}

test('侧边栏菜单路径全部注册到 Vue Router', () => {
  const appSource = readProjectFile('src/App.vue')
  const routerSource = readProjectFile('src/router/index.js')
  const routePaths = new Set(extractRoutePaths(routerSource))
  const menuPaths = unique(Array.from(appSource.matchAll(/\{\s*path:\s*'([^']+)',\s*label:/g)).map(match => match[1]))

  assert(menuPaths.length > 0)
  menuPaths.forEach(menuPath => {
    assert(routePaths.has(menuPath), `菜单路径未注册路由：${menuPath}`)
  })
})

test('路由组件 import 均指向真实页面文件', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const imports = Array.from(routerSource.matchAll(/import\s+\w+\s+from\s+'([^']+)'/g)).map(match => match[1])
  const viewImports = imports.filter(importPath => importPath.indexOf('../views/') === 0)
  const lazyViews = Array.from(routerSource.matchAll(/component:\s*view\('([^']+)'\)/g)).map(match => match[1])

  assert(viewImports.length > 0 || lazyViews.length > 0)
  viewImports.forEach(importPath => {
    const absolutePath = path.resolve(projectRoot, 'src/router', importPath)
    assert(fs.existsSync(absolutePath), `路由组件文件不存在：${importPath}`)
  })
  lazyViews.forEach(viewName => {
    const absolutePath = path.resolve(projectRoot, 'src/views', `${viewName}.vue`)
    assert(fs.existsSync(absolutePath), `懒加载路由组件文件不存在：${viewName}.vue`)
  })
})

test('租户页面引用的 tenant API 均已导出', () => {
  const tenantApiSource = readProjectFile('src/api/tenant.js')
  const exportedNames = new Set(Array.from(tenantApiSource.matchAll(/export\s+function\s+([A-Za-z_$][\w$]*)/g)).map(match => match[1]))
  const viewFiles = fs.readdirSync(path.join(projectRoot, 'src/views')).filter(file => file.endsWith('.vue'))
  const missing = []

  viewFiles.forEach(file => {
    const source = readProjectFile(`src/views/${file}`)
    const importMatches = source.matchAll(/import\s+\{([\s\S]*?)\}\s+from\s+'..\/api\/tenant'/g)
    for (const match of importMatches) {
      match[1].split(',')
        .map(name => name.trim())
        .filter(Boolean)
        .map(name => name.split(/\s+as\s+/)[0].trim())
        .forEach(name => {
          if (!exportedNames.has(name)) {
            missing.push(`${file}:${name}`)
          }
        })
    }
  })

  assert.deepStrictEqual(missing, [])
})

test('页面模板中的本地点击处理方法均存在', () => {
  const viewFiles = fs.readdirSync(path.join(projectRoot, 'src/views')).filter(file => file.endsWith('.vue'))
  const missing = []

  viewFiles.forEach(file => {
    const source = readProjectFile(`src/views/${file}`)
    const methodNames = new Set(extractMethodNames(source))
    extractLocalClickHandlers(source).forEach(handler => {
      if (!methodNames.has(handler)) {
        missing.push(`${file}:${handler}`)
      }
    })
  })

  assert.deepStrictEqual(missing, [])
})
