# Sync_Stonedge - verifica a versão instalada e a ligação (só leitura): data e tamanho do executável, processos
# a correr e hora de arranque, últimas 15 linhas do registo. Guarda em verificar_sync.txt, ao lado do script.
$out = Join-Path $PSScriptRoot "verificar_sync.txt"
$exe = Join-Path $env:LOCALAPPDATA "Programs\Sync_Stonedge\Sync_Stonedge.exe"
$r = @("Verificacao $(Get-Date -Format s)")
$r += "exe: $((Get-Item $exe).LastWriteTime)  $((Get-Item $exe).Length) bytes"
$r += "processos: " + ((Get-Process Sync_Stonedge -ErrorAction SilentlyContinue | ForEach-Object { "$($_.Id)@$($_.StartTime)" }) -join ", ")
$r += Get-Content (Join-Path $env:APPDATA "Sync_Stonedge\sync_stonedge.log") -Tail 15 -Encoding UTF8
$r | Out-File $out -Encoding utf8
