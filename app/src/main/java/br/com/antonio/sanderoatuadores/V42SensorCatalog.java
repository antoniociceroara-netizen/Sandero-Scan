package br.com.antonio.sanderoatuadores;

import java.util.Locale;

/**
 * Leituras proprietárias V42 somente leitura.
 *
 * Somente entram itens cuja escala, unidade ou lista de estados está
 * definida de forma inequívoca nos dados mínimos extraídos da
 * definição fornecida. Nenhum valor é estimado.
 */
public final class V42SensorCatalog {
    private V42SensorCatalog() {}

    public enum Kind { LINEAR, INJECTION_17BIT, FAN_REQUEST, ENUM, BIT_ENUM }

    public static final class Sensor {
        public final String name;
        public final String did;
        public final int bytes;
        public final Kind kind;
        public final double multiplier;
        public final double addend;
        public final String unit;
        public final int decimals;
        public final String point;
        public final int bitShift;
        public final int bitMask;
        public final String[] states;

        private Sensor(String name, String did, int bytes, Kind kind,
                       double multiplier, double addend, String unit,
                       int decimals, String point, int bitShift,
                       int bitMask, String[] states) {
            this.name = name;
            this.did = did;
            this.bytes = bytes;
            this.kind = kind;
            this.multiplier = multiplier;
            this.addend = addend;
            this.unit = unit;
            this.decimals = decimals;
            this.point = point;
            this.bitShift = bitShift;
            this.bitMask = bitMask;
            this.states = states;
        }

        public String request() { return "22" + did; }
    }

    private static Sensor linear(String name, String did, int bytes,
                                 double multiplier, double addend,
                                 String unit, int decimals, String point) {
        return new Sensor(name, did, bytes, Kind.LINEAR, multiplier,
                addend, unit, decimals, point, 0, 0, null);
    }

    private static Sensor raw(String name, String did, String unit,
                              String point) {
        return linear(name, did, 2, 1.0, 0.0, unit, 0, point);
    }

    private static Sensor injection(String name, String did) {
        return new Sensor(name, did, 3, Kind.INJECTION_17BIT, 4.0, 0.0,
                "µs", 0, "FUEL_TRIM", 0, 0, null);
    }

    private static Sensor bit(String name, String did, int shift,
                              String off, String on, String point) {
        return new Sensor(name, did, 1, Kind.BIT_ENUM, 1.0, 0.0, "",
                0, point, shift, 1, new String[]{off, on});
    }

    private static Sensor bits(String name, String did, int shift, int mask,
                               String[] states, String point) {
        return new Sensor(name, did, 1, Kind.BIT_ENUM, 1.0, 0.0, "",
                0, point, shift, mask, states);
    }

    private static Sensor state(String name, String did, String[] states,
                                String point) {
        return new Sensor(name, did, 1, Kind.ENUM, 1.0, 0.0, "",
                0, point, 0, 0xFF, states);
    }

