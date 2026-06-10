const fs = require('fs')
const path = require('path')

const projectRoot = path.resolve(__dirname, '..')
const scanTargets = [
  path.join(projectRoot, 'src'),
  path.join(projectRoot, 'public'),
  path.join(projectRoot, 'vue.config.js')
]

const blockedPatterns = [
  { name: 'Vue v-html', pattern: /\bv-html\b/ },
  { name: 'DOM innerHTML', pattern: /\binnerHTML\b/ },
  { name: 'DOM outerHTML', pattern: /\bouterHTML\b/ },
  { name: 'DOM insertAdjacentHTML', pattern: /\binsertAdjacentHTML\b/ },
  { name: 'document.write', pattern: /\bdocument\.write\b/ },
  { name: 'dynamic script element', pattern: /\bcreateElement\s*\(\s*['"]script['"]\s*\)/ },
  { name: 'eval call', pattern: /\beval\s*\(/ },
  { name: 'new Function', pattern: /\bnew\s+Function\b/ },
  { name: 'remote http resource', pattern: /https?:\/\// }
]

const allowedRemoteResources = [
  {
    file: 'vue.config.js',
    pattern: /https?:\/\/|ws:\/\//,
    reason: '本地开发 CSP 仅允许 localhost 与 127.0.0.1 调试来源'
  }
]

const allowedBlobDownloadFiles = new Set([
  path.normalize('src/utils/csvDownload.js'),
  path.normalize('src/views/TenantCustomers.vue'),
  path.normalize('src/views/TenantReportCenter.vue'),
  path.normalize('src/views/TenantReports.vue')
])

function collectFiles(target) {
  if (!fs.existsSync(target)) {
    return []
  }
  const stat = fs.statSync(target)
  if (stat.isFile()) {
    return [target]
  }
  return fs.readdirSync(target, { withFileTypes: true }).flatMap((entry) => {
    const entryPath = path.join(target, entry.name)
    if (entry.isDirectory()) {
      return collectFiles(entryPath)
    }
    return entry.isFile() ? [entryPath] : []
  })
}

function relativeFile(file) {
  return path.normalize(path.relative(projectRoot, file))
}

function isAllowedRemote(relativePath, line) {
  return allowedRemoteResources.some((allow) => {
    return relativePath === path.normalize(allow.file) && allow.pattern.test(line)
  })
}

function isAllowedBlobDownload(relativePath, line) {
  return allowedBlobDownloadFiles.has(relativePath) && /URL\.createObjectURL/.test(line)
}

function isAllowedCreateAnchor(line) {
  return /\bcreateElement\s*\(\s*['"]a['"]\s*\)/.test(line)
}

function scanFile(file) {
  const relativePath = relativeFile(file)
  const source = fs.readFileSync(file, 'utf8')
  const violations = []

  source.split(/\r?\n/).forEach((line, index) => {
    blockedPatterns.forEach((rule) => {
      if (!rule.pattern.test(line)) {
        return
      }
      if (rule.name === 'remote http resource' && isAllowedRemote(relativePath, line)) {
        return
      }
      if (rule.name === 'dynamic script element' && isAllowedCreateAnchor(line)) {
        return
      }
      violations.push(`${relativePath}:${index + 1} ${rule.name}`)
    })

    if (/URL\.createObjectURL/.test(line) && !isAllowedBlobDownload(relativePath, line)) {
      violations.push(`${relativePath}:${index + 1} unreviewed URL.createObjectURL`)
    }
  })

  return violations
}

const files = scanTargets.flatMap(collectFiles)
  .filter((file) => /\.(js|vue|html|css)$/.test(file))

const violations = files.flatMap(scanFile)

if (violations.length > 0) {
  console.error('Frontend XSS/security scan failed:')
  violations.forEach((violation) => console.error(`- ${violation}`))
  process.exit(1)
}

console.log(`Frontend XSS/security scan passed: ${files.length} files checked.`)
