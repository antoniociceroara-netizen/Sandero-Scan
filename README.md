# Sandero Scan

Aplicativo Android de diagnóstico para Renault Sandero 2009/10
1.0 16V D4D, central Valeo V42 e UCH transversal, com adaptador
ELM327 Bluetooth (`OBDII`).

Versão atual: **3.1.34** (`versionCode` 96). Nome visível:
**Sandero Scan**; pacote e assinatura mantidos para atualizar por
cima da instalação existente. APK da release:
`sandero-scan-3.1.34.apk`.

## Recursos

- Conexão Bluetooth clássico SPP com adaptador ELM327 pareado,
  detecção de protocolo e diagnóstico de conexão.
- **Dados ao vivo:** 21 PIDs OBD2 e 56 leituras proprietárias
  V42 somente leitura, gráfico principal e mini-gráfico em todos
  os sensores numéricos, leitura contínua automática ao
  conectar e exportação CSV.
- **Atuadores do motor:** 13 testes Output Control (ventoinha
  baixa/alta, bicos 1–4, borboleta, bomba, cânister, relé A/C e
  PTC 1–3), somente após identificação compatível `2180 → 6180`,
  com checklist, confirmação, Stop e restauração do adaptador.
- **Modelo 3D:** GLB local embutido (tonielpro520, CC BY 4.0) e
  somente GLB local, sem embed Sketchfab; arrastar gira,
  pinça amplia e o marcador acompanha a peça selecionada.
- **UCH:** identificação, backup, 14 atuadores, 16 configurações
  reversíveis, 27 parâmetros, estados e 12 falhas somente
  leitura, com ajuste ao padrão da definição mediante seleção e
  confirmação.
- **Km:** registro manual de quilometragem; não altera painel
  nem EEPROM.
- **Terminal:** somente leitura, com log copiável.
- **Atualização automática:** verifica a última release do
  GitHub (API com User-Agent/Accept; se a API responder HTTP
  403 pelo limite sem login, usa o feed `releases.atom` e o
  redirect `releases/latest`), baixa o APK dentro do aplicativo
  e abre o instalador do Android.

## Compilação

```bash
./build.sh
```

O workflow **Build APK** (`.github/workflows/build.yml`) compila
ao enviar alterações para `main` ou ao ser executado manualmente
em **Actions**, com JDK 17 e Android SDK 34. Sem os Secrets de
assinatura, gera somente APK de depuração e não publica release;
com os quatro Secrets configurados, gera o APK assinado e
publica-o na release `v<versionName>`, somente com o APK anexado.

## Versão 3.1.34

- `versionCode`: 96
- `versionName`: 3.1.34
- Terminal não enviava comandos com a leitura contínua
  automática ligada: o botão Enviar ficava desabilitado e o
  envio era bloqueado. Agora Enviar fica habilitado, pausa a
  leitura contínua, restaura o timing seguro e executa o
  comando após o ciclo atual, na mesma fila. Diagnóstico de
  conexão idem. Ao conectar, serviço em primeiro plano
  (dispositivo conectado) mantém o mesmo socket SPP ao sair
  do aplicativo, com notificação "Sandero Scan conectado" e
  ação Desconectar; voltar não reconecta e a leitura contínua
  retoma se estava ligada. Sem alteração de layout. Não
  comprovado no carro.

## Versão 3.1.33

- `versionCode`: 95
- `versionName`: 3.1.33
- Terminal menor para caber na tela sem rolagem da página: a
  altura do log é calculada pela altura da tela (entre 180 e
  420 dp), reservando abas, status, campo e botões. Só o log
  rola por dentro. Resto inalterado. Não comprovado no carro.

## Versão 3.1.32

- `versionCode`: 94
- `versionName`: 3.1.32
- Página do Terminal inteira, sem informações além do status
  de conexão, terminal e log: título, perfil, aviso, cartão de
  conexão e textos explicativos somem nessa página (ficam só as
  abas de navegação), o status de conexão aparece no topo do
  terminal e o log ocupa a tela. Resto inalterado. Não
  comprovado no carro.

## Versão 3.1.31

- `versionCode`: 93
- `versionName`: 3.1.31
- Motor desligado mostrando RPM 222 fixo: parser OBD2 agora
  exige comprimento e checksum válidos quando há cabeçalho
  KWP, só aceita resposta sem cabeçalho no início da linha com
  comprimento exato (ou CAN 7E8–7EF com comprimento exato) e
  recusa `41+PID` dentro do payload de outro quadro. Sem
  resposta nova, o valor velho é removido também na leitura
  contínua, em vez de repetir em amostras novas. Inclui a
  correção da tela de logs da 3.1.30 (congela ao tocar, retoma
  no fim), sem alteração de layout. Não comprovado no carro.

## Versão 3.1.30

- `versionCode`: 92
- `versionName`: 3.1.30
- Estado da 3.1.27 mais correção da tela de logs, sem layout
  geral: ao tocar no log, a exibição congela para leitura
  (novas linhas ficam pendentes, sem `append`, `setText` ou
  rolagem automática) e só retoma quando o senhor volta ao fim
  do log. Não comprovado no carro.

## Versão 3.1.29

- `versionCode`: 91
- `versionName`: 3.1.29
- Retorno ao estado da 3.1.27, sem layout: a falha de conexão
  era outro aplicativo usando o Bluetooth. Revertidas a ordem
  inseguro-primeiro, o timeout de 12 s, o `cancelDiscovery` por
  tentativa, os 2 s entre tentativas e o vínculo/tipo no log
  da 3.1.28; voltam normal, alternativo, canal 1 normal e
  canal 1 alternativo, timeout de 20 s e 1,5 s entre
  tentativas. Publicada como versão nova para atualizar por
  cima da 3.1.28. Não comprovado no carro.

## Versão 3.1.28

- `versionCode`: 90
- `versionName`: 3.1.28
- Conexão SPP auditada pelo log real (tentativa segura travando
  20003 ms): ordem invertida para inseguro UUID, canal 1
  inseguro sem SDP, seguro UUID e canal 1 seguro; timeout de
  12 s por tentativa, `cancelDiscovery` antes de cada uma, 2 s
  entre tentativas e vínculo/tipo do adaptador no log. Sem
  layout. Não comprovado no carro.

## Versão 3.1.27

- `versionCode`: 89
- `versionName`: 3.1.27
- Gargalo de logs corrigido sem layout: `AsyncLogBuffer` com fila
  assíncrona, ring buffer de 400 linhas e atualização da aba
  Terminal agrupada a cada 300 ms somente quando visível, usando
  `append()` do acréscimo em vez de redesenhar o texto inteiro a
  cada linha. CSV de sensores gerado fora da thread da interface
  a partir de cópia das amostras. Não aplicado: gravar log em
  arquivo continuamente (o aplicativo não tinha esse arquivo e o
  histórico completo em disco mudaria armazenamento/privacidade);
  copiar/compartilhar usa o mesmo ring buffer exibido.
  Auditoria da falha SPP na 3.1.26: o código de conexão era
  idêntico desde a 3.1.20; corrigidos o vigia de timeout
  (marca por tentativa, sem fechar socket já conectado) e as
  tentativas 3–4, que agora vão direto ao canal RFCOMM 1 sem
  SDP, com 1,5 s entre tentativas e tempo de cada uma no log.
  Não comprovado no carro.

## Versão 3.1.26

- `versionCode`: 88
- `versionName`: 3.1.26
- Otimização completa aplicada em Java, sem reescrever em
  Kotlin e sem layout: os pontos de sanitização, handshake,
  cache, keep-alive, tiers e sufixo de resposta única já estavam
  na 3.1.25. Novo: timing rápido `ATAT2`/`ATST19` somente na
  leitura OBD2 ao vivo, pausa de 15 ms entre ciclos e retorno
  automático ao timing seguro conhecido `ATAT1`/`ATST64` ao
  parar ou se surgir `NO DATA` com timing rápido (repetindo o
  pedido). Sufixo `1` recusado com `?` é desligado na conexão.
  Não aplicado: `ensureTargetMode` com `ATH0`/`ATSP0` e
  restauração `ATSTFF`, que quebrariam o transporte guardado;
  CR solto de resync continua fora. Não comprovado no carro.

## Versão 3.1.25

- `versionCode`: 87
- `versionName`: 3.1.25
- Guia de melhorias de conexão e leituras aplicado nos pontos
  válidos, sem layout: sanitização central
  `ElmTransport.extractCleanHex()` (status/eco AT fora do hex em
  OBD2, DDT e UCH, quadro válido no mesmo segmento preservado);
  handshake adaptativo `sendAtAdaptive()` compacto/espaçado com
  recusa só após as duas formas; cache `activeHeaderMode`
  (OBD/V42/UCH/UNKNOWN) sem pular identificação; keep-alive
  `3E01` após ~2,5 s ocioso somente em sessão estendida já
  identificada; leitura ao vivo em 3 tiers (rápidos todo ciclo
  com RPM e sondas, médios a cada 3, lentos a cada 10, ciclo 0
  completo, V42 a cada 5 após `6180`). Ressincronia drena
  respostas pendentes sem enviar CR solto (no ELM327 isso
  repetiria o último comando) e timeout sem prompt continua
  fechando a conexão. Não comprovado no carro.

## Versão 3.1.24

