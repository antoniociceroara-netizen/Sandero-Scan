package br.com.antonio.sanderoatuadores;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Cliente ELM327 por Bluetooth classico (SPP).
 *
 * Padrao SOMENTE LEITURA: comandos OBD2 passam por {@link CommandPolicy}.
 * Teste real de atuador so existe via executeDdtPlan(), com plano
 * executavel do definicao completa incorporada V42_2A ou de definicao opcional verificada
 * (ver {@link DdtDefinition}); nenhum byte e inventado aqui.
 * Timeout ou resposta anormal encerra a conexao para nao
 * dessincronizar o adaptador nem contaminar a proxima leitura.
 */
public final class Elm327Client {
    private static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final int MAX_RESPONSE_CHARS = 8192;
    private static final long CONNECT_TIMEOUT_MS = 12000L;

    public interface Logger { void log(String line); }

    private interface KwpIdentification<T> {
        T check(String response, String label) throws IOException;
    }

    private final Logger logger;
    private final Object commandLock = new Object();
    private volatile BluetoothSocket socket;
    private volatile InputStream in;
    private volatile OutputStream out;
    private volatile boolean connected;
    // Transporte validado por identificacao 6180 nesta sessao do
    // aplicativo. Reutilizado primeiro em testes/sensores; a
    // identificacao continua obrigatoria antes de qualquer atuador.
    private volatile String v42Transport = "";
    // Identificacao exata usa ATSH82<alvo>F1 (10C0/2180: 2 bytes).
    // Pedidos seguintes ao modulo ja identificado usam cabecalho
    // dinamico pelo tamanho real do pedido (82/83/...<alvo>F1).
    private volatile String v42Header = "";
    private volatile String v42Address = "7A";
    private volatile String uchTransport = "";
    private volatile String uchHeader = "";
    private volatile String currentKwpAddress = "";
    private volatile String currentKwpHeader = "";
    private volatile String uchDiagnostic =
            "Tentativas UCH: ainda não testadas.";
    private volatile String obdTransport = "";
    private volatile String obdHeader = "";
    // Cache do modo/cabecalho ativo ("OBD", "V42:...", "UCH:..."),
    // para nao reenviar setup AT a cada pedido. Nao pula
    // identificacao: ATPC/restauracao/terminal/desconexao voltam
    // para UNKNOWN e a proxima operacao reconfigura e identifica.
    private volatile String activeHeaderMode = "UNKNOWN";
    // Sessao estendida KWP aberta (50C0) e ultimo trafego nela,
    // para TesterPresent 3E01 apos ~2,5 s ocioso.
    private volatile String kwpSessionAddress = "";
    private volatile long lastKwpTrafficMs = 0L;
    private volatile String lastProtocolNumber = "";
    private volatile boolean obdDetectionFailed;
    private volatile boolean fastObdPollingWanted;
    private volatile boolean fastObdPollingActive;
    private volatile boolean singleFrameSuffixUnsupported;
    // Capacidades ausentes neste clone; nao repetir tentativas
    // inuteis a cada variante/motor/UCH/OBD2 na mesma conexao.
    private volatile boolean slowInitUnsupported;
    private volatile boolean fastInitUnsupported;
    // Capacidades reais deste adaptador nesta conexao: comando AT
    // exato recusado nao e repetido; versao comercial nao prova nada.
    private final java.util.Set<String> refusedAdapterCommands =
            java.util.Collections.synchronizedSet(
                    new java.util.LinkedHashSet<>());
    private volatile String transportDiagnostic =
            "Transporte V42: ainda não testado.\n"
                    + "Transporte OBD2: ainda não testado.";

    public Elm327Client(Logger logger) { this.logger = logger; }

    public boolean isConnected() { return connected; }

    private void rememberRefused(String cmd, String response) {
        if (cmd != null && ElmTransport.isAdapterRefusal(response)) {
            refusedAdapterCommands.add(cmd.trim().toUpperCase(
                    java.util.Locale.US));
        }
    }

    public String adapterCapabilitySummary() {
        StringBuilder out = new StringBuilder(
                "Capacidades reais do adaptador nesta conexao: ");
        out.append("AT SI=").append(slowInitUnsupported
                ? "recusado" : "nao recusado");
        out.append(", ATFI=").append(fastInitUnsupported
                ? "recusado" : "nao recusado");
        out.append(", comandos AT recusados=");
        synchronized (refusedAdapterCommands) {
            out.append(refusedAdapterCommands.isEmpty() ? "nenhum"
                    : refusedAdapterCommands.toString());
        }
        return out.toString();
    }

    private void clearKwpSession() {
        kwpSessionAddress = "";
        lastKwpTrafficMs = 0L;
    }

    private void markKwpTraffic(String address) {
        if (address != null && address.equals(kwpSessionAddress)) {
            lastKwpTrafficMs = System.currentTimeMillis();
        }
    }

    /**
     * Keep-alive da sessao estendida: TesterPresent 3E01 somente
     * se a sessao 50C0 deste modulo ja foi aberta e identificada
     * (modo V42/UCH), apos ~2,5 s sem trafego KWP e antes do
     * proximo pedido. Nunca antes de identificar, nunca em OBD2
     * generico/CAN e nunca no lugar de Stop/sessao padrao.
     */
    private void ensureKwpKeepAlive(String address, String request)
            throws IOException {
        if (!address.equals(kwpSessionAddress)
                || lastKwpTrafficMs <= 0L
                || System.currentTimeMillis() - lastKwpTrafficMs < 2500L
                || request.startsWith("3E")
                || request.startsWith("1081")
                || !(activeHeaderMode.startsWith("V42:")
                        || activeHeaderMode.startsWith("UCH:"))) {
            return;
        }
        logger.log("Keep-alive KWP " + address
                + ": 3E01 apos ocioso");
        String response = kwpRequestInternal(address, "3E01", 2000,
                null, null, null);
        if (ElmTransport.isNegativeResponse(response, "3E")
                || ElmTransport.isNoData(response)) {
            logger.log("Keep-alive KWP sem confirmacao: "
                    + oneLine(response));
            clearKwpSession();
        }
    }

    /** Identifica o motor (somente leitura) e restaura o adaptador. */
    public String identifyMotor(DdtDefinition definition)
            throws IOException {
        boolean configured = false;
        try {
            configured = true;
            logger.log("Definicao motor: "
                    + DdtDefinition.DEFINITION_SOURCE + " • "
                    + DdtDefinition.DEFINITION_VERSION);
            DdtDefinition.EcuIdentification ident = identifyV42(
                    definition, definition.identificationRequest());
            return "Motor identificado: " + ident.describe()
                    + " • transporte " + v42Transport;
        } finally {
            if (configured) restoreReadOnlyAdapter();
        }
    }

    private volatile int closeCount;

    /**
     * SPP classico UUID 00001101: normal, depois "insecure" (alguns
     * clones exigem) e uma segunda rodada curta de recuperacao.
     * Modelo de interoperabilidade observado no Car Scanner:
     * tentativas de conexao/recuperacao configuraveis; aqui o limite
     * e fixo e curto para nao prender a tela. Desconectar durante a
     * espera cancela as proximas tentativas.
     */
    public void connect(BluetoothDevice device) throws IOException {
        closeQuietly();
        final int session = closeCount;
        IOException last = null;
        // Auditoria 3.1.27 (falha SPP na 3.1.26): o codigo de
        // conexao era identico desde a 3.1.20, mas as 4 tentativas
        // dependiam so do SDP do UUID SPP. Clone com SDP velho/
        // ocupado falha rapido com "read failed, socket closed"
        // nas 4. As duas ultimas tentativas vao direto ao canal
        // RFCOMM 1 (sem SDP), como fazem os aplicativos que
        // conectam nesses clones. Cada tentativa registra o
        // tempo decorrido para separar falha rapida de timeout.
        // Auditoria 3.1.28 (log real: tentativa 1 segura travou
        // 20003 ms): clone OBDII costuma aceitar SPP inseguro e
        // travar na autenticacao do socket seguro, ocupando o
        // adaptador para as tentativas seguintes. Inseguro e
        // canal 1 vem primeiro; seguro so como ultimo recurso.
        String[] modes = {"alternativo", "canal 1 alternativo",
                "normal", "canal 1 normal"};
        for (int attempt = 0; attempt < modes.length; attempt++) {
            if (closeCount != session) {
                throw last != null ? last
                        : new IOException("Conexao cancelada.");
            }
            long startedMs = System.currentTimeMillis();
            try {
                // Descoberta ativa (deste ou de outro aplicativo)
                // bloqueia RFCOMM; cancelar antes de cada
                // tentativa, nao so da primeira.
                try {
                    BluetoothAdapter adapter =
                            BluetoothAdapter.getDefaultAdapter();
                    if (adapter != null) adapter.cancelDiscovery();
                } catch (RuntimeException ignored) {}
                logger.log("Conectando SPP " + modes[attempt]
                        + " (tentativa " + (attempt + 1) + "/"
                        + modes.length + ").");
                openSocket(createSocket(device, attempt));
                logger.log("Conectado SPP " + modes[attempt]
                        + " em " + (System.currentTimeMillis()
                                - startedMs) + " ms.");
                return;
            } catch (IOException e) {
                last = e;
                if (closeCount != session) throw e;
                logger.log("SPP " + modes[attempt] + " falhou em "
                        + (System.currentTimeMillis() - startedMs)
                        + " ms: " + e.getMessage());
                if (attempt + 1 < modes.length) {
                    // Clone precisa assentar entre tentativas;
                    // 600 ms reaproveitava o SDP/socket morrendo.
                    sleepChecked(2000);
                }
            }
        }
        throw last != null ? last
                : new IOException("Falha de conexao Bluetooth.");
    }

    private BluetoothSocket createSocket(BluetoothDevice device,
                                         int attempt)
            throws IOException {
        switch (attempt) {
            case 0:
                return device.createInsecureRfcommSocketToServiceRecord(
                        SPP_UUID);
            case 2:
                return device.createRfcommSocketToServiceRecord(
                        SPP_UUID);
            default:
                // Canal RFCOMM 1 direto, sem consulta SDP: o
                // metodo publico nao expoe canal, entao reflexao
                // no metodo oculto; se o Android recusar, cai
                // para o UUID correspondente.
                boolean insecure = attempt == 1;
                try {
                    java.lang.reflect.Method m = device.getClass()
                            .getMethod(insecure
                                    ? "createInsecureRfcommSocket"
                                    : "createRfcommSocket",
                                    int.class);
                    return (BluetoothSocket) m.invoke(device, 1);
                } catch (Exception e) {
                    logger.log("Canal 1 indisponivel ("
                            + e.getClass().getSimpleName()
                            + "); usando UUID SPP.");
                    return insecure
                            ? device.createInsecureRfcommSocketToServiceRecord(
                                    SPP_UUID)
                            : device.createRfcommSocketToServiceRecord(
                                    SPP_UUID);
                }
        }
    }