    public static final Sensor[] ALL = {
        // Quilometragem guardada na central do motor (somente leitura)
        linear("Odômetro (central do motor)", "2006", 3, 1.0, 0,
                "km", 0, "RPM"),

        // Pedal e borboleta
        raw("Pedal trilha 1", "200B", "mV", "PEDAL"),
        raw("Pedal trilha 2", "200C", "mV", "PEDAL"),
        linear("Borboleta trilha 1", "2415", 2, 1.0 / 20.0, 0,
                "%", 1, "THROTTLE"),
        linear("Borboleta trilha 2", "2416", 2, 1.0 / 20.0, 0,
                "%", 1, "THROTTLE"),
        raw("Borboleta trilha 1 (mV)", "2418", "mV", "THROTTLE"),
        raw("Borboleta trilha 2 (mV)", "2419", "mV", "THROTTLE"),
        linear("Borboleta comandada", "2414", 2, 1.0 / 20.0, 0,
                "%", 1, "THROTTLE"),

        // Ar, temperaturas e pressões
        raw("MAP", "240B", "mbar", "MAP"),
        linear("Temperatura do coletor", "243F", 2, 0.1, -273.0,
                "°C", 1, "INTAKE"),
        linear("Temperatura do motor", "2001", 2, 0.1, -273.0,
                "°C", 1, "COOLANT"),
        raw("Pressão atmosférica", "2009", "mbar", "MAP"),
        linear("Tensão sensor temperatura motor", "FD8B", 2,
                1.0 / 819.2, 0, "V", 2, "COOLANT"),
        linear("Tensão sensor MAP", "FD81", 2,
                1.0 / 819.2, 0, "V", 2, "MAP"),
        linear("Tensão sensor temperatura ar", "FD83", 2,
                1.0 / 819.2, 0, "V", 2, "INTAKE"),

        // Sondas, riqueza e injeção
        raw("Sonda antes do catalisador", "2449", "mV", "LAMBDA1"),
        raw("Sonda depois do catalisador", "244A", "mV", "LAMBDA2"),
        state("Regulação de riqueza", "284E", new String[]{
                "Partida", "Malha aberta", "Carga plena",
                "Pré-malha fechada", "Malha fechada"}, "FUEL_TRIM"),
        linear("Adaptação de riqueza", "2851", 1,
                1.0 / 384.0, 256.0 / 384.0, "", 3, "FUEL_TRIM"),
        linear("Offset de riqueza", "2852", 1, 4.0, -512.0,
                "µs", 0, "FUEL_TRIM"),
        linear("Comando do cânister", "2822", 2,
                1.0 / 655.35, 0, "%", 1, "FUEL_TRIM"),
        injection("Tempo de injeção 1", "2854"),
        injection("Tempo de injeção 2", "2855"),
        injection("Tempo de injeção 3", "2856"),
        injection("Tempo de injeção 4", "2857"),

        // Ignição, detonação e falhas de combustão
        linear("Avanço de ignição", "2807", 1,
                1.0 / 2.666, -63.0 / 2.666, "°", 1, "TIMING"),
        raw("Detonação cilindro 1", "2847", "", "KNOCK"),
        raw("Detonação cilindro 2", "2848", "", "KNOCK"),
        raw("Detonação cilindro 3", "2849", "", "KNOCK"),
        raw("Detonação cilindro 4", "284A", "", "KNOCK"),
        linear("Ruído médio de detonação", "284D", 1, 1.0, 0,
                "", 0, "KNOCK"),
        raw("Falhas de combustão 1", "2841", "", "KNOCK"),
        raw("Falhas de combustão 2", "2842", "", "KNOCK"),
        raw("Falhas de combustão 3", "2843", "", "KNOCK"),
        raw("Falhas de combustão 4", "2844", "", "KNOCK"),
        raw("Falhas de combustão total", "2874", "", "KNOCK"),

        // Alimentação elétrica e carga
        raw("Alimentação sensores 1", "2021", "mV", "VOLTAGE"),
        raw("Alimentação sensores 2", "2022", "mV", "VOLTAGE"),
        raw("Alimentação sensores 3", "2023", "mV", "VOLTAGE"),
        linear("Carga do alternador", "2099", 1,
                1.0 / 2.55, 0, "%", 0, "VOLTAGE"),
        linear("Potência do alternador", "2057", 2, 10.0, 0,
                "W", 0, "VOLTAGE"),
        linear("Meta de marcha lenta", "2024", 2, 0.25, 0,
                "rpm", 0, "RPM"),
        linear("Carga de ar do motor", "245E", 2,
                1.0 / 16384.0, 0, "", 3, "LOAD"),

        // Estados e pedidos
        new Sensor("Pedido de ventoinha", "204A", 1,
                Kind.FAN_REQUEST, 1.0, 0.0, "", 0, "COOLANT",
                0, 0xFF, null),
        bits("Pedal de freio", "200F", 4, 0x0F,
                new String[]{"Solto", "Pressionado",
                        "Pressionado confirmado"}, "PEDAL"),
        bits("Interruptor freio abertura", "2026", 6, 0x03,
                new String[]{"—", "Solto", "Pressionado"}, "PEDAL"),
        bits("Interruptor freio fechamento", "2025", 6, 0x03,
                new String[]{"—", "Solto", "Pressionado"}, "PEDAL"),
        bit("Pedal de embreagem", "2059", 7,
                "Solto", "Pressionado", "PEDAL"),
        state("Estado do motor", "2010", new String[]{
                "Parado", "Arrastado", "Apagou", "Funcionando"}, "RPM"),
        bit("Sincronismo virabrequim", "2016", 7,
                "Sem sincronismo", "Sincronizado", "RPM"),
        bit("Modo de emergência", "205B", 7,
                "Desativado", "Ativado", "THROTTLE"),
        bits("Luz de injeção", "2028", 6, 0x03,
                new String[]{"Apagada", "Acesa", "Piscando",
                        "Autoteste"}, "VOLTAGE"),

        // Ar-condicionado opcional
        bit("Ar-condicionado", "201E", 7,
                "Desativado", "Ativado", "COOLANT"),
        bit("Pedido de ar-condicionado", "2092", 7,
                "Não", "Sim", "COOLANT"),
        linear("Pressão do ar-condicionado", "222A", 2, 0.1, 0,
                "bar", 1, "COOLANT"),
        linear("Tensão sensor pressão AC", "200D", 2, 0.01, 0,
                "V", 2, "COOLANT")
    };

