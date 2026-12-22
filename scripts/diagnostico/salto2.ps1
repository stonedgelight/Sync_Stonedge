# Sync_Stonedge - procura o telemóvel atrás de um repetidor (só leitura): pings com TTL 1, 2 e 3 pela placa Wi-Fi
# para um endereço privado inexistente, e teste à porta do serviço nos endereços que respondem e no último IP guardado.
param(
  [string]$Interface = "Wi-Fi",
  [int]$Porta = 47800,
  [string]$Sonda = "10.255.255.254"
)
$out = Join-Path $PSScriptRoot "salto2.txt"
$L = New-Object System.Collections.Generic.List[string]
function Nota($t) { $L.Add([string]$t); Write-Host $t }
$c = Get-NetIPConfiguration -InterfaceAlias $Interface
$src = $c.IPv4Address.IPAddress; $gw = $c.IPv4DefaultGateway.NextHop
Nota "Wi-Fi $src gw $gw  $(Get-Date -Format s)"
foreach ($ttl in 1, 2, 3) {
  Nota "--- ping -S $src -i $ttl $Sonda"
  (ping -n 1 -w 1500 -i $ttl -S $src $Sonda) | ForEach-Object { Nota $_ }
}
$cfg = Get-Content (Join-Path $env:APPDATA "Sync_Stonedge\config.json") -Raw | ConvertFrom-Json
Nota "host guardado no Sync: $($cfg.host)"
$ips = @()
foreach ($linha in $L) { foreach ($m in [regex]::Matches($linha, '\b(\d{1,3}\.){3}\d{1,3}\b')) { $ips += $m.Value } }
$cand = @($ips | Where-Object { $_ -ne $src -and $_ -ne $gw -and $_ -ne $Sonda } | Select-Object -Unique)
$cand += $cfg.host
foreach ($h in ($cand | Select-Object -Unique)) {
  $t = New-Object Net.Sockets.TcpClient; $ok = $false
  try { $ok = $t.ConnectAsync($h, $Porta).Wait(3000) -and $t.Connected } catch {}
  $t.Close(); Nota "TCP $h`:$Porta -> $ok"
}
$log = Join-Path $env:APPDATA "Sync_Stonedge\sync_stonedge.log"
Nota "--- registo Sync (ultimas 12)"; Get-Content $log -Tail 12 -Encoding UTF8 | ForEach-Object { Nota $_ }
$L | Out-File $out -Encoding utf8
Start-Sleep -Seconds 2
