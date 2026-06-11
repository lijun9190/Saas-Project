param(
    [Parameter(Mandatory = $true)]
    [string]$JarPath
)

# 生产入口始终显式激活 prod，由 application-prod.yml 的启动门禁复核安全配置。
$resolvedJarPath = (Resolve-Path -LiteralPath $JarPath -ErrorAction Stop).Path
& java "-Dspring.profiles.active=prod" -jar $resolvedJarPath
exit $LASTEXITCODE
