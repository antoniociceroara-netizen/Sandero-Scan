package br.com.antonio.sanderoatuadores;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Dados em texto/JSON. Classe pura, testável na JVM.
 */
public final class ReportBuilder {
    private ReportBuilder() {}

    public static final class Data {
        public long generatedAtMs = System.currentTimeMillis();
        public String appVersion = "";
        public String adapterName = "";
        public String adapterId = "";
        public String protocol = "";
        public String connectorVoltage = "";
        public boolean connected;
        /** Valores ao vivo mais recentes por PID. */
        public Map<Integer, Double> liveValues;
        /** null = falhas ainda não lidas. */
        public List<String> confirmedDtcs;
        public List<String> pendingDtcs;
        public List<DataSnapshot> snapshots = new ArrayList<>();
        public List<DataSnapshot> recordingSamples = new ArrayList<>();
        public String recordingNote = "";
        /** Histórico de sessões de teste (simulação x real explícito). */
        public List<String> testHistory = new ArrayList<>();
        public String rawLog = "";
    }

    private static final Locale PT = Locale.forLanguageTag("pt-BR");

    public static String dateTime(long ms) {
        return new SimpleDateFormat("dd/MM/yyyy 'às' HH:mm:ss", PT)
                .format(new Date(ms));
    }

    private static String time(long ms) {
        return new SimpleDateFormat("HH:mm:ss", PT).format(new Date(ms));
    }

    // ================= Texto =================

    public static String buildText(Data d) {
        List<DiagnosticInterpreter.Alert> alerts = alertsOf(d);
        CylinderStatus.Result cyl =
                CylinderStatus.fromDtcs(d.confirmedDtcs, d.pendingDtcs);
        StringBuilder sb = new StringBuilder();
        sb.append("SANDERO ATUADORES\n");
        sb.append("Data: ").append(dateTime(d.generatedAtMs)).append("\n");
        sb.append("Carro: Sandero 2009/10 D4D V42\n");
        if (!d.appVersion.isEmpty()) {
            sb.append("Versão: ").append(d.appVersion).append("\n");
        }
        sb.append("Adaptador: ").append(orDash(d.adapterName));
        if (!d.adapterId.isEmpty()) sb.append(" (").append(d.adapterId).append(")");
        sb.append(d.connected ? " — conectado" : " — desconectado");
        sb.append("\n");
        sb.append("Protocolo: ").append(orDash(d.protocol)).append("\n");
        sb.append("Tensão no conector: ").append(orDash(d.connectorVoltage)).append("\n");

        sb.append("\nSENSORES\n");
        if (d.liveValues == null || d.liveValues.isEmpty()) {
            sb.append("Sem dados.\n");
        } else {
            appendValues(sb, d.liveValues);
        }

        sb.append("\nFALHAS\n");
        appendDtcs(sb, "Confirmadas", d.confirmedDtcs);
        appendDtcs(sb, "Pendentes", d.pendingDtcs);
        sb.append("Falhas não apagadas.\n");

        sb.append("\nCILINDROS\n");
        if (!cyl.hasData) {
            sb.append("Sem dados.\n");
        } else {
            for (int i = 0; i < 4; i++) {
                sb.append("Cilindro ").append(i + 1).append(": ")
                        .append(cyl.cylinders[i].label).append("\n");
            }
            if (cyl.genericMisfire) {
                sb.append("P0300 presente: falha múltipla/aleatória.\n");
            }
        }

        sb.append("\nALERTAS\n");
        for (DiagnosticInterpreter.Alert a : alerts) {
            sb.append(a.toText()).append("\n");
        }

        if (!d.snapshots.isEmpty()) {
            sb.append("\nCAPTURAS\n");
            for (DataSnapshot s : d.snapshots) {
                sb.append("[").append(time(s.timestampMs)).append("] ");
                if (!s.label.isEmpty()) sb.append(s.label).append(" — ");
                sb.append(compactValues(s)).append("\n");
            }
        }

        if (!d.recordingSamples.isEmpty() || !d.recordingNote.isEmpty()) {
            sb.append("\nGRAVAÇÃO\n");
            if (!d.recordingNote.isEmpty()) sb.append(d.recordingNote).append("\n");
            if (!d.recordingSamples.isEmpty()) {
                long first = d.recordingSamples.get(0).timestampMs;
                long last = d.recordingSamples
                        .get(d.recordingSamples.size() - 1).timestampMs;
                sb.append("Amostras: ").append(d.recordingSamples.size())
                        .append(" em ").append(Math.max(0, (last - first) / 1000))
                        .append(" s\n");
                appendStats(sb, d.recordingSamples);
                sb.append("Série:\n");
                for (DataSnapshot s : d.recordingSamples) {
                    sb.append(time(s.timestampMs)).append("; ")
                            .append(num(s.get(0x0C), 0)).append(" rpm; ")
                            .append(num(s.get(0x05), 0)).append(" °C; ")
                            .append(num(s.get(0x11), 1)).append(" %; ")
                            .append(num(s.get(0x0B), 0)).append(" kPa; ")
                            .append(num(s.get(0x06), 1)).append(" %; ")
                            .append(num(s.get(0x07), 1)).append(" %; ")
                            .append(num(s.get(0x14), 3)).append(" V\n");
                }
            }
        }

        sb.append("\nTESTES\n");
        if (d.testHistory.isEmpty()) {
            sb.append("Nenhum teste.\n");
        } else {
            for (String line : d.testHistory) sb.append("• ").append(line).append("\n");
        }

        sb.append("\nREGISTRO\n");
        String log = d.rawLog == null ? "" : d.rawLog.trim();
        if (log.isEmpty()) {
            sb.append("(vazio)\n");
        } else {
            int max = 12000;
            if (log.length() > max) {
                sb.append("(trecho final)\n");
                log = log.substring(log.length() - max);
            }
            sb.append(log).append("\n");
        }
        
        return sb.toString();
    }

