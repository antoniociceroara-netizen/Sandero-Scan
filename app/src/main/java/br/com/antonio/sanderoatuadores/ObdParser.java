package br.com.antonio.sanderoatuadores;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Parser puro (testavel na JVM) para respostas textuais do ELM327. */
public final class ObdParser {
    private ObdParser() {}

    public static String cleanHex(String response) {
        return ElmTransport.extractCleanHex(response);
    }

    private static int expectedPidBytes(int pid) {
        switch (pid) {
            case 0x00: case 0x20: case 0x40: return 4;
            case 0x0C: case 0x14: case 0x15: case 0x1F:
            case 0x21: case 0x42: return 2;
            default: return 1;
        }
    }

    /**
     * Retorna os bytes apos 41+PID. Em KWP com cabecalho
     * (ex.: 84 F1 7A 41 0C 0B B8 FF), valida comprimento e
     * checksum e prefere a central do motor (7A); checksum e
     * quadros atrasados de outro PID nunca viram dado. Sem
     * cabecalho, usa o comprimento exato do PID.
     */
    public static int[] pidData(String response, int pid) {
        if (response == null) return null;
        int expected = expectedPidBytes(pid);
        int[] best = null;
        int bestScore = -1;
        for (String line : response.split("[\\r\\n]+")) {
            String hex = cleanHex(line);
            // CAN 11 bits com ATH1/ATS0: "7E804410C0BB8" ou
            // "7E8 04 41 0C 0B B8". O ID tem 3 digitos; sem
            // retirar ID+comprimento, os bytes desalinham.
            if (hex.length() == 5 + (expected + 2) * 2
                    && hex.startsWith("7E")
                    && "89ABCDEF".indexOf(hex.charAt(2)) >= 0
                    && Integer.parseInt(hex.substring(3, 5), 16)
                            == expected + 2) {
                hex = hex.substring(5);
            }
            if ((hex.length() & 1) == 1) hex = hex.substring(0, hex.length() - 1);
            int byteCount = hex.length() / 2;
            int[] frame = new int[byteCount];
            for (int i = 0; i < byteCount; i++) {
                frame[i] = Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
            }
            for (int at = 0; at + 1 < byteCount; at++) {
                if (frame[at] != 0x41 || frame[at + 1] != pid) continue;
                int available = byteCount - at - 2;
                if (available < expected
                        && !((pid == 0x14 || pid == 0x15)
                                && available == 1)) continue;
                int score;
                if (at >= 3 && (frame[at - 3] & 0xC0) == 0x80
                        && frame[at - 2] == 0xF1) {
                    // Cabecalho KWP presente: comprimento e
                    // checksum sao obrigatorios. Sem isso, um
                    // quadro truncado/atrasado (ex.: RPM 222 com
                    // motor desligado) nao pode virar leitura.
                    int format = frame[at - 3];
                    int source = frame[at - 1];
                    int length = format & 0x3F;
                    if (length != expected + 2
                            || at + length >= byteCount) continue;
                    int sum = 0;
                    for (int i = at - 3; i < at + length; i++) sum += frame[i];
                    if ((sum & 0xFF) != frame[at + length]) continue;
                    score = source == 0x7A ? 3 : 2;
                } else if (at == 0) {
                    // Sem cabecalho: so o inicio da linha, com o
                    // comprimento exato do PID (sonda pode vir
                    // com 1 byte). 41+PID dentro do payload de
                    // outro quadro nunca e leitura deste PID.
                    if (available != expected
                            && !(available == 1 && expected == 2
                                    && (pid == 0x14 || pid == 0x15))) {
                        continue;
                    }
                    score = 1;
                } else {
                    continue;
                }
                if (score >= bestScore) {
                    bestScore = score;
                    best = new int[Math.min(expected, available)];
                    System.arraycopy(frame, at + 2, best, 0, best.length);
                }
            }
        }
        return best;
    }

