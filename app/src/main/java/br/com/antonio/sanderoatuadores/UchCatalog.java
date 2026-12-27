package br.com.antonio.sanderoatuadores;

import java.util.Locale;

/** Catalogo UCH validado contra a definicao completa incorporada; Logan/Sandero I, Vdiag 08/09/0E/0F, KWP2000. */
public final class UchCatalog {
    /** Origem: definicao completa incorporada (nao e a base ECU inteira). */
    public static final String DEFINITION_SOURCE =
            "UCH_transv_7_1_20130122T095956 "
                    + "(JSON+layout completos incorporados no APK)";
    public static final String DEFINITION_VERSION =
            "UCH transversal Vdiag 08/09/0E/0F, KWP2000, endereco 26";
    public static final String ADDRESS = "26";
    private UchCatalog() {}

    public static final String IDENT_REQUEST = "2180";
    public static final String CONFIG_REQUEST = "21D0";
    public static final String FACTORY_CONFIG_REQUEST = "21D1";
    public static final String SESSION_REQUEST = "10C0";
    public static final String INPUTS_REQUEST = "21DC";
    public static final String OUTPUTS_REQUEST = "21DD";
    public static final String VALUES_REQUEST = "21DE";
    public static final String FAULTS_REQUEST = "2194";

    public enum Actuator {
        LOCK("Travar portas", 0x80),
        UNLOCK("Destravar portas", 0x81),
        UNLOCK_DRIVER("Destravar motorista", 0x82),
        INDICATOR_RIGHT("Setas direitas", 0x83),
        INDICATOR_LEFT("Setas esquerdas", 0x84),
        INTERIOR_LIGHT("Luz interna", 0x85),
        WIPER_FRONT("Limpador dianteiro", 0x87),
        WIPER_REAR("Limpador traseiro", 0x89),
        INTERIOR_RELAY("Relé luz interna", 0x8A),
        LOCK_LED("LED da trava", 0x8B),
        IMMOBILIZER_LED("LED do imobilizador", 0x8C),
        REAR_DEFOG("Desembaçador traseiro", 0x8E),
        BUZZER("Buzzer", 0x9D),
        REAR_FOG("Neblina traseira", 0x9E);

        public final String title;
        public final int id;
        Actuator(String title, int id) { this.title = title; this.id = id; }
        public String startRequest() { return request(1); }
        public String stopRequest() { return request(0); }
        private String request(int action) {
            return String.format(Locale.US, "30%02X00%02X", id, action);
        }
    }

    public enum Config {
        CAR_PERMISSION("Autorização travamento em movimento", 3, 4,
                "3BD0030201", "3BD0030200"),
        AUTO_LOCK("Travamento em movimento", 3, 3,
                "3BD0040201", "3BD0040200"),
        AUTO_RELOCK("Retravamento automático", 3, 6,
                "3BD0010201", "3BD0010200"),
        SINGLE_DOOR("Abertura só motorista", 4, 6,
                "3BD0010301", "3BD0010300"),
        INTERIOR_TIMER("Temporizador luz interna", 3, 0,
                "3BD0070201", "3BD0070200"),
        INTERIOR_CONTROL("Controle luz interna", 5, 5,
                "3BD0020401", "3BD0020400"),
        REAR_WIPER("Limpador traseiro", 4, 3,
                "3BD0040301", "3BD0040300"),
        REAR_FOG("Neblina traseira", 4, 4,
                "3BD0030301", "3BD0030300"),
        REAR_DEFOG("Desembaçador traseiro", 2, 4,
                "3BD0030101", "3BD0030100"),
        DEFOG_ENGINE("Desembaçador com motor ligado", 4, 2,
                "3BD0050301", "3BD0050300"),
        SEATBELT_BUZZER("Buzzer do cinto", 5, 0,
                "3BD0070401", "3BD0070400"),
        OVERSPEED_BUZZER("Buzzer acima de 120 km/h", 2, 7,
                "3BD0000101", "3BD0000100"),
        INTERIOR_SUPPLY("Alimentação da luz interna", 3, 1,
                "3BD0060201", "3BD0060200"),
        LOCK_BUTTON_ONE_POSITION("Botão de trava", 4, 5,
                "3BD0020301", "3BD0020300", "1 posição", "2 posições"),
        RF_PRESENT("Chave com controle RF", 5, 1,
                "3BD0060401", "3BD0060400", "Presente", "Ausente"),
        KEY_TWO_BUTTONS("Botões da chave RF", 5, 4,
                "3BD0030401", "3BD0030400", "2 botões", "1 botão");

