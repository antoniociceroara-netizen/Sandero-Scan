package br.com.antonio.sanderoatuadores;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Valores OBD2 e formatação. Classe pura, testável na JVM.
 */
public final class DataSnapshot {
    public final long timestampMs;
    public final String label;
    /** Valores por PID OBD2 (ex.: 0x0C = rotação). Cópia imutável. */
    public final Map<Integer, Double> values;
    /** Tensão no conector (ATRV) como texto, ex.: "12.4V"; pode ser "". */
    public final String connectorVoltage;

    public DataSnapshot(long timestampMs, String label,
                        Map<Integer, Double> values, String connectorVoltage) {
        this.timestampMs = timestampMs;
        this.label = label == null ? "" : label;
        this.values = Collections.unmodifiableMap(
                new HashMap<>(values == null
                        ? Collections.<Integer, Double>emptyMap() : values));
        this.connectorVoltage = connectorVoltage == null ? "" : connectorVoltage;
    }

    public Double get(int pid) { return values.get(pid); }

    /** PIDs que o aplicativo lê, na ordem de exibição. */
    public static final int[] PIDS = {
            0x0C, 0x0D, 0x05, 0x0F, 0x11, 0x04,
            0x0B, 0x0E, 0x06, 0x07, 0x14, 0x15, 0x49, 0x4A,
            0x45, 0x4C, 0x33, 0x1F, 0x21, 0x2F, 0x42
    };

    public static String label(int pid) {
        switch (pid) {
            case 0x0C: return "Rotação";
            case 0x0D: return "Velocidade";
            case 0x05: return "Temperatura do motor";
            case 0x0F: return "Temperatura do ar";
            case 0x11: return "Borboleta";
            case 0x04: return "Carga";
            case 0x0B: return "MAP";
            case 0x0E: return "Avanço";
            case 0x06: return "Ajuste curto";
            case 0x07: return "Ajuste longo";
            case 0x14: return "Sonda B1S1";
            case 0x15: return "Sonda B1S2";
            case 0x49: return "Pedal";
            case 0x4A: return "Pedal E";
            case 0x45: return "Borboleta relativa";
            case 0x4C: return "Borboleta comandada OBD2";
            case 0x33: return "Pressão barométrica";
            case 0x1F: return "Tempo desde partida";
            case 0x21: return "Distância com luz de injeção";
            case 0x2F: return "Nível de combustível";
            case 0x42: return "Tensão";
            default: return "PID " + String.format(Locale.US, "%02X", pid);
        }
    }

    public static String unit(int pid) {
        switch (pid) {
            case 0x0C: return "rpm";
            case 0x0D: return "km/h";
            case 0x05:
            case 0x0F: return "°C";
            case 0x11:
            case 0x49:
            case 0x4A:
            case 0x45:
            case 0x4C:
            case 0x2F:
            case 0x04:
            case 0x06:
            case 0x07: return "%";
            case 0x0B:
            case 0x33: return "kPa";
            case 0x1F: return "s";
            case 0x21: return "km";
            case 0x0E: return "graus";
            case 0x14:
            case 0x15:
            case 0x42: return "V";
            default: return "";
        }
    }

    public static int decimals(int pid) {
        switch (pid) {
            case 0x14:
            case 0x15: return 3;
            case 0x42: return 2;
            case 0x11:
            case 0x49:
            case 0x4A:
            case 0x45:
            case 0x4C:
            case 0x2F:
            case 0x04:
            case 0x06:
            case 0x07:
            case 0x0E: return 1;
            default: return 0;
        }
    }

    /** Valor formatado em pt-BR com unidade, ou "sem resposta". */
    public static String formatValue(int pid, Double value) {
        if (value == null) return "Sem dados";
        return String.format(Locale.forLanguageTag("pt-BR"),
                "%." + decimals(pid) + "f %s", value, unit(pid)).trim();
    }