    /**
     * PIDs suportados na faixa iniciada em base (0x00, 0x20, 0x40),
     * unindo as respostas de todas as centrais. Null se ilegivel.
     */
    public static java.util.Set<Integer> supportedPids(String response,
                                                       int base) {
        if (response == null) return null;
        java.util.Set<Integer> pids = null;
        String marker = String.format(Locale.US, "41%02X", base);
        for (String line : response.split("[\\r\\n]+")) {
            String hex = cleanHex(line);
            int at = hex.indexOf(marker);
            if (at < 0 || at + 12 > hex.length()) continue;
            long mask = Long.parseLong(hex.substring(at + 4, at + 12), 16);
            if (pids == null) pids = new java.util.HashSet<>();
            for (int i = 0; i < 32; i++) {
                if ((mask & (0x80000000L >>> i)) != 0) pids.add(base + i + 1);
            }
        }
        return pids;
    }

    public static Double pidValue(String response, int pid) {
        int[] b = pidData(response, pid);
        if (b == null || b.length == 0) return null;
        switch (pid) {
            case 0x04: // carga calculada %
            case 0x11: // posicao da borboleta %
            case 0x49: // pedal do acelerador D %
            case 0x4A: // pedal do acelerador E %
            case 0x45: // borboleta relativa %
            case 0x4C: // borboleta comandada %
            case 0x2F: // nivel de combustivel %
                return b[0] * 100.0 / 255.0;
            case 0x05: // temperatura do liquido C
            case 0x0F: // temperatura do ar C
                return (double) (b[0] - 40);
            case 0x06: // ajuste curto %
            case 0x07: // ajuste longo %
                return (b[0] - 128) * 100.0 / 128.0;
            case 0x0B: // MAP kPa
            case 0x33: // pressao barometrica kPa
                return (double) b[0];
            case 0x1F: // tempo desde partida s
            case 0x21: // distancia com MIL acesa km
                if (b.length < 2) return null;
                return (double) ((b[0] << 8) + b[1]);
            case 0x0C: // RPM
                if (b.length < 2) return null;
                return ((b[0] << 8) + b[1]) / 4.0;
            case 0x0D: // velocidade km/h
                return (double) b[0];
            case 0x0E: // avanco graus
                return b[0] / 2.0 - 64.0;
            case 0x14: // sonda banco1 sensor1 V (primeiro byte)
            case 0x15: // sonda banco1 sensor2 V (primeiro byte)
                return b[0] / 200.0;
            case 0x42: // tensao do modulo V
                if (b.length < 2) return null;
                return ((b[0] << 8) + b[1]) / 1000.0;
            default:
                return null;
        }
    }

    /**
     * Le DTCs de respostas dos modos 03 (confirmadas, prefixo 43) e
     * 07 (pendentes, prefixo 47). Aceita o formato CAN com contagem
     * (43 01 03 35) e o formato K-line sem contagem (43 03 35 00 00).
     */
    public static List<String> dtcs(String response, int mode) {
        List<String> result = new ArrayList<>();
        if (response == null) return result;
        String prefix = mode == 0x07 ? "47" : "43";
        String joined = response.toUpperCase(Locale.US)
                .replaceAll("(?m)^\\s*[0-9A-F]\\s*:", "");
        if (response.contains("0:") || response.contains("1:")) {
            joined = joined.replaceAll("[\\r\\n]+", "");
        }
        for (String rawLine : joined.split("[\\r\\n]+")) {
            String hex = cleanHex(rawLine);
            int at = hex.indexOf(prefix);
            if (at < 0) continue;
            // Evita confundir o eco do comando (03/07) com resposta: exige prefixo.
            String data = hex.substring(at + 2);
            if ((data.length() & 1) == 1) data = data.substring(0, data.length() - 1);
            int byteCount = data.length() / 2;
            int startByte = 0;
            if (byteCount >= 3) {
                int count = Integer.parseInt(data.substring(0, 2), 16);
                // Formato com contagem: sobram exatamente count*2 bytes.
                if (count > 0 && count <= 20 && byteCount - 1 >= count * 2) {
                    startByte = 1;
                }
            }
            int limit = startByte == 1 ? Math.min(byteCount, 1 + Integer.parseInt(data.substring(0, 2), 16) * 2) : byteCount;
            for (int i = startByte; i + 1 < limit; i += 2) {
                int hi = Integer.parseInt(data.substring(i * 2, i * 2 + 2), 16);
                int lo = Integer.parseInt(data.substring(i * 2 + 2, i * 2 + 4), 16);
                if (hi == 0 && lo == 0) continue;
                String code = decodeDtc(hi, lo);
                if (!result.contains(code)) result.add(code);
            }
        }
        return result;
    }

