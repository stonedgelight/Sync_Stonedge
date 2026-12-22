# Sync_Stonedge - segundo diagnóstico de rede com VPN (só leitura): Wi-Fi atual, tabela ARP, ping ao gateway,
# portas TCP no gateway (80, 443, 53 e a do serviço) e definições de kill switch, rede local e split tunneling da VPN.
# O valor por omissão é o da Proton VPN. Para outra VPN: -PastaVpn (pasta com os .json de definições).
param(
  [string]$Interface = "Wi-Fi",
  [int]$Porta = 47800,
  [string[]]$PastaVpn = @("$env:LOCALAPPDATA\Proton\Proton VPN\Storage")
)
$ErrorActionPreference = "Continue"
$out = Join-Path $PSScriptRoot "rede_vpn2.txt"
$L = New-Object System.Collections.Generic.List[string]
function Nota($t) { $L.Add([string]$t); Write-Host $t }
function Bloco($titulo, [scriptblock]$sb) { Nota ""; Nota "=== $titulo"; try { (& $sb | Out-String -Width 220).TrimEnd() -split "`r?`n" | ForEach-Object { Nota $_ } } catch { Nota "ERRO: $_" } }
Nota "Diagnostico 2 $(Get-Date -Format s)"
Bloco "Wi-Fi atual" { netsh wlan show interfaces }
Bloco "Tabela ARP do Wi-Fi" { arp -a -N (Get-NetIPAddress -InterfaceAlias $Interface -AddressFamily IPv4).IPAddress }
$gw = (Get-NetIPConfiguration -InterfaceAlias $Interface).IPv4DefaultGateway.NextHop
Bloco "Ping ao gateway (5x)" { Test-Connection $gw -Count 5 -ErrorAction SilentlyContinue | Select-Object Address, ResponseTime, StatusCode }
foreach ($p in 80, 443, 53, $Porta) {
  $t = New-Object Net.Sockets.TcpClient; $ok = $false
  try { $ok = $t.ConnectAsync($gw, $p).Wait(3000) -and $t.Connected } catch {}
  $t.Close(); Nota "TCP $gw`:$p -> $ok"
}
# Só se escrevem os campos desta lista (kill switch, rede local, split tunneling). O resto das definições fica de fora.
$permitidos = "KillSwitch|SplitTunnel|LocalAreaNetwork|Lan(?![a-z])"
foreach ($f in Get-ChildItem $PastaVpn -Filter *.json -ErrorAction SilentlyContinue) {
  Nota ""; Nota "=== Definicoes $($f.Name) (so kill switch, rede local e split tunneling)"
  $j = Get-Content $f.FullName -Raw | ConvertFrom-Json
  foreach ($p in $j.PSObject.Properties) {
    $v = [string]$p.Value
    if ($p.Name -match "Token|Password|Key|Secret|Certificate|Auth|Email|Username|Session") { continue }
    if ($p.Name -cnotmatch $permitidos) { continue }
    Nota ("  {0} = {1}" -f $p.Name, $v.Substring(0, [Math]::Min(600, $v.Length)))
  }
}
$L | Out-File $out -Encoding utf8
Nota ""; Nota "Guardado em $out"
Read-Host "Enter para fechar"