    private static List<DiagnosticInterpreter.Alert> alertsOf(Data d) {
        return DiagnosticInterpreter.interpret(d.liveValues, d.confirmedDtcs,
                d.pendingDtcs, DataSnapshot.parseVoltage(d.connectorVoltage));
    }

    private static void appendValues(StringBuilder sb, Map<Integer, Double> values) {
        for (int pid : DataSnapshot.PIDS) {
            sb.append(DataSnapshot.label(pid)).append(": ")
                    .append(DataSnapshot.formatValue(pid, values.get(pid)))
                    .append("\n");
        }
    }

    private static String compactValues(DataSnapshot s) {
        StringBuilder sb = new StringBuilder();
        for (int pid : DataSnapshot.PIDS) {
            Double v = s.get(pid);
            if (v == null) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(DataSnapshot.label(pid)).append(" ")
                    .append(DataSnapshot.formatValue(pid, v));
        }
        if (!s.connectorVoltage.isEmpty()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append("tensão no conector ").append(s.connectorVoltage);
        }
        return sb.length() == 0 ? "sem valores" : sb.toString();
    }

    private static void appendDtcs(StringBuilder sb, String title,
                                   List<String> codes) {
        sb.append(title).append(": ");
        if (codes == null) {
            sb.append("não lidos\n");
            return;
        }
        if (codes.isEmpty()) {
            sb.append("nenhum retornado\n");
            return;
        }
        sb.append("\n");
        for (String code : codes) {
            sb.append("• ").append(code).append(" — ")
                    .append(ObdParser.describeDtc(code)).append("\n");
        }
    }

    private static void appendStats(StringBuilder sb, List<DataSnapshot> samples) {
        int[] pids = {0x0C, 0x05, 0x11, 0x0B, 0x06, 0x07, 0x14};
        for (int pid : pids) {
            double min = Double.MAX_VALUE, max = -Double.MAX_VALUE, sum = 0;
            int n = 0;
            for (DataSnapshot s : samples) {
                Double v = s.get(pid);
                if (v == null) continue;
                min = Math.min(min, v);
                max = Math.max(max, v);
                sum += v;
                n++;
            }
            if (n == 0) continue;
            sb.append(DataSnapshot.label(pid)).append(": mín ")
                    .append(DataSnapshot.formatValue(pid, min))
                    .append(", média ")
                    .append(DataSnapshot.formatValue(pid, sum / n))
                    .append(", máx ")
                    .append(DataSnapshot.formatValue(pid, max))
                    .append(" (").append(n).append(" amostras)\n");
        }
    }

    private static String num(Double value, int decimals) {
        if (value == null) return "—";
        return String.format(PT, "%." + decimals + "f", value);
    }

    private static String orDash(String s) {
        return s == null || s.trim().isEmpty() ? "—" : s.trim();
    }

    // ================= JSON =================

