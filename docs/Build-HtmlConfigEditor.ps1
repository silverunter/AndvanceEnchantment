$ErrorActionPreference='Stop'
$root=(Resolve-Path "$PSScriptRoot\..").Path
$utf=[Text.UTF8Encoding]::new($false)
$template=[IO.File]::ReadAllText("$PSScriptRoot\html-config-workbench.template.html",$utf)
$files=[ordered]@{}
if(Test-Path "$root\SilverEnchantments\pom.xml"){
 $module="$root\SilverEnchantments"
 $project='silver-enchantments';$name='enchantments.html';$title='SilverEnchantments 附魔配置';$accent='#bfa4fa'
 $intro='内置附魔目录 · 搜索、修改、导入已有配置。启用 HTML 后，插件以该文件中的附魔目录为准。'
 Get-ChildItem -LiteralPath "$module\src\main\resources\enchants" -File -Filter '*.yml' | Sort-Object Name | % {$files[$_.Name]=[IO.File]::ReadAllText($_.FullName,$utf)}
}else{
 $module=$root
 $project='silver-ancient';$name='ancient.html';$title='Silver Ancient 古城配置';$accent='#80e0c6'
 $intro='离线管理远古之城核心玩法 · 觉醒、随机事件、遗物掉率和动态区域。'
 $files['ancient.yml']=[IO.File]::ReadAllText("$module\src\main\resources\ancient.yml",$utf)
}
if(!$files.Count){throw 'No source settings found'}
$out=Join-Path $module 'target'
[void][IO.Directory]::CreateDirectory($out)
$data=[ordered]@{project=$project;version=1;files=$files}
$json=($data | ConvertTo-Json -Depth 4 -Compress).Replace('<','\u003c').Replace('>','\u003e').Replace('&','\u0026')
$html=$template.Replace('@@TITLE@@',$title).Replace('@@ACCENT@@',$accent).Replace('@@INTRO@@',$intro).Replace('@@DATA@@',$json)
[IO.File]::WriteAllText("$module\src\main\resources\$name",$html,$utf)
[IO.File]::WriteAllText("$out\$name",$html,$utf)
Get-Item -LiteralPath "$out\$name"