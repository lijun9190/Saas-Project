const fs = require('fs')
const path = require('path')
const { spawnSync } = require('child_process')

const projectRoot = path.resolve(__dirname, '..')
const testsDir = path.join(projectRoot, 'tests')
const testFiles = fs.readdirSync(testsDir)
  .filter(file => file.endsWith('.test.js'))
  .sort()

if (testFiles.length === 0) {
  console.log('No test files found.')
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