    public static String decodeDtc(int hi, int lo) {
        char[] systems = {'P', 'C', 'B', 'U'};
        char system = systems[(hi >> 6) & 0x03];
        int digit1 = (hi >> 4) & 0x03;
        int digit2 = hi & 0x0F;
        return String.format(Locale.US, "%c%d%X%02X", system, digit1, digit2, lo);
    }

    public static boolean isNoData(String response) {
        if (response == null) return true;
        String r = response.toUpperCase(Locale.US);
        String hex = cleanHex(r);
        if (hex.matches(".*41[0-9A-F]{2}[0-9A-F]{2,}.*")
                || hex.contains("43") || hex.contains("47")) {
            // SEARCHING/NO DATA atrasado nao apaga PID valido.
            return false;
        }
        return r.contains("NO DATA") || r.contains("UNABLE TO CONNECT")
                || r.contains("CAN ERROR") || r.contains("SEARCHING")
                || r.contains("?") || r.contains("ERROR")
                || r.contains("STOPPED") || r.trim().isEmpty();
    }

    public static String describeDtc(String code) {
        if (code == null) return "";
        switch (code) {
            case "P0105": return "Circuito do sensor MAP/barometrico";
            case "P0110": return "Circuito do sensor de temperatura do ar";
            case "P0115": return "Circuito do sensor de temperatura do motor";
            case "P0120": return "Circuito do sensor de posicao da borboleta";
            case "P0130": return "Circuito da sonda lambda (banco 1, sensor 1)";
            case "P0135": return "Aquecedor da sonda lambda (banco 1, sensor 1)";
            case "P0136": return "Circuito da sonda lambda (banco 1, sensor 2, pos-catalisador)";
            case "P0141": return "Aquecedor da sonda lambda (banco 1, sensor 2)";
            case "P0230": return "Circuito primario do rele da bomba de combustivel";
            case "P0170": return "Ajuste de combustivel fora da faixa";
            case "P0201": return "Circuito do injetor do cilindro 1";
            case "P0202": return "Circuito do injetor do cilindro 2";
            case "P0203": return "Circuito do injetor do cilindro 3";
            case "P0204": return "Circuito do injetor do cilindro 4";
            case "P0300": return "Falha de combustao aleatoria/multipla";
            case "P0301": return "Falha de combustao no cilindro 1";
            case "P0302": return "Falha de combustao no cilindro 2";
            case "P0303": return "Falha de combustao no cilindro 3";
            case "P0304": return "Falha de combustao no cilindro 4";
            case "P0335": return "Circuito do sensor de rotacao (CKP)";
            case "P0340": return "Circuito do sensor de fase/comando";
            case "P0351": return "Circuito da bobina de ignicao A";
            case "P0352": return "Circuito da bobina de ignicao B";
            case "P0443": return "Valvula de purga do canister (EVAP)";
            case "P0444": return "Valvula de purga do canister aberta (EVAP)";
            case "P0445": return "Valvula de purga do canister em curto (EVAP)";
            case "P2120": return "Circuito do sensor do pedal do acelerador D";
            case "P2125": return "Circuito do sensor do pedal do acelerador E";
            case "P0500": return "Sensor de velocidade do veiculo";
            case "P0560": return "Tensao do sistema fora da faixa";
            case "P0606": return "Processador da central de injecao";
            default: return "Sem descrição";
        }
    }
}
