# Sync_Stonedge - redes Wi-Fi (só leitura): rede a que o PC está ligado, perfis guardados, redes visíveis e
# IP e gateway da placa Wi-Fi. Serve para saber se o PC está no hotspot do telemóvel ou num repetidor.
param([string]$Interface = "Wi-Fi")
$out = Join-Path $PSScriptRoot "redes_wifi.txt"
$L = New-Object System.Collections.Generic.List[string]
function Nota($t) { $L.Add([string]$t); Write-Host $t }
Nota "Leitura $(Get-Date -Format s)"
Nota "=== Ligacao atual"; (netsh wlan show interfaces) | ForEach-Object { Nota $_ }
Nota "=== Perfis guardados (ordem atual)"; (netsh wlan show profiles) | ForEach-Object { Nota $_ }
Nota "=== Redes visiveis"; (netsh wlan show networks mode=bssid) | ForEach-Object { Nota $_ }
Nota "=== IP/gateway Wi-Fi"; Get-NetIPConfiguration -InterfaceAlias $Interface -ErrorAction SilentlyContinue | ForEach-Object { Nota ("{0} gw {1}" -f ($_.IPv4Address.IPAddress -join ","), ($_.IPv4DefaultGateway.NextHop -join ",")) }
$L | Out-File $out -Encoding utf8
Nota "Guardado em $out"
Start-Sleep -Seconds 3
