# 校园综合服务平台 · 明文凭证闸门（Windows PowerShell）
# 规则：初始口令明文只允许出现在需求与验收文档（PRO.md、tasks.md、checklist.md）、deploy/init.sql 的注释行（-- 开头），以及本闸门脚本自身。
# 扫到其它命中即阻断发布（退出码 1）。
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path (Join-Path $root 'PRO.md'))) { $root = (Get-Location).Path }
Write-Output "[credentials] 仓库根目录：$root"

$excludeDirs = @('.git', 'node_modules', 'target', 'dist', 'unpackage', 'logs', 'data')
$selfNames = @('check-credentials.ps1', 'check-credentials.sh')
$files = Get-ChildItem -Path $root -Recurse -File -ErrorAction SilentlyContinue | Where-Object {
  $p = $_.FullName
  $skip = $false
  foreach ($d in $excludeDirs) {
    if ($p -match "[\\/]$([regex]::Escape($d))[\\/]") { $skip = $true; break }
  }
  if ($selfNames -contains $_.Name) { $skip = $true }
  if ($_.Extension -in @('.png', '.jpg', '.jpeg', '.gif', '.ico', '.svg', '.woff', '.woff2', '.ttf', '.jar', '.zip', '.gz', '.sql.gz')) { $skip = $true }
  -not $skip
}

$fail = 0
$tokenA = 'Quantaida' + '@2026'
$tokenB = 'Admin' + '@2026'
$pattern = [regex]::Escape($tokenA) + '|' + [regex]::Escape($tokenB)

Write-Output "[credentials] 1/2 扫描明文初始口令……"
foreach ($f in $files) {
  $rel = $f.FullName.Substring($root.Length).TrimStart('\', '/') -replace '\\', '/'
  $lines = @()
  try { $lines = Get-Content -Path $f.FullName -Encoding UTF8 -ErrorAction Stop } catch { continue }
  for ($i = 0; $i -lt $lines.Count; $i++) {
    $line = [string]$lines[$i]
    if ($line -notmatch $pattern) { continue }
    if ($rel -in @('PRO.md', 'tasks.md', 'checklist.md')) { continue }
    if ($rel -eq 'deploy/init.sql') {
      if ($line -match '^\s*--') { continue }
    }
    Write-Output ("[credentials] 命中：{0}:{1}: {2}" -f $rel, ($i + 1), $line.Trim())
    $fail = 1
  }
}

Write-Output "[credentials] 2/2 扫描前端/门户/文档中的口令字段回显……"
$scanDirs = @('frontend', 'portal', 'docs', 'miniapp')
foreach ($dir in $scanDirs) {
  $full = Join-Path $root $dir
  if (-not (Test-Path $full)) { continue }
  $hits = Get-ChildItem -Path $full -Recurse -File -Include *.vue, *.ts, *.js, *.tsx, *.html, *.md, *.json -ErrorAction SilentlyContinue | Where-Object {
    $_.FullName -notmatch '[\\/](node_modules|dist|unpackage)[\\/]'
  } | Select-String -Pattern '"(password|passwordHash|password_hash)"\s*:' -ErrorAction SilentlyContinue
  if ($hits) {
    $hits | Select-Object -First 10 | ForEach-Object { Write-Output ("[credentials] 疑似口令回显：{0}:{1}: {2}" -f $_.Path, $_.LineNumber, $_.Line.Trim()); $fail = 1 }
  }
}

if ($fail -ne 0) {
  Write-Output '[credentials] 闸门未通过，已阻断发布。'
  exit 1
}
Write-Output '[credentials] 闸门通过：未发现明文凭证回显。'
exit 0