    private void openSocket(final BluetoothSocket candidate)
            throws IOException {
        socket = candidate;
        // BluetoothSocket.connect() pode travar sem timeout proprio.
        // O vigia fecha o socket se a conexao nao concluir, o que faz
        // connect() falhar em vez de deixar o aplicativo pendurado.
        // Auditoria 3.1.27: o vigia consultava a flag global
        // "connected"; se connect() retornasse perto do limite e
        // a flag ainda nao tivesse virado, ele fechava um socket
        // ja conectado ("socket closed" cedo). Agora cada
        // tentativa tem sua propria marca, virada assim que
        // connect() retorna, antes de abrir os fluxos.
        final java.util.concurrent.atomic.AtomicBoolean attemptDone =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        Thread watchdog = new Thread(() -> {
            try { Thread.sleep(CONNECT_TIMEOUT_MS); }
            catch (InterruptedException e) { return; }
            if (!attemptDone.get() && socket == candidate) {
                logger.log("Tempo esgotado conectando ("
                        + CONNECT_TIMEOUT_MS
                        + " ms); fechando socket.");
                try { candidate.close(); } catch (Exception ignored) {}
            }
        }, "elm-connect-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
        try {
            candidate.connect();
            attemptDone.set(true);
            in = candidate.getInputStream();
            out = candidate.getOutputStream();
            connected = true;
            activeHeaderMode = "UNKNOWN";
            clearKwpSession();
            currentKwpAddress = "";
            currentKwpHeader = "";
            slowInitUnsupported = false;
            fastInitUnsupported = false;
            refusedAdapterCommands.clear();
            obdDetectionFailed = false;
            fastObdPollingWanted = false;
            fastObdPollingActive = false;
            singleFrameSuffixUnsupported = false;
        } catch (IOException | RuntimeException e) {
            attemptDone.set(true);
            connected = false;
            try { candidate.close(); } catch (Exception ignored) {}
            if (socket == candidate) {
                socket = null; in = null; out = null;
            }
            throw e;
        } finally {
            watchdog.interrupt();
        }
    }

    public void closeQuietly() {
        closeCount++;
        connected = false;
        fastObdPollingWanted = false;
        fastObdPollingActive = false;
        activeHeaderMode = "UNKNOWN";
        clearKwpSession();
        currentKwpAddress = "";
        currentKwpHeader = "";
        BluetoothSocket s = socket;
        InputStream i = in;
        OutputStream o = out;
        socket = null; in = null; out = null;
        try { if (i != null) i.close(); } catch (Exception ignored) {}
        try { if (o != null) o.close(); } catch (Exception ignored) {}
        try { if (s != null) s.close(); } catch (Exception ignored) {}
    }

    /**
     * Envia um comando da lista permitida e espera o prompt '>'.
     * Comando fora da lista e recusado sem tocar o Bluetooth.
     */
    public String command(String rawCmd, long timeoutMs) throws IOException {
        return rawCommand(CommandPolicy.requireAllowed(rawCmd), timeoutMs);
    }

    /**
     * Terminal manual somente leitura (modelo Car Scanner): AT do
     * adaptador e pedidos de leitura conhecidos, validados por
     * {@link TerminalPolicy}. Escrita/atuador/apagar e sempre
     * bloqueado aqui, sem excecao por identificacao previa: escrita
     * so existe nos fluxos normais, apos identificacao 6180. Um
     * comando por vez (trava do rawCommand) e timeout por tipo.
     * O estado manual do adaptador invalida o modo guardado, para a
     * proxima operacao do aplicativo reconfigurar o transporte.
     */
    public String terminalCommand(String rawCmd) throws IOException {
        TerminalPolicy.Decision decision =
                TerminalPolicy.requireAllowed(rawCmd);
        if (!connected) {
            throw new IOException("Adaptador não conectado.");
        }
        activeHeaderMode = "UNKNOWN";
        clearKwpSession();
        currentKwpAddress = "";
        currentKwpHeader = "";
        return rawCommand(decision.command, decision.timeoutMs);
    }

    private String rawCommand(String cmd, long timeoutMs) throws IOException {
        synchronized (commandLock) {
            if (!connected || out == null || in == null) {
                throw new IOException("Adaptador nao conectado.");
            }
            logger.log("> " + cmd);
            try {
                out.write((cmd + "\r").getBytes(StandardCharsets.US_ASCII));
                out.flush();
            } catch (IOException e) {
                closeQuietly();
                throw e;
            }
            StringBuilder sb = new StringBuilder();
            // Auditoria 3.1.22 A: ATFI/10C0/2180 com ATSTFF podem
            // demorar mais que 15 s no Bluetooth classico; teto
            // de 20 s so para esses comandos. Timeout continua
            // fechando: sem prompt, sessao dessincronizada nao
            // pode receber ATPC nem proximo comando.
            long effectiveTimeout = timeoutMs;
            String compactCmd = ElmTransport.compactAtCommand(cmd);
            if ("ATFI".equals(compactCmd) || "10C0".equals(compactCmd)
                    || "2180".equals(compactCmd)) {
                effectiveTimeout = Math.max(effectiveTimeout, 20000L);
            }
            long deadline = System.currentTimeMillis()
                    + Math.max(500L, Math.min(effectiveTimeout, 20000L));
            byte[] buffer = new byte[256];
            try {
                while (System.currentTimeMillis() < deadline) {
                    int available = in.available();
                    if (available > 0) {
                        int read = in.read(buffer, 0,
                                Math.min(buffer.length, available));
                        if (read < 0) {
                            throw new IOException(
                                    "Conexao Bluetooth encerrada.");
                        }
                        for (int i = 0; i < read; i++) {
                            char c = (char) (buffer[i] & 0xFF);
                            if (c == '>') {
                                String response = sb.toString().trim();
                                logger.log("< " + response
                                        .replaceAll("[\\r\\n]+", " | "));
                                return response;
                            }
                            sb.append(c);
                            if (sb.length() > MAX_RESPONSE_CHARS) {
                                throw new IOException("Resposta anormal do "
                                        + "adaptador; conexao encerrada por "
                                        + "seguranca.");
                            }
                        }
                    } else {
                        try { Thread.sleep(15); }
                        catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IOException("Leitura interrompida.");
                        }
                    }
                }
            } catch (IOException e) {
                // Nao reutilizar uma sessao dessincronizada: resposta
                // atrasada nao pode ser confundida com a proxima.
                logger.log("< (erro) " + e.getMessage());
                closeQuietly();
                throw e;
            }
            String partial = sb.toString().trim();
            logger.log("< (timeout) "
                    + partial.replaceAll("[\\r\\n]+", " | "));
            closeQuietly();
            throw new IOException("Sem resposta: " + cmd
                    + ". Conexão encerrada.");
        }
    }