    public static String buildJson(Data d) {
        List<DiagnosticInterpreter.Alert> alerts = alertsOf(d);
        CylinderStatus.Result cyl =
                CylinderStatus.fromDtcs(d.confirmedDtcs, d.pendingDtcs);
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        field(sb, "relatorio", "sandero-scan", true);
        field(sb, "geradoEm", dateTime(d.generatedAtMs), true);
        field(sb, "carro", "Sandero 2009/10 D4D V42", true);
        field(sb, "aplicativoVersao", d.appVersion, true);
        field(sb, "adaptador", d.adapterName, true);
        field(sb, "adaptadorId", d.adapterId, true);
        sb.append("  \"conectado\": ").append(d.connected).append(",\n");
        field(sb, "protocolo", d.protocol, true);
        field(sb, "tensaoConector", d.connectorVoltage, true);

        sb.append("  \"dadosAoVivo\": ");
        appendValuesJson(sb, d.liveValues);
        sb.append(",\n");

        sb.append("  \"falhasConfirmadas\": ");
        appendDtcsJson(sb, d.confirmedDtcs);
        sb.append(",\n  \"falhasPendentes\": ");
        appendDtcsJson(sb, d.pendingDtcs);
        sb.append(",\n");

        sb.append("  \"cilindros\": {\"comDados\": ").append(cyl.hasData)
                .append(", \"falhaMultiplaP0300\": ").append(cyl.genericMisfire);
        for (int i = 0; i < 4; i++) {
            sb.append(", \"cilindro").append(i + 1).append("\": \"")
                    .append(escape(cyl.cylinders[i].label)).append("\"");
        }
        sb.append("},\n");

        sb.append("  \"interpretacaoLocal\": [");
        for (int i = 0; i < alerts.size(); i++) {
            DiagnosticInterpreter.Alert a = alerts.get(i);
            if (i > 0) sb.append(",");
            sb.append("\n    {\"nivel\": \"").append(escape(a.severity.label))
                    .append("\", \"titulo\": \"").append(escape(a.title))
                    .append("\", \"evidencia\": \"").append(escape(a.evidence))
                    .append("\", \"possivelCausa\": \"")
                    .append(escape(a.possibleCause))
                    .append("\", \"proximoTeste\": \"")
                    .append(escape(a.nextTest)).append("\"}");
        }
        sb.append(alerts.isEmpty() ? "],\n" : "\n  ],\n");

        sb.append("  \"fotosDosDados\": [");
        for (int i = 0; i < d.snapshots.size(); i++) {
            DataSnapshot s = d.snapshots.get(i);
            if (i > 0) sb.append(",");
            sb.append("\n    {\"hora\": \"").append(time(s.timestampMs))
                    .append("\", \"rotulo\": \"").append(escape(s.label))
                    .append("\", \"valores\": ");
            appendValuesJson(sb, s.values);
            sb.append("}");
        }
        sb.append(d.snapshots.isEmpty() ? "],\n" : "\n  ],\n");

        sb.append("  \"gravacao\": {\"nota\": \"")
                .append(escape(d.recordingNote)).append("\", \"amostras\": [");
        for (int i = 0; i < d.recordingSamples.size(); i++) {
            DataSnapshot s = d.recordingSamples.get(i);
            if (i > 0) sb.append(",");
            sb.append("\n    {\"hora\": \"").append(time(s.timestampMs))
                    .append("\", \"valores\": ");
            appendValuesJson(sb, s.values);
            sb.append("}");
        }
        sb.append(d.recordingSamples.isEmpty() ? "]},\n" : "\n  ]},\n");

        sb.append("  \"testesAtuadores\": [");
        for (int i = 0; i < d.testHistory.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append("\"").append(escape(d.testHistory.get(i))).append("\"");
        }
        sb.append("],\n");

        String log = d.rawLog == null ? "" : d.rawLog.trim();
        if (log.length() > 12000) log = log.substring(log.length() - 12000);
        field(sb, "registroTecnicoBruto", log, false);
        sb.append("}\n");
        return sb.toString();
    }

    private static void field(StringBuilder sb, String key, String value,
                              boolean comma) {
        sb.append("  \"").append(key).append("\": \"")
                .append(escape(value == null ? "" : value)).append("\"")
                .append(comma ? ",\n" : "\n");
    }

    private static void appendValuesJson(StringBuilder sb,
                                         Map<Integer, Double> values) {
        sb.append("{");
        boolean first = true;
        if (values != null) {
            for (int pid : DataSnapshot.PIDS) {
                Double v = values.get(pid);
                if (v == null) continue;
                if (!first) sb.append(", ");
                first = false;
                sb.append("\"").append(escape(DataSnapshot.label(pid)))
                        .append("\": {\"valor\": ")
                        .append(String.format(Locale.US, "%.3f", v))
                        .append(", \"unidade\": \"")
                        .append(escape(DataSnapshot.unit(pid))).append("\"}");
            }
        }
        sb.append("}");
    }

    private static void appendDtcsJson(StringBuilder sb, List<String> codes) {
        if (codes == null) {
            sb.append("null");
            return;
        }
        sb.append("[");
        for (int i = 0; i < codes.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append("{\"codigo\": \"").append(escape(codes.get(i)))
                    .append("\", \"descricao\": \"")
                    .append(escape(ObdParser.describeDtc(codes.get(i))))
                    .append("\"}");
        }
        sb.append("]");
    }

    static String escape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        out.append(String.format(Locale.US, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
            }
        }
        return out.toString();
    }
}