    public static Sensor byDid(String did) {
        for (Sensor sensor : ALL) {
            if (sensor.did.equals(did)) return sensor;
        }
        return null;
    }

    /** Contador de falhas de combustão do cilindro (1–4), somente leitura. */
    public static Sensor misfireCounter(int cylinder) {
        if (cylinder < 1 || cylinder > 4) return null;
        return byDid("284" + cylinder);
    }

    public static Sensor misfireTotal() { return byDid("2874"); }

    /** Decodifica resposta 62 DID + dados; null se ausente/inválida. */
    public static String decode(Sensor sensor, String response) {
        if (sensor == null || response == null) return null;
        String hex = response.toUpperCase(Locale.US)
                .replaceAll("[^0-9A-F]", "");
        if (hex.contains("7F22")) return null;
        String marker = "62" + sensor.did;
        int at = hex.lastIndexOf(marker);
        if (at < 0) return null;
        int start = at + marker.length();
        int chars = sensor.bytes * 2;
        if (start + chars > hex.length()) return null;
        long raw;
        try {
            raw = Long.parseLong(hex.substring(start, start + chars), 16);
        } catch (NumberFormatException e) {
            return null;
        }

        switch (sensor.kind) {
            case INJECTION_17BIT: {
                long value = (raw >> 7) * 4L;
                return value + " " + sensor.unit;
            }
            case FAN_REQUEST: {
                boolean low = (raw & 0xA2) != 0;
                boolean high = (raw & 0x51) != 0;
                if (low && high) return "Baixa + alta";
                if (low) return "Baixa";
                if (high) return "Alta";
                return "Sem pedido";
            }
            case ENUM: {
                int index = enumIndex(sensor, (int) raw);
                return index >= 0 && index < sensor.states.length
                        ? sensor.states[index] : null;
            }
            case BIT_ENUM: {
                int value = (int) ((raw >> sensor.bitShift)
                        & sensor.bitMask);
                return value < sensor.states.length
                        ? sensor.states[value] : null;
            }
            case LINEAR:
            default: {
                double value = raw * sensor.multiplier + sensor.addend;
                String format = "%." + sensor.decimals + "f";
                String text = String.format(Locale.forLanguageTag("pt-BR"),
                        format, value);
                return sensor.unit.isEmpty() ? text
                        : text + " " + sensor.unit;
            }
        }
    }

    private static int enumIndex(Sensor sensor, int raw) {
        if ("284E".equals(sensor.did)) {
            switch (raw) {
                case 1: return 0;
                case 2: return 1;
                case 4: return 2;
                case 8: return 3;
                case 16: return 4;
                default: return -1;
            }
        }
        if ("2010".equals(sensor.did)) {
            switch (raw) {
                case 0: return 0;
                case 16: return 1;
                case 32: return 2;
                case 48: return 3;
                default: return -1;
            }
        }
        return raw;
    }
}
