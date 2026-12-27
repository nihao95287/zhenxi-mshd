param([switch]$Stop)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$bin = Join-Path $PSScriptRoot '.tools\mysql-8.4.6-winx64\bin'
$db = Join-Path $PSScriptRoot 'data\mysql'
$cfg = Join-Path $PSScriptRoot 'data\local.properties'
$admin = Join-Path $PSScriptRoot 'data\admin.cnf'
$init = Join-Path $PSScriptRoot 'data\init.sql'
function New-LocalPassword {
  $bytes = New-Object byte[] 24
  [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
  return [BitConverter]::ToString($bytes).Replace('-','')
}
if(!(Test-Path "$bin\mysqld.exe")){& "$PSScriptRoot\setup-mysql.ps1"}
if($Stop){
  & "$bin\mysqladmin.exe" "--defaults-file=$admin" shutdown
  exit $LASTEXITCODE
}
if(!(Test-Path $db)){
  New-Item -ItemType Directory -Path $db -Force | Out-Null
  $rootPwd = New-LocalPassword
  $appPwd = New-LocalPassword
  $testPwd = New-LocalPassword
  @("[client]","user=root","password=$rootPwd","host=127.0.0.1","port=33306","protocol=TCP") | Set-Content $admin -Encoding ascii
  @("spring.datasource.username=zxapp","spring.datasource.password=$appPwd") | Set-Content $cfg -Encoding ascii
  @("spring.datasource.username=zxtest","spring.datasource.password=$testPwd") | Set-Content data/test.properties -Encoding ascii
  @(
    "ALTER USER 'root'@'localhost' IDENTIFIED BY '$rootPwd';",
    "CREATE DATABASE zhenxi CHARACTER SET utf8mb4 COLLATE utf8mb4_bin;",
    "CREATE USER 'zxapp'@'127.0.0.1' IDENTIFIED BY '$appPwd';",
    "GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, REFERENCES ON zhenxi.* TO 'zxapp'@'127.0.0.1';",
    "CREATE USER 'zxtest'@'127.0.0.1' IDENTIFIED BY '$testPwd';",
    "GRANT ALL ON zxtest.* TO 'zxtest'@'127.0.0.1';",
    "GRANT ALL ON zxui.* TO 'zxtest'@'127.0.0.1';"
  ) | Set-Content $init -Encoding ascii
  & "$bin\mysqld.exe" --no-defaults "--datadir=$db" --initialize-insecure --console
  if($LASTEXITCODE){throw 'MySQL initialization failed'}
}
function Test-LocalMysql {
  & "$bin\mysql.exe" "--defaults-file=$admin" -N -e "SELECT 1" 2>$null | Out-Null
  return ($LASTEXITCODE -eq 0)
}
$running = Get-Process mysqld -ErrorAction SilentlyContinue | Where-Object {$_.Path -eq "$bin\mysqld.exe"}
if(!$running){
  $options = @('--no-defaults',"--datadir=""$db""",'--port=33306','--bind-address=127.0.0.1','--mysqlx=OFF','--max-allowed-packet=128M','--log-error=mysql.log')
  if(Test-Path $init){$options += "--init-file=""$init"""}
  $p=Start-Process "$bin\mysqld.exe" -ArgumentList $options -WindowStyle Hidden -PassThru
}
for($i=0;$i -lt 60;$i++){
  Start-Sleep -Milliseconds 500
  if($p -and $p.HasExited){throw 'Check data/mysql/mysql.log'}
  try{if(Test-LocalMysql){
    if(Test-Path $init){Remove-Item -LiteralPath $init}
    Write-Output 'MySQL ready on 127.0.0.1:33306'
    return
  }}catch{}
}
throw 'MySQL not ready'


