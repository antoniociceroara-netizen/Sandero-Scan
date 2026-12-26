package br.com.antonio.sanderoatuadores;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Registro manual de quilometragem. Não acessa painel nem EEPROM. */
public final class MileageLog {
    private MileageLog() {}

    public static final class Record {
        public final long id;
        public final String date;
        public final double distanceKm;
        public final String note;
        public Record(long id, String date, double distanceKm, String note) {
            this.id = id;
            this.date = date == null ? "" : date.trim();
            this.distanceKm = distanceKm;
            this.note = note == null ? "" : note.trim();
        }
    }

    public static double total(double initialKm, List<Record> records) {
        double sum = initialKm;
        for (Record record : records) sum += record.distanceKm;
        return sum;
    }

    public static double accumulated(List<Record> records) {
        double sum = 0;
        for (Record record : records) sum += record.distanceKm;
        return sum;
    }

    public static String encode(List<Record> records) {
        StringBuilder out = new StringBuilder();
        for (Record record : records) {
            if (out.length() > 0) out.append('\n');
            out.append(record.id).append('\t')
                    .append(escape(record.date)).append('\t')
                    .append(String.format(Locale.US, "%.3f",
                            record.distanceKm)).append('\t')
                    .append(escape(record.note));
        }
        return out.toString();
    }

    public static List<Record> decode(String encoded) {
        List<Record> records = new ArrayList<>();
        if (encoded == null || encoded.trim().isEmpty()) return records;
        for (String line : encoded.split("\\n")) {
            String[] parts = line.split("\\t", -1);
            if (parts.length < 4) continue;
            try {
                records.add(new Record(Long.parseLong(parts[0]),
                        unescape(parts[1]), Double.parseDouble(parts[2]),
                        unescape(parts[3])));
            } catch (NumberFormatException ignored) {}
        }
        return records;
    }

    /** Linhas: data;distância;observação ou distância;observação. */
    public static List<Record> parseImport(String text, String today,
                                           long firstId) {
        List<Record> records = new ArrayList<>();
        if (text == null) return records;
        String start = text.trim();
        if (start.startsWith("data;distancia_km;observacao;total_estimado_km")) {
            return parseCsv(start, firstId);
        }
        long id = firstId;
        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.toLowerCase(Locale.US)
                    .startsWith("data;")) continue;
            String[] parts = line.split(";", -1);
            try {
                if (parts.length >= 2 && isDate(parts[0].trim())) {
                    double distance = parseKm(parts[1]);
                    String note = parts.length >= 3
                            ? joinFrom(parts, 2) : "";
                    if (distance > 0) records.add(new Record(id++,
                            parts[0].trim(), distance, note));
                } else {
                    double distance = parseKm(parts[0]);
                    String note = parts.length >= 2
                            ? joinFrom(parts, 1) : "";
                    if (distance > 0) records.add(new Record(id++,
                            today, distance, note));
                }
            } catch (NumberFormatException ignored) {}
        }
        return records;
    }

    public static String csv(double initialKm, List<Record> records) {
        StringBuilder out = new StringBuilder();
        out.append("data;distancia_km;observacao;total_estimado_km\n");
        double running = initialKm;
        for (Record record : records) {
            running += record.distanceKm;
            out.append(csvField(record.date)).append(';')
                    .append(formatKm(record.distanceKm)).append(';')
                    .append(csvField(record.note)).append(';')
                    .append(formatKm(running)).append('\n');
        }
        return out.toString();
    }

    public static String text(double initialKm, List<Record> records) {
        StringBuilder out = new StringBuilder();
        out.append("Quilometragem — registro manual\n");
        out.append("Hodômetro inicial: ")
                .append(formatKm(initialKm)).append(" km\n");
        out.append("Distância acumulada: ")
                .append(formatKm(accumulated(records))).append(" km\n");
        out.append("Total estimado: ")
                .append(formatKm(total(initialKm, records)))
                .append(" km\n\nHistórico\n");
        for (Record record : records) {
            out.append(record.date).append(" • ")
                    .append(formatKm(record.distanceKm)).append(" km");
            if (!record.note.isEmpty()) {
                out.append(" • ").append(record.note);
            }
            out.append('\n');
        }
        return out.toString();
    }

    public static String formatKm(double value) {
        return String.format(Locale.US, "%.1f", value);
    }

    public static double parseKm(String value) {
        double km = Double.parseDouble(value.trim().replace(',', '.'));
        if (Double.isNaN(km) || Double.isInfinite(km)) {
            throw new NumberFormatException("valor nao finito");
        }
        return km;
    }

    private static boolean isDate(String value) {
        return value.matches("\\d{4}-\\d{2}-\\d{2}");
    }

    private static String joinFrom(String[] parts, int start) {
        StringBuilder out = new StringBuilder();
        for (int i = start; i < parts.length; i++) {
            if (i > start) out.append(';');
            out.append(parts[i].trim());
        }
        return out.toString();
    }

    private static String csvField(String value) {
        if (value.contains(";") || value.contains("\"")
                || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\")
                .replace("\t", "\\t").replace("\n", "\\n");
    }

    private static String unescape(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                c = next == 'n' ? '\n' : next == 't' ? '\t' : next;
            }
            out.append(c);
        }
        return out.toString();
    }

    /** Le o CSV gerado por csv(): aceita aspas e ignora a coluna de total. */
    private static List<Record> parseCsv(String text, long firstId) {
        List<Record> records = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        String all = text + "\n";
        for (int i = 0; i < all.length(); i++) {
            char c = all.charAt(i);
            if (quoted) {
                if (c != '"') field.append(c);
                else if (all.charAt(i + 1) == '"') field.append(all.charAt(++i));
                else quoted = false;
            } else if (c == '"' && field.length() == 0) {
                quoted = true;
            } else if (c == ';') {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == '\n') {
                row.add(field.toString().trim());
                field.setLength(0);
                if (row.size() == 4 && isDate(row.get(0).trim())) {
                    try {
                        double km = parseKm(row.get(1));
                        if (km > 0) records.add(new Record(firstId++,
                                row.get(0), km, row.get(2)));
                    } catch (NumberFormatException ignored) {}
                }
                row.clear();
            } else if (c != '\r') {
                field.append(c);
            }
        }
        return records;
    }
}
