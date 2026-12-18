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