        public final String title;
        public final int configByteIndex;
        public final int bit;
        public final String onRequest;
        public final String offRequest;
        public final String onLabel;
        public final String offLabel;
        Config(String title, int configByteIndex, int bit,
               String onRequest, String offRequest) {
            this(title, configByteIndex, bit, onRequest, offRequest,
                    "Ativado", "Desativado");
        }
        Config(String title, int configByteIndex, int bit,
               String onRequest, String offRequest,
               String onLabel, String offLabel) {
            this.title = title;
            this.configByteIndex = configByteIndex;
            this.bit = bit;
            this.onRequest = onRequest;
            this.offRequest = offRequest;
            this.onLabel = onLabel;
            this.offLabel = offLabel;
        }
        public String label(boolean enabled) {
            return enabled ? onLabel : offLabel;
        }
        public String request(boolean enabled) {
            return enabled ? onRequest : offRequest;
        }
    }


    /** Parâmetros numéricos 21D1/3BD1. Escalas da definição UCH. */
    public enum Parameter {
        INTERIOR_TIMER("Tempo da luz interna", "06", 8, 0.8, 1, "s", 0, 75, true),
        INTERIOR_OFF("Desligar luz interna após", "05", 7, 0.84, 1, "min", 1, 60, true),
        WIPER_MIN("Limpador dianteiro mínimo", "09", 11, 12, 1, "ms", 0, 50, true),
        WIPER_BLOCK_MAX("Limpador bloqueado máximo", "0A", 12, 1, 1, "s", 1, 30, true),
        WIPER_BLOCK_STOP("Pausa após bloqueio do limpador", "0B", 13, 1, 1, "s", 0, 30, true),
        WIPER_RESUME("Retomada após bloqueio do limpador", "0C", 14, 1, 1, "bruto", 0, 255, false),
        WIPER_PARK_FILTER("Filtro parada limpador dianteiro", "0D", 15, 6, 1, "ms", 0, 20, true),
        WIPER_PARK_DELAY("Retardo parada limpador dianteiro", "0E", 16, 6, 1, "ms", 0, 50, true),
        WASH_SHORT_WIPES("Varridas após lavagem curta", "13", 21, 1, 1, "vezes", 0, 10, true),
        WASH_LONG_WIPES("Varridas após lavagem longa", "14", 22, 1, 1, "vezes", 0, 10, true),
        WASH_THRESHOLD("Limiar lavagem curta/longa", "15", 23, 12, 1, "ms", 1, 100, true),
        REAR_WIPER_PARK_DELAY("Retardo parada limpador traseiro", "24", 38, 6, 1, "ms", 0, 50, true),
        REAR_WASH_WIPES("Varridas após lavagem traseira", "25", 39, 1, 1, "vezes", 0, 10, true),
        AUTO_LOCK_SPEED("Velocidade do travamento", "27", 41, 1, 1, "km/h", 1, 30, true),
        LOCK_COMMAND_TIME("Tempo de comando das travas", "28", 42, 10, 1, "ms", 10, 100, true),
        LOCK_MAX_COMMANDS("Máximo de comandos das travas", "29", 43, 1, 1, "vezes", 1, 30, true),
        LOCK_PROTECTION_REF("Referência proteção das travas", "2A", 44, 1, 2, "s", 1, 20, true),
        AUTO_RELOCK_TIME("Tempo do retravamento", "2B", 45, 1, 1, "s", 5, 120, true),
        DOUBLE_PRESS_TIME("Tempo do duplo toque RF", "2E", 48, 1, 1, "bruto", 0, 255, false),
        REAR_DEFOG_TIME("Tempo do desembaçador", "2F", 49, 0.84, 1, "min", 1, 30, true),
        REAR_DEFOG_INHIBIT("Inibição do botão desembaçador", "30", 50, 25, 1, "ms", 0, 40, true),
        SEATBELT_BUZZER_SPEED("Velocidade buzzer do cinto", "32", 52, 1, 1, "km/h", 0, 50, true),
        SEATBELT_BUZZER_TIME("Duração buzzer do cinto", "33", 53, 0.9, 1, "s", 0, 102, true),
        SEATBELT_BUZZER_COUNT("Repetições buzzer do cinto", "34", 54, 1, 1, "vezes", 0, 30, true),
        INDICATOR_BEEP_TIME("Bip das setas", "36", 56, 6, 1, "ms", 0, 50, true),
        INDICATOR_PERIOD("Período das setas", "37", 57, 100, 1, "ms", 4, 15, true),
        INDICATOR_DEGRADED_PERIOD("Período setas degradado", "38", 58, 100, 1, "ms", 2, 10, true);

