package br.com.antonio.sanderoatuadores;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Lista fechada de comandos que este aplicativo pode enviar.
 *
 * Padrao SOMENTE LEITURA. Esta lista cobre OBD2 de leitura; teste real
 * de atuador nao passa por aqui nem por comando solto: so pelo plano
 * executavel de definicao DDT importada (Elm327Client.executeDdtPlan).
 * Escrita, configuracao, adaptacao, remap e limpeza de falhas nao
 * existem neste aplicativo.
 *
 * Classe pura (sem Android), testavel na JVM.
 */
public final class CommandPolicy {
    private CommandPolicy() {}

    /** Comandos AT que configuram/leem apenas o adaptador ELM327. */
    private static final Set<String> ADAPTER_COMMANDS = setOf(
            "ATZ",   // reinicia o adaptador
            "ATE0",  // eco desligado
            "ATL0",  // sem linefeed extra
            "ATS0",  // respostas sem espacos
            "ATH0",  // sem cabecalhos
            "ATAT1", // tempo adaptativo do adaptador
            "ATSP0", // protocolo AUTOMATICO (nunca forcado)
            "ATI",   // identificacao do adaptador
            "ATRV",  // tensao medida no conector
            "ATDP",  // protocolo detectado
            "ATDPN"  // numero do protocolo detectado
    );

    /**
     * PIDs OBD2 modo 01 (somente leitura) usados nas telas.
     * 0100 entra separado: lista de PIDs suportados/deteccao.
     */
    private static final Set<Integer> LIVE_PIDS = intSetOf(
            0x04, // carga calculada
            0x05, // temperatura do motor
            0x06, // ajuste curto de combustivel
            0x07, // ajuste longo de combustivel
            0x0B, // pressao MAP
            0x0C, // rotacao
            0x0D, // velocidade
            0x0E, // avanco de ignicao
            0x0F, // temperatura do ar
            0x11, // posicao da borboleta
            0x14, // sonda B1S1
            0x15, // sonda B1S2
            0x1F, // tempo desde partida
            0x21, // distancia com luz de injecao
            0x2F, // nivel de combustivel
            0x33, // pressao barometrica
            0x42, // tensao do modulo
            0x45, // borboleta relativa
            0x49, // pedal do acelerador D
            0x4A, // pedal do acelerador E
            0x4C  // borboleta comandada
    );

    /** Modos OBD2 somente leitura permitidos alem do modo 01 restrito. */
    private static final Set<String> READ_ONLY_MODES = setOf(
            "03", // falhas confirmadas
            "07"  // falhas pendentes
    );

    public static boolean isAllowed(String rawCommand) {
        String cmd = normalize(rawCommand);
        if (cmd.isEmpty()) return false;
        if (ADAPTER_COMMANDS.contains(cmd)) return true;
        if (READ_ONLY_MODES.contains(cmd)) return true;
        if ("0100".equals(cmd) || "0120".equals(cmd)
                || "0140".equals(cmd)) return true; // PIDs suportados
        if (cmd.length() == 4 && cmd.startsWith("01")) {
            try {
                int pid = Integer.parseInt(cmd.substring(2), 16);
                return LIVE_PIDS.contains(pid);
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return false;
    }

    /** Recusa qualquer comando fora da lista, antes de enviar. */
    public static String requireAllowed(String rawCommand) {
        String cmd = normalize(rawCommand);
        if (!isAllowed(cmd)) {
            throw new SecurityException(
                    "Comando bloqueado pela auditoria de seguranca: " + cmd);
        }
        return cmd;
    }

    public static String normalize(String rawCommand) {
        if (rawCommand == null) return "";
        return rawCommand.trim().replaceAll("\\s+", "")
                .toUpperCase(Locale.US);
    }

    public static Set<String> adapterCommands() {
        return Collections.unmodifiableSet(ADAPTER_COMMANDS);
    }

    public static Set<Integer> livePids() {
        return Collections.unmodifiableSet(LIVE_PIDS);
    }

    private static Set<String> setOf(String... values) {
        Set<String> set = new HashSet<>();
        Collections.addAll(set, values);
        return set;
    }

    private static Set<Integer> intSetOf(int... values) {
        Set<Integer> set = new HashSet<>();
        for (int value : values) set.add(value);
        return set;
    }
}
