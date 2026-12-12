<#
.SYNOPSIS
    检查 mods 目录里损坏的 jar（0 字节 / 截断 / 其实是网页），可选隔离到子目录。

.DESCRIPTION
    针对 "java.util.zip.ZipException: zip file is empty" 这类启动前崩溃：
    Fabric Loader 扫描 jar 时只要有一个坏文件，整个 Mod discovery 就失败，
    启动器通常误报为「Mod 互不兼容」。

    本脚本只做三件事：读文件头、尝试打开 ZIP、报告/隔离坏文件。
    不会联网，不会删除文件（-Fix 是移动到 _broken-<时间> 子目录，可手动恢复）。

.PARAMETER ModsPath
    mods 目录。默认：<本脚本上级>\run\mods（开发环境）；不存在时会报错让你手动指定。

.PARAMETER Fix
    把坏 jar 移动到 <ModsPath>\_broken-yyyyMMdd-HHmmss\ ，而不是只报告。

.EXAMPLE
    pwsh -File tools\check_mods_jar.ps1 -ModsPath "E:\Ricordrailexpress A0.0.1\.minecraft\versions\瑞科德列车2.0\mods"

.EXAMPLE
    pwsh -File tools\check_mods_jar.ps1 -ModsPath "...\mods" -Fix
#>
[CmdletBinding()]
param(
    [string]$ModsPath = (Join-Path (Split-Path -Parent $PSScriptRoot) 'run\mods'),
    [switch]$Fix
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

if (-not (Test-Path -LiteralPath $ModsPath -PathType Container)) {
    Write-Host "找不到 mods 目录：$ModsPath" -ForegroundColor Red
    Write-Host "请用 -ModsPath '<你的 mods 目录>' 指定。" -ForegroundColor Yellow
    exit 2
}

$ModsPath = (Resolve-Path -LiteralPath $ModsPath).Path
Write-Host "扫描：$ModsPath" -ForegroundColor Cyan

$jars = @(Get-ChildItem -LiteralPath $ModsPath -Filter '*.jar' -File | Sort-Object Name)
if ($jars.Count -eq 0) {
    Write-Host '目录里没有 .jar 文件。' -ForegroundColor Yellow
    exit 0
}

$bad = New-Object System.Collections.Generic.List[object]

foreach ($jar in $jars) {
    $reason = $null
    $entries = -1
    if ($jar.Length -ge 1MB) { $sizeText = '{0:N1} MB' -f ($jar.Length / 1MB) }
    elseif ($jar.Length -ge 1KB) { $sizeText = '{0:N0} KB' -f ($jar.Length / 1KB) }
    else { $sizeText = "$($jar.Length) 字节" }

    if ($jar.Length -eq 0) {
        $reason = '空文件（下载被中断 / 写入失败）'
    }
    else {
        # ZIP 本地文件头必须以 'PK' 开头；否则多半是镜像返回的 HTML / 纯文本错误页
        $head = New-Object byte[] 4
        $fs = [System.IO.File]::OpenRead($jar.FullName)
        try { $null = $fs.Read($head, 0, 4) } finally { $fs.Dispose() }
        if (-not ($head[0] -eq 0x50 -and $head[1] -eq 0x4B)) {
            $reason = '不是 ZIP（文件头不是 PK，多半是错误页/不完整下载）'
        }
        else {
            try {
                $zip = [System.IO.Compression.ZipFile]::OpenRead($jar.FullName)
                try { $entries = $zip.Entries.Count } finally { $zip.Dispose() }
                if ($entries -eq 0) { $reason = 'ZIP 为空（0 个条目）' }
            }
            catch {
                $reason = "ZIP 损坏：$($_.Exception.Message)"
            }
        }
    }

    if ($reason) {
        $bad.Add([pscustomobject]@{ Name = $jar.Name; Size = $jar.Length; Reason = $reason; FullName = $jar.FullName })
        Write-Host ("[坏] {0}  ({1})  {2}" -f $jar.Name, $sizeText, $reason) -ForegroundColor Red
    }
    else {
        Write-Host ("[OK] {0}  ({1}, {2} 个条目)" -f $jar.Name, $sizeText, $entries) -ForegroundColor DarkGray
    }
}

# 同名 mod 重复检查：v4/v5 的 mod id 都是 automodpack，同时启用会报重复 mod id
$am = @($jars | Where-Object { $_.Name -like 'automodpack*' })
if ($am.Count -gt 1) {
    Write-Host ''
    Write-Host "警告：mods 里有 $($am.Count) 个 automodpack jar，同时启用会报重复 mod id：" -ForegroundColor Yellow
    $am | ForEach-Object { Write-Host "  - $($_.Name)" -ForegroundColor Yellow }
    Write-Host '  只留要测的那一个（升 v5 就删掉 4.0.5）。' -ForegroundColor Yellow
}

Write-Host ''
if ($bad.Count -eq 0) {
    Write-Host "完成：$($jars.Count) 个 jar 全部可读。" -ForegroundColor Green
    exit 0
}

Write-Host "发现 $($bad.Count) 个坏 jar。" -ForegroundColor Red

if (-not $Fix) {
    Write-Host '加 -Fix 可把它们移到 _broken-<时间> 子目录（不删除，可恢复）。' -ForegroundColor Yellow
    exit 1
}

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$quarantine = Join-Path $ModsPath "_broken-$stamp"
$null = New-Item -ItemType Directory -Path $quarantine -Force
foreach ($b in $bad) {
    Move-Item -LiteralPath $b.FullName -Destination (Join-Path $quarantine $b.Name) -Force
    Write-Host ("已隔离：{0} -> {1}" -f $b.Name, $quarantine) -ForegroundColor Green
}
Write-Host ''
Write-Host "坏 jar 已移到：$quarantine" -ForegroundColor Cyan
Write-Host '重新下载这些 jar 后放回 mods，再跑一次本脚本确认全部 OK。' -ForegroundColor Cyan
exit 0