        public final String title;
        public final String code;
        public final int firstByte;
        public final double step;
        public final double divideBy;
        public final String unit;
        public final int minRaw;
        public final int maxRaw;
        public final boolean writable;
        Parameter(String title, String code, int firstByte, double step,
                  double divideBy, String unit, int minRaw, int maxRaw,
                  boolean writable) {
            this.title = title; this.code = code; this.firstByte = firstByte;
            this.step = step; this.divideBy = divideBy; this.unit = unit;
            this.minRaw = minRaw; this.maxRaw = maxRaw;
            this.writable = writable;
        }
        public String request(int raw) {
            return String.format(Locale.US, "3BD1%s%02X", code, raw);
        }
        public double value(int raw) { return raw * step / divideBy; }
        public int raw(double value) {
            return (int) Math.round(value * divideBy / step);
        }
        public String formatRaw(int raw) {
            if (!writable) return raw + " bruto";
            double v = value(raw);
            String number = Math.abs(v - Math.rint(v)) < 0.001
                    ? String.format(Locale.US, "%.0f", v)
                    : String.format(Locale.US, "%.2f", v)
                            .replaceAll("0+$", "").replaceAll("\\.$", "");
            return number + " " + unit;
        }
        public String rangeText() {
            return formatRaw(minRaw) + " a " + formatRaw(maxRaw);
        }
    }

