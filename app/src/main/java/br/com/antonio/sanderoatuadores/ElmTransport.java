package br.com.antonio.sanderoatuadores;

import java.util.Locale;

/**
 * Regras puras de transporte ELM327, testaveis na JVM.
 *
 * O campo baudrate das definicoes DDT/DDT4All nem sempre e a
 * velocidade do barramento CAN. Em especial, 10400 e a taxa K-line
 * herdada da definicao e nao pode virar "CAN de 10 kbit/s".
 */
public final class ElmTransport {
    private ElmTransport() {}

    /**
     * Comando ATSP para CAN. Baudrate vazio, zero ou 10400 significa
     * velocidade nao informada pela definicao: para os IDs Renault
     * 7E0/7E8 vale ISO 15765-4 11 bits/500 kbit/s (ATSP6).
     */
    public static String canProtocolCommand(String canSendId,
                                            String baudrate) {
        int sendId;
        try {
            sendId = Integer.parseInt(
                    canSendId == null ? "" : canSendId.trim(), 16);
        } catch (NumberFormatException e) {
            return "";
        }
        long baud = numericBaud(baudrate);
        boolean unknown = baud == 0L || baud == 10400L;
        if (sendId <= 0x7FF) {
            if (unknown || baud == 500L || baud == 500000L) return "ATSP6";
            if (baud == 250L || baud == 250000L) return "ATSP8";
            return "";
        }
        if (unknown || baud == 500L || baud == 500000L) return "ATSP7";
        if (baud == 250L || baud == 250000L) return "ATSP9";
        return "";
    }

    /**
     * Sequencia CAN do projeto SanderoB90 v02 enviado pelo usuario:
     * reset, formatacao, ISO 15765-4 11 bits/500k (ATSP6),
     * envio 7E0 e filtro de resposta 7E8. So configura o
     * adaptador; identificacao 2180 continua obrigatoria antes
     * de qualquer Output Control.
     */
    public static String[] canActuatorInitCommands() {
        return new String[]{"ATZ", "ATE0", "ATL0", "ATS0", "ATH1",
                "ATSP6", "ATSH7E0", "ATCRA7E8"};
    }