    /**
     * Contexto dos ajustes de combustivel (0106/0107) para os
     * cartoes existentes: RPM, tensao e temperatura do motor
     * junto do ajuste, com aviso quando o motor nao esta quente
     * (>= 80 C) ou fora da marcha lenta (600-950 rpm parado).
     * Nessa condicao o ajuste nao e interpretavel.
     */
    public static String fuelTrimContext(Double rpm, Double voltage,
                                         Double coolantC, Double speedKmh) {
        StringBuilder out = new StringBuilder();
        out.append("RPM ").append(rpm == null ? "sem dados"
                : String.format(Locale.forLanguageTag("pt-BR"),
                        "%.0f", rpm));
        out.append(" • Tensão ").append(voltage == null ? "sem dados"
                : String.format(Locale.forLanguageTag("pt-BR"),
                        "%.2f V", voltage));
        out.append(" • Temperatura ").append(coolantC == null
                ? "sem dados"
                : String.format(Locale.forLanguageTag("pt-BR"),
                        "%.0f °C", coolantC));
        java.util.List<String> warnings = new java.util.ArrayList<>();
        if (coolantC == null || coolantC < 80.0) {
            warnings.add("motor não quente");
        }
        boolean idle = rpm != null && rpm >= 600.0 && rpm <= 950.0
                && (speedKmh == null || speedKmh <= 1.0);
        if (!idle) warnings.add("fora da marcha lenta");
        out.append("\n");
        if (warnings.isEmpty()) {
            out.append("Motor quente em marcha lenta");
        } else {
            out.append("⚠ ");
            for (int i = 0; i < warnings.size(); i++) {
                if (i > 0) out.append(" • ");
                String w = warnings.get(i);
                out.append(i == 0
                        ? Character.toUpperCase(w.charAt(0))
                                + w.substring(1)
                        : w);
            }
            out.append(" — ajuste não interpretável");
        }
        return out.toString();
    }

    /** CSV das amostras OBD2 + leituras V42 alinhadas por índice. */
    public static String csv(java.util.List<DataSnapshot> samples,
                             java.util.List<java.util.Map<String, String>> v42) {
        StringBuilder out = new StringBuilder("timestamp_ms");
        for (int pid : PIDS) {
            out.append(',').append(csvCell(label(pid) + " (" + unit(pid) + ")"));
        }
        out.append(",Tensão conector");
        for (V42SensorCatalog.Sensor sensor : V42SensorCatalog.ALL) {
            out.append(',').append(csvCell("V42 " + sensor.name
                    + " " + sensor.did));
        }
        out.append('\n');
        if (samples == null) return out.toString();
        for (int i = 0; i < samples.size(); i++) {
            DataSnapshot sample = samples.get(i);
            out.append(sample.timestampMs);
            for (int pid : PIDS) {
                out.append(',');
                Double value = sample.values.get(pid);
                if (value != null) {
                    out.append(String.format(Locale.US, "%.3f", value));
                }
            }
            out.append(',').append(csvCell(sample.connectorVoltage));
            java.util.Map<String, String> row = v42 != null && i < v42.size()
                    ? v42.get(i) : null;
            for (V42SensorCatalog.Sensor sensor : V42SensorCatalog.ALL) {
                out.append(',');
                if (row != null && row.get(sensor.did) != null) {
                    out.append(csvCell(row.get(sensor.did)));
                }
            }
            out.append('\n');
        }
        return out.toString();
    }

    private static String csvCell(String value) {
        String text = value == null ? "" : value;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    /** Extrai o número de um texto tipo "12.4V" / "12,4 V"; null se não der. */
    public static Double parseVoltage(String text) {
        if (text == null) return null;
        String cleaned = text.replace(',', '.')
                .replaceAll("[^0-9.]", " ").trim();
        if (cleaned.isEmpty()) return null;
        try {
            return Double.parseDouble(cleaned.split("\\s+")[0]);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