    /** Estados somente leitura: configuração, entradas e saídas. */
    public enum State {
        PERIMETER_ALARM("Alarme perimétrico", "61D0", 2, 6, "Presente", "Ausente"),
        SECOND_ALARM("Pré-disposição alarme adicional", "61D0", 5, 3, "Presente", "Ausente"),
        TRAILER_BUZZER("Buzzer de seta com reboque", "61D0", 4, 1, "Ativado", "Desativado"),
        FRONT_DOORS("Portas dianteiras", "61DC", 4, 3, "Aberta", "Fechada"),
        REAR_DOORS("Portas traseiras", "61DC", 4, 1, "Aberta", "Fechada"),
        LOCK_BUTTON("Botão travar", "61DC", 2, 6, "Acionado", "Livre"),
        UNLOCK_BUTTON("Botão destravar", "61DC", 2, 5, "Acionado", "Livre"),
        INDICATOR_RIGHT_INPUT("Entrada seta direita", "61DC", 4, 5, "Ativa", "Inativa"),
        INDICATOR_LEFT_INPUT("Entrada seta esquerda", "61DC", 4, 4, "Ativa", "Inativa"),
        HAZARD_INPUT("Entrada alerta", "61DC", 4, 6, "Ativa", "Inativa"),
        SIDE_LIGHTS("Lanternas", "61DC", 4, 7, "Ligadas", "Desligadas"),
        HEADLIGHTS("Farol/neblina dianteira", "61DC", 6, 4, "Ligado", "Desligado"),
        REAR_FOG_INPUT("Entrada neblina traseira", "61DC", 6, 1, "Ativa", "Inativa"),
        FRONT_WIPER_INPUT("Intermitente dianteiro", "61DC", 5, 7, "Ativo", "Inativo"),
        FRONT_WIPER_PARK("Parada limpador dianteiro", "61DC", 4, 2, "Na parada", "Fora da parada"),
        FRONT_WASHER("Lavador dianteiro", "61DC", 4, 0, "Acionado", "Livre"),
        REAR_WIPER_INPUT("Intermitente traseiro", "61DC", 3, 5, "Ativo", "Inativo"),
        REAR_WIPER_PARK("Parada limpador traseiro", "61DC", 3, 7, "Na parada", "Fora da parada"),
        REAR_WASHER("Lavador traseiro", "61DC", 2, 2, "Acionado", "Livre"),
        REAR_DEFOG_BUTTON("Botão desembaçador", "61DC", 2, 1, "Acionado", "Livre"),
        SEATBELT("Cinto do motorista", "61DC", 6, 0, "Sem cinto", "Com cinto"),
        IGNITION("Ignição", "61DC", 2, 7, "Ligada", "Desligada"),
        ENGINE_RUNNING("Motor ligado", "61DC", 7, 6, "Sim", "Não"),
        SPEED_SIGNAL("Sinal de velocidade", "61DC", 6, 5, "Ativo", "Inativo"),
        LOCK_OUTPUT("Saída travar portas", "61DD", 2, 7, "Ativa", "Inativa"),
        UNLOCK_DRIVER_OUTPUT("Saída destravar motorista", "61DD", 2, 6, "Ativa", "Inativa"),
        UNLOCK_OTHERS_OUTPUT("Saída destravar demais portas", "61DD", 2, 5, "Ativa", "Inativa"),
        INDICATOR_RIGHT_OUTPUT("Saída setas direitas", "61DD", 2, 4, "Ativa", "Inativa"),
        INDICATOR_LEFT_OUTPUT("Saída setas esquerdas", "61DD", 2, 3, "Ativa", "Inativa"),
        INDICATOR_NORMAL_RATE("Setas frequência normal", "61DD", 2, 2, "Ativa", "Inativa"),
        INDICATOR_DOUBLE_RATE("Setas frequência dupla", "61DD", 2, 1, "Ativa", "Inativa"),
        INTERIOR_TIMER_OUTPUT("Luz interna temporizada", "61DD", 2, 0, "Ativa", "Inativa"),
        INTERIOR_SUPPLY_OUTPUT("Alimentação luz interna", "61DD", 3, 0, "Ativa", "Inativa"),
        LOCK_LED_OUTPUT("LED da trava", "61DD", 3, 5, "Ligado", "Desligado"),
        IMMOBILIZER_LED_OUTPUT("LED do imobilizador", "61DD", 3, 4, "Ligado", "Desligado"),
        REAR_FOG_OUTPUT("Saída neblina traseira", "61DD", 3, 2, "Ativa", "Inativa"),
        FRONT_WIPER_OUTPUT("Saída limpador dianteiro", "61DD", 3, 7, "Ativa", "Inativa"),
        REAR_WIPER_OUTPUT("Saída limpador traseiro", "61DD", 4, 6, "Ativa", "Inativa"),
        REAR_DEFOG_OUTPUT("Saída desembaçador", "61DD", 4, 0, "Ativa", "Inativa"),
        BUZZER_OUTPUT("Saída buzzer", "61DD", 7, 7, "Ativa", "Inativa");

        public final String title;
        public final String prefix;
        public final int byteIndex;
        public final int bit;
        public final String onLabel;
        public final String offLabel;
        State(String title, String prefix, int byteIndex, int bit,
              String onLabel, String offLabel) {
            this.title = title; this.prefix = prefix;
            this.byteIndex = byteIndex; this.bit = bit;
            this.onLabel = onLabel; this.offLabel = offLabel;
        }
    }

    /** Falhas somente leitura, sem apagar. */
    public enum Fault {
        INDICATOR_STATUS("Estado das setas", 2, 1),
        REAR_WIPER_PARK("Parada limpador traseiro", 2, 4),
        FRONT_WIPER_PARK("Parada limpador dianteiro", 2, 5),
        LOCK_BUTTON_AT_IGNITION("Botão travar acionado ao ligar", 2, 6),
        UNLOCK_BUTTON_AT_IGNITION("Botão destravar acionado ao ligar", 2, 7),
        REAR_DEFOG_OPEN("Desembaçador aberto/massa", 4, 0),
        REAR_DEFOG_SHORT("Desembaçador curto +12 V", 4, 1),
        INDICATOR_STATUS_MEMO("Memória estado das setas", 8, 1),
        REAR_WIPER_PARK_MEMO("Memória parada limpador traseiro", 8, 4),
        FRONT_WIPER_PARK_MEMO("Memória parada limpador dianteiro", 8, 5),
        REAR_DEFOG_OPEN_MEMO("Memória desembaçador aberto/massa", 10, 0),
        REAR_DEFOG_SHORT_MEMO("Memória desembaçador curto +12 V", 10, 1);

