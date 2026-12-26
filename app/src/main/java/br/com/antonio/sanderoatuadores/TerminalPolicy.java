package br.com.antonio.sanderoatuadores;

import java.util.Locale;

/**
 * Politica do Terminal manual (modelo Car Scanner): SOMENTE LEITURA.
 *
 * Permitidos: comandos AT do adaptador e pedidos de leitura
 * conhecidos (01/02/03/07/09, 21xx, 22xxxx, 3E, 10C0/1081).
 * Escrita/atuador/apagar (31/30/3B/2E/14/04/27/28 etc.) e qualquer
 * outro servico sao sempre bloqueados aqui: o terminal nunca libera
 * escrita manual, com ou sem identificacao previa. Identificacao
 * 6180 continua obrigatoria nos fluxos normais de atuador/escrita,
 * que nao passam pelo terminal.
 *
 * Classe pura (sem Android), testavel na JVM.
 */
public final class TerminalPolicy {
    private TerminalPolicy() {}

    public static final String BLOCKED_MESSAGE =
            "Bloqueado: terminal somente leitura.";
    public static final String INVALID_MESSAGE =
            "Comando inválido. Use AT... ou hex de leitura (ex.: 2180).";

    /** Resultado da validacao de um comando digitado no terminal. */
    public static final class Decision {
        public final boolean allowed;
        /** Comando normalizado (maiusculas, sem espacos). */
        public final String command;
        /** Mensagem curta quando bloqueado/invalido; "" se permitido. */
        public final String message;
        /** Timeout sugerido para o comando permitido. */
        public final long timeoutMs;

        Decision(boolean allowed, String command, String message,
                 long timeoutMs) {
            this.allowed = allowed;
            this.command = command;
            this.message = message;
            this.timeoutMs = timeoutMs;
        }
    }

    public static String normalize(String rawCommand) {
        if (rawCommand == null) return "";
        return rawCommand.trim().replaceAll("\\s+", "")
                .toUpperCase(Locale.US);
    }

    public static Decision check(String rawCommand) {
        String cmd = normalize(rawCommand);
        if (cmd.isEmpty() || cmd.length() > 16) {
            return blocked(cmd, INVALID_MESSAGE);
        }
        if (cmd.startsWith("AT")) return checkAdapter(cmd);
        if (!cmd.matches("[0-9A-F]+") || cmd.length() % 2 != 0) {
            return blocked(cmd, INVALID_MESSAGE);
        }
        return checkReadRequest(cmd);
    }

    public static boolean isAllowed(String rawCommand) {
        return check(rawCommand).allowed;
    }

    /** Recusa comando fora da lista somente leitura, antes de enviar. */
    public static Decision requireAllowed(String rawCommand) {
        Decision decision = check(rawCommand);
        if (!decision.allowed) {
            throw new SecurityException(decision.message);
        }
        return decision;
    }

    private static Decision checkAdapter(String cmd) {
        if (!cmd.matches("AT[A-Z0-9]*")) {
            return blocked(cmd, INVALID_MESSAGE);
        }
        // Allowlist fechada: monitor, bypass, baud, flow-control,
        // reset e parametros persistentes ficam fora do terminal.
        if (!cmd.matches("AT(|I|RV|DP|DPN|E[01]|L[01]|S[01]|H[01]|AT[0-2]|AL|SP[0-9A-C]|SH[0-9A-F]{3,6}|CRA[0-9A-F]{3}|CAF[01]|IIA[0-9A-F]{2}|FI|SI|PC|KW[01]|SW[0-9A-F]{2}|IB[0-9A-F]{2}|ST[0-9A-F]{2})")
                && !cmd.startsWith("ATWM")) {
            return blocked(cmd, BLOCKED_MESSAGE);
        }
        // ATWM define a mensagem de wakeup enviada pelo adaptador;
        // so o TesterPresent padrao (81<alvo>F13E) e leitura. Outro
        // payload poderia embutir servico de escrita no wakeup.
        if (cmd.startsWith("ATWM")
                && !cmd.matches("ATWM8[0-9A-F]{3}F13E")) {
            return blocked(cmd, BLOCKED_MESSAGE);
        }
        long timeout = "ATFI".equals(cmd) || "ATSI".equals(cmd)
                ? 15000L : 5000L;
        return new Decision(true, cmd, "", timeout);
    }

    private static Decision checkReadRequest(String cmd) {
        String service = cmd.substring(0, 2);
        boolean allowed;
        switch (service) {
            case "01": // OBD2 dados ao vivo: 01 + PID
            case "09": // OBD2 informacao do veiculo: 09 + PID
            case "21": // leitura local Renault (ex.: 2180)
                allowed = cmd.length() == 4;
                break;
            case "02": // freeze frame: 02 + PID + quadro
                allowed = cmd.length() == 6;
                break;
            case "03": // falhas confirmadas
            case "07": // falhas pendentes
                allowed = cmd.length() == 2;
                break;
            case "22": // leitura por DID: 22 + DID
                allowed = cmd.length() == 6;
                break;
            case "3E": // TesterPresent
                allowed = "3E".equals(cmd) || "3E00".equals(cmd)
                        || "3E01".equals(cmd);
                break;
            case "10": // sessao: somente 10C0/1081 conhecidos
                allowed = "10C0".equals(cmd) || "1081".equals(cmd);
                break;
            default:
                // 04/14 apagar falhas, 27 seguranca, 28 comunicacao,
                // 2E escrita, 2F/30/31 atuador, 3B escrita local e
                // qualquer outro servico: sempre bloqueado.
                allowed = false;
                break;
        }
        if (!allowed) {
            // Servico de leitura com tamanho errado e formato
            // invalido; servico fora da lista e bloqueio.
            boolean readService = "01".equals(service)
                    || "02".equals(service) || "03".equals(service)
                    || "07".equals(service) || "09".equals(service)
                    || "21".equals(service) || "22".equals(service);
            return blocked(cmd, readService
                    ? INVALID_MESSAGE : BLOCKED_MESSAGE);
        }
        return new Decision(true, cmd, "", 10000L);
    }

    private static Decision blocked(String cmd, String message) {
        return new Decision(false, cmd, message, 0L);
    }
}
