param(
    [string]$BackupFile
)

$ErrorActionPreference = 'Stop'
$results = [System.Collections.Generic.List[object]]::new()

# 记录单项只读检查结果，不执行数据库连接或恢复命令。
function Add-CheckResult {
    param([string]$Item, [bool]$Passed, [string]$Detail)
    $results.Add([pscustomobject]@{
        Item = $Item
        Passed = $Passed
        Detail = $Detail
    })
}

# 检查 MySQL 客户端工具是否可供后续隔离演练使用。
$mysql = Get-Command mysql -ErrorAction SilentlyContinue
$mysqldump = Get-Command mysqldump -ErrorAction SilentlyContinue
Add-CheckResult 'mysql 客户端' ($null -ne $mysql) $(if ($mysql) { '已找到' } else { '未找到，请在演练环境安装' })
Add-CheckResult 'mysqldump 工具' ($null -ne $mysqldump) $(if ($mysqldump) { '已找到' } else { '未找到，请在演练环境安装' })

if ([string]::IsNullOrWhiteSpace($BackupFile)) {
    Add-CheckResult '备份文件' $false '未提供 -BackupFile，仅完成工具预检'
} else {
    $resolved = Resolve-Path -LiteralPath $BackupFile -ErrorAction SilentlyContinue
    if ($null -eq $resolved) {
        Add-CheckResult '备份文件' $false '文件不存在或不可读'
    } else {
        $file = Get-Item -LiteralPath $resolved.Path
        Add-CheckResult '备份文件可读' ($file.Length -gt 0) "大小=$($file.Length) 字节"
        $head = Get-Content -LiteralPath $resolved.Path -TotalCount 200 -ErrorAction Stop
        $text = $head -join "`n"
        Add-CheckResult 'SQL 结构标识' ($text -match '(?i)CREATE\s+TABLE|INSERT\s+INTO') '检查前 200 行是否包含结构或数据语句'
        $hash = Get-FileHash -LiteralPath $resolved.Path -Algorithm SHA256
        Add-CheckResult '备份摘要' $true "SHA256=$($hash.Hash)"
    }
}

$results | Format-Table -AutoSize
if ($results.Where({ -not $_.Passed }).Count -gt 0) {
    exit 2
}