        public final String title;
        public final int byteIndex;
        public final int bit;
        Fault(String title, int byteIndex, int bit) {
            this.title = title; this.byteIndex = byteIndex; this.bit = bit;
        }
    }

    public static final class Identification {
        public final int diagVersion;
        public final String supplier;
        public final String software;
        public final String version;
        Identification(int d, String s, String soft, String v) {
            diagVersion = d; supplier = s; software = soft; version = v;
        }
        public boolean matches() {
            if (diagVersion == 8 || diagVersion == 9) {
                return "001".equals(supplier) && "0522".equals(software)
                        && "0500".equals(version);
            }
            if (diagVersion == 14) {
                return "002".equals(supplier) && "0201".equals(software)
                        && "0000".equals(version);
            }
            if (diagVersion == 15) {
                return "001".equals(supplier) && "0350".equals(software)
                        && "0000".equals(version);
            }
            return false;
        }
        public String describe() {
            return String.format(Locale.US,
                    "UCH Vdiag %02X fornecedor %s software %s versao %s",
                    diagVersion, supplier, software, version);
        }
    }

    public static Identification parseIdentification(String response) {
        return parseIdentification(response, ADDRESS);
    }

    /** 6180 so vale vindo do endereco 26 quando ha cabecalho. */
    public static Identification parseIdentification(String response,
                                                     String address) {
        if (!hasExpectedSource(response, address)) return null;
        byte[] b = bytesAfter(response, "6180");
        if (b == null || b.length < 26) return null;
        int diag = b[7] & 0xFF;
        String supplier = ascii(b, 8, 3);
        String software = hex(b, 16, 2);
        String version = hex(b, 18, 2);
        if (supplier.isEmpty()) return null;
        return new Identification(diag, supplier, software, version);
    }

    static boolean hasExpectedSource(String response, String address) {
        if (response == null || address == null) return false;
        String hex = normalize(response);
        int at = hex.indexOf("6180");
        if (at < 0) return false;
        int f1 = hex.lastIndexOf("F1", at);
        if (f1 < 0 || f1 + 4 > at) return true;
        return address.toUpperCase(Locale.US)
                .equals(hex.substring(f1 + 2, f1 + 4));
    }

    /** Allowlist de escrita: somente pedidos exatos do catalogo. */
    public static String requireConfigWrite(Config config, boolean enabled) {
        if (config == null) throw new IllegalArgumentException("config");
        String request = config.request(enabled);
        if (!request.matches("3BD0[0-9A-F]{4}0[01]")
                || config.configByteIndex < 2
                || config.configByteIndex > 5
                || config.bit < 0 || config.bit > 7) {
            throw new IllegalArgumentException(
                    "Escrita UCH fora da allowlist: " + request);
        }
        return request;
    }

    /** Allowlist de parametro: codigo, escala e faixa do catalogo. */
    public static String requireParameterWrite(Parameter parameter, int raw) {
        if (parameter == null || !parameter.writable
                || raw < parameter.minRaw || raw > parameter.maxRaw
                || parameter.step <= 0 || parameter.divideBy <= 0
                || !parameter.code.matches("[0-9A-F]{2}")) {
            throw new IllegalArgumentException(
                    "Parametro UCH fora da allowlist/faixa segura");
        }
        String request = parameter.request(raw);
        if (!request.matches("3BD1[0-9A-F]{4}")) {
            throw new IllegalArgumentException(
                    "Escrita UCH fora da allowlist: " + request);
        }
        return request;
    }

    public static byte[] parseConfig(String response) {
        byte[] b = bytesAfter(response, "61D0");
        return b != null && b.length >= 6 ? b : null;
    }

