# Hibernar

App Android que observa o nível de bateria e, ao cruzar um limiar configurável, corta a conectividade para preservar carga até o alarme da manhã seguinte.

## O que ele faz

- **Limiar ajustável** (5% a 50%) com marcação visual da folga sobre a carga atual.
- **Janela noturna**: só age entre os horários definidos, para não cortar o sinal no meio do dia.
- **Ações de hibernação**: modo avião, economia de bateria, opção de manter o Bluetooth ligado para o Encontre Meu Dispositivo continuar enxergando o aparelho.
- **Alarme garantido** via `setAlarmClock`, a única categoria que o Doze não adia. Sobe o volume de alarme para o máximo no momento de tocar e devolve o valor anterior depois.
- **Medição real de consumo**: registra as leituras de bateria fora da tomada e calcula a taxa em %/h do seu aparelho, com recomendação de limiar baseada nela em vez de um chute.
- **Saída automática** ao conectar o carregador; o alarme também desfaz a hibernação antes de tocar.
- **Desligamento real** (`svc power shutdown`) e religamento por RTC, quando há root.

## O que ele não faz sem root

Desligar o celular por app é impossível no Android: `android.permission.SHUTDOWN` é `signature|privileged` e só apps assinados pelo fabricante recebem. `DevicePolicyManager` oferece apenas `reboot()`, e ainda assim exige device owner. Por isso a hibernação por conectividade é o caminho padrão do app.

Desligar o Bluetooth também virou exclusividade de root: `BluetoothAdapter.disable()` foi removido na API 33.

## Vínculo Tailscale x Surfshark

O Android permite apenas uma VPN ativa por vez, então ligar o Tailscale já derruba o Surfshark sem precisar de nada. O app cobre o outro lado: quando o Tailscale sai do ar, ele espera 3 segundos, abre o Surfshark e toca no botão de conectar.

A detecção de qual VPN está ativa é feita pelas notificações persistentes dos dois apps — mais confiável que o callback de rede, que não informa a quem pertence o túnel. O toque no botão usa um serviço de acessibilidade restrito, por declaração no manifesto, a enxergar somente `com.surfshark.vpnclient.android`.

Exige duas permissões concedidas na interface do app, ambas sem ADB: acesso às notificações e acessibilidade.

Limitação conhecida: o Surfshark não publica intent de automação, então o caminho é o toque na tela. Se o app mudar os rótulos dos botões, a lista em `SurfsharkClicker.CONNECT_LABELS` precisa ser atualizada.

## Moto Edge 20

O aparelho não tem root de fábrica, então o app opera na via `WRITE_SECURE_SETTINGS`. Nessa geração de Android o modo avião responde bem à gravação da configuração, que é o caminho usado aqui.

A Motorola encerra serviços em segundo plano com agressividade. Além da isenção de otimização de bateria que o app pede sozinho na primeira abertura, vale conferir em **Ajustes → Bateria → Otimização de bateria** se o Hibernar está como "Não otimizado".

## Instalação

1. Faça push do repositório no GitHub. O workflow em `.github/workflows/build.yml` gera o APK e publica como artefato em **Actions → Build APK → hibernar-debug**.
2. Instale o APK no celular.
3. Conceda a permissão que nenhum app pode conceder a si mesmo. É uma linha, uma vez só, e nunca mais:

```bash
adb shell pm grant br.com.hibernar.app android.permission.WRITE_SECURE_SETTINGS
```

O botão "Copiar comando ADB" dentro do app coloca essa linha na área de transferência.

Sem computador: ative a **depuração sem fio** nas Opções do desenvolvedor, use "Parear dispositivo com código" e rode o comando pelo LADB, no próprio aparelho. A permissão fica gravada para sempre; depois é só desligar a depuração sem fio.

4. Pronto. O app abre já ligado, com limiar de 15%, janela das 20h às 6h e alarme às 8h. Só mexa se quiser mudar algo.

Com root, o passo 3 é dispensável: o app usa `su` como primeira via para todas as ações.

## Antes de confiar

Rode uma noite de medição com a proteção ligada e o alarme desligado. No dia seguinte, o cartão de estado mostra a taxa real em %/h. O texto abaixo do slider converte essa taxa no limiar que cobre a sua pior noite, com 3% de reserva para o corte por tensão.

O religamento por RTC depende do kernel do aparelho. O nó `/sys/class/rtc/rtc0/wakealarm` existe na maioria, mas nem todo bootloader liga o telefone a partir dele. Teste com o alarme em poucos minutos antes de depender disso para acordar.

## Estrutura

```
app/src/main/java/br/com/hibernar/app/
├── MainActivity.kt              tela raiz e permissão de notificação
├── BootReceiver.kt              religa o monitor após reinício
├── data/
│   ├── Config.kt                preferências + StateFlow
│   └── BatteryLog.kt            amostras de bateria e taxa de descarga
├── system/
│   ├── SystemController.kt      root → WRITE_SECURE_SETTINGS → falha explícita
│   └── HibernationManager.kt    entra e sai da hibernação
├── alarm/
│   ├── AlarmScheduler.kt        setAlarmClock
│   ├── AlarmReceiver.kt         restaura conectividade e abre a tela
│   └── AlarmActivity.kt         tela cheia sobre a de bloqueio
├── service/
│   └── BatteryMonitorService.kt serviço em foreground
└── ui/                          tema, componentes e tela principal
```
