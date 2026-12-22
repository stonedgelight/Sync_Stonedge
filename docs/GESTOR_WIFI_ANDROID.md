# Gestor Wi-Fi (Android)

App Android irmã do GestorWiFi do Windows: mantém o aparelho ligado à rede Wi-Fi de maior prioridade
que tenha internet. Pensada para uma casa com um repetidor em modo router que repete o hotspot de um
telemóvel, mais uma rede de recurso. Para tablets, telemóveis, TV e projetores Android.

Código: `android/wifi` (Java, sem bibliotecas externas). Motor testável fora do Android:
`tools/wifi_teste/MotorTeste.java` (corre no CI).

## Regras

1. Desligado: liga à primeira rede da lista que esteja visível (sinal ≥ −78 dBm) e tenha password.
2. Ligado sem internet durante 45 s: passa à seguinte; a rede fica de castigo 3, 6, 12 e depois 15 min.
3. Ligado com internet: sobe para uma rede de maior prioridade visível com bom sinal há 2 minutos.
4. Uma tentativa sem internet em 45 s falha e volta à rede anterior.
5. Redes de um repetidor podem ter `depende` = SSID da fonte (o hotspot). Sem internet num repetidor,
   as outras bandas do mesmo repetidor ficam também de castigo; quando a fonte volta a aparecer na
   pesquisa, o castigo acaba logo e o aparelho regressa ao repetidor em segundos.
6. Uma rede fora da lista (ligada à mão) conta como a última prioridade.
7. Pesquisas intermitentes: uma rede conta como visível se foi vista nos últimos 60 s (e numa pesquisa dos
   últimos 35 s para subir). Visto num projetor Rockchip: ligado em 5 GHz, só apanha os canais de 2,4 GHz
   em algumas pesquisas. Para ligar já (desligado ou sem internet) tem de estar na pesquisa atual.
8. Cadência das pesquisas (`Motor.Tempos`). Uma pesquisa completa tira o rádio do canal durante 3 a 5 s; numa
   TV a ver vídeo dava picos de latência de 100 a 220 ms a cada 30 s. Por isso:

   | Situação | Pesquisa |
   |---|---|
   | Desligado, sem internet ou a meio de uma tentativa | 30 s |
   | Com internet e uma rede de maior prioridade à vista, a confirmar os 2 min | 30 s |
   | Com internet e nenhuma rede de maior prioridade à vista | 2 min |
   | Com internet na rede de maior prioridade, ou app em pausa | 10 min |

   Custo: uma rede melhor que reapareça é notada até 2 min mais tarde. Se a rede atual cair, a pesquisa é imediata.

## Canal do instalador (ADB)

No Android 11+ a shell do ADB pode não ter acesso a `Android/data` (visto no projetor). A app expõe um
fornecedor de conteúdo que só aceita chamadas da shell do ADB (uid 2000) ou de root:

```
adb shell content call --uri content://pt.andrecarmo.gestorwifi.adb --method importar --arg <json em base64>
adb shell content read --uri content://pt.andrecarmo.gestorwifi.adb/estado
adb shell content call --uri content://pt.andrecarmo.gestorwifi.adb --method pausa --arg 1
```

## Limites do Android (verificados na documentação oficial)

- Desde o Android 10, apps com targetSdk 29+ não podem criar redes nem trocar de rede
  (`addNetwork` devolve −1, `enableNetwork` devolve false). Esta app declara **targetSdk 28**, por isso
  continua a poder fazê-lo, e por isso não pode ir para a Play Store: instala-se por ADB.
- Uma app só pode gerir as redes que ela própria criou. Se o aparelho já tiver a rede guardada pelo
  utilizador, a app mostra «o aparelho já tem esta rede guardada» e é preciso esquecê-la nas definições
  Wi-Fi (o instalador do PC faz isso por ADB no Android 11+).
- Sem permissão de localização e com a localização desligada, o Android esconde o nome da rede atual e
  as redes visíveis. A app não mexe na ligação nesse caso e avisa na janela.
- Com o ecrã desligado o Android pode adormecer o processo; a gestão retoma quando o ecrã acende ou o
  Wi-Fi muda.

## Configuração vinda do PC

O instalador do PC deixa `redes.json` em `Android/data/pt.andrecarmo.gestorwifi/files/`:

```json
{"redes": [{"ssid": "Repetidor", "password": "…", "depende": "Hotspot"}, {"ssid": "Hotspot", "password": "…"}]}
```

A app importa o ficheiro e apaga-o. A password vazia mantém a que a app já tinha. Na mesma pasta a app
escreve `estado.json` (sem passwords) e `registo.txt`, que o instalador lê por ADB para o relatório.

## Instalação

APK em `https://github.com/stonedgelight/Sync_Stonedge/releases/download/wifi-dev/GestorWiFi.apk`
(atualizado a cada alteração no ramo main). Por ADB:

```
adb install -r -g GestorWiFi.apk
adb shell settings put global wifi_scan_throttle_enabled 0
adb shell am start -n pt.andrecarmo.gestorwifi/.MainActivity
```
