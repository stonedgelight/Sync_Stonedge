# Alterações

Formato: data, versão, o que mudou, ficheiros e impacto noutros projetos.
As entradas marcadas **[integração]** afetam o Motor comercial e estão também em
`CHANGELOG-integracao.md` desse projeto.

## Gestor Wi-Fi Android · 2026-12-22 · Pesquisas espaçadas quando há internet

- A app pesquisava redes de 30 em 30 s em todas as situações. Numa TV a ver vídeo, cada pesquisa (3 a 5 s) dava
  picos de latência de 100 a 220 ms. Passa a pesquisar de 10 em 10 min na rede de maior prioridade com internet e
  de 2 em 2 min numa rede de menor prioridade; mantém os 30 s quando está à procura de rede ou a confirmar uma melhor.
- Testes do motor: 6 cenários novos (14 a 19), com pesquisas simuladas como no Android. Os 13 anteriores não mudam.
- Ficheiros: `android/wifi/src/main/java/pt/andrecarmo/gestorwifi/Motor.java`, `tools/wifi_teste/MotorTeste.java`,
  `docs/GESTOR_WIFI_ANDROID.md`.
- Sem impacto na app Sync_Stonedge nem no Motor comercial.

## Sem versão nova · 2026-12-22 · Nomes de rede de exemplo e documentação

- Gestor Wi-Fi: os testes do motor e um comentário em `Rede.java` passam a usar nomes de rede de
  exemplo (`Rede-Principal`, `Rede-Principal_5G`, `Rede-Hotspot`, `Rede-Reserva`, `Rede-Externa`).
  Os 13 cenários são os mesmos e dão os mesmos resultados.
- A app não tem nomes de rede no código. Recebe a lista do instalador do PC (`redes.json`) ou da
  própria janela e guarda-a no aparelho. O APK não muda.
- O documento de integração com o Motor comercial sai deste repositório. O README e o início de
  `desktop/sync_stonedge/localapi.py` ficam com o resumo da API local (endereços, campos e
  cabeçalho `X-Sync-Token`).
- Ficheiros: `tools/wifi_teste/MotorTeste.java`,
  `android/wifi/src/main/java/pt/andrecarmo/gestorwifi/Rede.java`,
  `docs/` (documento de integração retirado), `README.md`, `desktop/sync_stonedge/localapi.py`.
- Nas apps só mudam comentários. A API local e o protocolo ficam iguais. Sem impacto no Motor
  comercial.

## Sem versão nova · 2026-12-22 · Scripts de diagnóstico e resolução de problemas

- Scripts de diagnóstico só de leitura para Windows em `scripts/diagnostico`: `recolha_adb`
  (PC e telemóvel por ADB), `rede_vpn` e `rede_vpn2` (rede com VPN e porta 47800), `verificar_sync`
  (versão instalada, processos e registo), `redes_wifi` e `salto2` (telemóvel atrás de um repetidor).
- README: nova secção «Resolução de problemas» (VPN com kill switch, endereço do hotspot que muda,
  telemóvel atrás de um repetidor, arranque com o Windows).
- `.gitignore`: as saídas dos scripts (`*.txt` e a pasta `resultado`) ficam fora do repositório.
- Ficheiros: `scripts/diagnostico/` (novo), `README.md`, `.gitignore`.
- Sem alterações ao código das apps. Sem impacto no Motor comercial.

## Gestor Wi-Fi Android 0.1 · 2026-12-18 · Nova app

- Nova app Android (`android/wifi`, pacote `pt.andrecarmo.gestorwifi`): prioridades Wi-Fi com troca
  automática, igual ao GestorWiFi do Windows, para tablets, telemóveis, TV e projetores.
  Detalhes e limites do Android: `docs/GESTOR_WIFI_ANDROID.md`.
- CI: testes do motor (13 cenários) e APK `GestorWiFi.apk` publicado no canal `wifi-dev`.
- Sem impacto na app Sync_Stonedge nem no Motor comercial.

## 0.3.0 · 2026-12-18 · Telemóvel atrás de um repetidor

- Descoberta pelo segundo salto: quando o PC está ligado a um repetidor em modo router (NAT), como a
  rede do repetidor lá de casa, o gateway deixa de ser o telemóvel. O PC envia pela placa Wi-Fi um ping com
  TTL 2 para um endereço privado inexistente; quem responde é o telemóvel, e a app liga-se a esse IP.
  Testado no PC real: 2.º salto 10.49.251.7 = telemóvel. Funciona com a VPN e o kill switch (é rede local).
- Ficheiros: `desktop/sync_stonedge/discovery.py`, `desktop/sync_stonedge/client.py`,
  `desktop/tests/test_discovery.py` (novo). Sem impacto no Motor comercial nem na app Android.

## 0.2.1 · 2026-12-04 · Arranque automático no Windows

- A opção «Arrancar com o sistema» passa a criar um atalho na pasta Arranque do Windows
  (`shell:startup`), visível em Definições > Apps > Arranque. A entrada antiga na chave Run do
  registo é migrada automaticamente.
- Mostra um alerta de confirmação ao ativar ou desativar, e uma mensagem se falhar.
- Ficheiros: `desktop/sync_stonedge/autostart.py`, `desktop/sync_stonedge/app.py`.
- Sem impacto no Motor comercial nem na app Android.

## 0.2.0 · 2026-11-24 · Chamadas pedidas pelo PC **[integração]**

**Novo**
- API local no PC (`127.0.0.1`, token em `api.json`): `GET /api/status`, `POST /api/dial`,
  `GET /api/calls`. Contrato: documento de integração, retirado deste repositório em 2026-12-22.
- Protocolo PC ↔ telemóvel: mensagens `dial`, `dial_ack` e `call_state`.
- Android: o número enviado pelo PC aparece no marcador (ou numa notificação que o abre); o
  utilizador carrega em ligar. Estado da chamada (a tocar, em curso, terminada) enviado ao PC.
- Android: secção «6 · Chamadas pedidas pelo PC» com as permissões necessárias.
- Simulador (`tools/fake_phone.py`) responde a `dial` e simula uma chamada de 2 s.

**Ficheiros**
- PC: `desktop/sync_stonedge/localapi.py` (novo), `app.py`, `client.py`, `__init__.py`.
- Android: `Dialer.kt`, `CallMonitor.kt` (novos), `SyncServer.kt`, `SyncCore.kt`,
  `ServerService.kt`, `MainActivity.kt`, `SyncApp.kt`, `AndroidManifest.xml`.
- `scripts/windows/instalar_android.ps1`: espera pelo telemóvel, diagnóstico claro, novas permissões.

**Impacto no Motor comercial**: passa a poder usar a API local (módulo `motor/chamadas.py`).
Requer Sync_Stonedge ≥ 0.2.0 no PC e no telemóvel.

## 0.1.0 · 2026-11-24 · Primeira versão

- Notificações do telemóvel no PC (Windows 11), emparelhamento por PIN, TLS com certificado fixado,
  histórico, escolha por app, instaladores e compilação automática.
