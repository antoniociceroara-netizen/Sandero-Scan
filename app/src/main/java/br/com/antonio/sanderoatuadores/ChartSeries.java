package br.com.antonio.sanderoatuadores;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Série temporal de um sensor a partir das amostras reais registradas.
 * Classe pura, testável na JVM. Sem amostras = série vazia; nenhum
 * valor é inventado ou interpolado.
 */
public final class ChartSeries {
    private ChartSeries() {}

    public static final class Point {
        public final long timestampMs;
        public final double value;

        public Point(long timestampMs, double value) {
            this.timestampMs = timestampMs;
            this.value = value;
        }
    }

    public static final class Series {
        public final List<Point> points;
        public final double min;
        public final double max;
        public final double average;
        public final double current;

        private Series(List<Point> points) {
            this.points = Collections.unmodifiableList(points);
            if (points.isEmpty()) {
                min = max = average = current = Double.NaN;
            } else {
                double lo = Double.POSITIVE_INFINITY;
                double hi = Double.NEGATIVE_INFINITY;
                double sum = 0;
                for (Point p : points) {
                    lo = Math.min(lo, p.value);
                    hi = Math.max(hi, p.value);
                    sum += p.value;
                }
                min = lo;
                max = hi;
                average = sum / points.size();
                current = points.get(points.size() - 1).value;
            }
        }

        public boolean isEmpty() { return points.isEmpty(); }
        public int count() { return points.size(); }

        public long firstMs() {
            return points.isEmpty() ? 0 : points.get(0).timestampMs;
        }

        public long lastMs() {
            return points.isEmpty() ? 0
                    : points.get(points.size() - 1).timestampMs;
        }

        public long spanMs() { return lastMs() - firstMs(); }

        /** Limite inferior do eixo Y, com folga; nunca corta o mínimo. */
        public double axisMin() {
            if (isEmpty()) return 0;
            return min - pad();
        }

        /** Limite superior do eixo Y, com folga; nunca corta o máximo. */
        public double axisMax() {
            if (isEmpty()) return 1;
            return max + pad();
        }

        private double pad() {
            double range = max - min;
            if (range > 0) return range * 0.1;
            // Linha plana: folga proporcional ao valor, com piso.
            return Math.max(0.1, Math.abs(max) * 0.1);
        }
    }

    /** Série OBD2 de um PID; amostras sem esse PID são ignoradas. */
    public static Series fromObd(List<DataSnapshot> samples, int pid) {
        List<Point> points = new ArrayList<>();
        if (samples != null) {
            for (DataSnapshot sample : samples) {
                Double value = sample.values.get(pid);
                if (value != null && !value.isNaN()
                        && !value.isInfinite()) {
                    points.add(new Point(sample.timestampMs, value));
                }
            }
        }
        return new Series(points);
    }

    /**
     * Série V42 de um DID. As leituras V42 são guardadas formatadas
     * (ex.: "850 µs", "0,45 V"); estados em texto ("Malha fechada")
     * não viram número e ficam fora do gráfico.
     */
    public static Series fromV42(List<DataSnapshot> samples,
                                 List<Map<String, String>> v42Samples,
                                 String did) {
        List<Point> points = new ArrayList<>();
        if (samples != null && v42Samples != null) {
            int n = Math.min(samples.size(), v42Samples.size());
            for (int i = 0; i < n; i++) {
                Map<String, String> row = v42Samples.get(i);
                Double value = row == null ? null
                        : parseNumeric(row.get(did));
                if (value != null) {
                    points.add(new Point(
                            samples.get(i).timestampMs, value));
                }
            }
        }
        return new Series(points);
    }

    /**
     * Número de um texto formatado em pt-BR ("1.234,5 %", "-3,2 °C",
     * "12.345 mV"). Retorna null para texto sem número (estados).
     */
    public static Double parseNumeric(String text) {
        if (text == null) return null;
        String cleaned = text.trim()
                .replaceAll("[^0-9,.\\-]", " ").trim();
        if (cleaned.isEmpty()) return null;
        String token = cleaned.split("\\s+")[0];
        // Sinal só vale no início; hífen solto no meio invalida.
        if (token.indexOf('-', 1) >= 0) return null;
        try {
            if (token.contains(",")) {
                // pt-BR: ponto é milhar, vírgula é decimal.
                token = token.replace(".", "").replace(',', '.');
            } else if (token.matches("-?\\d{1,3}(\\.\\d{3})+")) {
                // "12.345" sem vírgula = milhar pt-BR.
                token = token.replace(".", "");
            }
            double value = Double.parseDouble(token);
            return Double.isNaN(value) || Double.isInfinite(value)
                    ? null : value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Duração curta pt-BR: "45 s", "3 min 20 s", "1 h 05 min". */
    public static String formatDuration(long ms) {
        long seconds = Math.max(0, ms) / 1000;
        if (seconds < 60) return seconds + " s";
        long minutes = seconds / 60;
        if (minutes < 60) {
            return String.format(Locale.forLanguageTag("pt-BR"),
                    "%d min %02d s", minutes, seconds % 60);
        }
        return String.format(Locale.forLanguageTag("pt-BR"),
                "%d h %02d min", minutes / 60, minutes % 60);
    }

    /** Valor com unidade em pt-BR, ou "—" sem valor. */
    public static String format(double value, int decimals, String unit) {
        if (Double.isNaN(value)) return "—";
        String text = String.format(Locale.forLanguageTag("pt-BR"),
                "%." + decimals + "f", value);
        return unit == null || unit.isEmpty() ? text : text + " " + unit;
    }
}