    /**
     * Ressincronia segura: drena bytes/respostas atrasadas antes
     * de trocar protocolo. Nao envia CR solto: no ELM327, CR sem
     * comando repete o ultimo comando, o que poderia repetir um
     * pedido ao carro. Timeout sem prompt continua fechando.
     * Clone pode entregar SEARCHING/CAN ERROR/UNABLE depois do
     * prompt anterior; sem drenar, essa resposta e atribuida ao
     * proximo AT (ex.: falso "sem suporte a ATSP5: CAN ERROR").
     * Espera prompt/quietude curta, registra e descarta somente
     * o que ja estava pendente; nao envia comando ao carro.
     */
    private String resyncAdapter(String label,
                                                StringBuilder attempts,
                                                StringBuilder diagnostic)
            throws IOException {
        String drained;
        synchronized (commandLock) {
            if (!connected || in == null) return "";
            StringBuilder sb = new StringBuilder();
            long deadline = System.currentTimeMillis() + 1500L;
            long quietDeadline = System.currentTimeMillis() + 350L;
            byte[] buffer = new byte[256];
            try {
                while (System.currentTimeMillis() < deadline
                        && System.currentTimeMillis() < quietDeadline) {
                    int available = in.available();
                    if (available > 0) {
                        int read = in.read(buffer, 0,
                                Math.min(buffer.length, available));
                        if (read < 0) {
                            throw new IOException(
                                    "Conexao Bluetooth encerrada.");
                        }
                        for (int i = 0; i < read; i++) {
                            sb.append((char) (buffer[i] & 0xFF));
                        }
                        if (sb.length() > MAX_RESPONSE_CHARS) {
                            throw new IOException("Resposta anormal do "
                                    + "adaptador; conexao encerrada por "
                                    + "seguranca.");
                        }
                        quietDeadline = System.currentTimeMillis() + 300L;
                    } else {
                        try { Thread.sleep(15); }
                        catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IOException("Leitura interrompida.");
                        }
                    }
                }
            } catch (IOException e) {
                logger.log("< (erro drenagem) " + e.getMessage());
                closeQuietly();
                throw e;
            }
            drained = sb.toString().trim();
        }
        if (diagnostic != null) {
            diagnostic.append("\n- ").append(label)
                    .append(" drenagem <= ")
                    .append(drained.isEmpty() ? "(nada pendente)"
                            : oneLine(drained));
        }
        if (!drained.isEmpty()) {
            logger.log("Resposta pendente descartada antes de "
                    + label + ": " + oneLine(drained));
            if (attempts != null
                    && ElmTransport.isStaleBusResponse(drained)) {
                attempts.append(label).append(" drenagem=")
                        .append(oneLine(drained)).append("; ");
            }
        }
        return drained;
    }

    /**
     * Formata o adaptador sem tocar no barramento: eco, linefeed,
     * espacos, cabecalho e mensagens longas. Nao assume estado
     * herdado de CAN/KWP/OBD2/importado nem de ATD/ATWS/ATZ.
     */
    private void adapterFormatting(boolean headers) throws IOException {
        adapterCommand("ATE0", false);
        adapterCommand("ATL0", false);
        adapterCommand("ATS0", false);
        adapterCommand(headers ? "ATH1" : "ATH0", false);
        adapterCommand("ATAL", false);
    }

    private void diagnosticAdapterFormatting(String label,
                                             StringBuilder attempts,
                                             StringBuilder diagnostic)
            throws IOException {
        for (String cmd : new String[]{"ATE0", "ATL0", "ATS0", "ATAL"}) {
            sendAtAdaptive(cmd, false, label, attempts,
                    diagnostic);
        }
    }

    /**
     * Executa TESTE REAL somente a partir de plano DDT executavel.
     * O plano ja traz pedidos, enderecamento e parada do arquivo
     * embutido/importado; aqui nada e chutado. Adaptador clone que recusar a
     * configuracao gera erro antes de qualquer pedido a central.
     */
    public String executeDdtPlan(DdtDefinition definition,
                                 DdtDefinition.TestPlan plan)
            throws IOException {
        if (definition == null || plan == null || !plan.executable()) {
            throw new SecurityException("Teste indisponível.");
        }
        logger.log("Definicao motor: "
                + DdtDefinition.DEFINITION_SOURCE + " • "
                + DdtDefinition.DEFINITION_VERSION);
        if (plan.isOutputControl()) {
            return executeOutputControl(definition, plan);
        }
        StringBuilder result = new StringBuilder();
        boolean configured = false;
        try {
            configured = true;
            identifyV42(definition, definition.identificationRequest());
            configureDdtTransport(definition);
            for (DdtDefinition.SequenceStep step : plan.steps) {
                String response = rawCommand(step.request.sentBytes, 8000);
                result.append(step.request.name).append(" -> ")
                        .append(step.request.sentBytes).append("  <=  ")
                        .append(response.replaceAll("[\\r\\n]+", " | "))
                        .append("\n");
                validateDdtResponse(step.request, response);
                if (step.delayMs > 0) {
                    try { Thread.sleep(Math.min(step.delayMs, 30000L)); }
                    catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Teste interrompido.");
                    }
                }
            }
            return result.toString().trim();
        } finally {
            if (configured && !plan.stopRequests.isEmpty() && connected) {
                for (DdtDefinition.RequestDef stop : plan.stopRequests) {
                    try {
                        String r = v42Request(stop.sentBytes, 5000);
                        logger.log("Parada definida no arquivo: " + stop.name
                                + " -> " + stop.sentBytes + " <= "
                                + r.replaceAll("[\\r\\n]+", " | "));
                    } catch (Exception e) {
                        logger.log("Parada definida no arquivo falhou: "
                                + e.getMessage());
                    }
                }
            }
            if (configured) restoreReadOnlyAdapter();
        }
    }

    /**
     * TESTE REAL via Output Control (JSON DDT4All verificado):
     * sessao estendida da definicao, Start Temporary, janela curta de
     * observacao do aplicativo com TesterPresent no meio, Status, e no
     * finally SEMPRE Stop, sessao padrao e restauracao do adaptador.
     * Um atuador por vez; nada de escrita/configuracao/apagar falhas.
     */
    private String executeOutputControl(DdtDefinition definition,
                                        DdtDefinition.TestPlan plan)
            throws IOException {
        StringBuilder result = new StringBuilder();
        boolean configured = false;
        boolean sessionOpened = false;
        boolean startAttempted = false;
        try {
            // Identificacao SOMENTE LEITURA da ECU real antes de
            // qualquer sessao/Output Control. Nome de arquivo nao
            // basta: se nao ler/decodificar ou nao bater com o
            // AutoIdent da definicao, bloqueia sem acionar nada.
            // identifyV42 configura o transporte e, se a primeira
            // configuracao nao obtiver resposta, tenta somente
            // variacoes de leitura do adaptador antes de desistir.
            configured = true;
            DdtDefinition.EcuIdentification ident = identifyV42(
                    definition, plan.identificationRequest);
            result.append("Central identificada: ")
                    .append(ident.describe()).append("\n");

            sessionOpened = true; // tenta fechar mesmo se resposta perder
            String session = v42Request(plan.sessionRequest.sentBytes, 8000);
            result.append(plan.sessionRequest.name).append(" -> ")
                    .append(plan.sessionRequest.sentBytes).append("  <=  ")
                    .append(oneLine(session)).append("\n");
            if (DdtDefinition.isNegativeResponse(session, "10")
                    || !normalizeHex(session).contains(
                            plan.sessionRequest.replyBytes)) {
                throw new IOException("Sessão recusada: "
                        + session.trim() + ".");
            }
            sessionOpened = true;

            DdtDefinition.RequestDef start = plan.steps.get(0).request;
            startAttempted = true;
            String startResp = v42Request(start.sentBytes, 8000);
            int startStatus = checkedOutputStatus(start, startResp,
                    plan.outputControlId);
            result.append(start.name).append(" -> ")
                    .append(start.sentBytes).append("  <=  ")
                    .append(oneLine(startResp)).append("  [")
                    .append(DdtDefinition.outputControlStatusText(
                            startStatus)).append("]\n");
            if (startStatus != 1) {
                throw new IOException("Teste não iniciou: "
                        + DdtDefinition.outputControlStatusText(startStatus)
                        + ".");
            }

            long half = DdtDefinition.OUTPUT_CONTROL_OBSERVE_MS / 2;
            sleepChecked(half);
            if (plan.testerPresentRequest != null && connected) {
                String tp = v42Request(
                        plan.testerPresentRequest.sentBytes, 5000);
                result.append(plan.testerPresentRequest.name)
                        .append(" -> ")
                        .append(plan.testerPresentRequest.sentBytes)
                        .append("  <=  ").append(oneLine(tp)).append("\n");
                if (DdtDefinition.isNegativeResponse(tp, "3E")) {
                    throw new IOException("Sessão interrompida: "
                            + tp.trim() + ".");
                }
            }
            sleepChecked(DdtDefinition.OUTPUT_CONTROL_OBSERVE_MS - half);

            DdtDefinition.RequestDef statusReq = plan.steps.get(1).request;
            String statusResp = v42Request(statusReq.sentBytes, 8000);
            int status = checkedOutputStatus(statusReq, statusResp,
                    plan.outputControlId);
            result.append(statusReq.name).append(" -> ")
                    .append(statusReq.sentBytes).append("  <=  ")
                    .append(oneLine(statusResp)).append("  [")
                    .append(DdtDefinition.outputControlStatusText(status))
                    .append("]\n");
            if (status == 18 || status == 32 || status == 34) {
                throw new IOException("Teste falhou: "
                        + DdtDefinition.outputControlStatusText(status)
                        + ".");
            }
            result.append("Duração: ")
                    .append(DdtDefinition.OUTPUT_CONTROL_OBSERVE_MS / 1000)
                    .append(" s");
            return result.toString().trim();
        } finally {
            if (configured && startAttempted && connected) {
                for (DdtDefinition.RequestDef stop : plan.stopRequests) {
                    try {
                        String r = v42Request(stop.sentBytes, 5000);
                        int st = DdtDefinition.parseOutputControlStatus(
                                r, plan.outputControlId);
                        logger.log("Stop Output Control: " + stop.name
                                + " -> " + stop.sentBytes + " <= "
                                + oneLine(r) + (st >= 0 ? " ["
                                        + DdtDefinition
                                                .outputControlStatusText(st)
                                        + "]" : ""));
                    } catch (Exception e) {
                        logger.log("Stop Output Control falhou: "
                                + e.getMessage());
                    }
                }
            }
            if (configured && sessionOpened && connected
                    && plan.defaultSessionRequest != null) {
                try {
                        String r = v42Request(
                                plan.defaultSessionRequest.sentBytes, 5000);
                        clearKwpSession();
                        logger.log("Sessao padrao: "
                                + plan.defaultSessionRequest.name + " -> "
                                + plan.defaultSessionRequest.sentBytes
                                + " <= " + oneLine(r));
                    } catch (Exception e) {
                        logger.log("Volta a sessao padrao falhou: "
                                + e.getMessage());
                    }
            }
            if (configured) restoreReadOnlyAdapter();
        }
    }


    public static final class UchSnapshot {
        public String identification = "";
        public String configHex = "";
        public String factoryConfigHex = "";
        public final Map<String, Boolean> values = new LinkedHashMap<>();
        public final Map<String, Integer> parameters = new LinkedHashMap<>();
        public final Map<String, String> states = new LinkedHashMap<>();
        public final Map<String, Boolean> faults = new LinkedHashMap<>();
    }

    public UchSnapshot readUch() throws IOException {
        logger.log("Definicao UCH: " + UchCatalog.DEFINITION_SOURCE
                + " • " + UchCatalog.DEFINITION_VERSION);
        boolean configured = false;
        try {
            configured = true;
            return readUchSnapshot(configureUchTransport());
        } finally {
            if (configured) restoreReadOnlyAdapter();
        }
    }

    public String executeUchActuator(UchCatalog.Actuator actuator)
            throws IOException {
        boolean configured = false;
        boolean started = false;
        boolean sessionOpened = false;
        try {
            configured = true;
            UchSnapshot before = readUchSnapshot(configureUchTransport());
            sessionOpened = true;
            enterUchSession();
            started = true;
            String response = uchRequest(actuator.startRequest(), 8000);
            int status = UchCatalog.actuatorStatus(response, actuator);
            if (UchCatalog.negative(response, "30") || status < 0) {
                throw new IOException("Teste recusado: " + response.trim());
            }
            sleepChecked(1200);
            return before.identification + " • Teste concluído";
        } finally {
            if (configured && started && connected) {
                try { uchRequest(actuator.stopRequest(), 5000); }
                catch (Exception e) {
                    logger.log("Stop UCH falhou: " + e.getMessage());
                }
            }
            if (configured && sessionOpened) exitUchSession();
            if (configured) restoreReadOnlyAdapter();
        }
    }

    public UchSnapshot writeUchConfig(UchCatalog.Config config,
                                      boolean enabled,
                                      boolean expectedCurrent)
            throws IOException {
        boolean configured = false;
        boolean sessionOpened = false;
        try {
            configured = true;
            UchSnapshot before = readUchSnapshot(configureUchTransport());
            Boolean current = before.values.get(config.name());
            if (current == null || current.booleanValue() != expectedCurrent) {
                throw new IOException("Configuração alterada. Ler UCH novamente.");
            }
            if (current.booleanValue() == enabled) return before;
            String writeRequest =
                    UchCatalog.requireConfigWrite(config, enabled);
            sessionOpened = true;
            enterUchSession();
            String response = uchRequest(writeRequest, 8000);
            if (UchCatalog.negative(response, "3B")
                    || !UchCatalog.positive(response, "7BD0")) {
                throw new IOException("Configuração recusada: "
                        + response.trim());
            }
            UchSnapshot after = readUchSnapshot();
            Boolean verified = after.values.get(config.name());
            boolean diverged = verified == null
                    || verified.booleanValue() != enabled
                    || uchDiverged(before, after, config.name(), null);
            if (diverged) {
                try {
                    uchRequest(UchCatalog.requireConfigWrite(
                            config, expectedCurrent), 8000);
                } catch (Exception ignored) {}
                throw new IOException(
                        "Configuração divergiu na releitura; "
                                + "restauracao tentada.");
            }
            return after;
        } finally {
            if (configured && sessionOpened) exitUchSession();
            if (configured) restoreReadOnlyAdapter();
        }
    }


    public UchSnapshot writeUchParameter(UchCatalog.Parameter parameter,
                                         int raw, int expectedRaw)
            throws IOException {
        String writeRequest;
        try {
            writeRequest = UchCatalog.requireParameterWrite(
                    parameter, raw);
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage());
        }
        boolean configured = false;
        boolean sessionOpened = false;
        try {
            configured = true;
            UchSnapshot before = readUchSnapshot(configureUchTransport());
            Integer current = before.parameters.get(parameter.name());
            if (current == null || current.intValue() != expectedRaw) {
                throw new IOException("Parâmetro alterado. Ler UCH novamente.");
            }
            if (current.intValue() == raw) return before;
            sessionOpened = true;
            enterUchSession();
            String response = uchRequest(writeRequest, 8000);
            if (UchCatalog.negative(response, "3B")
                    || !UchCatalog.positive(response, "7BD1")) {
                throw new IOException("Parâmetro recusado: "
                        + response.trim());
            }
            UchSnapshot after = readUchSnapshot();
            Integer verified = after.parameters.get(parameter.name());
            boolean diverged = verified == null
                    || verified.intValue() != raw
                    || uchDiverged(before, after, null,
                            parameter.name());
            if (diverged) {
                try {
                    uchRequest(UchCatalog.requireParameterWrite(
                            parameter, expectedRaw), 8000);
                } catch (Exception ignored) {}
                throw new IOException(
                        "Parametro divergiu na releitura; "
                                + "restauracao tentada.");
            }
            return after;
        } finally {
            if (configured && sessionOpened) exitUchSession();
            if (configured) restoreReadOnlyAdapter();
        }
    }

    /** Outro item mudou junto: divergencia, aborta/restaura. */
    private static boolean uchDiverged(UchSnapshot before,
                                       UchSnapshot after,
                                       String changedConfig,
                                       String changedParameter) {
        if (!before.identification.equals(after.identification)) {
            return true;
        }
        for (UchCatalog.Config item : UchCatalog.Config.values()) {
            if (item.name().equals(changedConfig)) continue;
            Boolean a = before.values.get(item.name());
            Boolean b = after.values.get(item.name());
            if (a != null && b != null && !a.equals(b)) return true;
        }
        for (UchCatalog.Parameter item
                : UchCatalog.Parameter.values()) {
            if (item.name().equals(changedParameter)) continue;
            Integer a = before.parameters.get(item.name());
            Integer b = after.parameters.get(item.name());
            if (a != null && b != null && !a.equals(b)) return true;
        }
        return false;
    }

    private UchSnapshot readUchSnapshot() throws IOException {
        return readUchSnapshot(null);
    }

    private UchSnapshot readUchSnapshot(String initialIdentResponse)
            throws IOException {
        String identResponse = initialIdentResponse == null
                ? uchRequest(UchCatalog.IDENT_REQUEST, 10000)
                : initialIdentResponse;
        UchCatalog.Identification ident =
                UchCatalog.parseIdentification(identResponse);
        if (ident == null) {
            throw new IOException(shortNoResponse("UCH", "2180",
                    identResponse));
        }
        if (!ident.matches()) {
            throw new IOException("UCH incompatível: "
                    + ident.describe() + " fornecedor " + ident.supplier
                    + " software " + ident.software + " versão "
                    + ident.version + ".");
        }
        String configResponse = uchRequest(UchCatalog.CONFIG_REQUEST, 8000);
        byte[] config = UchCatalog.parseConfig(configResponse);
        if (config == null) throw new IOException("Configuração não lida.");
        String factoryResponse =
                uchRequest(UchCatalog.FACTORY_CONFIG_REQUEST, 8000);
        byte[] factory = UchCatalog.bytesAfter(factoryResponse, "61D1");
        UchSnapshot snapshot = new UchSnapshot();
        snapshot.identification = ident.describe();
        snapshot.configHex = UchCatalog.hex(config);
        snapshot.factoryConfigHex = UchCatalog.hex(factory);
        for (UchCatalog.Config item : UchCatalog.Config.values()) {
            snapshot.values.put(item.name(),
                    UchCatalog.configValue(config, item));
        }
        for (UchCatalog.Parameter item : UchCatalog.Parameter.values()) {
            Integer raw = UchCatalog.parameterRaw(factory, item);
            if (raw != null) snapshot.parameters.put(item.name(), raw);
        }
        for (UchCatalog.State item : UchCatalog.State.values()) {
            if ("61D0".equals(item.prefix)) {
                Boolean value = UchCatalog.stateValue(configResponse, item);
                if (value != null) snapshot.states.put(item.name(),
                        value ? item.onLabel : item.offLabel);
            }
        }
        readUchStates(snapshot, UchCatalog.INPUTS_REQUEST, "61DC");
        readUchStates(snapshot, UchCatalog.OUTPUTS_REQUEST, "61DD");
        try {
            String values = uchRequest(UchCatalog.VALUES_REQUEST, 8000);
            putIfPresent(snapshot.states, "SPEED",
                    UchCatalog.speedValue(values));
            putIfPresent(snapshot.states, "INDICATOR_CURRENT",
                    UchCatalog.indicatorCurrentValue(values));
            putIfPresent(snapshot.states, "BATTERY_VOLTAGE",
                    UchCatalog.batteryVoltageValue(values));
        } catch (IOException e) {
            if (!connected) throw e;
            logger.log("Valores UCH sem leitura");
        }
        try {
            String faults = uchRequest(UchCatalog.FAULTS_REQUEST, 8000);
            for (UchCatalog.Fault item : UchCatalog.Fault.values()) {
                Boolean value = UchCatalog.faultValue(faults, item);
                if (value != null) snapshot.faults.put(item.name(), value);
            }
        } catch (IOException e) {
            if (!connected) throw e;
            logger.log("Falhas UCH sem leitura");
        }
        return snapshot;
    }


    private void readUchStates(UchSnapshot snapshot, String request,
                               String prefix) throws IOException {
        try {
            String response = uchRequest(request, 8000);
            for (UchCatalog.State item : UchCatalog.State.values()) {
                if (!prefix.equals(item.prefix)) continue;
                Boolean value = UchCatalog.stateValue(response, item);
                if (value != null) snapshot.states.put(item.name(),
                        value ? item.onLabel : item.offLabel);
            }
        } catch (IOException e) {
            if (!connected) throw e;
            logger.log("Estados UCH sem leitura: " + request);
        }
    }

    private static void putIfPresent(Map<String, String> map, String key,
                                     String value) {
        if (value != null) map.put(key, value);
    }

    private void enterUchSession() throws IOException {
        String response = uchRequest(UchCatalog.SESSION_REQUEST, 8000);
        if (UchCatalog.negative(response, "10")
                || !(UchCatalog.positive(response, "50C0")
                        || UchCatalog.positive(response, "50"))) {
            throw new IOException("Sessão UCH recusada: " + response.trim());
        }
        kwpSessionAddress = "26";
        lastKwpTrafficMs = System.currentTimeMillis();
    }

    /** Definicao UCH nao tem 1081: fecha pelo adaptador (ATPC). */
    private void exitUchSession() {
        clearKwpSession();
        if (!connected) return;
        try {
            String response = rawCommand("ATPC", 3000);
            logger.log("Fecha protocolo UCH ATPC <= "
                    + oneLine(response));
        } catch (Exception e) {
            logger.log("Fechar protocolo UCH falhou: "
                    + e.getMessage());
        }
    }

    /**
     * Identificacao exata do modulo K-line (3.1.22), somente
     * leitura. Cada inicializacao: ATPC, espera de ~5 s,
     * configuracao exata (ATH1, ATSH82<alvo>F1, ATWM81<alvo>F13E,
     * ATIB10, ATSTFF, ATSP5, ATIIA<alvo>) e ATFI se ainda nao
     * recusado nesta conexao. Depois do BUS INIT OK envia 10C0 e
     * em seguida 2180, na mesma sessao, sem ATPC entre os dois.
     * Se ATFI responder "?", nao repete ATFI nesta conexao: o
     * primeiro pedido (10C0) inicia o barramento. NO DATA isolado
     * repete o mesmo pedido ate 2 vezes antes de reinicializar.
     * Sessao aberta somente com 50C0 E 6180; resposta completa
     * com ATH1 de 10C0/2180 registrada no diagnostico e no log.
     * Sem 6180 compativel, nada de atuador/escrita e liberado.
     */
    private <T> T identifyExactKwp(String address, String label,
            StringBuilder attempts, StringBuilder diagnostic,
            KwpIdentification<T> checker) throws IOException {
        for (int init = 1; init <= 3; init++) {
            String attemptLabel = label + " exata " + init;
            initializeExactKwp(address, attemptLabel, attempts,
                    diagnostic);
            String session = requestWithNoDataRepeats("10C0",
                    attemptLabel, attempts, diagnostic);
            if (!normalizeHex(session).contains("50C0")) {
                clearKwpSession();
                diagnostic.append("\n- ").append(attemptLabel)
                        .append(" sessao nao aberta: sem 50C0"
                                + " (sessao aberta so com 50C0 e 6180)");
                logger.log(attemptLabel
                        + " sem 50C0; sessao nao aberta");
                continue;
            }
            kwpSessionAddress = address;
            lastKwpTrafficMs = System.currentTimeMillis();
            // Mesma sessao: nenhum ATPC entre 10C0 e 2180.
            long sessionOpenMs = System.currentTimeMillis();
            String identResponse = requestWithNoDataRepeats("2180",
                    attemptLabel, attempts, diagnostic);
            long elapsedMs = System.currentTimeMillis() - sessionOpenMs;
            markKwpTraffic(address);
            diagnostic.append("\n- ").append(attemptLabel)
                    .append(" tempo 50C0->2180 elapsedMs=")
                    .append(elapsedMs);
            logger.log(attemptLabel + " tempo 50C0->2180 elapsedMs="
                    + elapsedMs);
            if (!ElmTransport.isSessionOpen(session, identResponse)) {
                diagnostic.append("\n- ").append(attemptLabel)
                        .append(" sessao nao aberta: 50C0 sem 6180"
                                + " (sessao aberta so com 50C0 e 6180)");
                logger.log(attemptLabel
                        + " 50C0 sem 6180; sessao nao aberta");
                continue;
            }
            T ident = checker.check(identResponse, attemptLabel);
            if (ident != null) {
                diagnostic.append("\n- ").append(attemptLabel)
                        .append(" sessao aberta: 50C0 e 6180");
                return ident;
            }
            diagnostic.append("\n- ").append(attemptLabel)
                    .append(" 6180 nao decodificou/compativel;"
                            + " reinicializando");
        }
        return null;
    }

    /**
     * Pedido de identificacao com resposta completa registrada.
     * NO DATA isolado repete o mesmo pedido 1-2 vezes, na mesma
     * sessao, antes de qualquer reinicializacao.
     */
    private String requestWithNoDataRepeats(String request,
            String label, StringBuilder attempts,
            StringBuilder diagnostic) throws IOException {
        String response = rawCommand(request, 15000);
        attempts.append(label).append(" ").append(request).append("=")
                .append(oneLine(response)).append("; ");
        diagnostic.append("\n- ").append(label).append(" ATH1 ")
                .append(request).append(" resposta completa <= ")
                .append(oneLine(response));
        for (int repeat = 1; repeat <= 2
                && ElmTransport.isIsolatedNoData(response); repeat++) {
            diagnostic.append("\n- ").append(label).append(" ")
                    .append(request).append(" NO DATA isolado;"
                            + " repetindo pedido ").append(repeat)
                    .append("/2 sem reinicializar");
            logger.log(label + " " + request
                    + " NO DATA isolado; repetindo pedido "
                    + repeat + "/2 sem reinicializar");
            response = rawCommand(request, 15000);
            attempts.append(label).append(" ").append(request)
                    .append(" repeticao ").append(repeat).append("=")
                    .append(oneLine(response)).append("; ");
            diagnostic.append("\n- ").append(label).append(" ATH1 ")
                    .append(request).append(" repeticao ")
                    .append(repeat).append(" resposta completa <= ")
                    .append(oneLine(response));
        }
        return response;
    }

    /**
     * Configura KWP2000/K-line da UCH (alvo 26) com a sequencia
     * exata e identifica a central: 10C0 depois 2180, sessao
     * aberta so com 50C0 e 6180 compativel. Retorna a resposta
     * 6180 compativel; atuador/configuracao so depois disso.
     */
    private String configureUchTransport() throws IOException {
        StringBuilder attempts = new StringBuilder();
        StringBuilder diagnostic = new StringBuilder(
                "Tentativas UCH (sequencia exata K-line, somente "
                        + "leitura 10C0 depois 2180; perfis conhecidos: "
                        + RenaultCanProfiles.describe() + "):");
        String identResponse;
        try {
            identResponse = identifyExactKwp("26", "UCH", attempts,
                    diagnostic, (response, attemptLabel) -> {
                        UchCatalog.Identification ident =
                                UchCatalog.parseIdentification(response);
                        if (ident == null) return null;
                        if (!ident.matches()) {
                            uchDiagnostic = diagnostic.toString();
                            throw new IOException(
                                    "UCH incompatível: "
                                            + ident.describe()
                                            + " fornecedor " + ident.supplier
                                            + " software " + ident.software
                                            + " versão " + ident.version
                                            + ". Atuadores bloqueados.");
                        }
                        return response;
                    });
        } catch (IOException e) {
            uchDiagnostic = diagnostic.toString();
            throw e;
        }
        if (identResponse != null) {
            UchCatalog.Identification ident =
                    UchCatalog.parseIdentification(identResponse);
            uchTransport = "KWP_FAST_DYN";
            uchHeader = "8226F1";
            activeHeaderMode = "UCH:" + uchTransport;
            diagnostic.append("\nTransporte UCH que respondeu: ")
                    .append("sequencia exata ATSP5 8226F1 • ")
                    .append(ident.describe());
            uchDiagnostic = diagnostic.toString();
            logger.log("Transporte UCH validado: sequencia exata"
                    + " ATSP5 8226F1 • " + ident.describe());
            return identResponse;
        }
        diagnostic.append("\nTransporte UCH que respondeu: nenhum");
        uchDiagnostic = diagnostic.toString();
        throw new IOException(finalKwpFailure("UCH", attempts));
    }

    /**
     * Erro curto para a tela: modulo + ultima resposta relevante.
     * Sem culpar o adaptador e sem lista de tentativas na UI; o log
     * completo de diagnostico continua em uchDiagnostic/
     * transportDiagnostic e no Terminal / log.
     */
    private String finalKwpFailure(String module,
                                   StringBuilder attempts) {
        return shortNoResponse(module, "2180",
                lastIdentificationResponse(attempts));
    }

    private static String shortNoResponse(String module, String request,
                                          String response) {
        String detail = oneLine(response).trim();
        if (detail.isEmpty()) detail = "sem resposta";
        if (detail.length() > 60) {
            detail = detail.substring(0, 60).trim();
        }
        return "Sem resposta da " + module + ". Última resposta: "
                + request + " = " + detail + ". Abra Terminal / log.";
    }

    /**
     * Ultima resposta relevante da identificacao: 2180, com
     * fallback para 10C0 e ATFI quando a falha ocorreu antes
     * do 2180 (auditoria consolidada).
     */
    private static String lastIdentificationResponse(
            StringBuilder attempts) {
        if (attempts == null) return "";
        String text = attempts.toString();
        for (String marker : new String[] {"2180=", "10C0=", "ATFI="}) {
            int start = text.lastIndexOf(marker);
            if (start < 0) continue;
            String tail = text.substring(start + marker.length());
            int end = tail.indexOf(';');
            return (end >= 0 ? tail.substring(0, end) : tail).trim();
        }
        return "";
    }

    /**
     * Inicializacao exata K-line: ATPC e espera de ~5 s antes da
     * nova inicializacao, formatacao, configuracao exata antes do
     * primeiro pedido (ATH1, ATSH82<alvo>F1, ATWM81<alvo>F13E,
     * ATIB10, ATSTFF, ATSP5, ATIIA<alvo>) e ATFI. Se ATFI
     * responder "?" nesta conexao, marca e nao repete ATFI nesta
     * conexao: o primeiro pedido inicia o barramento.
     */
    private boolean initializeExactKwp(String address, String label,
            StringBuilder attempts, StringBuilder diagnostic)
            throws IOException {
        cleanKwpReset(label, attempts, diagnostic);
        diagnosticAdapterFormatting(label, attempts, diagnostic);
        for (String cmd
                : ElmTransport.renaultKwpExactSetupCommands(address)) {
            // Auditoria B: forma espacada se compacta recusada.
            sendAtAdaptive(cmd, false, label, attempts,
                    diagnostic);
        }
        currentKwpAddress = address;
        currentKwpHeader = ElmTransport.renaultKwpExactHeader(address);
        activeHeaderMode = "UNKNOWN";
        if (fastInitUnsupported) {
            diagnostic.append("\n- ").append(label)
                    .append(" ATFI recusado antes nesta conexao;"
                            + " nao repetir: primeiro pedido inicia"
                            + " o barramento");
            logger.log(label + " ATFI recusado antes nesta conexao;"
                    + " nao repetir, primeiro pedido inicia"
                    + " o barramento");
            return true;
        }
        String init = rawCommand("ATFI", 15000);
        attempts.append(label).append(" ATFI=")
                .append(oneLine(init)).append("; ");
        diagnostic.append("\n- ").append(label).append(" ATFI <= ")
                .append(oneLine(init));
        if (ElmTransport.isAdapterRefusal(init)) {
            fastInitUnsupported = true;
            logger.log(label + " ATFI recusado (?); nao repetir"
                    + " ATFI nesta conexao: primeiro pedido inicia"
                    + " o barramento");
            diagnostic.append("\n- ").append(label)
                    .append(" ATFI recusado; nao repetir nesta"
                            + " conexao: primeiro pedido inicia"
                            + " o barramento");
        } else if (ElmTransport.isBusInitOk(init)) {
            logger.log(label + " BUS INIT OK; 10C0 depois 2180"
                    + " na mesma sessao, sem ATPC entre");
        } else {
            logger.log(label + " ATFI sem BUS INIT OK: "
                    + oneLine(init)
                    + "; primeiro pedido tenta iniciar o barramento");
        }
        return true;
    }

    /**
     * Handshake adaptativo de comando AT: completo no
     * diagnostico, curto nas tentativas (so falha/retry entra).
     * Clone que recusa a forma compacta recebe a espacada (e
     * vice-versa) uma vez; comando so e lembrado como recusado
     * depois que as duas formas falham. ATFI nunca e repetido
     * nesta conexao depois de recusado. Resposta atrasada de
     * barramento drena e repete o AT, sem virar recusa.
     */
    private String sendAtAdaptive(String cmd, boolean required,
                                            String label,
                                            StringBuilder attempts,
                                            StringBuilder diagnostic)
            throws IOException {
        if (attempts == null) attempts = new StringBuilder();
        if (diagnostic == null) diagnostic = new StringBuilder();
        if (refusedAdapterCommands.contains(
                cmd.trim().toUpperCase(java.util.Locale.US))) {
            String alternate = cmd.contains(" ")
                    ? ElmTransport.compactAtCommand(cmd)
                    : ElmTransport.spacedAtCommand(cmd);
            if (refusedAdapterCommands.contains(
                    alternate.trim().toUpperCase(java.util.Locale.US))
                    || "ATFI".equals(ElmTransport.compactAtCommand(cmd))) {
                diagnostic.append("\n- ").append(label).append(" ")
                        .append(cmd)
                        .append(" <= recusado antes; nao repetir");
                if (required) {
                    throw new IOException("Adaptador nao aplica " + cmd
                            + " (recusado antes nesta conexao).");
                }
                return "?";
            }
            diagnostic.append("\n- ").append(label).append(" ")
                    .append(cmd).append(" recusado antes; usando ")
                    .append(alternate);
            cmd = alternate;
        }
        String response = rawCommand(cmd, 5000);
        diagnostic.append("\n- ").append(label).append(" ")
                .append(cmd).append(" <= ").append(oneLine(response));
        if (ElmTransport.isStaleBusResponse(response)) {
            attempts.append(label).append(" ").append(cmd).append("=")
                    .append(oneLine(response)).append("; ");
            resyncAdapter(label + " após " + cmd,
                    attempts, diagnostic);
            response = rawCommand(cmd, 5000);
            diagnostic.append("\n- ").append(label).append(" ")
                    .append(cmd).append(" retry <= ")
                    .append(oneLine(response));
            if (ElmTransport.isStaleBusResponse(response)) {
                attempts.append(label).append(" ").append(cmd)
                        .append(" retry=").append(oneLine(response))
                        .append("; ");
                logger.log(label + " " + cmd
                        + " com resposta de barramento atrasada: "
                        + oneLine(response) + "; continuando");
                return response;
            }
        }
        if (ElmTransport.isAdapterRefusal(response)
                && !"ATFI".equals(ElmTransport.compactAtCommand(cmd))) {
            attempts.append(label).append(" ").append(cmd).append("=")
                    .append(oneLine(response)).append("; ");
            String retry = cmd.contains(" ")
                    ? ElmTransport.compactAtCommand(cmd)
                    : ElmTransport.spacedAtCommand(cmd);
            response = rawCommand(retry, 5000);
            diagnostic.append("\n- ").append(label).append(" ")
                    .append(retry).append(" retry <= ")
                    .append(oneLine(response));
            if (!ElmTransport.isAdapterOk(response)) {
                attempts.append(label).append(" ").append(retry)
                        .append("=").append(oneLine(response))
                        .append("; ");
            }
            if (ElmTransport.isAdapterRefusal(response)) {
                // Auditoria C: so lembra apos compacta E espacada.
                rememberRefused(cmd, "?");
                rememberRefused(retry, response);
            }
            cmd = retry;
        }
        if (required && !ElmTransport.isAdapterOk(response)) {
            if (!attempts.toString().contains(cmd + "="
                    + oneLine(response))) {
                attempts.append(label).append(" ").append(cmd)
                        .append("=").append(oneLine(response))
                        .append("; ");
            }
            throw new IOException("Adaptador não aplicou " + cmd
                    + ": " + oneLine(response) + ".");
        }
        return response;
    }

    /**
     * Fecha o protocolo anterior: ATPC e, se o clone recusar,
     * ATWS (warm start) quando suportado. Depois drena
     * prompt/respostas pendentes e espera ~5 s apos o ATPC
     * antes de nova inicializacao.
     */
    private void cleanKwpReset(String label, StringBuilder attempts,
                               StringBuilder diagnostic)
            throws IOException {
        clearKwpSession();
        if (!connected) return;
        try {
            String closed = rawCommand("ATPC", 3000);
            diagnostic.append("\n- ").append(label)
                    .append(" ATPC <= ").append(oneLine(closed));
            if (ElmTransport.isAdapterRefusal(closed)) {
                attempts.append(label).append(" ATPC=")
                        .append(oneLine(closed)).append("; ");
                String warm = rawCommand("ATWS", 5000);
                diagnostic.append("\n- ").append(label)
                        .append(" ATWS <= ").append(oneLine(warm));
                if (!ElmTransport.isAdapterOk(warm)) {
                    attempts.append(label).append(" ATWS=")
                            .append(oneLine(warm)).append("; ");
                }
            }
        } catch (IOException e) {
            if (!connected) throw e;
            diagnostic.append("\n- ").append(label)
                    .append(" ATPC/ATWS <= erro: ")
                    .append(e.getMessage());
        }
        resyncAdapter(label, attempts, diagnostic);
        activeHeaderMode = "UNKNOWN";
        currentKwpAddress = "";
        currentKwpHeader = "";
        diagnostic.append("\n- ").append(label)
                .append(" espera ~5s apos ATPC antes de nova"
                        + " inicializacao");
        logger.log(label + " espera ~5s apos ATPC antes de nova"
                + " inicializacao");
        sleepChecked(5000);
    }

    /**
     * Leitura proprietária V42 somente leitura. Identifica a ECU antes
     * dos DIDs e restaura o adaptador ao padrão ao terminar. Resposta
     * negativa/sem dados de um DID não derruba os demais.
     */
    public Map<String, String> readV42Sensors(DdtDefinition definition)
            throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        boolean configured = false;
        try {
            configured = true;
            identifyV42(definition, definition.identificationRequest());
            for (V42SensorCatalog.Sensor sensor : V42SensorCatalog.ALL) {
                if (values.containsKey(sensor.did)) continue;
                try {
                    String response = v42Request(sensor.request(), 5000);
                    String decoded = V42SensorCatalog.decode(sensor, response);
                    if (decoded != null) values.put(sensor.did, decoded);
                } catch (IOException e) {
                    if (!connected) throw e;
                    logger.log("Sensor V42 sem leitura: " + sensor.did);
                }
            }
            return values;
        } finally {
            if (configured) restoreReadOnlyAdapter();
        }
    }

    /** Somente leitura (222006). Null se a central nao informar. */
    public Long readOdometer(DdtDefinition definition) throws IOException {
        try {
            identifyV42(definition, definition.identificationRequest());
            V42SensorCatalog.Sensor sensor = V42SensorCatalog.byDid("2006");
            String text = V42SensorCatalog.decode(sensor,
                    v42Request(sensor.request(), 5000));
            if (text == null) return null;
            long km = Long.parseLong(text.replaceAll("[^0-9]", ""));
            return km > 0 && km < 2000000L ? km : null;
        } finally {
            restoreReadOnlyAdapter();
        }
    }

    /**
     * Leitura curta para o teste de cilindro: identifica a V42 e lê
     * somente o contador de falhas do cilindro e o total. Não escreve,
     * não apaga falhas e restaura o adaptador ao terminar.
     */
    public Map<String, String> readCylinderCounters(
            DdtDefinition definition, int cylinder) throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        boolean configured = false;
        try {
            configured = true;
            identifyV42(definition, definition.identificationRequest());
            V42SensorCatalog.Sensor[] sensors = {
                    V42SensorCatalog.misfireCounter(cylinder),
                    V42SensorCatalog.misfireTotal()};
            for (V42SensorCatalog.Sensor sensor : sensors) {
                if (sensor == null) continue;
                try {
                    String response = v42Request(sensor.request(), 5000);
                    String decoded =
                            V42SensorCatalog.decode(sensor, response);
                    if (decoded != null) values.put(sensor.did, decoded);
                } catch (IOException e) {
                    if (!connected) throw e;
                    logger.log("Contador de cilindro sem leitura: "
                            + sensor.did);
                }
            }
            return values;
        } finally {
            if (configured) restoreReadOnlyAdapter();
        }
    }

    private int checkedOutputStatus(DdtDefinition.RequestDef request,
                                    String response, int actuatorId)
            throws IOException {
        if (DdtDefinition.isNegativeResponse(response, "30")) {
            throw new IOException("Comando recusado: "
                    + response.trim() + ".");
        }
        int status = DdtDefinition.parseOutputControlStatus(
                response, actuatorId);
        if (status < 0) {
            if (ElmTransport.isNoData(response)) {
                throw new IOException("Sem resposta da central. "
                        + "Detalhe: " + oneLine(response) + ".");
            }
            throw new IOException("Resposta inválida: "
                    + response.trim() + ".");
        }
        return status;
    }

    /**
     * Pedido KWP com cabecalho pelo tamanho real. Troca ATSH
     * somente quando alvo/comprimento mudam; ATAL ja foi ligado
     * no setup. Sem isso o clone manda quadro truncado e a ECU
     * ignora (BUS INIT: OK | NO DATA no 2180 com 81<alvo>F1).
     */
    private String kwpRequest(String address, String request,
                              long timeoutMs, String label,
                              StringBuilder attempts,
                              StringBuilder diagnostic)
            throws IOException {
        ensureKwpKeepAlive(address, request);
        return kwpRequestInternal(address, request, timeoutMs, label,
                attempts, diagnostic);
    }

    private String kwpRequestInternal(String address, String request,
                              long timeoutMs, String label,
                              StringBuilder attempts,
                              StringBuilder diagnostic)
            throws IOException {
        String header = ElmTransport.kwpHeader(address, request);
        if (header.isEmpty()) {
            throw new IOException("Pedido KWP inválido: " + request);
        }
        if (!address.equals(currentKwpAddress)
                || !header.equals(currentKwpHeader)) {
            String cmd = ElmTransport.kwpHeaderCommand(address,
                    request);
            if (diagnostic != null) {
                sendAtAdaptive(cmd, true, label, attempts,
                        diagnostic);
            } else {
                adapterCommand(cmd, true);
            }
            currentKwpAddress = address;
            currentKwpHeader = header;
        }
        String response = rawCommand(request, timeoutMs);
        markKwpTraffic(address);
        return response;
    }

    private String kwpRequest(String address, String request,
                              long timeoutMs) throws IOException {
        return kwpRequest(address, request, timeoutMs, null, null,
                null);
    }

    /** Pedido a V42 ja identificada; CAN nao usa cabecalho KWP. */
    private String v42Request(String request, long timeoutMs)
            throws IOException {
        if (ElmTransport.isKwpTransport(v42Transport)
                && activeHeaderMode.startsWith("V42:")) {
            return kwpRequest(v42Address, request, timeoutMs);
        }
        return rawCommand(request, timeoutMs);
    }

    /** Pedido a UCH ja identificada, cabecalho KWP dinamico. */
    private String uchRequest(String request, long timeoutMs)
            throws IOException {
        return kwpRequest("26", request, timeoutMs);
    }

    private void sleepChecked(long ms) throws IOException {
        try { Thread.sleep(ms); }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Teste interrompido.");
        }
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replaceAll("[\r\n]+", " | ");
    }

    private static String normalizeHex(String s) {
        return ElmTransport.extractCleanHex(s);
    }

    /**
     * Volta o adaptador ao padrao somente leitura: ATPC fecha o
     * protocolo/wakeup, drena respostas pendentes, ATD restaura
     * defaults (cabecalho/filtro/ATIIA/ATWM/ATSW/protocolo); se
     * ATD for recusado, ATWS e depois ATZ. Por fim formata
     * ATE0/ATL0/ATS0/ATH0/ATAL, ATAT1 e ATSP0. Se nao der,
     * desconecta para nao deixar wakeup/protocolo alterado.
     */
    private void restoreReadOnlyAdapter() {
        fastObdPollingActive = false;
        clearKwpSession();
        if (!connected) return;
        try {
            String closed = rawCommand("ATPC", 3000);
            logger.log("ATPC na restauracao <= " + oneLine(closed));
            resyncAdapter("restauração", null, null);
            String defaults = rawCommand("ATD", 3000);
            if (ElmTransport.isAdapterRefusal(defaults)) {
                String warm = rawCommand("ATWS", 5000);
                logger.log("ATD recusado; ATWS <= " + oneLine(warm));
                if (ElmTransport.isAdapterRefusal(warm)) {
                    String reset = rawCommand("ATZ", 5000);
                    logger.log("ATWS recusado; ATZ <= "
                            + oneLine(reset));
                }
                resyncAdapter("restauração", null, null);
            }
            adapterFormatting(false);
            adapterCommand("ATAT1", false);
            adapterCommand("ATSP0", false);
            activeHeaderMode = "UNKNOWN";
            currentKwpAddress = "";
            currentKwpHeader = "";
        } catch (Exception e) {
            logger.log("Nao consegui restaurar o adaptador; "
                    + "desconectando por seguranca: " + e.getMessage());
            closeQuietly();
        }
    }

    /**
     * Identifica a V42 somente por leitura. A definicao e CAN
     * (7E0/7E8), mas a conexao real deste Sandero e K-line
     * (ATDPN A5, CAN ERROR): usa a sequencia exata K-line
     * (configuracao 827AF1, ATFI se nao recusado, 10C0 depois
     * 2180 na mesma sessao) e compara o 6180 lido com o
     * AutoIdent da definicao CAN. Sem correspondencia do
     * AutoIdent, atuadores ficam bloqueados. CAN so e tentado
     * como fallback quando a conexao nao e K-line conhecida e
     * nenhum 6180 foi lido; incompatibilidade nunca cai para
     * outro transporte para liberar atuador.
     */
    private DdtDefinition.EcuIdentification identifyV42(
            DdtDefinition definition,
            DdtDefinition.RequestDef identificationRequest)
            throws IOException {
        if (definition == null || identificationRequest == null) {
            throw new IOException("Identificação indisponível.");
        }
        StringBuilder attempts = new StringBuilder();
        StringBuilder diagnostic = new StringBuilder(
                "Tentativas V42 (sequencia exata K-line, somente "
                        + "leitura 10C0 depois 2180):");
        diagnostic.append("\n- Definicao V42 protocolo ")
                .append(definition.protocol)
                .append("; AutoIdent esperado: ")
                .append(definition.autoIdent);
        v42Header = "";
        boolean kwpKnown = ElmTransport.isKwpFastProtocolNumber(
                lastProtocolNumber)
                || "ATSP5".equals(obdTransport)
                || "ATSP4".equals(obdTransport)
                || ElmTransport.isKwpTransport(v42Transport);
        DdtDefinition.EcuIdentification ident;
        try {
            ident = identifyExactKwp("7A", "Motor", attempts,
                    diagnostic, (response, attemptLabel) ->
                            checkedIdentification(definition, response,
                                    attemptLabel, attempts, diagnostic));
        } catch (IOException e) {
            if (e.getMessage() != null && e.getMessage().startsWith(
                    "Central incompatível")) {
                v42Transport = "";
                v42Header = "";
                activeHeaderMode = "UNKNOWN";
            }
            transportDiagnostic = diagnostic.toString();
            throw e;
        }
        if (ident != null) {
            v42Transport = "KWP_FAST_DYN";
            v42Address = "7A";
            v42Header = "827AF1";
            activeHeaderMode = "V42:" + v42Transport;
            diagnostic.append("\nTransporte V42 que respondeu: ")
                    .append("sequencia exata ATSP5 827AF1 • ")
                    .append(ident.describe());
            transportDiagnostic = diagnostic.toString();
            logger.log("Transporte V42 validado: sequencia exata"
                    + " ATSP5 827AF1 • " + ident.describe());
            return ident;
        }
        if (!kwpKnown && connected) {
            // Fallback CAN 7E0/7E8 somente sem K-line conhecido e
            // sem 6180 lido; AutoIdent continua obrigatorio.
            try {
                DdtDefinition.EcuIdentification canIdent =
                        identifyV42CanZip(definition,
                                identificationRequest, attempts,
                                diagnostic);
                if (canIdent != null) {
                    v42Transport = "CAN";
                    v42Header = "7E0";
                    activeHeaderMode = "V42:CAN";
                    diagnostic.append(
                            "\nTransporte V42 que respondeu: ")
                            .append("CAN 7E0/7E8 • ")
                            .append(canIdent.describe());
                    transportDiagnostic = diagnostic.toString();
                    return canIdent;
                }
            } catch (IOException e) {
                if (!connected || (e.getMessage() != null
                        && e.getMessage().startsWith(
                                "Central incompatível"))) {
                    v42Transport = "";
                    transportDiagnostic = diagnostic.toString();
                    throw e;
                }
                diagnostic.append("\n- CAN 7E0/7E8: ")
                        .append(e.getMessage());
            }
        }
        v42Transport = "";
        diagnostic.append("\nTransporte V42 que respondeu: nenhum");
        transportDiagnostic = diagnostic.toString();
        throw new IOException(finalKwpFailure("central", attempts));
    }

    private DdtDefinition.EcuIdentification checkedIdentification(
            DdtDefinition definition, String response, String label,
            StringBuilder attempts, StringBuilder diagnostic)
            throws IOException {
        return checkedIdentification(definition, response, label,
                attempts, diagnostic,
                label.startsWith("CAN") ? "7E8" : "7A");
    }

    private DdtDefinition.EcuIdentification checkedIdentification(
            DdtDefinition definition, String response, String label,
            StringBuilder attempts, StringBuilder diagnostic,
            String expectedAddress) throws IOException {
        DdtDefinition.EcuIdentification ident =
                DdtDefinition.parseIdentification(response,
                        expectedAddress);
        if (!attempts.toString().contains("2180="
                + oneLine(response))) {
            attempts.append(label).append(" 2180=")
                    .append(oneLine(response)).append("; ");
        }
        diagnostic.append("\n- ").append(label)
                .append(" ATH1 2180 resposta completa <= ")
                .append(oneLine(response));
        if (ident == null) {
            diagnostic.append("\n- ").append(label)
                    .append(" AutoIdent: 6180 nao decodificou;"
                            + " atuadores bloqueados");
            return null;
        }
        boolean matches = definition.identificationMatches(ident);
        diagnostic.append("\n- ").append(label)
                .append(" AutoIdent definicao (protocolo ")
                .append(definition.protocol).append("): ")
                .append(definition.autoIdent)
                .append("; 6180 lido: ").append(ident.describe())
                .append("; correspondencia: ")
                .append(matches ? "sim" : "nao")
                .append(matches ? "" : "; atuadores bloqueados");
        logger.log("AutoIdent definicao " + definition.protocol
                + " " + definition.autoIdent + " x 6180 lido "
                + ident.describe() + ": "
                + (matches ? "correspondencia"
                        : "sem correspondencia; atuadores bloqueados"));
        if (!matches) {
            throw new IOException("Central incompatível: "
                    + ident.describe()
                    + " nao corresponde ao AutoIdent da definicao "
                    + definition.protocol + " " + definition.autoIdent
                    + ". Atuadores bloqueados.");
        }
        logger.log("ECU identificada (somente leitura): "
                + ident.describe());
        return ident;
    }

    /**
     * Identificacao V42 pelo caminho CAN do projeto v02:
     * ATZ/ATE0/ATL0/ATS0/ATH1/ATSP6/ATSH7E0/ATCRA7E8 e pedido
     * somente leitura 2180. Output Control so depois, pelo fluxo
     * normal com sessao, Stop e restauracao.
     */
    private DdtDefinition.EcuIdentification identifyV42CanZip(
            DdtDefinition definition,
            DdtDefinition.RequestDef identificationRequest,
            StringBuilder attempts, StringBuilder diagnostic)
            throws IOException {
        for (String cmd : ElmTransport.canActuatorInitCommands()) {
            String response = rawCommand(cmd,
                    "ATZ".equals(cmd) ? 8000 : 5000);
            diagnostic.append("\n- CAN ").append(cmd)
                    .append(" <= ").append(oneLine(response));
            if (!"ATZ".equals(cmd)
                    && ElmTransport.isAdapterRefusal(response)) {
                attempts.append("CAN ").append(cmd).append("=")
                        .append(oneLine(response)).append("; ");
                return null;
            }
        }
        String response = rawCommand(
                identificationRequest.sentBytes, 10000);
        return checkedIdentification(definition, response,
                "CAN 7E0/7E8", attempts, diagnostic);
    }

    private void configureDdtTransport(DdtDefinition d) throws IOException {
        configureDdtTransport(d, true, true);
    }

    private void configureDdtTransport(DdtDefinition d,
                                       boolean strictFilter,
                                       boolean headers)
            throws IOException {
        clearKwpSession();
        if (!d.elmInitCommands.isEmpty() && strictFilter) {
            // Comandos AT importados so configuram o adaptador;
            // plano XML sem 6180 ja nasce bloqueado em DdtDefinition.
            resyncAdapter("CAN importado", null, null);
            for (String cmd : d.elmInitCommands) {
                adapterCommand(cmd, true);
            }
            return;
        }
        String protocol = d.protocol == null ? ""
                : d.protocol.toUpperCase(java.util.Locale.US);
        if (!protocol.contains("CAN")) {
            throw new IOException("Transporte não suportado: "
                    + d.protocol + ".");
        }
        String elmProtocol = ElmTransport.canProtocolCommand(
                d.canSendId, d.baudrate);
        if (elmProtocol.isEmpty()) {
            throw new IOException("Velocidade CAN da definição não "
                    + "suportada: " + d.baudrate + ".");
        }
        int sendId = Integer.parseInt(d.canSendId, 16);
        // Fecha protocolo/wakeup anterior e drena CAN ERROR/
        // SEARCHING atrasado antes de atribuir resposta ao ATSP.
        adapterCommand("ATPC", false);
        resyncAdapter("CAN", null, null);
        adapterFormatting(headers);
        // Sequencia fixa antes de 2180: protocolo CAN explicito,
        // cabecalho, filtro opcional, formatacao automatica e
        // timeout fixo do adaptador. ATAT0 ate identificar; nada
        // de ATSP0/SEARCHING aqui.
        adapterCommand(elmProtocol, true);
        adapterCommand("ATSH" + padId(d.canSendId, sendId), true);
        if (strictFilter) {
            int receiveId = Integer.parseInt(d.canReceiveId, 16);
            adapterCommand("ATCRA" + padId(d.canReceiveId, receiveId),
                    false);
        }
        adapterCommand("ATCAF1", false);
        adapterCommand("ATSTFF", false);
        adapterCommand("ATAT0", false);
    }

    /**
     * Envia comando AT de configuracao do adaptador. Recusa real
     * (?/UNKNOWN) de comando obrigatorio vira "adaptador sem
     * suporte"; a outra forma (espacada/compacta) e tentada uma
     * vez, exceto ATFI, nunca repetido nesta conexao depois de
     * recusado. CAN ERROR/SEARCHING/NO DATA e resposta de
     * barramento atrasada: drena, repete o AT uma vez e, se
     * persistir, registra e continua sem chamar de sem suporte.
     */
    private String adapterCommand(String cmd, boolean required)
            throws IOException {
        if ("ATFI".equals(ElmTransport.compactAtCommand(cmd))
                && fastInitUnsupported) {
            logger.log("ATFI recusado antes nesta conexao;"
                    + " nao repetir");
            return "?";
        }
        String response = sendAtAdaptive(cmd, required, "adaptador",
                null, null);
        if (!required && ElmTransport.isAdapterRefusal(response)) {
            logger.log("Comando opcional não aplicado pelo adaptador: "
                    + cmd + " <= " + oneLine(response));
        }
        return response;
    }

    private static String padId(String id, int value) {
        return value <= 0x7FF
                ? String.format(java.util.Locale.US, "%03X", value)
                : String.format(java.util.Locale.US, "%08X", value);
    }

    private static void validateDdtResponse(
            DdtDefinition.RequestDef request, String response)
            throws IOException {
        String hex = ElmTransport.extractCleanHex(response);
        if (hex.contains("7F") && request.sentBytes.length() >= 2
                && hex.contains("7F" + request.sentBytes.substring(0, 2))) {
            throw new IOException("Comando recusado: "
                    + response.trim() + ".");
        }
        if (!request.replyBytes.isEmpty()
                && !hex.contains(request.replyBytes)) {
            if (ElmTransport.isNoData(response)) {
                throw new IOException("Sem resposta da central. "
                        + "Detalhe: " + oneLine(response) + ".");
            }
            if (ElmTransport.isAdapterRefusal(response)) {
                throw new IOException("Adaptador sem suporte ao pedido "
                        + request.sentBytes + ": "
                        + oneLine(response) + ".");
            }
            throw new IOException("Resposta inválida: "
                    + response.trim() + ".");
        }
        if (request.minBytes > 0 && hex.length() < request.minBytes * 2) {
            throw new IOException("Resposta curta: "
                    + response.trim() + ".");
        }
    }

    /**
     * Inicializacao de leitura OBD2. O diagnostico real mostrou
     * ATDPN A5 (KWP fast init salvo) e CAN ERROR em ATSP6; por
     * isso protocolo 5 detectado/guardado vem antes de CAN e nao
     * se forca CAN quando K-line ja e conhecido. Sem pista, tenta
     * automatico e depois CAN/KWP rapido/KWP lento/ISO 9141, sempre
     * somente leitura 0100. O transporte que responder 4100 fica
     * guardado para os PIDs dos sensores.
     */
    public InitResult initialize() throws IOException {
        InitResult result = new InitResult();
        // Inspecao do APK enviado: inicializacao forcada
        // ATZ;ATE0 e ATST 64 em strings legiveis. Sequencia
        // equivalente propria em ElmTransport.
        for (String cmd : ElmTransport.genericObdInitCommands()) {
            String response = rawCommand(cmd, 5000);
            if ("ATZ".equals(cmd)) result.banner = response;
            if (ElmTransport.isAdapterRefusal(response)) {
                rememberRefused(cmd, response);
                logger.log(cmd + " recusado; continuando inicializacao");
            }
        }
        resyncAdapter("inicialização", null, null);
        result.version = safeCommand("ATI", 3000);
        result.voltage = safeCommand("ATRV", 3000);
        result.protocol = safeCommand("ATDP", 3000);
        result.protocolNumber = safeCommand("ATDPN", 3000);
        lastProtocolNumber = result.protocolNumber;

        StringBuilder diagnostic = new StringBuilder(
                "Tentativas OBD2 (somente leitura 0100):");
        diagnostic.append("\n- ATDPN inicial <= ")
                .append(oneLine(result.protocolNumber));
        String supported = detectObdTransport("0100", diagnostic);
        result.supported = supported;
        result.transport = obdTransport.isEmpty()
                ? "não detectado"
                : obdTransport + (obdHeader.isEmpty()
                        ? "" : " " + obdHeader);
        diagnostic.append("\nTransporte OBD2 que respondeu: ")
                .append(result.transport);
        transportDiagnostic = diagnostic.toString();
        if (!obdTransport.isEmpty()) {
            result.protocol = safeCommand("ATDP", 3000);
            result.protocolNumber = safeCommand("ATDPN", 3000);
            lastProtocolNumber = result.protocolNumber;
        }
        return result;
    }

    /** Timing rapido so na leitura OBD2 ao vivo; nunca em 6180. */
    public void enableFastObdPolling() {
        fastObdPollingWanted = true;
        applyFastObdPollingIfReady();
    }

    public void restoreSafeTiming() {
        fastObdPollingWanted = false;
        if (!connected || !fastObdPollingActive) return;
        try {
            for (String cmd : ElmTransport.safeObdTimingCommands()) {
                adapterCommand(cmd, false);
            }
        } catch (Exception e) {
            logger.log("Nao consegui restaurar timing OBD2: "
                    + e.getMessage());
        } finally {
            fastObdPollingActive = false;
        }
    }

    private void applyFastObdPollingIfReady() {
        if (!connected || !fastObdPollingWanted
                || fastObdPollingActive
                || !"OBD".equals(activeHeaderMode)) return;
        fastObdPollingActive = true;
        try {
            for (String cmd : ElmTransport.fastObdPollingCommands()) {
                String r = adapterCommand(cmd, false);
                if (ElmTransport.isAdapterRefusal(r)) {
                    logger.log("Timing rapido nao aplicado: " + cmd);
                    restoreSafeTiming();
                    return;
                }
            }
            logger.log("Timing rapido OBD2 ativo: ATAT2/ATST19");
        } catch (Exception e) {
            logger.log("Timing rapido OBD2 nao aplicado: "
                    + e.getMessage());
            fastObdPollingActive = false;
        }
    }

    /**
     * Le um PID OBD2 modo 01 reutilizando o transporte guardado.
     * Apos teste V42/UCH o adaptador volta ao padrao; aqui ele e
     * reconfigurado no protocolo que ja respondeu (CAN ou K-line),
     * sem cair em SEARCHING/NO DATA de deteccao automatica.
     */
    public String readObd(String rawCmd, long timeoutMs)
            throws IOException {
        String cmd = CommandPolicy.requireAllowed(rawCmd);
        if (!cmd.startsWith("01") && !"03".equals(cmd)
                && !"07".equals(cmd)) {
            throw new SecurityException("Pedido OBD2 não permitido: "
                    + cmd);
        }
        if (!obdTransport.isEmpty()
                && "OBD".equals(activeHeaderMode)) {
            applyFastObdPollingIfReady();
            boolean kwp = "ATSP4".equals(obdTransport)
                    || "ATSP5".equals(obdTransport)
                    || "ATSP0".equals(obdTransport);
            String wire = singleFrameSuffixUnsupported ? cmd
                    : ElmTransport.obdMode01Request(cmd, kwp);
            String response = rawCommand(wire, timeoutMs);
            if (response.contains("?") && !wire.equals(cmd)) {
                singleFrameSuffixUnsupported = true;
                response = rawCommand(cmd, timeoutMs);
            }
            if (ElmTransport.isNoData(response)
                    && !wire.equals(cmd)) {
                response = rawCommand(cmd, timeoutMs);
            }
            if (ElmTransport.isNoData(response)
                    && fastObdPollingActive) {
                logger.log("NO DATA com timing rapido; voltando "
                        + "ao timing seguro e repetindo " + cmd);
                restoreSafeTiming();
                response = rawCommand(cmd, timeoutMs);
            }
            if (!ElmTransport.isNoData(response)) return response;
            logger.log("OBD2 sem resposta no transporte guardado; "
                    + "reinicializando " + obdTransport);
            activeHeaderMode = "UNKNOWN";
        }
        if (!obdTransport.isEmpty()) {
            StringBuilder diagnostic = new StringBuilder(
                    "Reutilizando OBD2 guardado:");
            String response = tryObdTransport(obdTransport, obdHeader,
                    cmd, diagnostic);
            transportDiagnostic = diagnostic.toString()
                    + "\nTransporte OBD2 que respondeu: "
                    + obdTransport
                    + (obdHeader.isEmpty() ? "" : " " + obdHeader);
            if (response != null) return response;
            obdTransport = "";
            obdHeader = "";
        }
        if (obdDetectionFailed && v42Transport.isEmpty()) {
            // Ja tentou tudo na conexao; nao repetir a varredura
            // inteira a cada PID da leitura continua.
            return "NO DATA";
        }
        StringBuilder diagnostic = new StringBuilder(
                "Tentativas OBD2 (somente leitura " + cmd + "):");
        String response = detectObdTransport(cmd, diagnostic);
        transportDiagnostic = diagnostic.toString()
                + "\nTransporte OBD2 que respondeu: "
                + (obdTransport.isEmpty() ? "nenhum" : obdTransport);
        return response.isEmpty() ? "NO DATA" : response;
    }

    private static String obdExpectedPrefix(String request) {
        if ("03".equals(request)) return "43";
        if ("07".equals(request)) return "47";
        return "41" + request.substring(2);
    }

    /** Falhas OBD2 confirmadas/pendentes, somente leitura. */
    public String[] readFaults() throws IOException {
        return new String[]{readObd("03", 8000),
                readObd("07", 8000)};
    }

    /**
     * Apaga falhas OBD2 (modo 04, projeto generico enviado).
     * NUNCA automatico: so chamado pelo botao proprio apos
     * confirmacao explicita na tela. Reutiliza o transporte
     * OBD2 que ja respondeu; resposta 44 confirma.
     */
    public String clearFaults() throws IOException {
        if (obdTransport.isEmpty()
                || !"OBD".equals(activeHeaderMode)) {
            String probe = readObd("0100", 8000);
            if (!normalizeHex(probe).contains("4100")) {
                throw new IOException("Sem transporte OBD2 validado; "
                        + "falhas nao apagadas.");
            }
        }
        String response = rawCommand("04", 10000);
        logger.log("Apagar falhas OBD2 04 <= " + oneLine(response));
        String clearHex = normalizeHex(response);
        if (clearHex.contains("7F04") || !clearHex.contains("44")) {
            throw new IOException("Central não confirmou apagar "
                    + "falhas: " + oneLine(response) + ".");
        }
        return response;
    }

    private String detectObdTransport(String request,
                                      StringBuilder diagnostic)
            throws IOException {
        String expected = obdExpectedPrefix(request);
        // 1) Transporte OBD2 ja validado.
        if (!obdTransport.isEmpty()) {
            String r = tryObdTransport(obdTransport, obdHeader,
                    request, diagnostic);
            if (r != null) return r;
            obdTransport = "";
            obdHeader = "";
        }
        // 2) V42 validada em K-line: OBD2 no mesmo barramento.
        if (ElmTransport.isKwpTransport(v42Transport)) {
            String protocol = v42Transport.startsWith("KWP_FAST")
                    ? "ATSP5" : "ATSP4";
            String header = v42Header.isEmpty()
                    ? ElmTransport.v42TransportHeader(v42Transport)
                    : v42Header;
            String r = tryObdTransport(protocol, header,
                    request, diagnostic);
            if (r != null) return r;
        }
        // 3) ATDPN A5/5: KWP fast init salvo/conhecido. O
        // generico real respondeu 4100 em automatico; nao forcar
        // CAN nem comecar pelo endereco proprietario.
        if (ElmTransport.isKwpFastProtocolNumber(lastProtocolNumber)) {
            String r = tryObdTransport("ATSP0", "",
                    request, diagnostic);
            if (r != null) return r;
            r = tryObdTransport("ATSP5", "", request, diagnostic);
            if (r != null) return r;
            r = tryObdTransport("ATSP5", "827AF1",
                    request, diagnostic);
            if (r != null) return r;
            r = tryObdTransport("ATSP3", "686AF1",
                    request, diagnostic);
            if (r != null) return r;
            obdDetectionFailed = true;
            return "NO DATA";
        }
        // 4) Sem pista: automatico, CAN, KWP exato, ISO 9141.
        String[][] order = {
                {"ATSP0", ""},
                {"ATSP6", ""},
                {"ATSP5", "827AF1"},
                {"ATSP3", "686AF1"}};
        String last = "NO DATA";
        for (String[] item : order) {
            String r = tryObdTransport(item[0], item[1],
                    request, diagnostic);
            if (r != null) return r;
            last = "NO DATA";
            if (!connected) break;
        }
        obdDetectionFailed = true;
        return last;
    }

    /**
     * Tenta um transporte OBD2 com pedido somente leitura. Retorna
     * a resposta se ela trouxer o prefixo esperado (4100/41xx);
     * caso contrario registra a tentativa e retorna null.
     */
    private String tryObdTransport(String protocol, String header,
                                   String request,
                                   StringBuilder diagnostic)
            throws IOException {
        String expected = obdExpectedPrefix(request);
        String label = protocol + (header.isEmpty() ? "" : " " + header);
        try {
            if ("ATSP0".equals(protocol) || "ATSP6".equals(protocol)) {
                adapterCommand("ATPC", false);
                resyncAdapter(label, null, diagnostic);
                adapterFormatting(false);
                adapterCommand(protocol, true);
                if ("ATSP6".equals(protocol)) {
                    adapterCommand("ATCAF1", false);
                }
                adapterCommand("ATST64", false);
                adapterCommand("ATAT1", false);
                String response = rawCommand(request, 10000);
                diagnostic.append("\n- ").append(label).append(" ")
                        .append(request).append(" <= ")
                        .append(oneLine(response));
                if (ElmTransport.isUsableResponse(response, expected)) {
                    obdTransport = protocol;
                    obdHeader = "";
                    obdDetectionFailed = false;
                    activeHeaderMode = "OBD";
                    logger.log("Transporte OBD2 validado: " + label);
                    applyFastObdPollingIfReady();
                    return response;
                }
                return null;
            }
            boolean fast = "ATSP5".equals(protocol);
            boolean proprietary = header.matches("8[0-9A-F][0-9A-F]{2}F1");
            if (proprietary) {
                String address = header.substring(2, 4);
                StringBuilder attempts = new StringBuilder();
                initializeExactKwp(address, label, attempts,
                        diagnostic);
                String response = kwpRequest(address, request, 10000,
                        label, attempts, diagnostic);
                diagnostic.append("\n- ").append(label).append(" ")
                        .append(request).append(" <= ")
                        .append(oneLine(response));
                if (ElmTransport.isUsableResponse(response, expected)) {
                    obdTransport = "ATSP5";
                    obdHeader = ElmTransport.kwpHeader(address,
                            request);
                    obdDetectionFailed = false;
                    activeHeaderMode = "OBD";
                    logger.log("Transporte OBD2 validado: " + label);
                    applyFastObdPollingIfReady();
                    return response;
                }
                return null;
            }
            // OBD2 padrao KWP/ISO 9141: endereco funcional de
            // inicializacao 33, sem StartCommunication manual.
            // Clone sem ATFI: fast cai para o pedido direto, sem
            // repetir ATFI nesta conexao; slow usa AT SI e, se
            // falhar, pedido direto uma vez.
            String[] methods = fast
                    ? new String[]{"ATFI", "direto"}
                    : new String[]{"AT SI", "direto"};
            for (String method : methods) {
                adapterCommand("ATPC", false);
                resyncAdapter(label, null, diagnostic);
                adapterFormatting(false);
                if (!header.isEmpty()) {
                    adapterCommand(ElmTransport.spacedAtCommand(
                            "ATSH" + header), true);
                }
                adapterCommand("AT IB 10", false);
                adapterCommand("AT ST FF", false);
                adapterCommand("AT AT 0", false);
                adapterCommand(ElmTransport.spacedAtCommand(protocol),
                        true);
                adapterCommand("AT IIA 33", false);
                if (!"direto".equals(method)) {
                    boolean unsupported = fast
                            ? fastInitUnsupported
                            : slowInitUnsupported;
                    if (unsupported) {
                        diagnostic.append("\n- ").append(label)
                                .append(" ").append(method)
                                .append(" <= sem suporte neste "
                                        + "adaptador");
                        sleepChecked(500);
                        continue;
                    }
                    String init = rawCommand(method, 12000);
                    diagnostic.append("\n- ").append(label)
                            .append(" ").append(method)
                            .append(" <= ").append(oneLine(init));
                    if (ElmTransport.isAdapterRefusal(init)) {
                        if (fast) fastInitUnsupported = true;
                        else slowInitUnsupported = true;
                    }
                    if (!ElmTransport.isBusInitOk(init)) {
                        sleepChecked(500);
                        continue;
                    }
                }
                adapterCommand("ATAT1", false);
                String response = rawCommand(request, 10000);
                diagnostic.append("\n- ").append(label).append(" ")
                        .append(method).append(" ").append(request)
                        .append(" <= ").append(oneLine(response));
                if (ElmTransport.isUsableResponse(response, expected)) {
                    obdTransport = protocol;
                    obdHeader = header;
                    obdDetectionFailed = false;
                    activeHeaderMode = "OBD";
                    logger.log("Transporte OBD2 validado: " + label
                            + " (" + method + ")");
                    applyFastObdPollingIfReady();
                    return response;
                }
                sleepChecked(500);
            }
            return null;
        } catch (IOException e) {
            if (!connected) throw e;
            diagnostic.append("\n- ").append(label).append(": ")
                    .append(e.getMessage());
            logger.log("Tentativa OBD2 " + label + " falhou: "
                    + e.getMessage());
            return null;
        }
    }

    /**
     * Diagnostico curto do adaptador para print/compartilhamento.
     * Somente comandos AT de leitura; nao envia pedido ao carro.
     */
    public String connectionDiagnostic() throws IOException {
        if (!connected) {
            throw new IOException("Adaptador não conectado.");
        }
        StringBuilder out = new StringBuilder();
        String[] commands = {"ATI", "ATRV", "ATDP", "ATDPN"};
        for (String cmd : commands) {
            String response = safeRawCommand(cmd, 5000);
            out.append(cmd).append(" <= ")
                    .append(response.trim().isEmpty()
                            ? "(sem resposta)" : oneLine(response))
                    .append("\n");
        }
        out.append("Definicao motor: ")
                .append(DdtDefinition.DEFINITION_SOURCE).append(" • ")
                .append(DdtDefinition.DEFINITION_VERSION).append("\n");
        out.append("Definicao UCH: ")
                .append(UchCatalog.DEFINITION_SOURCE).append(" • ")
                .append(UchCatalog.DEFINITION_VERSION).append("\n");
        out.append(adapterCapabilitySummary()).append("\n");
        out.append(transportDiagnostic).append("\n");
        out.append(uchDiagnostic).append("\n");
        out.append("Transporte V42 guardado: ")
                .append(ElmTransport.v42TransportLabel(v42Transport))
                .append(v42Header.isEmpty() ? ""
                        : " • cabeçalho " + v42Header)
                .append("\n");
        out.append("Transporte UCH guardado: ")
                .append(uchTransport.isEmpty()
                        ? "não detectado"
                        : uchTransport + " " + uchHeader)
                .append("\n");
        out.append("Transporte OBD2 guardado: ")
                .append(obdTransport.isEmpty()
                        ? "não detectado" : obdTransport
                                + (obdHeader.isEmpty() ? ""
                                        : " " + obdHeader));
        return out.toString().trim();
    }

    private String safeRawCommand(String cmd, long timeoutMs) {
        try { return rawCommand(cmd, timeoutMs); }
        catch (IOException e) { return ""; }
    }

    /**
     * Como command(), mas devolve "" em erro de comunicacao.
     * Comando fora da lista continua sendo recusado (SecurityException),
     * nunca engolido em silencio.
     */
    public String safeCommand(String cmd, long timeoutMs) {
        try { return command(cmd, timeoutMs); }
        catch (IOException e) { return ""; }
    }

    public static final class InitResult {
        public String banner = "";
        public String version = "";
        public String voltage = "";
        public String supported = "";
        public String protocol = "";
        public String protocolNumber = "";
        public String transport = "";
    }
}
