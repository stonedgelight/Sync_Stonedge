# Sync_Stonedge - recolha de dados do PC e do telemóvel por ADB (só leitura): versões, rede, definições do sistema,
# apps instaladas, política do dispositivo e listener de notificações. Guarda tudo na pasta "resultado", ao lado do script.
param([switch]$NoWait)
$ErrorActionPreference = "Continue"
function Find-Adb {
  $c = (Get-Command adb -ErrorAction SilentlyContinue).Source
  if ($c) { return $c }
  $cands = @("$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe", "C:\platform-tools\adb.exe",
             "C:\adb\adb.exe", "$env:USERPROFILE\platform-tools\adb.exe", "$env:USERPROFILE\scoop\shims\adb.exe")
  return $cands | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
}
# Corre o adb via cmd para evitar os falsos erros "NativeCommandError" do PowerShell 5.1
function Adb { & $script:adb @args 2>&1 | ForEach-Object { "$_" } }

function Wait-Device {
  Write-Host ""
  Write-Host "A procurar o telemovel por USB..."
  $shown = $false
  for ($i = 0; $i -lt 90; $i++) {
    $s = ((Adb get-state) | Out-String).Trim()
    if ($s -eq "device") { Write-Host "Telemovel ligado." -ForegroundColor Green; return $true }
    if ($s -match "unauthorized") {
      Write-Host "No telemovel: aceita 'Permitir depuracao USB' (marca 'Permitir sempre')." -ForegroundColor Yellow
    } elseif (-not $shown) {
      $shown = $true
      Write-Host "O Windows nao ve o telemovel por ADB. Confirma no telemovel:" -ForegroundColor Yellow
      Write-Host "  1. Definicoes > Definicoes adicionais > Opcoes de programador: LIGADO"
      Write-Host "     (se a entrada desapareceu: Definicoes > Acerca do telefone > toca 7x na versao do HyperOS)"
      Write-Host "  2. Nas Opcoes de programador: 'Depuracao USB' LIGADA"
      Write-Host "     e 'Instalar via USB' LIGADA (o Xiaomi exige-a para instalar apps)"
      Write-Host "  3. Ao ligar o cabo, escolhe 'Transferencia de ficheiros' na notificacao USB"
      Write-Host "  4. Aceita o pedido 'Permitir depuracao USB' que aparece no ecra"
      $pnp = Get-PnpDevice -PresentOnly -ErrorAction SilentlyContinue |
             Where-Object { $_.FriendlyName -match "ADB|Android|Xiaomi|Redmi|MTP|Composite ADB" }
      if ($pnp) { Write-Host "  (o Windows ve por USB: $($pnp.FriendlyName -join '; '))" }
      else { Write-Host "  (o Windows nao ve nenhum dispositivo Android por USB: cabo so de carga ou modo 'So carregar'?)" }
      Write-Host "Fico a espera ate 3 minutos..."
    }
    Start-Sleep -Seconds 2
  }
  return $false
}
$out = Join-Path $PSScriptRoot "resultado"
New-Item -ItemType Directory -Force -Path $out | Out-Null
$script:adb = Find-Adb
if (-not $script:adb) { Write-Host "adb nao encontrado"; exit 1 }
if (-not $NoWait) { if (-not (Wait-Device)) { exit 1 } }

& { "ADB: $script:adb"
    "=== windows ==="; (Get-CimInstance Win32_OperatingSystem).Caption; (Get-CimInstance Win32_OperatingSystem).BuildNumber
    "=== rede ==="; Get-NetIPConfiguration | ForEach-Object { "$($_.InterfaceAlias) | $($_.IPv4Address.IPAddress) | gw $($_.IPv4DefaultGateway.NextHop)" }
    Get-NetConnectionProfile | ForEach-Object { "$($_.Name) | $($_.InterfaceAlias) | $($_.NetworkCategory)" }
    "=== usb ==="; Get-PnpDevice -PresentOnly -ErrorAction SilentlyContinue | Where-Object { $_.FriendlyName -match "ADB|Android|Xiaomi|Redmi|MTP" } | ForEach-Object { "$($_.Status) $($_.FriendlyName)" }
} | Out-File "$out\00_ambiente.txt" -Encoding utf8

function A { $file = $args[0]; $rest = $args[1..($args.Count-1)]; Adb @rest | Out-File "$out\$file" -Encoding utf8 }
A "01_devices.txt" devices -l
$props = "ro.product.model ro.product.device ro.product.marketname ro.build.version.release ro.build.version.sdk ro.build.version.security_patch ro.build.version.incremental ro.mi.os.version.name ro.mi.os.version.code ro.mi.os.version.incremental ro.miui.ui.version.name sys.boot.reason persist.sys.boot.reason.history"
A "02_props.txt" shell "for p in $props; do echo `$p=`$(getprop `$p); done"
A "03_dev_settings.txt" shell "echo development_settings_enabled=`$(settings get global development_settings_enabled); echo adb_enabled=`$(settings get global adb_enabled); echo adb_wifi_enabled=`$(settings get global adb_wifi_enabled); uptime"
A "04_settings_historico.txt" shell dumpsys settings
A "05_pacotes_terceiros.txt" shell pm list packages -3
A "06_pacotes_sistema_relevantes.txt" shell "pm list packages -s | grep -iE 'security|cleaner|guard|powerkeeper|mdm|joyose|analytics'"
A "07_device_policy.txt" shell dumpsys device_policy
A "08_rede.txt" shell "ip -4 addr; echo; ip route"
A "09_deviceidle.txt" shell dumpsys deviceidle whitelist
A "10_logs_devsettings.txt" shell "logcat -d -b all | grep -iE 'development_settings|adb_enabled|DevelopmentSettings' | tail -n 200"
A "11_listener_atual.txt" shell settings get secure enabled_notification_listeners
Write-Host "Diagnostico guardado em $out" -ForegroundColor Green
