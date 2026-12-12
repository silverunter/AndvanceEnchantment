param(
 [Parameter(Mandatory)][string]$Candidate,
 [Parameter(Mandatory)][ValidatePattern('^[A-Fa-f0-9]{64}$')][string]$ExpectedSha256
)
$ErrorActionPreference='Stop'
$root=(Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..\..\..')).Path
$cache=(Resolve-Path -LiteralPath 'E:\Dot-DevCache\temp').Path
$fixture=Join-Path $cache 'r15-baseline-319d5b896f184670b88c0491156208d2'
$paper=Join-Path $fixture 'paper-1.21.4-232.jar'
$base=Join-Path $root '.test\r7-paper-isolated-20261204\instances\qa-6fe975995e'
$jar=(Resolve-Path -LiteralPath $Candidate).Path
if ([IO.Path]::GetDirectoryName($jar) -ine (Join-Path $root 'SilverEnchantments\target')) {throw 'Expected an isolated target candidate'}
if ((Get-FileHash -LiteralPath $jar).Hash -ne $ExpectedSha256 -or
    (Get-FileHash -LiteralPath $paper).Hash -ne '5EE4F542F628A14C644410B08C94EA42E772EF4D29FE92973636B6813D4EAFFC' -or
    (Get-FileHash -LiteralPath (Join-Path $fixture 'cache\mojang_1.21.4.jar')).Hash -ne '1066970B09E9C671844572291C4A871CC1AC2B85838BF7004FA0E778E10F1358'){
  throw 'Candidate, Paper or Vanilla SHA check failed'
}
$eula=Join-Path $base 'eula.txt'
if (([IO.File]::ReadAllText($eula)).Trim() -ne 'eula=true'){throw 'Accepted fixture EULA missing'}
$work=Join-Path $cache ('r10-bridge-smoke-'+[guid]::NewGuid().ToString('N'))
$bridgeClasses=Join-Path $work 'bridge'
$probeClasses=Join-Path $work 'probe'
[void][IO.Directory]::CreateDirectory($bridgeClasses)
[void][IO.Directory]::CreateDirectory($probeClasses)
$env:TMP=$work; $env:TEMP=$work
$jdk='C:\Program Files\Java\jdk-24'
Write-Output "R10_SMOKE_WORK=$work"
$cp=(@($jar,(Join-Path $base 'versions\1.21.4\paper-1.21.4.jar'))+@(Get-ChildItem -LiteralPath (Join-Path $base 'libraries') -Recurse -File -Filter '*.jar' | ForEach-Object FullName)) -join ';'
$opts=@('-J-XX:-UsePerfData',"-J-Djava.io.tmpdir=$work","-J-Duser.home=$work\home")
& "$jdk\bin\javac.exe" @opts --release 21 -encoding UTF-8 -cp $cp -d $bridgeClasses (Join-Path $PSScriptRoot 'OptionalBridge.java')
if ($LASTEXITCODE -ne 0) {throw 'Bridge compilation failed'}
[IO.File]::Copy((Join-Path $PSScriptRoot 'plugin.yml'),(Join-Path $bridgeClasses 'plugin.yml'),$false)
& "$jdk\bin\jar.exe" @opts cf (Join-Path $work 'Bridge.jar') -C $bridgeClasses .
if ($LASTEXITCODE -ne 0) {throw 'Bridge packaging failed'}
$src=@"
package example.silverbridge.test;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
public final class Smoke extends JavaPlugin {
  public void onEnable() {
    Bukkit.getScheduler().runTask(this, () -> {
      try {
        var bridge=Bukkit.getPluginManager().getPlugin("SilverEnchantmentsOptionalBridgeExample");
        if (!(bridge instanceof JavaPlugin instance) || !instance.isEnabled()
            || !instance.getCommand("sebridge").execute(Bukkit.getConsoleSender(),"sebridge",new String[0])) {
          throw new AssertionError("bridge command missing or inactive");
        }
        getLogger().info("R10_BRIDGE_COMMAND_COMPLETE");
      } catch(Throwable e) {
        getLogger().log(java.util.logging.Level.SEVERE,"R10_BRIDGE_FAIL",e);
      } finally { Bukkit.shutdown(); }
    });
  }
}
"@
$srcPath=Join-Path $work 'Smoke.java'
[IO.File]::WriteAllText($srcPath,$src,[Text.UTF8Encoding]::new($false))
[IO.File]::WriteAllLines((Join-Path $probeClasses 'plugin.yml'),@('name: SilverBridgeSmoke',"version: '1.0.0'",'main: example.silverbridge.test.Smoke',"api-version: '1.21.4'",'depend: [SilverEnchantmentsOptionalBridgeExample]'),[Text.UTF8Encoding]::new($false))
& "$jdk\bin\javac.exe" @opts --release 21 -encoding UTF-8 -cp $cp -d $probeClasses $srcPath
if ($LASTEXITCODE -ne 0) {throw 'Probe compilation failed'}
& "$jdk\bin\jar.exe" @opts cf (Join-Path $work 'Smoke.jar') -C $probeClasses .
if ($LASTEXITCODE -ne 0) {throw 'Probe packaging failed'}
$port=25784
foreach($mode in 'without','with'){
 if(Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue){throw 'Loopback port in use'}
 $server=Join-Path $work $mode
 $plugins=Join-Path $server 'plugins'
 [void][IO.Directory]::CreateDirectory($plugins)
 foreach($sub in 'libraries','versions','cache'){Copy-Item -LiteralPath (Join-Path $fixture $sub) -Destination $server -Recurse}
 [IO.File]::Copy($eula,(Join-Path $server 'eula.txt'),$false)
 [IO.File]::Copy((Join-Path $work 'Bridge.jar'),(Join-Path $plugins 'Bridge.jar'),$false)
 [IO.File]::Copy((Join-Path $work 'Smoke.jar'),(Join-Path $plugins 'Smoke.jar'),$false)
 if($mode -eq 'with'){[IO.File]::Copy($jar,(Join-Path $plugins 'SilverEnchantments.jar'),$false)}
 [IO.File]::WriteAllLines((Join-Path $server 'server.properties'),@('server-ip=127.0.0.1',"server-port=$port",'online-mode=true','white-list=true','enable-query=false','enable-rcon=false','view-distance=3','simulation-distance=3','generate-structures=false'),[Text.UTF8Encoding]::new($false))
 $out=Join-Path $server 'stdout.log'
 $p=Start-Process -FilePath "$jdk\bin\java.exe" -ArgumentList @('-Xms512M','-Xmx1G','-XX:-UsePerfData',"-Djava.io.tmpdir=$work","-Duser.home=$work\home",'-jar',$paper,'--nogui') -WorkingDirectory $server -RedirectStandardOutput $out -RedirectStandardError (Join-Path $server 'stderr.log') -WindowStyle Hidden -PassThru
 $handle=$p.Handle
 try{
  if(!$p.WaitForExit(150000)){throw 'Isolated bridge smoke timed out'}
  $want=if($mode -eq 'with'){'SilverEnchantments active: 80 definitions; life_steal present=true; signal registered=true'}else{'SilverEnchantments not active; optional integration skipped.'}
  if($p.ExitCode -ne 0 -or !(Select-String -LiteralPath $out -SimpleMatch $want -Quiet) -or
     !(Select-String -LiteralPath $out -SimpleMatch 'R10_BRIDGE_COMMAND_COMPLETE' -Quiet) -or
     (Select-String -LiteralPath $out -SimpleMatch 'R10_BRIDGE_FAIL' -Quiet)){throw "Bridge smoke failed: $mode ($out)"}
  "R10_BRIDGE_PASS $mode - $want"
 }finally{
  if(!$p.HasExited){$p.Kill();$p.WaitForExit()}
  $p.Dispose()
 }
}