    private static long numericBaud(String baudrate) {
        if (baudrate == null) return 0L;
        String digits = baudrate.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return 0L;
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /**
     * Numero de ATDPN: "A5" (automatico salvo) e "5" valem 5.
     * Aceita eco do clone ("ATDPN A5") e espacos/cabecalhos sem
     * transformar as letras do comando em numero de protocolo.
     */
    public static int protocolNumberValue(String response) {
        String r = upper(response).replace("ATDPN", " ")
                .replace("ATDP", " ");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\bA?([0-9A-F])\\b").matcher(r);
        String found = "";
        while (m.find()) found = m.group(1);
        if (found.isEmpty()) return -1;
        try {
            return Integer.parseInt(found, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static boolean isKwpFastProtocolNumber(String response) {
        return protocolNumberValue(response) == 5;
    }

    /**
     * Cabecalho KWP2000 Renault com comprimento real do pedido.
     * O clone real nao ajusta o byte de comprimento: com
     * ATSH8126F1 o quadro declara 1 byte e a UCH ignora o 2180
     * (2 bytes), devolvendo BUS INIT: OK | NO DATA. Por isso:
     * 1 byte -> 81<alvo>F1, 2 bytes -> 82<alvo>F1,
     * 3 bytes -> 83<alvo>F1, e assim por diante.
     */
    public static String kwpHeader(String functionalAddress,
                                   String request) {
        return kwpHeaderForLength(functionalAddress,
                requestByteCount(request));
    }

    public static String kwpHeaderForLength(String functionalAddress,
                                            int byteCount) {
        String addr = upper(functionalAddress).trim();
        if (!addr.matches("[0-9A-F]{2}")
                || byteCount < 1 || byteCount > 63) {
            return "";
        }
        return String.format(Locale.US, "%02X%sF1",
                0x80 + byteCount, addr);
    }

    /** Bytes de um pedido hex; espacos sao ignorados. */
    public static int requestByteCount(String request) {
        String hex = upper(request).replaceAll("[^0-9A-F]", "");
        return hex.length() % 2 == 0 ? hex.length() / 2 : 0;
    }

    /** Comando espacado que fixa o cabecalho dinamico do pedido. */
    public static String kwpHeaderCommand(String functionalAddress,
                                          String request) {
        String header = kwpHeader(functionalAddress, request);
        return header.isEmpty() ? ""
                : spacedAtCommand("ATSH" + header);
    }

    /** Cabecalho da identificacao 2180 (2 bytes): 82<alvo>F1. */
    public static String kwpHeader(String functionalAddress) {
        return kwpHeader(functionalAddress, "2180");
    }

    /**
     * Forma espacada DDT4All/PyRen de um comando AT. O clone real
     * interpretou ATKW0 e AT KW0 como consulta ATKW
     * ("1:-- 2:--"), sem desligar o keyword check.
     */
    public static String spacedAtCommand(String command) {
        String cmd = compactAtCommand(command);
        if (!cmd.startsWith("AT") || cmd.length() <= 2) return cmd;
        String rest = cmd.substring(2);
        String[] prefixes = {"IIA", "KW", "SH", "WM", "SW", "IB",
                "ST", "AT", "SP", "FI", "SI", "PC", "WS", "AL",
                "H", "E", "L", "S"};
        for (String prefix : prefixes) {
            if (!rest.startsWith(prefix)) continue;
            String value = rest.substring(prefix.length());
            if (("SH".equals(prefix) || "WM".equals(prefix))
                    && value.length() % 2 == 0 && !value.isEmpty()) {
                StringBuilder bytes = new StringBuilder();
                for (int i = 0; i < value.length(); i += 2) {
                    if (bytes.length() > 0) bytes.append(' ');
                    bytes.append(value, i, i + 2);
                }
                value = bytes.toString();
            }
            if ("KW".equals(prefix)) return "AT KW" + value;
            return "AT " + prefix + (value.isEmpty() ? "" : " " + value);
        }
        return "AT " + rest;
    }

    /** Forma compacta, para retry se o clone recusar a espacada. */
    public static String compactAtCommand(String command) {
        return upper(command).replaceAll("\\s+", "");
    }

    /** Variantes de ATKW0 aceitas por clones ELM327 diferentes. */
    public static String[] keywordOffCommands() {
        return new String[]{"ATKW0", "AT KW0", "ATKW 0", "AT KW 0"};
    }

    public static boolean isKeywordOffCommand(String command) {
        return "ATKW0".equals(compactAtCommand(command));
    }

    /**
     * Clone respondeu a consulta de keyword ("1:-- 2:--") em vez
     * de aplicar qualquer variante de ATKW0. Isso nao desliga o
     * keyword check, mas tambem nao pode bloquear a inicializacao.
     */
    public static boolean isKeywordQueryResponse(String response) {
        String r = upper(response);
        return r.contains("1:") && r.contains("2:")
                && !isAdapterOk(response);
    }

    /** OK real do adaptador; consulta ATKW e BUS INIT nao contam. */
    public static boolean isAdapterOk(String response) {
        String r = upper(response);
        return r.contains("OK") && !r.contains("BUS INIT")
                && !isNoData(r) && !r.contains("?");
    }

    /**
     * Sequencia DDT4All/PyRen antes de slow/fast init, com
     * espacos DDT4All/PyRen; ATKW0 tem variantes proprias.
     * AT IIA e enviado depois, junto do AT SP 4/5, para o
     * AT SI/AT FI acordar o endereco certo (7A motor, 26 UCH).
     */
    public static String[] renaultKwpSetupCommands(String address) {
        String addr = upper(address).trim();
        if (!addr.matches("[0-9A-F]{2}")) return new String[0];
        return new String[]{
                "AT H1",
                "AT AL",
                "AT KW0",
                "AT SH 82 " + addr + " F1",
                "AT SW 96",
                "AT WM 81 " + addr + " F1 3E",
                "AT IB 10",
                "AT ST FF",
                "AT AT 0"
        };
    }

    /**
     * Inicializacao generica equivalente propria. Inspecao de
     * interoperabilidade do APK enviado pelo usuario encontrou,
     * em strings legiveis, inicializacao forcada ATZ;ATE0 e opcao
     * de enviar ATST com valor 64, alem de perfil Renault/Dacia e
     * KWP2000. Nao ha string legivel de inicializacao especifica
     * Logan/Sandero/UCH/V42; perfis estao em dados comprimidos.
     * Sequencia aplicada: reset/eco, cabecalhos, automatico,
     * memoria desligada, timing adaptativo, mensagens longas e
     * ATST64 antes do 0100.
     */
    public static String[] genericObdInitCommands() {
        return new String[]{"ATZ", "ATE0", "ATH1", "ATSP0",
                "ATM0", "ATS0", "ATAT1", "ATAL", "ATST64"};
    }

    /**
     * Perfil do aplicativo enviado (strings do assembly do dev):
     * KWPConcatResponseLines e resposta unica esperada no modo 01
     * em KWP. Sufixo ELM "1" pede uma so resposta e encurta a
     * espera do clone; fora de KWP/modo 01 o pedido fica igual.
     */
    public static String obdMode01Request(String request,
                                          boolean kwpTransport) {
        String r = upper(request).trim();
        if (kwpTransport && r.matches("01[0-9A-F]{2}")) return r + "1";
        return r;
    }

    /** Reuso da sessao OBD2 ja inicializada para modulo Renault. */
    public static String[] renaultModuleReuseCommands() {
        return new String[]{"ATH1", "ATAL", "ATAT1", "ATST64"};
    }

    /**
     * Codigos Renault KWP encontrados no assembly do APK enviado:
     * modelos "ATSH81" + endereco + "F1;ATSW96;ATIB10;ATSP" +
     * protocolo + ";ATFI;", com rotulos "(KWP fast)" e
     * "(KWP 5baud)" e modulo "UCH" na mesma lista. Sem ATIIA,
     * ATWM ou ATKW0 nessa sequencia. Equivalente proprio, na
     * mesma ordem e forma compacta.
     */
    public static String[] renaultKwpModuleCommands(String address,
                                                    boolean fast) {
        String addr = upper(address).trim();
        if (!addr.matches("[0-9A-F]{2}")) return new String[0];
        return new String[]{
                "ATSH82" + addr + "F1",
                "ATSW96",
                "ATIB10",
                fast ? "ATSP5" : "ATSP4",
                fast ? "ATFI" : "ATSI"
        };
    }

    /**
     * Variante com endereco de inicializacao explicito: o assembly
     * traz ATIIA7A/ATIIA10/ATIIA13/ATIIA33 entre os comandos de
     * conexao. Mesma sequencia Renault KWP, com ATIIA<alvo> antes
     * do ATFI/ATSI, para clones que nao deduzem o endereco do
     * cabecalho. Tentada depois da sequencia sem ATIIA.
     */
    public static String[] renaultKwpModuleCommandsWithIia(
            String address, boolean fast) {
        String addr = upper(address).trim();
        if (!addr.matches("[0-9A-F]{2}")) return new String[0];
        return new String[]{
                "ATSH82" + addr + "F1",
                "ATSW96",
                "ATIB10",
                fast ? "ATSP5" : "ATSP4",
                "ATIIA" + addr,
                fast ? "ATFI" : "ATSI"
        };
    }

    /** Cabecalho do modulo p/ pedido 2180 (2 bytes): 82<alvo>F1. */
    public static String renaultKwpModuleHeader(String address) {
        String addr = upper(address).trim();
        return addr.matches("[0-9A-F]{2}") ? "82" + addr + "F1" : "";
    }

    /** Slow init PyRen: AT SP 4 -> AT IIA <alvo> -> AT SI. */
    public static String[] renaultKwpSlowInitCommands(String address) {
        String addr = upper(address).trim();
        if (!addr.matches("[0-9A-F]{2}")) return new String[0];
        return new String[]{"AT SP 4", "AT IIA " + addr, "AT SI"};
    }

    /** Fast init DDT: AT SP 5 -> AT IIA <alvo> -> AT FI. */
    public static String[] renaultKwpFastInitCommands(String address) {
        String addr = upper(address).trim();
        if (!addr.matches("[0-9A-F]{2}")) return new String[0];
        return new String[]{"AT SP 5", "AT IIA " + addr, "AT FI"};
    }

    /** Cabecalho ISO 9141-2 OBD2: 68 <alvo> F1 (ex.: 686AF1). */
    public static String iso9141Header(String functionalAddress) {
        String addr = upper(functionalAddress).trim();
        return addr.matches("[0-9A-F]{2}") ? "68" + addr + "F1" : "";
    }

    /**
     * Ordem de identificacao V42 somente leitura. A sequencia
     * Renault KWP vem primeiro: slow init PyRen (AT SP 4/AT IIA 7A/
     * AT SI), depois fast init DDT (AT SP 5/AT IIA 7A/AT FI ou 2180
     * direto se o clone recusar ATFI). CAN fica como fallback;
     * transporte ja validado nesta sessao vem primeiro.
     */
    public static String[] v42TransportOrder(String storedTransport) {
        return v42TransportOrder(storedTransport, false);
    }

    public static String[] v42TransportOrder(String storedTransport,
                                             boolean kwpKnown) {
        String stored = normalizeV42Transport(storedTransport);
        java.util.List<String> order = new java.util.ArrayList<>();
        if (!stored.isEmpty()) order.add(stored);
        String[] sequence = {"KWP_FAST_DYN", "KWP_SLOW_DYN", "CAN"};
        for (String item : sequence) {
            if (!order.contains(item)) order.add(item);
        }
        return order.toArray(new String[0]);
    }

    /** Nomes antigos 81/82 viram transporte de cabecalho dinamico. */
    public static String normalizeV42Transport(String transport) {
        String t = upper(transport).trim();
        if ("CAN".equals(t)) return t;
        if (t.startsWith("KWP_FAST")) return "KWP_FAST_DYN";
        if (t.startsWith("KWP_SLOW")) return "KWP_SLOW_DYN";
        return "";
    }

    public static boolean isKwpTransport(String transport) {
        return normalizeV42Transport(transport).startsWith("KWP_");
    }

    /** Cabecalho Renault da identificacao 2180: 827AF1. */
    public static String v42TransportHeader(String transport) {
        return isKwpTransport(transport) ? "827AF1" : "";
    }

    public static String v42TransportLabel(String transport) {
        String t = normalizeV42Transport(transport);
        if ("CAN".equals(t)) return "CAN ATSP6 7E0/7E8";
        if ("KWP_FAST_DYN".equals(t)) {
            return "K-line KWP2000 rápido AT SP 5 827AF1";
        }
        if ("KWP_SLOW_DYN".equals(t)) {
            return "K-line KWP2000 lento AT SP 4 827AF1";
        }
        return "não detectado";
    }

    public static boolean isCanError(String response) {
        return upper(response).contains("CAN ERROR");
    }

    public static boolean isBusInitOk(String response) {
        String r = upper(response);
        if (isNoData(r) || r.contains("BUS INIT: ERROR")
                || r.contains("BUS INIT...ERROR")) {
            return false;
        }
        return r.contains("BUS INIT: OK")
                || r.contains("BUS INIT...OK")
                || (r.contains("OK") && !isAdapterRefusal(r));
    }

    /** Resposta OBD2 utilizavel para o servico/prefixo esperado. */
    public static boolean isUsableResponse(String response,
                                           String expectedPrefix) {
        if (response == null) return false;
        String hex = upper(response).replaceAll("[^0-9A-F]", "");
        if (hex.contains(upper(expectedPrefix))) return true;
        return !isNoData(response) && !isAdapterRefusal(response)
                && hex.contains(upper(expectedPrefix));
    }

    /**
     * Adaptador nao reconhece/nao suporta o comando AT. Erro de
     * barramento (CAN ERROR, BUS INIT ERROR, NO DATA, UNABLE)
     * nunca e recusa de ATSP/ATSH: pode ser resposta atrasada da
     * tentativa anterior e deve ser drenado/reclassificado.
     */
    public static boolean isAdapterRefusal(String response) {
        String r = upper(response).trim();
        if (r.isEmpty() || r.contains("?")
                || r.contains("UNKNOWN COMMAND")) {
            return true;
        }
        String withoutBusErrors = r.replace("CAN ERROR", " ")
                .replace("BUS INIT: ERROR", " ")
                .replace("BUS INIT...ERROR", " ");
        return withoutBusErrors.contains("ERROR");
    }

    /** Resposta atrasada/de barramento, nao recusa do adaptador. */
    public static boolean isStaleBusResponse(String response) {
        String r = upper(response);
        return r.contains("SEARCHING") || isNoData(r)
                || r.contains("STOPPED");
    }

    /** O adaptador respondeu, mas nenhum modulo respondeu no barramento. */
    public static boolean isNoData(String response) {
        String r = upper(response);
        String hex = r.replaceAll("[^0-9A-F]", "");
        if (hex.matches(".*41[0-9A-F]{2}[0-9A-F]{2,}.*")
                || hex.contains("6180")) {
            return false;
        }
        return r.contains("NO DATA") || r.contains("UNABLE TO CONNECT")
                || r.contains("SEARCHING") || r.contains("?")
                || r.contains("BUS INIT: ERROR")
                || r.contains("BUS INIT...ERROR")
                || r.contains("CAN ERROR");
    }

    public static boolean isNegativeResponse(String response,
                                             String serviceHex) {
        String hex = upper(response).replaceAll("[^0-9A-F]", "");
        return hex.contains("7F" + upper(serviceHex));
    }

    /**
     * Log compartilhavel sem identificadores do telefone/carro.
     * Mantem comandos e respostas curtas de diagnostico, mas remove
     * MAC Bluetooth, VIN aparente e payloads hex longos (configuracao,
     * identificacao completa etc.).
     */
    public static String sanitizeLog(String log) {
        if (log == null || log.trim().isEmpty()) {
            return "Sem registros de conexão.";
        }
        String out = log;
        out = out.replaceAll(
                "(?i)\\b[0-9A-F]{2}(?::[0-9A-F]{2}){5}\\b",
                "[MAC removido]");
        out = out.replaceAll(
                "(?i)\\b[A-HJ-NPR-Z0-9]{17}\\b",
                "[identificador removido]");
        out = out.replaceAll("\\b[0-9A-Fa-f]{65,}\\b",
                "[resposta longa removida]");
        return out.trim();
    }

    private static String upper(String value) {
        return value == null ? "" : value.toUpperCase(Locale.US);
    }
}
