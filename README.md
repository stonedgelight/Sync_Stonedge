<p align="center">
  <img src="docs/logo.png" width="120" alt="Sync_Stonedge">
</p>

<h1 align="center">Sync_Stonedge</h1>

<p align="center">
  As notificações do telemóvel Android no PC, em Windows 11 e Linux.<br>
  Rede local, cifrado, sem nuvem e sem contas.
</p>

<p align="center">
  <a href="../../actions/workflows/build.yml"><img src="../../actions/workflows/build.yml/badge.svg" alt="build"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Windows-11-0078D4" alt="Windows 11">
  <img src="https://img.shields.io/badge/Ubuntu-em%20teste-E95420" alt="Ubuntu em teste">
  <img src="https://img.shields.io/badge/licen%C3%A7a-MIT-blue" alt="MIT">
</p>

---

## Propósito

O Sync_Stonedge nasceu de uma necessidade concreta: ver no computador, em tempo real, os alertas
que chegam ao telemóvel, sem depender de uma conta Microsoft, de um serviço na nuvem ou de uma
aplicação fechada que só existe para Windows.

É também uma peça do portefólio de [André Carmo](https://andrecarmo.pt), consultor de automação
e integração de sistemas com formação em Engenharia Eletrónica e Telecomunicações. O projeto junta
as áreas em que trabalho todos os dias: redes, protocolos, segurança, Android, aplicações de
desktop multiplataforma e entrega contínua. O código é meu, está aberto, e vai evoluir com novas
funções à medida que fizerem falta.

## O que faz (v0.3)

- Recebe no PC todas as notificações do telemóvel, com o nome e o ícone da app, o título, o texto
  e a fotografia do contacto quando existe (WhatsApp, Mensagens, Telegram, email...).
- Mostra-as como alertas nativos do Windows 11, que ficam guardados no Centro de Notificações.
  No Linux usa o sistema de notificações do ambiente de trabalho (D-Bus).
- Guarda um histórico pesquisável das últimas 300 notificações.
- Deixa escolher, app a app, entre **Enviar**, **Só o nome** (esconde o conteúdo) ou **Bloquear**.
  A lista inclui todas as apps instaladas, e as que forem instaladas no futuro seguem uma regra
  por omissão configurável.
- Quando o PC se liga, recebe um resumo das notificações que já estavam por ver.
- Modo "Não incomodar" e arranque automático com o sistema.
- **Chamadas pedidas pelo PC (v0.2).** Outras aplicações do PC podem pôr um número no marcador do
  telemóvel através de uma API local. O telemóvel nunca liga sozinho: o utilizador carrega em ligar.
  O estado da chamada (a tocar, em curso, terminada) volta ao PC. É assim que o
  [Motor comercial](docs/INTEGRACAO_MOTOR_COMERCIAL.md) faz a sua fila de chamadas a leads.

## Diferenças face às alternativas

| | Sync_Stonedge | Vínculo ao Telemóvel (Microsoft) | KDE Connect |
|---|---|---|---|
| Sistemas no PC | Windows 11 e Linux | Só Windows | Linux, Windows, macOS |
| Conta ou nuvem | Nenhuma | Conta Microsoft | Nenhuma |
| Funciona só com o hotspot do telemóvel | Sim, desenhado para isso | Depende de rede/Bluetooth | Sim |
| Firewall do PC | Não precisa de regras (o PC só faz ligações de saída) | Gerido pelo sistema | Precisa de portas abertas no PC |
| Alertas ficam no Centro de Notificações do Windows | Sim | Sim | Não (problema conhecido) |
| Filtro de duplicados (atualizações repetidas do WhatsApp) | Sim | Sim | Problemas conhecidos |
| Escolha por app: enviar, esconder conteúdo ou bloquear | Sim | Enviar ou bloquear | Sim |
| Código aberto e pequeno o suficiente para auditar | Sim (cerca de 3 100 linhas) | Não | Sim (projeto grande) |
| Âmbito | Focado em notificações, a crescer | Chamadas, SMS, fotos, ecrã | Muito amplo |

O objetivo não é substituir estas ferramentas em tudo o que fazem. É ter uma base própria, simples
e auditável, que resolve bem o essencial e onde cada nova função é decidida por quem a usa.

## Arquitetura

```mermaid
flowchart LR
    subgraph Telemóvel Android
        NL[NotificationListenerService] --> M[Filtros e modo por app]
        M --> S[Servidor WSS :47800<br>certificado próprio EC P-256]
        FG[Serviço em primeiro plano] -.mantém vivo.-> S
    end
    subgraph PC Windows / Linux
        C[Cliente WSS<br>impressão digital fixada] --> N[Alertas nativos<br>WinRT / D-Bus]
        C --> H[Histórico]
        T[Ícone na bandeja] --- C
    end
    S <-- Wi-Fi / hotspot --> C
```

**Porque é o telemóvel o servidor.** Quando o PC está ligado ao hotspot do telemóvel, o Windows
classifica essa rede como "Pública" e bloqueia ligações de entrada. Com o PC como cliente, só há
ligações de saída e nada precisa de ser aberto na firewall do Windows nem no `ufw` do Ubuntu.

**Como o PC encontra o telemóvel.** Tenta, por esta ordem: o último IP conhecido; o gateway por
omissão (no hotspot, o gateway é o próprio telemóvel); o segundo salto, para quando o PC está num
repetidor em modo router (um ping com TTL 2 pela placa Wi-Fi é respondido pelo telemóvel, que é o
gateway do repetidor); e, por fim, mDNS/DNS-SD (`_syncstonedge._tcp`) para quando ambos estão
ligados a um router.

## Segurança

- Todo o tráfego vai cifrado em TLS. O telemóvel gera o seu próprio certificado EC P-256 na
  primeira execução; a chave privada nunca sai do armazenamento privado da app.
- Emparelhamento com um código de 6 dígitos mostrado no telemóvel, válido 5 minutos e limitado a
  5 tentativas. As duas apps mostram a impressão digital do certificado para comparação visual.
- Depois do emparelhamento, o PC fixa a impressão digital do certificado e autentica-se com um
  token aleatório de 256 bits. O telemóvel guarda apenas o hash SHA-256 desse token.
- Se o certificado mudar, o PC recusa enviar o token e pede um novo emparelhamento.
- O servidor só aceita ligações de endereços de rede local; nada passa pela Internet.

## Instalação

### Telemóvel (Android 8.0 ou superior)

Com o telemóvel ligado por cabo e a depuração USB ativa, no Windows:

```
scripts\windows\instalar_android.bat
```

O script transfere a versão mais recente, instala-a por ADB e concede as permissões (acesso às
notificações, bateria sem restrições, execução em segundo plano). Em alternativa, transfere o
`Sync_Stonedge.apk` da página de [releases](../../releases) e instala-o à mão.

**Xiaomi, Redmi e POCO (MIUI/HyperOS).** O sistema termina apps em segundo plano de forma
agressiva. Na app, usa os botões «Arranque automático (Xiaomi)» e «Retirar restrições de bateria».

### PC com Windows 11

```
scripts\windows\instalar_pc.bat
```

Instala o executável em `%LOCALAPPDATA%\Programs\Sync_Stonedge`, cria um atalho no menu Iniciar e
arranca a app. Não é preciso Python.

### PC com Linux (a partir do código)

```bash
cd desktop
python3 -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
python -m sync_stonedge            # com interface
python -m sync_stonedge --console  # só terminal, útil em servidores
```

No GNOME, o ícone na bandeja precisa da extensão AppIndicator (já incluída no Ubuntu).

## Utilização

1. No telemóvel, abre o Sync_Stonedge e confirma que as permissões estão a verde.
2. No PC, abre o Sync_Stonedge. Na primeira vez, procura o telemóvel e pede o código.
3. No telemóvel, toca em «Gerar código de emparelhamento» e escreve os 6 dígitos no PC.
4. Usa «Enviar notificação de teste» no telemóvel para confirmar.

O menu do ícone na bandeja dá acesso ao histórico, ao modo "Não incomodar", ao arranque automático
e a um novo emparelhamento.

## Plataformas testadas

| Componente | Plataforma | Estado |
|---|---|---|
| App Android | Xiaomi Redmi Note 11 Pro 5G (HyperOS) | Notificações a funcionar; chamadas em teste |
| App de PC | Windows 11 Pro | Notificações a funcionar; API de chamadas em teste |
| App de PC | Ubuntu (GNOME) | Planeado |
| Protocolo | Simulador incluído (`tools/fake_phone.py`), CI no GitHub Actions | A passar |

## Desenvolvimento

```
android/   App Android em Kotlin (sem dependências da AndroidX)
desktop/   App de PC em Python (asyncio, websockets, desktop-notifier, pystray, Tkinter)
tools/     Simulador do telemóvel e gerador de ícones
scripts/   Instaladores para Windows
.github/   Compilação automática: APK, EXE do Windows e testes do protocolo
```

Testar a app de PC sem telemóvel:

```bash
python tools/fake_phone.py --port 47800          # mostra o PIN
python -m sync_stonedge --console --host 127.0.0.1
```

Cada `push` compila o APK e o executável do Windows; cada etiqueta `v*` publica uma release.

### Protocolo

Mensagens JSON sobre WebSocket seguro, com o tipo no campo `t`:

| Sentido | Tipo | Conteúdo |
|---|---|---|
| PC → tel. | `pair` | `pin`, `client` |
| PC → tel. | `hello` | `token`, `client` |
| tel. → PC | `paired` | `token` |
| tel. → PC | `pair_failed` | `reason`: `NO_PIN`, `EXPIRED`, `WRONG`, `LOCKED` |
| tel. → PC | `welcome` | `device`, `android`, `app` |
| tel. → PC | `notif` | `id`, `pkg`, `app`, `title`, `text`, `sub`, `time`, `replay`, `icon`, `image` |
| tel. → PC | `removed` | `id` |
| PC → tel. | `dial` | `req`, `number`, `name`, `lead_id` |
| tel. → PC | `dial_ack` | `req`, `ok`, `via`, `error` |
| tel. → PC | `call_state` | `state` (`ringing`, `offhook`, `idle`), `ts` |

### API local (para outras aplicações do PC)

Escuta só em `127.0.0.1`; a porta e o token ficam em `%APPDATA%\Sync_Stonedge\api.json`.
`GET /api/status`, `POST /api/dial`, `GET /api/calls?since=N`. Contrato completo e exemplo de
integração em [docs/INTEGRACAO_MOTOR_COMERCIAL.md](docs/INTEGRACAO_MOTOR_COMERCIAL.md).
Histórico de versões em [CHANGELOG.md](CHANGELOG.md).

## Gestor Wi-Fi (Android)

Segunda app do repositório: mantém tablets, TV e projetores Android ligados à rede Wi-Fi de maior
prioridade que tenha internet (repetidor → hotspot → rede de recurso), com troca automática.
Ver `docs/GESTOR_WIFI_ANDROID.md`.

## Resolução de problemas

A pasta `scripts/diagnostico` tem scripts só de leitura, para Windows, que ajudam nos casos abaixo.
Cada um tem um `.bat` com o mesmo nome e guarda o resultado na própria pasta, em ficheiros que o
`.gitignore` deixa fora do repositório. Esses ficheiros mostram endereços IP, nomes de redes Wi-Fi e
linhas do registo da app. Revê-os antes de os partilhares.

**VPN com bloqueio de tráfego local.** Com uma VPN ligada no PC e o kill switch ativo, o ping ao
telemóvel passa e a ligação TCP à porta 47800 falha. No registo da app
(`%APPDATA%\Sync_Stonedge\sync_stonedge.log`) aparece «Sem ligação a» com «timed out during opening
handshake». Resolve-se permitindo ligações à rede local nas definições da VPN, ou excluindo o
`Sync_Stonedge.exe` por split tunneling. O `rede_vpn.bat` mostra os adaptadores, as rotas, o ping e
o teste à porta no gateway do Wi-Fi. O `rede_vpn2.bat` testa mais portas no gateway e lê as
definições de kill switch, rede local e split tunneling da VPN. Os dois usam por omissão as pastas
da Proton VPN. Para outra VPN, indica a pasta de definições com `-PastaVpn`.

**O endereço do hotspot muda.** O telemóvel pode ficar com outro IP cada vez que o hotspot é ligado.
A app tenta primeiro o último IP conhecido e só depois o gateway por omissão, por isso a ligação
pode demorar cerca de 4 segundos a mais. No registo fica uma linha «Sem ligação a» seguida de
«Ligado a». É o comportamento esperado. O `verificar_sync.bat` corre sem janela e copia as últimas
linhas do registo para `verificar_sync.txt`.

**Telemóvel atrás de um repetidor.** Com o PC ligado a um repetidor em modo router, o gateway é o
repetidor e o telemóvel fica um salto depois. Desde a versão 0.3.0 a app encontra-o pelo segundo
salto. O `salto2.bat` repete esse teste à mão: envia pings com TTL 1, 2 e 3 pela placa Wi-Fi e
testa a porta 47800 nos endereços que respondem. Quem responde ao TTL 2 é o telemóvel. O
`redes_wifi.bat` mostra a rede a que o PC está ligado, os perfis guardados e as redes visíveis. Se a
placa não se chamar `Wi-Fi`, usa `-Interface`.

**Arranque com o Windows.** Desde a versão 0.2.1, a opção «Arrancar com o sistema» cria um atalho na
pasta Arranque do Windows (`shell:startup`). Se essa entrada estiver desligada em Definições >
Apps > Arranque, a app não arranca e não aparece nenhum erro. Liga-a nessa página. O
`verificar_sync.bat` mostra se o processo está a correr e a que horas arrancou.

**Dados do telemóvel por ADB.** O `recolha_adb.bat` corre-se à mão, com o telemóvel ligado por cabo
e a depuração USB ativa. Guarda na pasta `resultado` as versões do Windows e do Android, a rede, as
definições do sistema, a lista de apps instaladas, a política do dispositivo e o listener de
notificações ativo. Os ficheiros ficam só no PC.

## Próximos passos

- Versão Ubuntu testada e empacotada.
- Dispensar uma notificação no PC e ela desaparecer do telemóvel.
- Resposta rápida a mensagens (WhatsApp, SMS) a partir do PC.
- Transcrição das chamadas no PC, com aviso e consentimento do interlocutor.
- Nível de bateria do telemóvel no ícone da bandeja.
- Partilha da área de transferência e envio de ficheiros.

## Autor

**André Carmo** · Automação, IA e integração de sistemas
[andrecarmo.pt](https://andrecarmo.pt) · [LinkedIn](https://www.linkedin.com/in/stonedge)

Distribuído sob a [licença MIT](LICENSE).