- `versionCode`: 86
- `versionName`: 3.1.24
- Auditoria consolidada 3.1.22/3.1.23 aplicada nos pontos
  ainda válidos, sem layout: erro curto com fallback para
  `10C0=`/`ATFI=` quando a falha ocorre antes do `2180`;
  tempo `50C0->2180 elapsedMs` no log/diagnóstico; leitura
  V42 no loop ao vivo somente após `6180` compatível
  (`motorIdentified`), sem atrasar o OBD2 genérico no ciclo 0;
  linhas de status (`SEARCHING`, `BUS INIT`, `STOPPED`,
  `BUFFER FULL`, `NO DATA`, `CAN ERROR`, `UNABLE`) descartadas
  antes da extração hex em DDT/UCH; regra MAP alto só com
  motor quente (`coolant >= 75`). Pontos já presentes na
  3.1.23 mantidos: retry espaçado, recusa só após as duas
  formas, `BUS INIT OK` antes de `NO DATA` e teto de 20 s
  para `ATFI`/`10C0`/`2180`. Não comprovado no carro.

## Versão 3.1.23

- `versionCode`: 85
- `versionName`: 3.1.23
- Auditoria externa 3.1.22 aplicada nos pontos válidos, sem
  layout: timeout de 20 s para `ATFI`/`10C0`/`2180`; setup
  exato com tentativa espaçada se a compacta for recusada;
  comando só é lembrado como recusado após compacta e espaçada
  falharem (forma alternativa continua utilizável); `BUS INIT
  OK` combinado com `NO DATA` conta como inicialização OK;
  identificação manual libera nova tentativa V42. Timeout sem
  prompt continua fechando a conexão, para não dessincronizar.
  Não comprovado no carro.

## Versão 3.1.22

- `versionCode`: 84
- `versionName`: 3.1.22
- Correção do cabeçalho da identificação: `10C0` e `2180` têm
  2 bytes, então a configuração exata usa `ATSH827AF1` no motor
  e `ATSH8226F1` na UCH. Com `81` o clone truncava o pedido.
  O wakeup continua `ATWM817AF13E`/`ATWM8126F13E`, porque o
  TesterPresent `3E` tem 1 byte. Testes da sequência exata
  ajustados para exigir 82 nesses dois pedidos.
- Item 9 completo nos alertas de ajuste de combustível: o
  alerta moderado e o crítico mostram RPM, tensão e
  temperatura junto dos ajustes e pedem repetir com o motor
  quente em marcha lenta. Sem alteração de layout; gráfico da
  3.1.19 congelado. Não comprovado no carro.

## Versão 3.1.21

- `versionCode`: 83
- `versionName`: 3.1.21
- Identificação K-line exata do motor (7A) e da UCH (26), sem
  variantes: `ATPC`, espera de ~5 s, configuração antes do
  primeiro pedido `ATH1`, `ATSH817AF1`/`ATSH8126F1`,
  `ATWM817AF13E`/`ATWM8126F13E`, `ATIB10`, `ATSTFF`, `ATSP5`,
  `ATIIA7A`/`ATIIA26` e `ATFI`. Depois do `BUS INIT OK`,
  `10C0` e em seguida `2180` na mesma sessão, sem `ATPC`
  entre os dois. Se `ATFI` responder `?`, não repete `ATFI`
  nesta conexão: o primeiro pedido (`10C0`) inicia o
  barramento. `NO DATA` isolado repete o mesmo pedido até
  2 vezes antes de reinicializar. Variações de keyword check
  removidas. Resposta completa com `ATH1` de `10C0`/`2180`
  registrada; sessão aberta somente com `50C0` e `6180`.
- AutoIdent comparado: a definição V42 é CAN, a conexão é
  K-line; o `6180` lido é comparado ao AutoIdent da definição
  e, sem correspondência, os atuadores ficam bloqueados.
  CAN só é tentado se a conexão não for K-line conhecida e
  nenhum `6180` tiver sido lido.
- Cartões existentes de ajuste curto/longo mostram RPM,
  tensão e temperatura do motor junto do ajuste, com aviso
  de motor não quente/fora da marcha lenta. Sem alteração
  de layout; gráfico da 3.1.19 congelado. Não comprovado
  no carro.

## Versão 3.1.19

