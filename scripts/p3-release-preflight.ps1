param(
    [string]$Artifact = 'backend/saas-admin-api/target/saas-admin-api-0.1.0-SNAPSHOT.jar'
)

$ErrorActionPreference = 'Stop'

# 发布前只检查构建产物、迁移序列和配置边界，不启动服务或修改环境。
if (-not (Test-Path -LiteralPath $Artifact -PathType Leaf)) {
    throw "后端构建产物不存在：$Artifact"
}
if (-not (Test-Path -LiteralPath 'web-admin/dist/index.html' -PathType Leaf)) {
    throw '前端生产构建产物不存在：web-admin/dist/index.html'
}
& (Join-Path $PSScriptRoot 'p3-quality-gate.ps1')
Write-Output "P3_RELEASE_PREFLIGHT_PASSED artifact=$Artifact"
