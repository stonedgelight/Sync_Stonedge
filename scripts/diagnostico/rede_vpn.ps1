# Sync_Stonedge - diagnóstico de rede com VPN (só leitura): adaptadores, rotas, métricas, ping e porta do
# serviço no telemóvel (o gateway do Wi-Fi), registo da app e definições de kill switch e rede local da VPN.
# Os valores por omissão são os da Proton VPN. Para outra VPN: -ProcessosVpn (processos) e -PastaVpn (pastas de definições).
param(
  [int]$Porta = 47800,
  [string[]]$ProcessosVpn = @("ProtonVPN*", "ProtonVPNService*"),
  [string[]]$PastaVpn = @("$env:LOCALAPPDATA\Proton", "$env:LOCALAPPDATA\ProtonVPN", "$env:APPDATA\Proton", "$env:ProgramData\Proton", "$env:ProgramData\ProtonVPN")
)
$ErrorActionPreference = "Continue"
$out = Join-Path $PSScriptRoot "rede_vpn.txt"
$L = New-Object System.Collections.Generic.List[string]
function Nota($t) { $L.Add([string]$t); Write-Host $t }
function Bloco($titulo, [scriptblock]$sb) { Nota ""; Nota "=== $titulo"; try { (& $sb | Out-String -Width 220).TrimEnd() -split "`r?`n" | ForEach-Object { Nota $_ } } catch { Nota "ERRO: $_" } }

Nota "Diagnostico $(Get-Date -Format s)"
Bloco "Processos" { Get-Process (@("Sync_Stonedge") + $ProcessosVpn) -ErrorAction SilentlyContinue | Select-Object Name, Id, StartTime }
Bloco "Adaptadores" { Get-NetAdapter | Select-Object Name, InterfaceDescription, Status, ifIndex | Sort-Object Status }
Bloco "IPs e gateways" { Get-NetIPConfiguration | ForEach-Object { "{0} | {1} | gw {2} | if {3}" -f $_.InterfaceAlias, ($_.IPv4Address.IPAddress -join ","), ($_.IPv4DefaultGateway.NextHop -join ","), $_.InterfaceIndex } }
Bloco "Perfis de rede" { Get-NetConnectionProfile | Select-Object Name, InterfaceAlias, NetworkCategory }
Bloco "Rotas IPv4 (route print -4)" { route print -4 }
Bloco "Metricas" { Get-NetIPInterface -AddressFamily IPv4 | Where-Object ConnectionState -eq Connected | Select-Object InterfaceAlias, InterfaceMetric, AutomaticMetric }

$wifi = Get-NetIPConfiguration | Where-Object { $_.InterfaceAlias -match "Wi-?Fi|WLAN" -and $_.IPv4DefaultGateway } | Select-Object -First 1
$phone = if ($wifi) { $wifi.IPv4DefaultGateway.NextHop } else { $null }
$cfg = Join-Path $env:APPDATA "Sync_Stonedge\config.json"
if (Test-Path $cfg) { $c = Get-Content $cfg -Raw | ConvertFrom-Json; Nota ""; Nota "=== config.json: host guardado = $($c.host) ; porta = $($c.port) ; emparelhado = $([bool]$c.token)" }
Nota ""; Nota "=== Telemovel provavel (gateway do Wi-Fi): $phone"
if ($phone) {
  Bloco "Rota usada para o telemovel" { Find-NetRoute -RemoteIPAddress $phone | Select-Object -Last 1 InterfaceAlias, NextHop, DestinationPrefix }
  Bloco "Ping ao telemovel" { Test-Connection $phone -Count 2 -ErrorAction SilentlyContinue | Select-Object Address, ResponseTime, StatusCode }
  Bloco "Porta $Porta no telemovel" { Test-NetConnection $phone -Port $Porta -WarningAction SilentlyContinue | Select-Object RemoteAddress, InterfaceAlias, SourceAddress, TcpTestSucceeded }
}
Bloco "Gateways que a app tenta (route print 0.0.0.0)" { route print -4 0.0.0.0 }
Bloco "API local" { $a = Join-Path $env:APPDATA "Sync_Stonedge\api.json"; if (Test-Path $a) { Get-Content $a | ConvertFrom-Json | Select-Object port, pid, api_version } else { "api.json nao existe" } }
$log = Join-Path $env:APPDATA "Sync_Stonedge\sync_stonedge.log"
Bloco "Registo do Sync_Stonedge (ultimas 60 linhas)" { Get-Content $log -Tail 60 -Encoding UTF8 }
$pv = @()
foreach ($d in $PastaVpn) {
  $pv += Get-ChildItem $d -Recurse -Include *.json, *.config -ErrorAction SilentlyContinue | Where-Object { $_.Length -lt 300000 }
}
Bloco "Ficheiros de definicoes da VPN" { $pv | Select-Object -First 15 FullName, Length, LastWriteTime }
foreach ($f in $pv) {
  $raw = Get-Content $f.FullName -Raw -ErrorAction SilentlyContinue
  if (-not $raw) { continue }
  $hits = [regex]::Matches($raw, '"?(KillSwitch[A-Za-z]*|IsLocalAreaNetworkAccessEnabled|LocalAreaNetwork[A-Za-z]*|SplitTunnel[A-Za-z]*|AllowLan[A-Za-z]*|IsLanAllowed|Lan[A-Za-z]*)"?\s*[:=]\s*("[^"]*"|true|false|True|False|\d+|\[[^\]]*\])')
  foreach ($h in $hits) { Nota ("  {0}: {1}" -f $f.Name, $h.Value) }
}
$L | Out-File $out -Encoding utf8
Nota ""; Nota "Guardado em $out"
Read-Host "Enter para fechar"
