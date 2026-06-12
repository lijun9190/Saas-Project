param(
    [int]$Repeat = 1
)

$ErrorActionPreference = 'Stop'

# 执行不连接真实数据库的等价稳定性门禁，重复次数用于发现非确定性回归。
for ($round = 1; $round -le $Repeat; $round++) {
    Write-Output "P3_ACCEPTANCE_ROUND_START round=$round"
    & mvn -f pom.xml test
    if ($LASTEXITCODE -ne 0) {
        throw "后端全量测试失败，round=$round"
    }
    Push-Location web-admin
    try {
        & npm run test:all
        if ($LASTEXITCODE -ne 0) {
            throw "前端全量测试失败，round=$round"
        }
        & npm run lint
        if ($LASTEXITCODE -ne 0) {
            throw "前端 lint 失败，round=$round"
        }
        & npm run build
        if ($LASTEXITCODE -ne 0) {
            throw "前端生产构建失败，round=$round"
        }
    } finally {
        Pop-Location
    }
    & (Join-Path $PSScriptRoot 'p3-quality-gate.ps1')
    Write-Output "P3_ACCEPTANCE_ROUND_PASSED round=$round"
}

Write-Output "P3_ACCEPTANCE_GATE_PASSED repeat=$Repeat"
