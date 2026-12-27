package br.com.antonio.sanderoatuadores;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Regras locais de triagem. Classe pura, testável na JVM.
 */
public final class DiagnosticInterpreter {
    private DiagnosticInterpreter() {}

    public enum Severity {
        INFO("Info"),
        WARN("Atenção"),
        CRITICAL("Importante");

        public final String label;
        Severity(String label) { this.label = label; }
    }

    public static final class Alert {
        public final Severity severity;
        public final String title;
        public final String evidence;
        public final String possibleCause;
        public final String nextTest;

        Alert(Severity severity, String title, String evidence,
              String possibleCause, String nextTest) {
            this.severity = severity;
            this.title = title;
            this.evidence = evidence;
            this.possibleCause = possibleCause;
            this.nextTest = nextTest;
        }

        public String toText() {
            return "[" + severity.label + "] " + title
                    + "\nValor: " + evidence
                    + "\nCausa provável: " + possibleCause
                    + "\nVerificar: " + nextTest;
        }
    }

    /**
     * @param values          valores ao vivo por PID (pode vir vazio)
     * @param confirmedDtcs   códigos modo 03, ou null se não leu
     * @param pendingDtcs     códigos modo 07, ou null se não leu
     * @param connectorVolts  tensão no conector (ATRV), ou null
     */
    public static List<Alert> interpret(Map<Integer, Double> values,
                                        List<String> confirmedDtcs,
                                        List<String> pendingDtcs,
                                        Double connectorVolts) {
        List<Alert> alerts = new ArrayList<>();
        if (values == null) values = java.util.Collections.emptyMap();

        Double rpm = values.get(0x0C);
        Double speed = values.get(0x0D);
        Double coolant = values.get(0x05);
        Double intake = values.get(0x0F);
        Double throttle = values.get(0x11);
        Double load = values.get(0x04);
        Double map = values.get(0x0B);
        Double stft = values.get(0x06);
        Double ltft = values.get(0x07);
        Double lambda = values.get(0x14);
        Double moduleVolts = values.get(0x42);
        Double volts = connectorVolts != null ? connectorVolts : moduleVolts;
        boolean engineOn = rpm != null && rpm > 300;

        // ---- Falta de dados: dizer, não chutar ----
        if (values.isEmpty() && confirmedDtcs == null && pendingDtcs == null) {
            alerts.add(new Alert(Severity.INFO,
                    "Sem dados",
                    "Dados e falhas não lidos.",
                    "Sem conexão/leitura.",
                    "Conectar e ler dados/falhas."));
            return alerts;
        }
        if (confirmedDtcs == null && pendingDtcs == null) {
            alerts.add(new Alert(Severity.INFO,
                    "Falhas não lidas",
                    "Códigos não lidos.",
                    "Leitura pendente.",
                    "Ler falhas."));
        }

        // ---- Temperatura do motor ----
        if (coolant != null) {
            if (coolant >= 110) {
                alerts.add(new Alert(Severity.CRITICAL,
                        "Temperatura muito alta",
                        "Temp. do motor em " + fmt(coolant, 0) + " °C.",
                        "Ventoinha, nível, termostática ou sensor.",
                        "Desligar se subir. Nível e ventoinha."));
            } else if (coolant >= 105) {
                alerts.add(new Alert(Severity.WARN,
                        "Temperatura alta",
                        "Temp. do motor em " + fmt(coolant, 0) + " °C.",
                        "Ventoinha, radiador ou termostática.",
                        "Ventoinha e queda da temperatura."));
            } else if (engineOn && coolant <= 65) {
                alerts.add(new Alert(Severity.WARN,
                        "Temperatura baixa",
                        fmt(coolant, 0) + " °C a " + fmt(rpm, 0) + " rpm.",
                        "Termostática aberta ou sensor baixo.",
                        "Após 10–15 min: mangueira superior."));
            }
        }
        if (has(confirmedDtcs, "P0115") || has(pendingDtcs, "P0115")) {
            alerts.add(new Alert(Severity.WARN,
                    "Sensor de temperatura",
                    "P0115 presente (" + where(confirmedDtcs, pendingDtcs, "P0115") + ").",
                    "Sensor, conector ou fiação.",
                    "Conector; comparar com temperatura do ar."));
        }
        if (coolant != null && intake != null && !engineOn
                && Math.abs(coolant - intake) >= 25) {
            alerts.add(new Alert(Severity.INFO,
                    "Temperaturas divergentes",
                    "Motor " + fmt(coolant, 0) + " °C; ar "
                            + fmt(intake, 0) + " °C.",
                    "Motor quente ou sensor incorreto.",
                    "Repetir com motor frio."));
        }

        // ---- Tensão ----
        if (volts != null) {
            String src = connectorVolts != null
                    ? "no conector" : "do módulo";
            if (volts > 15.2) {
                alerts.add(new Alert(Severity.CRITICAL,
                        "Tensão alta",
                        "Tensão " + src + " em " + fmt(volts, 2) + " V.",
                        "Alternador ou aterramento.",
                        "Multímetro na bateria; limite ~14,8 V."));
            } else if (engineOn && volts < 13.0) {
                alerts.add(new Alert(Severity.WARN,
                        "Tensão baixa",
                        "Tensão " + src + " em " + fmt(volts, 2) + " V a "
                                + fmt(rpm, 0) + " rpm.",
                        "Alternador, correia, bateria ou cabo.",
                        "Bateria com motor/faróis ligados: 13,8–14,4 V."));
            } else if (!engineOn && volts < 11.8) {
                alerts.add(new Alert(Severity.WARN,
                        "Bateria baixa",
                        "Tensão " + src + " em " + fmt(volts, 2)
                                + " V com o motor desligado.",
                        "Bateria ou consumo parasita.",
                        "Testar bateria; normal 12,4–12,7 V."));
            }
        }
        if (has(confirmedDtcs, "P0560") || has(pendingDtcs, "P0560")) {
            alerts.add(new Alert(Severity.WARN,
                    "Tensão do sistema",
                    "P0560 presente (" + where(confirmedDtcs, pendingDtcs, "P0560") + ").",
                    "Bateria, alternador ou alimentação.",
                    "Bateria e alternador."));
        }

        // ---- Cilindros / ignição / injetores ----
        CylinderStatus.Result cyl =
                CylinderStatus.fromDtcs(confirmedDtcs, pendingDtcs);
        if (cyl.hasData) {
            for (int i = 0; i < 4; i++) {
                if (cyl.cylinders[i] == CylinderStatus.State.CONFIRMED
                        || cyl.cylinders[i] == CylinderStatus.State.PENDING) {
                    boolean confirmed =
                            cyl.cylinders[i] == CylinderStatus.State.CONFIRMED;
                    alerts.add(new Alert(
                            confirmed ? Severity.CRITICAL : Severity.WARN,
                            "Cilindro " + (i + 1)
                                    + (confirmed ? " — falha" : " — pendente"),
                            "P030" + (i + 1) + ". Cilindro 1: lado do câmbio.",
                            "Vela, cabo, bobina, bico ou compressão.",
                            "Trocar vela/cabo; clique do bico " + (i + 1) + "."));
                }
            }
            if (cyl.genericMisfire) {
                alerts.add(new Alert(Severity.WARN,
                        "Falha múltipla",
                        "P0300.",
                        "Bobina, combustível, ar falso ou mistura.",
                        "Ajustes, temperatura, bobina e pressão."));
            }
        }
        for (int i = 1; i <= 4; i++) {
            String code = "P020" + i;
            if (has(confirmedDtcs, code) || has(pendingDtcs, code)) {
                alerts.add(new Alert(Severity.WARN,
                        "Bico " + i,
                        code + " presente (" + where(confirmedDtcs, pendingDtcs, code) + ").",
                        "Bico, conector ou fiação.",
                        "Clique, conector e resistência."));
            }
        }
        for (String code : new String[]{"P0351", "P0352"}) {
            if (has(confirmedDtcs, code) || has(pendingDtcs, code)) {
                alerts.add(new Alert(Severity.WARN,
                        "Bobina",
                        code + " presente (" + where(confirmedDtcs, pendingDtcs, code) + ").",
                        "Bobina, conector ou fiação.",
                        "Conector; resistência 1–4 e 2–3."));
            }
        }

        if (has(confirmedDtcs, "P0230") || has(pendingDtcs, "P0230")) {
            alerts.add(new Alert(Severity.WARN,
                    "Relé da bomba",
                    "P0230 presente (" + where(confirmedDtcs, pendingDtcs, "P0230") + ").",
                    "Relé, fusível, fiação ou bomba.",
                    "Zumbido, fusível e relé."));
        }
        for (String code : new String[]{"P0443", "P0444", "P0445"}) {
            if (has(confirmedDtcs, code) || has(pendingDtcs, code)) {
                alerts.add(new Alert(Severity.WARN,
                        "Cânister",
                        code + " presente (" + where(confirmedDtcs, pendingDtcs, code) + ").",
                        "Válvula, conector ou mangueiras.",
                        "Mangueiras e conector."));
            }
        }

        // ---- Sensor de velocidade ----
        if (has(confirmedDtcs, "P0500") || has(pendingDtcs, "P0500")) {
            alerts.add(new Alert(Severity.WARN,
                    "Sensor de velocidade",
                    "P0500 presente (" + where(confirmedDtcs, pendingDtcs, "P0500")
                            + "). Velocidade lida agora: "
                            + (speed == null ? "sem resposta" : fmt(speed, 0) + " km/h") + ".",
                    "Sensor, engrenagem, conector ou fiação.",
                    "Conector, fiação e engrenagem do câmbio."));
        } else if (speed != null && speed == 0 && rpm != null && rpm > 2500) {
            alerts.add(new Alert(Severity.INFO,
                    "Velocidade zero",
                    "Velocidade 0 km/h a " + fmt(rpm, 0) + " rpm.",
                    "Normal parado; anormal em movimento.",
                    "Velocidade em movimento."));
        }

        // ---- Ajustes de combustível ----
        if (stft != null || ltft != null) {
            double st = stft == null ? 0 : stft;
            double lt = ltft == null ? 0 : ltft;
            double total = st + lt;
            String trimEvidence = "Curto " + fmtSigned(st)
                    + "%, longo " + fmtSigned(lt)
                    + "% (soma " + fmtSigned(total) + "%). "
                    + fuelTrimContext(rpm, volts, coolant);
            String repeatHotIdle = "Repetir com o motor quente "
                    + "em marcha lenta.";
            if (Math.abs(total) >= 25 || Math.abs(lt) >= 20) {
                alerts.add(new Alert(Severity.CRITICAL,
                        "Ajuste muito desviado",
                        trimEvidence,
                        total > 0
                                ? "Ar falso, pressão baixa, bico ou sonda."
                                : "Bico vazando, pressão alta ou sonda.",
                        repeatHotIdle + " Vácuo, pressão e sonda."));
            } else if (Math.abs(total) >= 12 || Math.abs(lt) >= 10) {
                alerts.add(new Alert(Severity.WARN,
                        "Ajuste desviado",
                        trimEvidence,
                        total > 0
                                ? "Mistura pobre compensada."
                                : "Mistura rica compensada.",
                        repeatHotIdle));
            }
        }
        if (has(confirmedDtcs, "P0170") || has(pendingDtcs, "P0170")) {
            alerts.add(new Alert(Severity.WARN,
                    "Ajuste fora da faixa",
                    "P0170 presente (" + where(confirmedDtcs, pendingDtcs, "P0170") + ").",
                    "Mistura fora da correção.",
                    "Ajustes e sonda."));
        }

        // ---- Borboleta x MAP x carga ----
        if (throttle != null && map != null && engineOn) {
            if (throttle <= 6 && map >= 75 && rpm < 1300
                        && coolant != null && coolant >= 75) {
                alerts.add(new Alert(Severity.WARN,
                        "MAP alto",
                        "Borboleta " + fmt(throttle, 1) + "%; MAP "
                                + fmt(map, 0) + " kPa.",
                        "Ar falso ou MAP alto.",
                        "Mangueiras; MAP desligado 95–101 kPa."));
            } else if (throttle >= 35 && map <= 35 && rpm > 1500) {
                alerts.add(new Alert(Severity.WARN,
                        "MAP baixo",
                        "Borboleta " + fmt(throttle, 1) + "%, MAP " + fmt(map, 0)
                                + " kPa a " + fmt(rpm, 0) + " rpm.",
                        "MAP obstruído ou borboleta incorreta.",
                        "Tomada do MAP; borboleta x rotação."));
            }
        }
        if (throttle != null && load != null && engineOn
                && throttle <= 6 && load >= 60 && rpm < 1300) {
            alerts.add(new Alert(Severity.INFO,
                    "Carga alta",
                    "Carga " + fmt(load, 1) + "% com borboleta " + fmt(throttle, 1)
                            + "% a " + fmt(rpm, 0) + " rpm.",
                    "Cilindro, ar-condicionado, direção ou mistura.",
                    "Repetir sem ar-condicionado/direção."));
        }
        if (has(confirmedDtcs, "P0120") || has(pendingDtcs, "P0120")
                || has(confirmedDtcs, "P0105") || has(pendingDtcs, "P0105")) {
            alerts.add(new Alert(Severity.WARN,
                    "Borboleta/MAP",
                    "P0120 ou P0105.",
                    "Sensor, conector ou fiação.",
                    "Conectores; borboleta % e MAP."));
        }

        // ---- Sonda lambda (foto única: só extremos) ----
        if (lambda != null && engineOn && coolant != null && coolant >= 75) {
            if (lambda <= 0.05 || lambda >= 1.05) {
                alerts.add(new Alert(Severity.INFO,
                        "Sonda em extremo",
                        "B1S1: " + fmt(lambda, 3) + " V.",
                        "Instante do ciclo, sonda ou mistura.",
                        "Oscilação 0,1–0,9 V em lenta."));
            }
        }

        // ---- Marcha lenta ----
        if (engineOn && speed != null && speed == 0
                && coolant != null && coolant >= 75) {
            if (rpm > 1150) {
                alerts.add(new Alert(Severity.INFO,
                        "Marcha lenta alta",
                        "Rotação " + fmt(rpm, 0) + " rpm parado, motor a "
                                + fmt(coolant, 0) + " °C.",
                        "Ar falso ou borboleta suja.",
                        "Mangueiras e borboleta."));
            } else if (rpm < 600) {
                alerts.add(new Alert(Severity.WARN,
                        "Marcha lenta baixa",
                        "Rotação " + fmt(rpm, 0) + " rpm parado, motor a "
                                + fmt(coolant, 0) + " °C.",
                        "Cilindro, borboleta ou mistura.",
                        "Códigos e ajustes."));
            }
        }

        if (alerts.isEmpty()) {
            alerts.add(new Alert(Severity.INFO,
                    "Sem alerta",
                    "Valores dentro das regras.",
                    "Defeito intermitente não descartado.",
                    "Gravar durante o sintoma."));
        }
        return alerts;
    }

    /** RPM, tensão e temperatura junto do ajuste (item 9). */
    private static String fuelTrimContext(Double rpm, Double volts,
                                          Double coolant) {
        return "RPM " + (rpm == null ? "sem dados" : fmt(rpm, 0))
                + " • Tensão " + (volts == null ? "sem dados"
                        : fmt(volts, 2) + " V")
                + " • Temperatura " + (coolant == null ? "sem dados"
                        : fmt(coolant, 0) + " °C") + ".";
    }

    private static boolean has(List<String> codes, String wanted) {
        if (codes == null) return false;
        for (String c : codes) if (wanted.equalsIgnoreCase(c)) return true;
        return false;
    }

    private static String where(List<String> confirmed, List<String> pending,
                                String code) {
        boolean c = has(confirmed, code);
        boolean p = has(pending, code);
        if (c && p) return "confirmado e pendente";
        return c ? "confirmado" : "pendente";
    }

    private static String fmt(double value, int decimals) {
        return String.format(Locale.forLanguageTag("pt-BR"),
                "%." + decimals + "f", value);
    }

    private static String fmtSigned(double value) {
        return String.format(Locale.forLanguageTag("pt-BR"), "%+.1f", value);
    }
}
