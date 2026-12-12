param([string]$Jar)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
if (-not $Jar) { $Jar = Join-Path $PSScriptRoot '..\SilverEnchantments\target\release-candidate\SilverEnchantments-2.2.0.jar' }
$resolved = (Get-Item -LiteralPath $Jar).FullName
$hash = (Get-FileHash -LiteralPath $resolved -Algorithm SHA256).Hash
if ($hash -cne 'EBED63D88F35F942F4D9D23D76F7BD78DEA8F7D3BD13A9B86B71A67345853D3F') { throw "Candidate SHA-256 mismatch: $resolved ($hash)" }

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead($resolved)
function Read-Entry([string]$Name) {
    $entry = @($zip.Entries | Where-Object FullName -CEQ $Name)
    if ($entry.Count -ne 1) { throw "Expected exactly one archive entry: $Name" }
    $reader = [IO.StreamReader]::new($entry[0].Open())
    try { $reader.ReadToEnd() } finally { $reader.Dispose() }
}
try {
    $plugin = Read-Entry 'plugin.yml'
    if ($plugin -cnotmatch '(?m)^name: SilverEnchantments\s*$') { throw 'Unexpected plugin name' }
    if ($plugin -cnotmatch "(?m)^version: '2\.2\.0'\s*$") { throw 'Unexpected plugin version' }
    foreach ($name in @('config.yml','messages.yml','rarities.yml')) { $null = Read-Entry $name }
    $units = @($zip.Entries | Where-Object FullName -CMatch '^enchants/[a-z0-9_]+\.yml$')
    if ($units.Count -ne 80 -or @($units.FullName | Sort-Object -Unique).Count -ne 80) {
        throw 'Candidate must contain 80 distinct bundled enchantment YAML files'
    }
} finally {
    $zip.Dispose()
}
[pscustomobject]@{ Plugin = 'SilverEnchantments'; Version = '2.2.0'; Jar = $resolved; SHA256 = $hash; Check = '80 bundled enchantment files; expected plugin metadata' }

