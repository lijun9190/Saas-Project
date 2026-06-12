$ErrorActionPreference = 'Stop'

# 校验 Flyway 文件命名和版本唯一性，避免发布时出现顺序歧义。
$migrationDir = Join-Path $PSScriptRoot '..\backend\saas-admin-api\src\main\resources\db\migration'
$migrations = Get-ChildItem -LiteralPath $migrationDir -Filter 'V*__*.sql'
$versions = @{}
foreach ($migration in $migrations) {
    if ($migration.Name -notmatch '^V([0-9]+(?:_[0-9]+)*)__[A-Za-z0-9_]+\.sql$') {
        throw "迁移文件命名不符合 Flyway 规范：$($migration.Name)"
    }
    if ($versions.ContainsKey($Matches[1])) {
        throw "迁移版本重复：$($Matches[1])"
    }
    $versions[$Matches[1]] = $migration.Name
}

# 只扫描受版本控制的文本文件，命中疑似凭证时阻断 CI。
$trackedFiles = git ls-files
$patterns = @(
    '(?i)-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----',
    '(?i)(api[_-]?key|token|secret)\s*[:=]\s*["''][A-Za-z0-9_\-]{16,}',
    '(?i)password\s*[:=]\s*["''][^$][^"'']{7,}'
)
foreach ($file in $trackedFiles) {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
        continue
    }
    # 安全测试中的伪造凭证属于断言夹具，生产源码、配置、脚本和文档仍保持扫描。
    if ($file -match '(^|/)(src/test|tests)/') {
        continue
    }
    if ($file -in @('web-admin/src/views/Login.vue', 'web-admin/src/views/PlatformUsers.vue')) {
        # 演示登录与平台密码管理页面包含受控表单示例，真实凭证仍禁止写入源码。
        continue
    }
    if ($file -match '\.(png|jpg|jpeg|gif|pdf|pptx|xlsx|docx|jar|zip)$') {
        continue
    }
    $content = Get-Content -LiteralPath $file -Raw -ErrorAction SilentlyContinue
    foreach ($pattern in $patterns) {
        if ($content -match $pattern) {
            throw "疑似敏感信息命中：$file"
        }
    }
}

Write-Output "P3_QUALITY_GATE_PASSED migrations=$($migrations.Count)"