    public static boolean configValue(byte[] config, Config item) {
        return config != null && config.length > item.configByteIndex
                && ((config[item.configByteIndex] >> item.bit) & 1) == 1;
    }


    public static Integer parameterRaw(byte[] factory, Parameter item) {
        int index = item.firstByte - 1;
        return factory != null && factory.length > index
                ? factory[index] & 0xFF : null;
    }

    public static Boolean stateValue(String response, State item) {
        byte[] b = bytesAfter(response, item.prefix);
        return b != null && b.length > item.byteIndex
                ? ((b[item.byteIndex] >> item.bit) & 1) == 1 : null;
    }

    public static Boolean faultValue(String response, Fault item) {
        byte[] b = bytesAfter(response, "6194");
        return b != null && b.length > item.byteIndex
                ? ((b[item.byteIndex] >> item.bit) & 1) == 1 : null;
    }

    public static String speedValue(String response) {
        byte[] b = bytesAfter(response, "61DE");
        if (b == null || b.length <= 4) return null;
        int raw = ((b[3] & 0xFF) << 8) | (b[4] & 0xFF);
        return String.format(Locale.US, "%.2f km/h", raw / 100.0);
    }

    public static String indicatorCurrentValue(String response) {
        byte[] b = bytesAfter(response, "61DE");
        if (b == null || b.length <= 7) return null;
        return String.format(Locale.US, "%.2f A", (b[7] & 0xFF) / 76.0);
    }

    public static String batteryVoltageValue(String response) {
        byte[] b = bytesAfter(response, "61DE");
        if (b == null || b.length <= 14) return null;
        return String.format(Locale.US, "%.2f V",
                (b[14] & 0xFF) * 20.0 / 255.0);
    }

    public static int actuatorStatus(String response, Actuator actuator) {
        byte[] b = bytesAfter(response,
                String.format(Locale.US, "70%02X", actuator.id));
        return b != null && b.length >= 3 ? b[2] & 0xFF : -1;
    }

    public static boolean positive(String response, String prefix) {
        return bytesAfter(response, prefix) != null;
    }

    public static boolean negative(String response, String service) {
        String hex = normalize(response);
        return hex.contains("7F" + service);
    }

    public static String hex(byte[] bytes) {
        if (bytes == null) return "";
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format(Locale.US, "%02X", b));
        return out.toString();
    }

    static byte[] bytesAfter(String response, String prefix) {
        String hex = normalize(response);
        int at = hex.indexOf(prefix);
        if (at < 0) return null;
        String tail = hex.substring(at);
        if ((tail.length() & 1) == 1) tail = tail.substring(0, tail.length() - 1);
        byte[] out = new byte[tail.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(
                    tail.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static String normalize(String response) {
        return response == null ? "" : stripStatusLines(response)
                .replaceAll("[^0-9A-F]", "");
    }

    /** Linhas de status nao viram hex espurio (SEARCHING etc.). */
    static String stripStatusLines(String response) {
        if (response == null) return "";
        StringBuilder out = new StringBuilder();
        for (String line : response.toUpperCase(Locale.US)
                .split("[\\r\\n|]+")) {
            String t = line.trim();
            if (t.isEmpty() || t.contains("SEARCHING")
                    || t.contains("BUS INIT") || t.contains("STOPPED")
                    || t.contains("BUFFER FULL")
                    || t.contains("NO DATA")
                    || t.contains("CAN ERROR")
                    || t.contains("UNABLE")) {
                continue;
            }
            out.append(t).append('\n');
        }
        return out.toString();
    }

    private static String ascii(byte[] b, int offset, int length) {
        StringBuilder out = new StringBuilder();
        for (int i = offset; i < offset + length && i < b.length; i++) {
            int c = b[i] & 0xFF;
            if (c < 32 || c > 126) return "";
            out.append((char) c);
        }
        return out.toString().trim();
    }

    private static String hex(byte[] b, int offset, int length) {
        StringBuilder out = new StringBuilder();
        for (int i = offset; i < offset + length && i < b.length; i++) {
            out.append(String.format(Locale.US, "%02X", b[i]));
        }
        return out.toString();
    }
}
