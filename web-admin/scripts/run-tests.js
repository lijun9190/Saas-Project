const fs = require('fs')
const path = require('path')
const { spawnSync } = require('child_process')

const projectRoot = path.resolve(__dirname, '..')
const testsDir = path.join(projectRoot, 'tests')
const categoryArg = process.argv.find(arg => arg.startsWith('--category='))
const categoryValueArg = process.argv.findIndex(arg => arg === '--category')
const category = categoryArg
  ? categoryArg.split('=')[1]
  : categoryValueArg >= 0
    ? process.argv[categoryValueArg + 1]
    : 'product'
const supportedCategories = ['product', 'docs', 'all']

if (!supportedCategories.includes(category)) {
  console.error(`Unsupported test category: ${category}`)
  process.exit(1)
}

// 将读取文档、计划或治理记录的测试隔离到 docs 分类，避免默认产品测试信号被文档字符串检查淹没。
function isDocumentComplianceTest(fileName, source) {
  const documentNamePattern = /^(internalBeta|m2|realCrm).*\.test\.js$|^(dependencyUpgradeAuditPlan|sessionSecurityPlan|sqlPatchIdempotencyChecklist)\.test\.js$/
  return documentNamePattern.test(fileName) ||
    /readDoc\s*\(/.test(source) ||
    /readProjectFile\(['"]docs\//.test(source) ||
    /readProjectFile\(['"](plan|procedure)\.md/.test(source)
}

const testFiles = fs.readdirSync(testsDir)
  .filter(file => file.endsWith('.test.js'))
  .filter(file => {
    if (category === 'all') {
      return true
    }
    const source = fs.readFileSync(path.join(testsDir, file), 'utf8')
    const documentTest = isDocumentComplianceTest(file, source)
    return category === 'docs' ? documentTest : !documentTest
  })
  .sort()

if (testFiles.length === 0) {
  console.log(`No ${category} test files found.`)
  process.exit(0)
}

for (const file of testFiles) {
  const relativePath = path.join('tests', file)
  console.log(`\n> node ${relativePath}`)
  // 使用当前 Node 可执行文件运行测试，确保 Windows 和类 Unix 环境行为一致。
  const result = spawnSync(process.execPath, [path.join(testsDir, file)], {
    cwd: projectRoot,
    stdio: 'inherit'
  })
  if (result.error) {
    console.error(result.error.message)
    process.exit(1)
  }
  if (result.status !== 0) {
    process.exit(result.status || 1)
  }
}
