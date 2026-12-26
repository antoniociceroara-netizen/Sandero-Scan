package br.com.antonio.sanderoatuadores;

/**
 * Sensores OBD2 do Sandero D4D. Classe pura, testável na JVM.
 */
public final class SensorCatalog {
    private SensorCatalog() {}

    public static final class Sensor {
        public final String name;
        /** PID OBD2 modo 01, ou -1 quando não há leitura ao vivo. */
        public final int pid;
        public final String observe;
        public final String symptom;
        /** Códigos de falha relacionados, para sinalizar no cartão. */
        public final String[] dtcs;

        Sensor(String name, int pid, String observe, String symptom,
               String[] dtcs) {
            this.name = name;
            this.pid = pid;
            this.observe = observe;
            this.symptom = symptom;
            this.dtcs = dtcs;
        }
    }

    public static final Sensor[] ALL = {
        new Sensor("Rotação / TDC", 0x0C,
                "Lenta quente: 700–850 rpm.",
                "P0335",
                new String[]{"P0335"}),
        new Sensor("MAP", 0x0B,
                "Desligado: 95–101 kPa. Lenta: menor.",
                "P0105",
                new String[]{"P0105"}),
        new Sensor("Temperatura do motor", 0x05,
                "Normal: 85–95 °C.",
                "P0115",
                new String[]{"P0115"}),
        new Sensor("Temperatura do ar", 0x0F,
                "Motor frio: próxima do ambiente.",
                "P0110",
                new String[]{"P0110"}),
        new Sensor("Borboleta", 0x11,
                "Sobe sem saltos.",
                "P0120",
                new String[]{"P0120"}),
        new Sensor("Pedal do acelerador", 0x49,
                "Acompanha a borboleta.",
                "P2120, P2125",
                new String[]{"P2120", "P2125"}),
        new Sensor("Sonda B1S1", 0x14,
                "Quente: 0,1–0,9 V, oscilando.",
                "P0130, P0135",
                new String[]{"P0130", "P0135"}),
        new Sensor("Sonda B1S2", 0x15,
                "Quente: 0,5–0,8 V, estável.",
                "P0136, P0141",
                new String[]{"P0136", "P0141"}),
        new Sensor("Velocidade", 0x0D,
                "Parado: 0 km/h.",
                "P0500",
                new String[]{"P0500"}),
        new Sensor("Tensão", 0x42,
                "Desligado: 12,4–12,7 V. Ligado: 13,8–14,4 V.",
                "P0560",
                new String[]{"P0560"}),
        new Sensor("Ajuste curto", 0x06,
                "Quente: próximo de 0%.",
                "P0170",
                new String[]{"P0170"}),
        new Sensor("Ajuste longo", 0x07,
                "Próximo de 0%.",
                "P0170",
                new String[]{"P0170"}),
        new Sensor("Avanço de ignição", 0x0E,
                "Sem saltos bruscos.",
                "—",
                new String[]{}),
        new Sensor("Carga do motor", 0x04,
                "Baixa em lenta.",
                "—",
                new String[]{}),
        new Sensor("Pedal E", 0x4A,
                "Acompanha o pedal D.",
                "P2125",
                new String[]{"P2125"}),
        new Sensor("Borboleta relativa", 0x45,
                "Sobe sem saltos.",
                "P0120",
                new String[]{"P0120"}),
        new Sensor("Borboleta comandada OBD2", 0x4C,
                "Comando da central.",
                "P0120",
                new String[]{"P0120"}),
        new Sensor("Pressão barométrica", 0x33,
                "Perto do MAP com motor desligado.",
                "P0105",
                new String[]{"P0105"}),
        new Sensor("Tempo desde partida", 0x1F,
                "Sobe com motor ligado.",
                "—",
                new String[]{}),
        new Sensor("Distância com luz de injeção", 0x21,
                "Zero sem luz acesa.",
                "—",
                new String[]{}),
        new Sensor("Nível de combustível", 0x2F,
                "Conforme o tanque.",
                "—",
                new String[]{})
    };
}
