$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force .tools | Out-Null
$zip = '.tools/mysql.zip'
if (!(Test-Path $zip)) {
  $ProgressPreference='SilentlyContinue'
  Invoke-WebRequest -UseBasicParsing 'https://cdn.mysql.com/archives/mysql-8.4/mysql-8.4.6-winx64.zip' -OutFile $zip
}
if ((Get-FileHash $zip).Hash -ne 'B6C152F9F3AAA7294EB47DB698E47974D37B261BF3CAB4F90DC1243BB5ECD204') {throw 'Unexpected MySQL archive checksum'}
tar.exe -xf $zip -C .tools
if ($LASTEXITCODE) {throw 'Cannot unpack MySQL'}