- `versionCode`: 81
- `versionName`: 3.1.19
- Gráfico e seção de dados ao vivo exatamente como na prévia
  da 3.1.17 (título **leitura contínua automática**, só
  **Parar leitura**/**Retomar leitura** e textos de estado da
  3.1.17), sem mudar mais nada.

## Versão 3.1.18

- `versionCode`: 80
- `versionName`: 3.1.18
- Estilo anterior do gráfico restaurado (título, botões
  **Atualizar** e **Leitura contínua** e textos de estado da
  3.1.16); mantida só a leitura contínua automática ao
  conectar e ao voltar para o aplicativo.

## Versão 3.1.17

- `versionCode`: 79
- `versionName`: 3.1.17
- Leitura contínua automática ao conectar, sem botão
  **Atualizar**: ao ligar o adaptador o aplicativo já entra
  lendo direto (RPM e sondas primeiro em cada ciclo) e
  retoma sozinho ao voltar para o aplicativo. Resta só
  **Parar leitura**/**Retomar leitura**. O estado vazio do
  gráfico e dos mini-gráficos reflete o estado real:
  desconectado pede conectar, lendo mostra
  “Lendo continuamente…”, pausado mostra “Leitura pausada”.

## Versão 3.1.16

- `versionCode`: 78
- `versionName`: 3.1.16
- Corrige `Atualização falhou: Files still open`: a sessão do
  `PackageInstaller` era confirmada (`commit`) ainda dentro do
  bloco que mantinha abertos o arquivo baixado e a saída da sessão.
  Agora a escrita do APK termina, faz `flush`/`fsync` e fecha os
  dois streams antes do `commit`; a sessão é fechada no `finally`
  e abandonada se a escrita ou o commit falhar. O stream da
  consulta da release também passou a fechar explicitamente.
  Layout inalterado. Como o defeito está no atualizador já
  instalado, esta versão precisa entrar uma vez manualmente por
  cima; as seguintes usam o fechamento corrigido.

## Versão 3.1.15

- `versionCode`: 77
- `versionName`: 3.1.15
- Reinspeção completa do material do dev, sem descartar:
  textos são dump de strings e log de filtro por palavra-chave
  (`uch`/`d4d` como substring, maioria falso positivo); a DLL
  principal é a mesma do Car Scanner. Recursos embutidos
  extraídos: `profiles7.db` é LZMA de 75 MB com conteúdo
  cifrado (entropia uniforme) e os bancos de módulo Renault
  são ofuscados — não foram quebrados nem copiados. O recurso
  legível `Renault.renault.db` traz 54 perfis de conexão CAN
  (arquivo, cabeçalhos, ATST64, sessão 10C0/1003), todos CAN
  moderno, nenhum B90 K-line; o catálogo completo entrou no
  aplicativo (`RenaultCanProfiles`) e é registrado no
  diagnóstico. Das strings de conexão (`ATIIA7A` etc.), a
  sequência Renault KWP ganhou variante com `ATIIA<alvo>`
  antes de `ATFI`/`ATSI`, tentada depois da sequência atual
  no motor 7A e na UCH 26. Identificação `6180` compatível
  continua obrigatória; layout inalterado; não comprovado no
  carro.

## Versão 3.1.14

- `versionCode`: 76
- `versionName`: 3.1.14
- Material do dev inspecionado em sandbox, sem executar DLL:
  ZIP com 35 assemblies e dump de strings; a DLL principal é a
  mesma do Car Scanner já analisada e não traz perfil legível
  Sandero/Logan/V42/UCH novo. Aplicado o que as strings provam:
  resposta única esperada no modo 01 em KWP (sufixo ELM `1` nos
  PIDs, com fallback sem sufixo), mantendo ATST64, template
  Renault KWP e cabeçalho dinâmico 82 já validados. Layout
  inalterado; ainda não comprovado no carro.

## Versão 3.1.13

- `versionCode`: 75
- `versionName`: 3.1.13
- Corrige a versão exibida no cabeçalho: ela era fixa em
  `3.1.10` no código, mesmo com APK 3.1.12 instalado, e fazia
  parecer que a atualização não tinha entrado. Agora o cabeçalho
  usa a `versionName` real do pacote instalado, e o aviso de
  “já está atualizado” mostra instalada e última release.
  Comparação numérica testada: 3.1.12 > 3.1.10 > 3.1.9.
  Layout inalterado.

## Versão 3.1.12

- `versionCode`: 74
- `versionName`: 3.1.12
- Corrige a comparação de assinatura da atualização: certificados
  são comparados por conteúdo (`Arrays.deepEquals`), não pela
  referência dos arrays. A comparação anterior recusava APK com a
  mesma chave instalada. Layout inalterado.

## Versão 3.1.11

- `versionCode`: 73
- `versionName`: 3.1.11
- Parser OBD2/KWP por quadro: valida cabeçalho, comprimento e
  checksum, prefere a central do motor `7A` e usa o comprimento
  exato de cada PID; RPM `010C` e sondas `0114`/`0115` testados
  com quadros KWP reais de formato (750 rpm e 0,45 V).
- Ao conectar, entra em leitura contínua automaticamente, no
  fluxo do perfil de sensores enviado: RPM e sondas primeiro em
  cada ciclo, valores publicados durante o ciclo, OBD2 em todo
  ciclo e V42 a cada 5 ciclos. Layout inalterado.

## Versão 3.1.10

- `versionCode`: 72
- `versionName`: 3.1.10
- Ao conectar e detectar OBD2, lê os sensores automaticamente,
  reaproveitando a máscara `4100` e o transporte A5 validado, sem
  exigir **Atualizar**. Resposta válida de PID não é descartada por
  `SEARCHING...`/`NO DATA` atrasado. Layout inalterado.

## Versão 3.1.9

- `versionCode`: 71
- `versionName`: 3.1.9
- Auditoria de comandos contra definições V42/UCH e logs reais:
  cabeçalho KWP do módulo alinhado ao comprimento do `2180`
  (`82<alvo>F1`), recusa de `ATFI/ATSI` compacto não bloqueia a
  forma espaçada, sessão UCH aceita resposta `50` da definição e
  não envia `1081` fora da definição UCH, terminal com allowlist
  fechada de AT, parser de falhas/OBD2 corrigido e apagar falhas
  só com transporte validado. Layout inalterado.

## Versão 3.1.8

- `versionCode`: 70
- `versionName`: 3.1.8
- Atualização igual ao aplicativo de exemplo: consulta
  `https://api.github.com/repos/antoniociceroara-netizen/Sandero-Scan/releases/latest`,
  a versão vem da tag da release (`v3.1.8` → `3.1.8`) e o APK
  anexado (`sandero-scan-3.1.8.apk`) é baixado direto, sem
  `version.json` e sem fonte configurável.
- Verifica automaticamente ao abrir e ao retomar (limite curto
  de 5 min) e imediatamente pelo botão **Atualização**.
- Baixa a atualização dentro do app e abre diretamente o
  instalador Android, pedindo a confirmação final.
- Antes de instalar, valida pacote, versão igual à tag,
  `versionCode` maior e mesma assinatura da instalação atual.
- Solicita a permissão de instalação de apps desconhecidos
  (`REQUEST_INSTALL_PACKAGES`) quando necessário.
- Modelo 3D somente GLB local, sem embed Sketchfab, com
  renderização sob demanda para reduzir travamentos; marcador
  do atuador acompanha rotação e zoom.

## Assinatura para atualizações

Para publicar APKs que atualizam a instalação existente,
configure estes Actions Secrets no repositório **Sandero-Scan**:

- `ANDROID_KEYSTORE_BASE64` — keystore atual em base64
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

A chave precisa ser a mesma já usada nas versões instaladas;
com outra chave, o Android recusa atualizar por cima. O workflow
gera um APK assinado e publica-o na release somente quando os
quatro Secrets estão configurados. Sem eles, gera apenas um APK
de depuração, que não é publicado como atualização. Nenhuma
chave ou senha fica no repositório.

## Módulos

- **Motor:** modelo 3D, atuadores e sensores.
- **UCH:** identificação, backup, atuadores, configurações,
  parâmetros, estados e falhas.
- **Painel:** sem diagnóstico eletrônico.
- **Km:** registro manual de quilometragem; não altera painel.
- **Terminal:** terminal manual somente leitura (aba **Terminal** e
  botão **Terminal / log**), com campo de comando, **Enviar**, log
  rolável, **Copiar log** e **Limpar**.

## Motor

- **Atuadores:** 13 testes reais Output Control em cartões
  agrupados abaixo do modelo 3D limpo, sem coluna lateral:
  ventoinha baixa/alta, bicos 1–4, borboleta, bomba, cânister,
  relé A/C e PTC 1–3.
  Toque seleciona e abre a
  confirmação; durante o teste, botão, cartão e peça no 3D ficam
  em destaque pulsante com “TESTANDO”. Ao terminar, mostram
  “CONCLUÍDO” ou “FALHA”.
- **Cilindros 1–4:** botões no cartão Bicos injetores. Cada um usa
  o teste verificado do bico do cilindro, com RPM e contador de
  falhas de combustão antes/depois.
- Principais: borboleta, bomba, ventoinha baixa/alta, cânister e
  bicos 1–4.
- Equipamento opcional: relé do ar-condicionado e aquecedores
  PTC 1–3. Bomba e válvula de tanque adicional foram removidas:
  Renault brasileiro não tem tanque adicional.
- **Sensores:** seção própria com 21 parâmetros OBD2 e 55 leituras
  proprietárias V42 somente leitura, valores/unidades/estados,
  Atualizar, Leitura contínua e destaque no cartão/3D. OBD2 mostra
  a referência já catalogada; V42 mostra “Sem padrão definido”.
  Nenhuma adaptação é escrita ou resetada. Falhas OBD2 podem ser apagadas somente pelo botão próprio **Apagar falhas OBD2**, com confirmação e aviso; nunca automaticamente e sem apagar falhas da UCH.
  Borboleta é leitura/referência, com teste seguro do atuador; sem
  escrita de offset ou adaptação.

Sensores V42 incluem trilhas de pedal/borboleta, MAP, temperaturas,
sondas, avanço, detonação e falhas de combustão por cilindro,
riqueza, tempos de injeção, alimentações, pressão atmosférica,
pedido de ventoinha, freio, embreagem e ar-condicionado opcional.

## Segurança

Antes de acionar ou ler DIDs proprietários, o aplicativo identifica
a central por `2180`. Só continua com V42_2A, Vdiag 04/06,
fornecedor PIV, software 002A e versão aceita.

Checklist obrigatório:

- Carro parado, freio de mão, neutro.
- Motor desligado, ignição ligada.
- Área livre.
- Confirmação de acionamento.

Um atuador por vez, 3 s, Stop, sessão padrão e restauração do
adaptador. Erro encerra sem repetição automática.

## UCH

KWP2000/K-line, endereço 26, Vdiag 08/09/0E/0F. Identificação e
leitura/backup antes de teste, configuração ou parâmetro.
14 atuadores selecionáveis pelo cartão inteiro, 16 configurações
reversíveis e 27 parâmetros
(25 editáveis com limites; 2 somente leitura por escala incerta),
além de estados/entradas/saídas/valores e 12 falhas somente
leitura, sem apagar. Um teste/escrita por vez, com checklist,
Stop, verificação e restauração do adaptador/backup.

### Padrão da definição

Após **Ler UCH**, a revisão compara 43 itens com os modelos de
escrita de fábrica da definição `UCH_transv`: 16 configurações e
27 parâmetros. São 38 ajustáveis e 5 não ajustáveis. A lista
**Diferente do padrão** mostra atual • padrão e a confirmação pergunta “Deseja fazer o ajuste?”, permite seleção
individual, **Selecionar todos** e **Limpar seleção**. Nada é
aplicado automaticamente: **Aplicar selecionados** salva backup
pré-ajuste separado, exige checklist/confirmação, escreve um item
por vez e relê/verifica cada escrita. **Restaurar pré-ajuste**
volta somente os itens ajustáveis desse backup.

Não ajustáveis na revisão: botão de trava de 1/2 posições, chave
com controle RF, botões da chave RF e os 2 parâmetros de escala
incerta. Alarme, imobilizador/chave, airbag, diesel F8Q e APV
não entram no ajuste.

Alarme perimétrico/adicional e buzzer de reboque são somente
leitura. Não há ligação de transponder/verlog, proteção
perimétrica acionável, imobilizador, aprendizagem de chave, PIN,
EEPROM, VIN, diesel F8Q, presença de airbag ou escrita de
odômetro.

Painel B90 sem módulo diagnóstico endereçável: nenhum comando é
enviado.

## Quilometragem

Registro manual local: hodômetro inicial, distâncias com data e
observação, total estimado, histórico, editar/excluir, importar
texto e compartilhar texto/CSV. Não altera painel nem EEPROM.

## Auditoria de clicáveis (1.3.1)

Todos os botões, cartões, abas, linhas, checkboxes e diálogos foram
inventariados e conferidos no código (`tools/audit_clickables.py`,
rodado pelo `build.sh`): conexão, Motor/UCH/Painel/Km, atuadores
laterais e detalhados, cilindros, sensores, configurações,
parâmetros, estados, falhas, backup/restauração e quilometragem.
Correções: linha inteira de configuração/parâmetro UCH clicável,
estados/falhas e Painel com retorno ao toque, cartão do histórico
Km abre edição, checkbox do checklist com 52dp, retorno ao toque
durante operação ocupada ou conexão repetida e diálogos de Km que
não fecham com valor inválido. Auditoria de código/testes JVM;
sem emulador neste ambiente e ainda não testado no celular/carro.

## Build

```bash
./build.sh
```

APK: `dist/sandero-atuadores-debug.apk`.

Prévias: `preview/08-tela-inicial.png`,
`preview/09-modelo3d-sensores.png`, `preview/10-sensores.png`,
`preview/12-uch.png`,
`preview/13-uch-completa-km.png`,
`preview/14-selecao-atuadores.png`,
`preview/15-botoes-3d-cilindros.png`,
`preview/16-auditoria-clicaveis.png`,
`preview/17-padrao-uch.png`,
`preview/18-diagnostico-conexao.png`,
`preview/19-transporte-kline.png`,
`preview/20-startcommunication-kwp.png`,
`preview/21-sequencia-renault-kwp.png`,
`preview/22-clone-comandos-espacados.png` e modelos em
`preview/04`–`07`.

## Correção de comunicação 1.4.1

Após teste no carro com `OK NO DATA`, `SEARCHING... OK NO DATA` e
recusa de `ATFI`, o transporte foi corrigido:

- `baudrate=10400` da definição DDT é tratado como velocidade CAN
  não informada; V42 7E0/7E8 usa ISO 15765-4 11 bits/500 kbit/s
  (`ATSP6`), com `ATH1`, `ATSH7E0`, `ATCRA7E8`, `ATCAF1` e timeout.
- Se `2180` não responder, tenta somente leitura sem filtro
  restritivo/cabeçalho, depois TesterPresent e sessão de leitura.
  `NO DATA` é “sem resposta/protocolo não detectado”; “central
  incompatível” só aparece se `6180` for decodificado e não bater.
- UCH: se o clone recusar `ATFI`, tenta `ATSI` e depois o pedido
  somente leitura `2180` com `ATSH8126F1`/`ATSP5` para disparar a
  inicialização KWP. Identificação continua obrigatória antes de
  atuador ou escrita.
- **Diagnóstico de conexão** no cartão de conexão mostra/compartilha
  `ATI`, `ATRV`, `ATDP`, `ATDPN` e o registro de comandos/respostas,
  removendo MAC e respostas longas.

Ainda não retestado no carro após esta correção.

## Correção de transporte 1.4.2

Diagnóstico real da 1.4.1: adaptador clone `ELM327 v1.5`,
`ATRV 12.2V`, `ATDP AUTO`, `ATDPN A5`; `0100` em automático deu
`SEARCHING... OK NO DATA` e em `ATSP6` deu `CAN ERROR`. Ou seja,
protocolo salvo/detectado 5 (ISO14230-4 KWP fast init) e CAN sem
resposta: a V42 deste Sandero 2009/10 D4D provavelmente está em
K-line/KWP2000, apesar de a definição enviada dizer CAN 7E0/7E8
com endereço funcional `7A`.

- Identificação V42 somente leitura `2180` tenta, nesta ordem sem
  transporte conhecido: CAN `ATSP6` 7E0/7E8; KWP2000 rápido
  `ATSP5` com cabeçalho `817AF1` (`ATFI`, se o clone recusar
  `ATSI`/pedido direto); KWP2000 lento `ATSP4` com `817AF1`.
- Atuadores e sensores proprietários só são liberados se `6180`
  decodificar V42_2A, Vdiag 04/06, fornecedor PIV, software 002A
  e versão aceita, seja CAN ou K-line. O transporte que respondeu
  fica guardado e é tentado primeiro na sessão, testes e sensores;
  Stop, sessão padrão e restauração seguem esse transporte.
- Sensores OBD2: com `ATDPN A5`, usa K-line/KWP (`ATSP5`) antes de
  CAN e não força `ATSP6`; se necessário tenta `ATSP4` e ISO 9141
  `ATSP3`/`686AF1`, sempre somente leitura. O protocolo OBD2 que
  responder `4100` fica guardado para os PIDs.
- **Diagnóstico de conexão** mostra as tentativas CAN/K-line, qual
  transporte respondeu e o transporte guardado.
- Sem resposta em nenhum transporte, a mensagem pede verificar a
  ignição ligada, sem chamar a central de incompatível.

APK com nome único de versão: `dist/sandero-atuadores-1.4.2.apk`
(cópia também em `~/workspace/your_files/`). Ainda não retestado
no carro após esta correção.

## Correção de inicialização KWP 1.4.3

Print real da 1.4.2: OBD2 genérico respondeu `4100` em
`ATDPN A5`, ignição ligada, mas a identificação V42 falhou com
CAN `UNABLE TO CONNECT`/`NO DATA` e K-line `ATSP5 817AF1`
`ATFI=?`, `ATSI=OK`, `2180=BUS INIT: OK | NO DATA`.

- `ATSI`/`BUS INIT OK` não basta: após a inicialização do
  barramento, o aplicativo envia StartCommunication `81` e
  aguarda `C1`/key bytes antes do `2180`. Se o ELM já tiver
  iniciado a comunicação e `81` voltar negativo (`7F81`) ou sem
  dados, a resposta é registrada e o `2180` somente leitura ainda
  é tentado, sem travar.
- Variantes somente leitura, uma por vez e com reinicialização
  limpa (`ATPC` quando aceito + reconfiguração) entre elas:
  `ATSP5 817AF1 + 81 + 2180`; `ATSP4 817AF1 + ATSI + 81 + 2180`;
  `ATSP5 827AF1 + 2180`; `ATSP4 827AF1 + 2180`. Na variante 82,
  o `81` (1 byte) vai com cabeçalho `817AF1` e o `2180` (2 bytes)
  com `827AF1`.
- Mesma lógica na UCH: `8126F1`/`8226F1` em `ATSP5`/`ATSP4`, com
  StartCommunication antes do `2180`.
- Nenhum atuador/configuração é liberado sem `6180` compatível
  (V42_2A Vdiag 04/06 PIV 002A; UCH Vdiag 08/09/0E/0F). O
  transporte e o cabeçalho que responderem ficam guardados e são
  tentados primeiro; se a variante vencedora for 82, os pedidos
  seguintes ajustam o byte de comprimento do cabeçalho para o
  tamanho real de cada pedido.
- TesterPresent `3E01`/`3E00` não é enviado antes da
  identificação; só depois que uma sessão responder.
- **Diagnóstico de conexão** mostra cada variante, `ATFI`/`ATSI`,
  StartCommunication `81`/`C1`, `2180` e os transportes/cabeçalhos
  guardados de V42 e UCH.

APK com nome único de versão: `dist/sandero-atuadores-1.4.3.apk`
(cópia também em `~/workspace/your_files/`). Ainda não retestado
no carro após esta correção.


## Correção de sequência Renault KWP 1.4.4

Print real da 1.4.3: K-line `ATSP5 817AF1` com `ATFI=?`,
`ATSI=OK`, `81=BUS INIT: OK | NO DATA`, `2180=NO DATA`;
`direto81=BUS INIT: ERROR`; `ATSP4 ATSI=OK` e
`81=BUS INIT: ERROR`. O erro era inicializar sem `ATIIA`
(endereço de inicialização) e ainda enviar StartCommunication
`81` manual.

- Motor 7A e UCH 26 usam a sequência exata DDT4All/PyRen:
  `ATH1`, `ATKW0`, `ATSH81<alvo>F1`, `ATSW96`,
  `ATWM81<alvo>F13E`, `ATIB10`, `ATSTFF`, `ATAT0`.
- Slow init PyRen primeiro: `ATSP4`, `ATIIA<alvo>`, `ATSI`;
  com `BUS INIT OK`, `ATAT1` e `2180` direto, sem `81` manual
  (o ELM327 já faz o start communication na inicialização).
- Se slow falhar, fast init DDT: `ATSP5`, `ATIIA<alvo>`, `ATFI`,
  `ATAT1`; se o clone recusar `ATFI` com `?`, o próprio `2180`
  dispara o fast init.
- Se o primeiro `2180` não identificar, abre sessão `10C0` e
  repete `2180` uma vez, voltando para `1081`. Variantes
  `827AF1`/`8226F1` e `direto81` foram removidas.
- **Diagnóstico de conexão** registra cada AT e resposta da
  sequência, do init, do `2180` e do `10C0`/`1081`.
- Nenhum atuador/configuração é liberado sem `6180` compatível
  (V42_2A Vdiag 04/06 PIV 002A; UCH Vdiag 08/09/0E/0F). O
  transporte vencedor (slow/fast) fica guardado e é tentado
  primeiro; CAN continua apenas como fallback do motor.

APK com nome único de versão: `dist/sandero-atuadores-1.4.4.apk`
(cópia também em `~/workspace/your_files/`). Ainda não retestado
no carro após esta correção.

### Auditoria completa de inicialização/comunicação (1.4.4)

Revisão de todos os caminhos antes da entrega, sem correção
pontual:

- **Um comando por vez:** executor único na tela, `busy`/
  leitura contínua mutuamente exclusivos e trava no cliente
  ELM327. Cada comando espera o prompt `>`; timeout ou resposta
  anormal fecha a conexão para não dessincronizar. Tetos:
  AT 3–5 s, slow init 15 s, fast init 10 s, identificação
  15 s, sessão 10 s, sessão padrão/Stop 5 s, OBD2 10 s,
  PID 6 s, DID V42 5 s, UCH 8 s.
- **Drenagem:** antes de trocar protocolo, `ATPC` (e `ATWS`
  se o clone recusar `ATPC`), espera de prompt/quietude e
  descarte registrado de `SEARCHING`/`CAN ERROR`/`UNABLE`/
  `NO DATA` pendente. Erro de barramento atrasado nunca é
  classificado como “sem suporte a ATSP5”: o AT é repetido
  uma vez após drenar e, se persistir, a tentativa continua
  até o init/`2180` provar ou não o transporte.
- **Formatação:** nenhum caminho assume estado herdado.
  `ATE0` (eco), `ATL0` (linefeed), `ATS0` (espaços),
  `ATH0`/`ATH1` (cabeçalho) e `ATAL` (mensagem longa) são
  reaplicados. Parsers também aceitam eco, espaços,
  cabeçalho KWP/CAN, byte de comprimento e checksum final
  (checksum/length são validados pelo ELM327; o aplicativo
  ignora o checksum ao extrair o payload).
- **Inicialização do adaptador:** `ATZ`; se recusado, `ATWS`;
  drenagem; formatação sem cabeçalho; `ATAT1`; `ATI`, `ATRV`,
  `ATDP`, `ATDPN`. `ATDPN A5` com eco é lido como protocolo 5.
- **OBD2 genérico:** transporte validado primeiro. Com
  `ATDPN A5`, automático salvo (`ATSP0`, que respondeu
  `4100`), KWP padrão rápido, Renault lento/rápido `817AF1`,
  ISO 9141 `ATSP3`/`686AF1`; CAN não é forçado. Sem pista:
  automático, CAN, Renault lento/rápido, ISO 9141. OBD2
  padrão usa `ATKW0`, `ATIB10`, `ATSTFF`, `ATAT0`,
  `ATSP3/4/5`, `ATIIA33`; clone sem `ATFI` cai para o pedido
  direto, sem `ATSI` em protocolo rápido. Depois do init,
  `ATAT1`.
- **V42/UCH Renault KWP:** formatação do adaptador e setup
  exato `ATH1`, `ATKW0`, `ATSH81<alvo>F1`, `ATSW96`,
  `ATWM81<alvo>F13E` (wakeup TesterPresent `3E`),
  `ATIB10`, `ATSTFF`, `ATAT0`; slow PyRen
  `ATSP4`/`ATIIA<alvo>`/`ATSI`, `BUS INIT OK`, `ATAT1`,
  `2180`; se falhar, fast DDT `ATSP5`/`ATIIA<alvo>`/`ATFI`,
  `ATAT1`, `2180` direto se `ATFI=?`. Alvo motor `7A`,
  UCH `26`. Sem `81` manual e sem cabeçalho `82xxF1`. Se o
  primeiro `2180` não identificar: `10C0`, repetir `2180`
  uma vez e voltar `1081`.
- **V42 CAN (fallback):** `ATPC`, drenagem, formatação com
  cabeçalho, `ATSP6` (ou 7/8/9 conforme ID/velocidade real da
  definição; `10400` não é velocidade CAN), `ATSH7E0`,
  `ATCRA7E8` no modo estrito, `ATCAF1`, `ATSTFF`, `ATAT0`
  até identificar. Modos: filtro, sem filtro e sessão de
  leitura `10C0`/`2180`/`1081`. `CAN ERROR` encerra as
  variações CAN.
- **Sessões/Stop:** atuador V42 só após `6180` compatível,
  `10C0`, Start, TesterPresent `3E01` no meio da janela,
  Status, Stop somente se Start foi enviado e `1081`
  somente se a sessão abriu. UCH só após `6180` compatível;
  leitura sem sessão, atuador/escrita com `10C0`, Stop UCH
  mesmo se a resposta do Start se perder, verificação da
  escrita e `1081` antes de restaurar. Plano XML importado
  sem identificação `6180` conferida nasce bloqueado.
- **Restauração:** `ATPC`, drenagem, `ATD`; se recusado,
  `ATWS` e depois `ATZ`; formatação sem cabeçalho, `ATAT1`,
  `ATSP0`. Falha de restauração desconecta para não deixar
  wakeup, cabeçalho, filtro, `ATIIA` ou protocolo alterado.
- **Testes simulados:** `ATDPN A5` com eco, `SEARCHING`
  + `4100`, `CAN ERROR`, `ATFI=?`, `ATSI OK`,
  `BUS INIT OK`, `BUS INIT OK | NO DATA`,
  `BUS INIT ERROR`, `NO DATA`, eco/cabeçalho/espaços/
  checksum em OBD2, V42 `6180` e UCH `6180`.


## Compatibilidade com clone 1.4.5

Print real da UCH na 1.4.4: `ATKW0` respondeu `1:-- 2:--`
(o clone interpretou como consulta `ATKW`, sem desligar o
keyword check), `ATIB10=KBusBaud=10400 OK`, `ATSI=?`,
`ATFI=?` e `2180`/`10C0=BUS INIT: ERROR`. A definição UCH é
KWP2000 com fast init, endereço 26 e key bytes F1/26.

- Motor 7A e UCH 26 usam comandos com espaços, como
  DDT4All/PyRen: `AT KW0`, `AT FI`, `AT SI`, `AT IIA 26`/`7A`,
  `AT SH 81 26 F1`, `AT WM 81 26 F1 3E`, `AT SW 96`,
  `AT IB 10`, `AT ST FF`, `AT AT 0/1` e `AT SP 4/5`.
- Resposta `1:-- 2:--` é detectada como consulta não aplicada:
  repete `AT KW0` e só aceita `OK` como keyword check desligado.
  `KBusBaud=10400 OK` conta como OK. Recusa de outra forma tenta
  a forma alternativa espaçada/compacta uma vez.
- Se `AT FI`/`AT SI` espaçados funcionarem, são usados; se
  responderem `?`, o pedido direto `2180` dispara a
  inicialização. A UCH não encerra sem tentar o fast init
  espaçado com `AT KW0` aplicado, mesmo se o slow falhar no setup.
- Mensagem de erro curta: só inicialização e respostas
  relevantes (`AT SI`/`AT FI`, `2180`, `10C0`, falhas/retry).
  Todos os AT OK ficam somente no **Diagnóstico de conexão**.

APK com nome único de versão: `dist/sandero-atuadores-1.4.5.apk`
(cópia também em `~/workspace/your_files/`). Ainda não retestado
no carro após esta correção.

## Versão final 2.0.0

Print real da UCH na 1.4.5: `AT KW0` também respondeu
`1:-- 2:--` duas vezes e o aplicativo bloqueou slow/fast sem
tentar inicializar.

- Tenta as quatro variantes: `ATKW0`, `AT KW0`, `ATKW 0` e
  `AT KW 0`, no motor, na UCH e no OBD2 padrão.
- Se nenhuma responder `OK`, registra somente
  `keyword check não desligado` no erro curto e continua
  `AT SI`/`AT FI`/pedido direto `2180`. As keywords da UCH
  podem passar na conferência ou o clone pode ignorá-la.
- O log completo de cada variante fica no **Diagnóstico de
  conexão**.

APK final com nome único de versão: `dist/sandero-atuadores-2.0.0.apk`
(cópia também em `~/workspace/your_files/`). Ainda não retestado
no carro após esta correção.

Revisão final de comunicação com as respostas reais do clone:
OBD2 `A5` responde `4100`; `CAN ERROR`; `AT FI`/`AT SI`
respondem `?`; `ATKW0`/`AT KW0` respondem `1:-- 2:--`;
`AT IB 10=KBusBaud=10400 OK`; `BUS INIT OK/ERROR`; `NO DATA`.
Motor 7A e UCH 26 tentam slow/fast, comandos espaçados e
compactos quando aplicável, pedido direto `2180`, sessão
`10C0` e identificação obrigatória antes de atuador/configuração.
Capacidades ausentes do adaptador são lembradas na conexão para
não repetir tentativas inúteis. (A mensagem final dessa versão foi
substituída na 2.5.0 por erro curto, sem culpar o adaptador.)


## Versão final 2.1.0 — modelo Car Scanner + cabeçalho dinâmico

Causa raiz reavaliada pelos prints: OBD2 genérico responde nos
dois adaptadores; na UCH, o pedido direto `2180` deu
`BUS INIT: OK | NO DATA`. O clone não ajusta o byte de
comprimento do cabeçalho KWP: `ATSH8126F1` declara 1 byte, mas
`2180` tem 2 bytes, e a UCH ignora o quadro truncado.

- Cabeçalho KWP dinâmico pelo tamanho real do pedido, motor 7A
  e UCH 26: 1 byte `81<alvo>F1`, 2 bytes `82<alvo>F1`
  (`2180`/`10C0`/`1081`), 3 bytes `83<alvo>F1`, etc. `ATSH`
  troca só quando alvo/comprimento mudam; `ATAL` ligado.
- Fast init: `AT SP 5`, `AT IIA <alvo>`, cabeçalho `82<alvo>F1`,
  pedido direto `2180` sem depender de `AT FI`. Slow init:
  `AT SP 4`, `AT IIA <alvo>`, cabeçalho `82<alvo>F1`, `2180`
  direto/`AT SI` se suportado. `ATKW0` não bloqueia.
- Identificação `6180` continua obrigatória antes de atuador,
  configuração ou parâmetro; sessão e Stop usam o mesmo
  cabeçalho dinâmico.
- Fluxo no modelo do Car Scanner, sem copiar código/marca:
  perfil Renault → conectar adaptador → detectar protocolo →
  dados ao vivo/falhas OBD2 → módulos Motor/UCH. Terminal/log
  claro no botão **Terminal / log**.
- A sessão OBD2 que já respondeu `4100` é reaproveitada para
  V42/UCH trocando só `ATH1`/`ATAL`, `AT IIA` e o cabeçalho
  dinâmico, sem `ATPC`/reinicialização do barramento à toa. Se
  o adaptador voltou ao padrão, restabelece primeiro o OBD2
  simples guardado (`0100`) e reaproveita essa sessão.
- Falhas OBD2 confirmadas/pendentes (`03`/`07`) somente
  leitura, na tela de dados ao vivo.

APK final com nome único de versão:
`dist/sandero-atuadores-2.1.0.apk` (cópia também em
`~/workspace/your_files/`). Ainda não retestado no carro após
esta correção.


## Engenharia reversa de interoperabilidade (2.2.0)

Sem copiar código/marca/licença do Car Scanner: logs públicos de
interoperabilidade ELM327 mostram inicialização genérica com
`ATD`, `ATD0`, `ATE0`, `ATH1`, `ATSP0`, `ATM0`, `ATS0`, `ATAT1`,
`ATAL`, `ATST32`, seguida de `0100`. Diferenças corrigidas em
relação às versões anteriores: não começar com `ATZ` (apagava o
protocolo salvo A5), manter cabeçalhos ligados, usar timeout curto
`ATST32` no OBD2 genérico e reaproveitar a sessão já inicializada
para motor 7A/UCH 26 trocando só `ATH1`/`ATAL`/`ATAT1`/`ATST32` e
o cabeçalho KWP dinâmico (`82<alvo>F1` para `2180`), sem `AT IIA`
no reuso. Se o módulo não responder nessa sessão, mantém-se a
sequência Renault DDT/PyRen slow/fast com `AT IIA`, `AT SW 96`,
`AT WM 81<alvo>F13E`, `AT IB 10`, `AT ST FF`, `AT AT 0/1`.
Identificação `2180`→`6180` compatível continua obrigatória antes
de atuador/configuração.

## Inspeção do APK enviado (2.3.0)

APK Car Scanner 2.1.50 inspecionado em sandbox, sem executar e sem
copiar código proprietário. É Xamarin/MAUI: DEX, assemblies .NET em
`libassemblies...blob.so` e recursos/perfis comprimidos. Strings
legíveis encontradas: inicialização forçada `ATZ;ATE0`, opção de
enviar comando `ATST` com valor `64`, campos `tbProtocol`/`tbATST`,
`AdvancedELM327`, `KWP2000`/`KWPBaudRate`, perfil
Renault/Nissan/Dacia, `SiriusD42` e `Renault.EPS`. Não apareceu
string legível de inicialização específica Logan/Sandero/UCH/V42,
nem `817AF1`/`8126F1`/`2180`/`10C0`; esses dados, se existirem,
estão nos perfis comprimidos/obfuscados.

Sequência equivalente própria aplicada: `ATZ`, `ATE0`, `ATH1`,
`ATSP0`, `ATM0`, `ATS0`, `ATAT1`, `ATAL`, `ATST64`, depois `0100`.
Motor 7A/UCH 26 reaproveitam a sessão que respondeu, trocando só
`ATH1`/`ATAL`/`ATAT1`/`ATST64` e cabeçalho KWP dinâmico
`82<alvo>F1` para `2180`; reserva Renault slow/fast mantida.
Identificação `6180` compatível continua obrigatória.

APK final: `dist/sandero-atuadores-2.3.0.apk` (cópia em
`~/workspace/your_files/`). Ainda não retestado no carro.

## Códigos Renault do APK (2.4.0)

Inspeção aprofundada somente Renault, em sandbox, sem executar o
APK e sem copiar código proprietário: o blob
`libassemblies.armeabi-v7a.blob.so` (XABA) foi aberto e o assembly
`CarScannerMaui.dll` (XALZ/LZ4, 39.970.304 bytes) foi lido nas
strings UTF-16. Códigos Renault concretos encontrados:

- Modelo de módulo KWP: `ATSH81` + endereço +
  `F1;ATSW96;ATIB10;ATSP` + protocolo + `;ATFI;`, ao lado dos
  rótulos `(KWP fast)`, `(KWP 5baud)`, `(KWP)` e da lista de
  módulos com `UCH`, `Airbag #2`, `ABS #1/#2`, `Direction assist`.
- Sessão Renault/Dacia: `renault`/`dacia` junto de `1081`/`10C0`;
  `ATIIA7A` existe nas strings de inicialização.
- Perfis/recursos: `Sirius D42 (EN/RU)`, `Renault.db`,
  `Renault.renault.db`, `RenaultFapVer1/2/3` e bancos Renault
  modernos (EMS/EDC/Cluster/BCM). Não há string `Logan`/`Sandero`
  nem perfil UCH/V42 legível; os bancos `.db` embutidos não foram
  abertos/copiados.

Equivalente próprio aplicado como primeira tentativa da UCH 26 e
do motor 7A, na ordem e forma compacta encontradas:
`ATSH81<alvo>F1`, `ATSW96`, `ATIB10`, `ATSP5`, `ATFI`, depois
`2180` direto com cabeçalho fixo `81<alvo>F1`; variante 5 baud com
`ATSP4`/`ATSI`. Sem `ATIIA`/`ATWM`/`ATKW0`/`ATSTFF` antes dessa
sequência. Se `ATFI`/`ATSI` for recusado pelo clone, o `2180`
direto dispara a inicialização. Reuso da sessão OBD2 e sequência
DDT/PyRen continuam como reserva; identificação `6180` compatível
segue obrigatória antes de atuador/configuração.

APK final: `dist/sandero-atuadores-2.4.0.apk` (cópia em
`~/workspace/your_files/`). Ainda não retestado no carro.

## Correção UCH NO DATA + Terminal somente leitura (2.5.0)

Print real: UCH com `NO DATA` em todas as tentativas. Correções sem
culpar o adaptador:

- **Erro curto na tela:** removidas a recomendação de trocar de
  adaptador e a lista gigante de tentativas da mensagem de erro.
  Agora é só módulo + última resposta relevante, por exemplo:
  “Sem resposta da UCH. Última resposta: 2180 = NO DATA. Abra
  Terminal / log.” O log completo continua no diagnóstico
  (Terminal / log, **Diagnóstico de conexão**, **Copiar log**).
- **Terminal manual (modelo Car Scanner):** aba **Terminal** e botão
  **Terminal / log**; campo de comando, **Enviar**, log rolável com
  `> comando` e resposta, **Copiar log** (sanitizado) e **Limpar**.
  Somente leitura: comandos AT do adaptador e pedidos de leitura
  conhecidos (`01`/`02`/`03`/`07`/`09`, `21xx`, `22xxxx`, `3E`,
  `10C0`/`1081`). Escrita/atuador/apagar (`31`/`30`/`3B`/`2E`/`14`/
  `04`/`27`/`28` etc.), `ATPP` e wakeup `ATWM` fora do
  TesterPresent padrão são sempre bloqueados com mensagem curta —
  o terminal nunca libera escrita manual. Identificação `6180`
  continua obrigatória nos fluxos normais de atuador/escrita.
  Formato hex/AT validado, timeout por tipo de comando, um comando
  por vez, respeitando operação ocupada/leitura contínua/conexão.
  Exemplo manual UCH: `ATSP5`, `ATSH8226F1`, `ATFI`, `2180`.
- **Sessão limpa:** se o `2180` de uma variante não identificar, o
  barramento/adaptador é reinicializado entre as tentativas
  (`ATPC`/`ATWS` + drenagem, ou a reinicialização da própria
  variante) e só então `10C0` é enviado primeiro numa
  inicialização limpa, seguido de `2180` e volta com `1081`. Não se
  envia mais `10C0` na mesma sessão morta após `NO DATA`. Vale para
  UCH e motor (mesmo helper). Variantes idênticas (mesmo
  transporte/cabeçalho) não repetem na mesma identificação;
  identificação `6180` compatível continua obrigatória antes de
  qualquer atuador/escrita.

### Definição UCH local: verificado e não informado

Arquivo `base-inspecao/candidatos/UCH_transv_7_1_20130122T095956.json`,
bloco `obd` conferido diretamente:

- Verificado: `ecuname` “UCH transv 7_1”; `protocol` `KWP2000`;
  `fastinit` `true`; `funcaddr` `"26"` — endereço em hex, ou seja
  `0x26`; `funcname` `UCBIC/BFR`; `kw1` `F1`; `kw2` `26`. O pedido
  de identificação da definição é `2180` (`Lecture Ident.
  Calculateur`, `minbytes` 26).
- Não informado na definição: baudrate, pinagem do conector e
  condições de acesso (ignição/motor/portas etc.) não constam do
  bloco `obd` nem de campo equivalente no arquivo; nada disso foi
  inventado a partir da definição.
- Baud no código (não na definição): as sequências Renault do
  aplicativo enviam `ATIB10`/`AT IB 10` (`ElmTransport`), e o clone
  real já respondeu `KBusBaud=10400 OK` a esse comando (print
  registrado nas versões anteriores). É o único baud citado: vem do
  comando do aplicativo/resposta do adaptador, não da definição
  UCH.

APK final: `dist/sandero-atuadores-2.5.0.apk` (cópia em
`~/workspace/your_files/`). Ainda não testado no carro.


## Projetos enviados integrados (2.6.0)

- **Atuadores CAN v02:** sequência `ATZ/ATE0/ATL0/ATS0/ATH1/ATSP6/ATSH7E0/ATCRA7E8`
  como alternativa real do motor quando o transporte KWP não é o
  conhecido, e reserva quando KWP falha. A identificação somente
  leitura `2180 → 6180` compatível continua obrigatória também por
  CAN; sem ela nenhum Output Control é enviado. Sessão, Stop e
  restauração seguem o fluxo normal.
- **OBD2 genérico:** PIDs `010C/0105/010D/010B/010F` (entre os 14 já
  existentes), falhas confirmadas/pendentes `03/07` e apagar falhas
  `04` somente pelo botão **Apagar falhas OBD2** com confirmação.
  Terminal continua bloqueando `04`.
- Ainda não comprovado no carro abrindo UCH/motor proprietário.

## Auditoria externa corrigida (2.7.0)

1. **Definições:** plano mínimo verificado embutido, sem base inteira:
   motor `V42_2A_56_V05`, UCH `UCH_transv_7_1_20130122T095956`.
   Origem/versão aparecem no log e no diagnóstico. Mensagem antiga
   de falta de definição removida; plano sem definição verificada
   continua bloqueado.
2. **Não comprovado:** tela inicial e log dizem que atuadores não
   estão comprovados no carro até identificação real. Botões
   **Testar** do motor/UCH ficam **Bloqueado** até identificar o
   módulo; motor tem botão **Identificar motor (6180)** e UCH exige
   **Ler UCH**.
3. **Protocolos separados:** OBD2 genérico não libera atuador.
   Identificação exige endereço de origem esperado (`7A`, `26` ou
   CAN `7E8` quando há cabeçalho) + `6180` + Vdiag, fornecedor,
   software e versão compatíveis.
4. **Clone:** capacidades pela resposta real nesta conexão;
   comando AT recusado é lembrado e não repetido, e o diagnóstico
   lista ATKW0/AT SI/AT FI/comandos recusados. Número comercial
   1.45/2.0 não é usado como prova.
5. **Escrita UCH:** allowlist exata de configuração/parâmetro,
   código/escala/faixa, valor exato na escala, backup atual salvo
   antes, confirmação/checklist, leitura antes/depois, comparação
   dos demais itens e restauração tentada se divergir. Backup de
   outra identificação UCH não restaura.

Ainda não comprovado no carro: nenhuma identificação `6180`
compatível de motor/UCH foi registrada até esta versão.


## Ponto 1 — definições DDT completas (2.8.0)

O APK incorpora como assets íntegros, com SHA-256 conferido na
inicialização, somente os dois módulos relevantes:

- `DDT-Training_V42_2A_56_V05_20121127T094220.json` + `.layout`
  (636 pedidos, 836 dados);
- `UCH_transv_7_1_20130122T095956.json` + `.layout`
  (111 pedidos, 264 dados).

Na abertura, o aplicativo parseia JSON/layout, registra nome,
protocolo, endereço, contagens, origem e hashes no log, usa o JSON
V42 incorporado para identificação/atuadores e valida os catálogos
de sensores V42 e pedidos UCH contra os assets. Não incorpora a
base ECU inteira nem ABS/airbag.

## Conexões — comparação Car Scanner (2.8.5)

ZIP descompilado do Car Scanner 2.1.50 inspecionado em sandbox, sem
executar e sem copiar código proprietário. Transportes dele:
Bluetooth clássico SPP (inclusive insecure), Bluetooth LE, Wi-Fi
ELM327 (endereços/portas usuais 192.168.0.10:35000,
192.168.1.10:35000, 192.168.0.10:30000, 169.254.1.10:23,
192.168.0.74:23) e USB serial. Inicialização legível:
`ATZ;ATE0`, opção `ATST` 64, `AdvancedELM327`, `KWP2000`/
`KWPBaudRate`; módulo Renault KWP já incorporado nas versões
anteriores (`ATSH81<alvo>F1;ATSW96;ATIB10;ATSP5;ATFI;` fast ou
`ATSP4;ATSI` 5 baud, sessão `10C0/1081`).

O Sandero Atuadores já tinha SPP normal/insecure no UUID
`00001101-0000-1000-8000-00805F9B34FB`, `cancelDiscovery`,
timeout de conexão, `ATZ;ATE0`, `ATST64`, detecção OBD2,
reuso da sessão e sequência Renault KWP. Lacuna aproveitada:
tentativas de recuperação de conexão. Agora são até 4 tentativas
curtas — SPP normal, insecure, normal, insecure — com espera de
600/1200/600 ms e cancelamento ao desconectar. BLE/Wi-Fi/USB não
foram adicionados: o adaptador do carro é Bluetooth clássico
`OBDII`, e esses transportes exigiriam permissões/fluxos novos sem
necessidade comprovada. Identificação `6180` compatível continua
obrigatória antes de atuador/escrita. Ainda não comprovado no carro.


## Sensores — comparação Car Scanner (2.8.6)

ZIP descompilado inspecionado em sandbox, sem executar e sem copiar
código/banco proprietário. Na parte legível ele tem catálogo amplo de
PIDs OBD2 padrão (`PID_0101` em diante), editor de PID personalizado
com fórmula/multiplicador/offset, gráficos com mínimo/média/máximo,
gravador com exportação CSV e velocidade/altitude por GPS. Referências
Renault legíveis: perfil Renault/Nissan/Dacia, `Renault.EPS`, FAP e
Sirius D42; sem definição Sandero/Logan, Valeo V42 ou UCH B90 legível.

O Sandero Atuadores já tinha descoberta de PIDs suportados
(`0100/0120/0140`), leitura contínua e 55 leituras V42 da definição.
Lacunas aproveitadas sem inventar escala: 7 PIDs OBD2 padrão a mais,
somente quando o carro anuncia suporte — pedal E `014A`, borboleta
relativa `0145`, borboleta comandada `014C`, pressão barométrica
`0133`, tempo desde partida `011F`, distância com luz de injeção
`0121` e nível de combustível `012F` — total 21 OBD2. Cada leitura
(Atualizar ou contínua) vira amostra em memória, até 5.000, com
**CSV sensores** para compartilhar OBD2+V42 e **Limpar registro**.
Gráfico não foi adicionado e GPS não foi adicionado: exigiria
permissão de localização sem necessidade comprovada. Ainda não
comprovado no carro.


## Gráfico em Dados ao vivo (2.8.8)

Sem aba Gráficos separada: no modelo de fluxo/cartões do aplicativo
de referência enviado pelo usuário, sem copiar código, marca ou
assets, o gráfico fica no cartão principal de **Dados ao vivo**,
acima dos cartões de sensores. Desenha a linha temporal das amostras
reais já registradas (até 5.000, as mesmas do CSV sensores): seleção
por botão ou tocando no cartão de qualquer sensor OBD2 (21 PIDs) ou
V42 numérico da definição, eixo Y com escala, eixo de tempo,
atual/mínimo/média/máximo e contagem de amostras. Atualiza a cada
amostra durante a leitura contínua e ao Atualizar. Sem amostras
mostra estado vazio, sem valor inventado; estado V42 em texto mostra
que não tem gráfico numérico. **CSV sensores** e **Limpar registro**
ficam na mesma tela. Sem GPS/localização e sem permissão nova.
Ainda não comprovado no carro.

## Gráfico em todos os sensores (2.8.9)

Além do gráfico principal do sensor selecionado, cada cartão de
sensor numérico OBD2/V42 em **Dados ao vivo** mostra o seu próprio
mini-gráfico ao mesmo tempo, com as amostras reais registradas,
atual/mínimo/média/máximo e contagem. Cartão sem amostras mostra
"Sem amostras"; estado V42 em texto mostra que não tem gráfico
numérico. Atualiza a cada amostra da leitura contínua e ao
Atualizar. Ainda não comprovado no carro.

## Modelo 3D estilo visualizador (2.9.0)

Modelo Sketchfab "2009 Dacia Sandero Exclusive" verificado: pagina sem
download/licenca livre visivel, entao o arquivo nao foi copiado nem
embutido. O modelo 3D proprio foi redesenhado no mesmo estilo visual:
estudio claro, sombra suave, carroceria azul metalica reconhecivel do
Sandero 2009, vidros com brilho, farol/grade/placa, rodas de liga,
antena e retrovisor. Girar/zoom continuam por arrasto/pinca e os
marcadores dos atuadores/sensores animam no lugar durante o teste.
Ainda nao comprovado no carro.


## Embed Sketchfab (2.9.1)

Embed oficial do modelo **2009 Dacia Sandero**, de **Andrasfi Games**
(`d6cb4ae901c14935b056225893f47dad`, link curto enviado
`https://skfb.ly/pEwK9`), em WebView,
arrastar para girar e pinça para ampliar. O arquivo do modelo não é
baixado nem embutido no APK.

As permissões `INTERNET` e `ACCESS_NETWORK_STATE` servem somente
para carregar/verificar o embed Sketchfab. Sem internet, com erro
ou pelo botão **Modelo offline**, o aplicativo mostra o modelo 3D
próprio offline. O marcador sobreposto acompanha o atuador/sensor
selecionado e os estados selecionado/testando/concluído/falha; a
posição exata dentro do modelo Sketchfab não é controlada pelo
aplicativo. **Recentrar** recarrega o embed ou recentra o modelo
próprio. Ainda não comprovado no carro.

## Atribuição do modelo 3D (2.9.2)

A atribuição visível do modelo foi removida da interface em
2026-12-26, depois que Antônio informou que o criador autorizou o
uso sem citar a fonte. Este README mantém o registro interno da
origem, do modelo, do criador e do link de autorização/embed acima
para controle da licença. O arquivo do modelo continua sem ser
baixado nem embutido no APK; sem internet, o aplicativo usa o
modelo próprio offline. Ainda não comprovado no carro.

## Modelo 3D GLB embutido (2.9.3)

O GLB enviado por Antônio (`2000_dacia_sandero_1_yg9j.glb`, 11.311.848
bytes, SHA-256
`edb9f49ba6651525c7d7c63e73f003a1f9f67e2b9319d5f0f4ed918fb5e61a62`)
foi validado em sandbox sem execução: glTF 2.0, 66 malhas, 102.365
triângulos, 266.279 vértices, 44 materiais e 19 texturas PNG, sem
extensões obrigatórias. Metadados do arquivo: título "2000 Dacia
Sandero", autor tonielpro520, licença CC-BY-4.0, fonte
`https://sketchfab.com/3d-models/2000-dacia-sandero-313c05fa917f451eae848dd361404a85`.
O crédito visível "Modelo: tonielpro520 • CC BY 4.0" fica sob o modelo,
como a licença exige.

O arquivo vai embutido em `assets/model3d/sandero.glb` e é o modelo
principal: visualizador WebGL local próprio
(`assets/model3d/index.html`), servido só de dentro do APK por
interceptação de pedidos da WebView, sem rede. As permissões
`INTERNET` e `ACCESS_NETWORK_STATE` e todo o caminho do embed foram
removidos; não há botão nem rótulo de alternância de modelo, só
**Recentrar**. Arrastar gira, pinça amplia, e o marcador do
atuador/sensor selecionado é projetado sobre o carro acompanhando
seleção/testando/concluído/falha. A carroceria do GLB já é
prata/cinza, então nenhuma cor foi alterada. Se o WebGL falhar, o
modelo 3D próprio em Canvas assume sem mudar os testes. Ainda não
comprovado no carro.

## Atuadores no layout da prévia agrupada (2.9.5)

Na aba **Atuadores**, o modelo 3D volta a ficar grande
(300dp), com coluna lateral à direita: borboleta, bomba, ventoinha
**Baixa | Alta**, cânister, bicos **1 | 2 | 3 | 4** e relé A/C. Abaixo ficam os cartões detalhados de ventoinha,
bicos injetores, borboleta, bomba, cânister, relé A/C e aquecedor
PTC, cada um com botão **Testar/Bloqueado**. Seleção, teste e
resultado destacam ao mesmo tempo coluna, cartão e marcador no
modelo. Sem tanque adicional e sem rótulo de alternância de modelo.
Toque num bico continua sendo o teste do cilindro correspondente,
com RPM e contador de falhas antes/depois.


## Embed do mesmo modelo como visual principal (2.9.6)

O visual principal passa a ser o embed oficial Sketchfab do mesmo
modelo do GLB (`313c05fa917f451eae848dd361404a85`, tonielpro520),
pela qualidade do visualizador. O GLB continua embutido no APK e
assume automaticamente sem internet, em erro HTTP/rede ou após 15 s
sem o embed terminar de carregar; se o WebGL local também falhar, o
modelo em Canvas assume. Não há botão nem rótulo de alternância de
modelo, só **Recentrar** (recarrega o embed ou recentra a reserva).
Crédito visível mantido sob o modelo: "Modelo: tonielpro520 •
CC BY 4.0". Permissões `INTERNET` e `ACCESS_NETWORK_STATE` voltam
somente para o embed. Layout de Atuadores é o da prévia agrupada:
modelo grande, coluna lateral e cartões abaixo.


## Embed e GLB em camadas (2.9.7)

Embed e GLB funcionam juntos, sem troca visível: o GLB local aparece
imediatamente na camada de baixo e o embed Sketchfab do mesmo modelo
carrega invisível por cima; quando o visualizador sinaliza
`viewerready`, ele assume com fade de 600 ms. Se a internet cair, o
embed der erro ou passar de 20 s sem ficar pronto, a camada online
some com fade e o GLB continua por baixo já sincronizado. Ao voltar
a rede, o embed recarrega por cima. Marcador de atuador/sensor é
atualizado sempre no GLB local e o rótulo sobreposto acompanha os
dois; **Recentrar** recentra as duas camadas. Sem botão/rótulo de
alternância; crédito CC-BY mantido.


## Atuadores visíveis e modelo limpo (2.9.8)

A coluna lateral agrupada agora inclui também PTC 1–3, completando
os 13 atuadores visíveis de uma vez, sem cartões detalhados abaixo
e sem precisar rolar. Saíram as informações sob o modelo; em
Atuadores também somem o rótulo sobreposto e o botão Recentrar,
deixando só o modelo limpo. O crédito CC-BY mínimo fica discreto
fora da área do modelo, sob o botão de identificação.


## Atuadores como na prévia agrupada (2.9.9)

Atuadores volta exatamente ao arranjo da prévia agrupada aprovada:
cabeçalho visível, modelo 3D de 300dp à esquerda com rótulo do item,
coluna lateral (borboleta, bomba, ventoinha **Baixa | Alta**,
cânister, bicos **1 | 2 | 3 | 4**, relé A/C) e cartões detalhados
abaixo (ventoinha, bicos injetores, borboleta, bomba, cânister e
relé A/C). O único acréscimo é o **PTC 1 | 2 | 3** visível, na
coluna lateral e no cartão Aquecedor PTC. Não há informações sob o
modelo: sem texto de arrastar/pinça, sem Recentrar e sem alternância
de modelo naquela área; o crédito CC-BY mínimo fica discreto sob o
botão de identificação, fora da área do modelo.


## Km e modelo 3D (3.0.2)

Sem Km no topo: a central não entrega o hodômetro do painel, então
nenhum valor é exibido como se viesse da conexão. A aba **Km** manual
continua, com registro inicial, distâncias e total estimado.

Renderização do modelo melhorada na 3.0.2: resolução até DPR 3,
antialias, anisotropia nas texturas, cor sRGB com tonemapping,
metal/roughness dos materiais, três luzes com fresnel, câmera mais
perto e fundo de estúdio; embed Sketchfab com interface limpa.

## Renderização do modelo (3.0.3)

Só renderização, sem mexer em layout: estúdio claro como a prévia de
referência, câmera frontal 3/4 mais perto e baixa, reflexo de ambiente
procedural com softbox, verniz especular, vidro escuro, sombra de
contato e contraste/saturação maiores no GLB local; embed com tema
claro, DPR 2 e FOV menor. Ainda não comprovado no aparelho dele.
Marcador do atuador/sensor: pino nativo por cima do GLB e do embed,
com posicao por peca e cor por estado (selecionado/testando/
concluido/falha), pulsante durante o teste.


## Marcador sem rótulo duplicado (3.0.4)

O pino sobre o modelo 3D mostra só os anéis e o ponto na peça, sem
a etiqueta com o nome do atuador e sem a linha até o topo: o nome já
está no botão lateral destacado. Layout inalterado.


## Atuadores sem duplicidade (3.0.5)

Uma única seleção de atuadores: a coluna lateral ao lado do modelo
limpo, com os 13 testes visíveis e o pino na peça. Os cartões
detalhados duplicados abaixo do modelo foram removidos; abaixo fica
só **Identificar motor (6180)** e o crédito do modelo. A seleção e o
pino funcionam antes da identificação; o teste continua bloqueado
até `6180` compatível.


## Atuadores sem coluna lateral (3.0.6)

Correção do arranjo: saiu a coluna lateral ao lado do modelo e
voltaram os cartões agrupados abaixo, como na prévia aprovada —
Ventoinha **Baixa | Alta**, Bicos injetores **1 | 2 | 3 | 4**,
Borboleta, Bomba, Cânister, Relé A/C e Aquecedor PTC
**1 | 2 | 3**, todos os 13 visíveis. Modelo limpo em largura
total, só com o pino na peça; crédito CC-BY discreto abaixo dos
cartões. Seleção e pino funcionam antes da identificação; o
teste continua bloqueado até `6180` compatível. Ainda não
comprovado no carro.


## Proporção do modelo 3D (3.0.7)

Câmera inicial corrigida sem mudar o layout: GLB local mais longe
(distância 3,72), campo de visão fechado de 0,42 rad e embed com
FOV 24, reduzindo a distorção de perspectiva que deixava a frente
gigante e a traseira pequena. Modelo centralizado, sem escala
esticada em nenhum eixo; pino recalibrado para o novo enquadramento.
Ainda não comprovado no aparelho/carro.


## Botões dos atuadores (3.0.8)

Botões de ação e seletores dos atuadores padronizados em 52dp de
altura (antes 40/42dp, abaixo do mínimo e com texto cortado/
sobreposto), fonte 13sp, linha única com reticências, padding
uniforme e respiro maior nos cartões. Layout geral igual.


## Modelo 3D no aparelho (3.0.9)

Print real da 3.0.8 mostrou o Canvas azul antigo: os WebViews do
GLB/embed nasciam invisíveis e o aparelho podia pausar
JavaScript/WebGL antes de sinalizar pronto. Agora os WebViews
nascem visíveis (embed com alpha 0), o GLB local avisa pronto/erro
por ponte JavaScript com registro no log, há retry automático e
Recentrar recarrega se falhar. O Canvas azul nunca aparece: no
carregamento/falha fica pôster prata do próprio modelo. Marcador
só aparece depois de selecionar atuador/sensor. Ainda não
comprovado no aparelho/carro.


## Atualização automática (3.1.1)

Botão **Atualização** no cartão de conexão: fonte HTTPS configurável
do `version.json` (GitHub Releases:
`https://github.com/antoniociceroara-netizen/Sandero-Scan/releases/latest/download/version.json`).
Com a fonte salva, verifica ao abrir no máximo a cada 12 h, avisa se
houver versão maior, baixa o APK e confere SHA-256, pacote, versão e
mesma assinatura antes de entregar ao instalador do Android, que pede
a confirmação final. Permissão `REQUEST_INSTALL_PACKAGES`; sem ela, o
aplicativo orienta abrir as configurações. Sem rede ou sem fonte,
nada acontece e o uso offline continua igual. Publicação preparada em
`update-hosting/` (`publish-github.sh`); falta só criar o repositório,
`gh auth login` e colar a URL da fonte no aplicativo uma vez.

## Carregamento e marcador projetado (3.1.2)

Print real mostrou "modelo indisponível" transitório na abertura e
pino fixo na tela ao girar o modelo. Agora o GLB local faz preload
antes do embed (texturas em paralelo), fica invisível sob o pôster
com "Carregando modelo 3D…" e erros transitórios repetem em silêncio;
"indisponível" só após esgotar as tentativas. O pino é projetado da
câmera atual: no GLB local pela matriz de projeção e no embed pela
câmera do Sketchfab (`getCameraLookAt`), acompanhando rotação e zoom.
Ainda não comprovado no aparelho/carro.


## Botão Atualização manual (3.1.3)

O botão **Atualização** verifica imediatamente, ignorando o limite
de 12 h da verificação automática ao abrir, sem cache do manifesto,
e mostra verificando, já atualizado, nova versão ou o erro. Toque
longo abre a configuração da fonte HTTPS. A causa de não solicitar a
3.1.2 era o botão abrir só a configuração e a automática estar dentro
do intervalo de 12 h.

## Modelo em pé e atualização pela API do GitHub (3.1.6)

Print real e teste de renderização mostraram o GLB local de cabeça
para baixo, rodas para cima: a inversão y/z no visualizador desfazia
a matriz raiz do GLB, que já coloca y para cima. Inversão removida;
teste com screenshot confirmou carro em pé, frente 3/4, rotação por
arrastar e marcador acompanhando. Zoom por pinça usa o mesmo
caminho de toque de dois ponteiros.

Atualização: mesmo mecanismo do aplicativo de exemplo enviado por
Antônio (inspeção em sandbox, sem executar): consultar
`https://api.github.com/repos/antoniociceroara-netizen/Sandero-Scan/releases/latest`,
pegar o `browser_download_url` do asset `version.json`, comparar
versão e baixar o APK. Permissões já presentes: `INTERNET` e
`REQUEST_INSTALL_PACKAGES`. Diferenças mantidas a favor da
segurança: SHA-256, pacote, versão e assinatura conferidos antes de
instalar. Verificação automática ao abrir e ao retomar, com limite
curto de 5 min (antes 12 h, causa de não chamar atualização);
manual pelo botão **Atualização** continua imediata. Reserva:
`releases/latest/download/version.json` se a API falhar.

## Atualização pela tag da release (3.1.7)

Igual ao exemplo `animesfire`, no repositório Sandero-Scan:
consulta `releases/latest` pela API do GitHub, versão pela tag
`v3.1.7`, download direto do asset `sandero-scan-3.1.7.apk`, sem
`version.json`. Valida pacote, versão da tag, `versionCode`
maior e mesma assinatura antes de instalar; sem permissão de
apps desconhecidos, abre as configurações do Android.
Workflow **Build APK** e Secrets de assinatura preparados em
`.github/workflows/build.yml`. Ainda não comprovado no
aparelho/carro.


## Modelo local sem embed (3.1.8)

- Embed Sketchfab removido: uma unica WebView com GLB local.
- Render sob demanda (parado nao redesenha em loop), DPR limitado
  a 1,75 e anisotropia ate 4x para reduzir travamento.
