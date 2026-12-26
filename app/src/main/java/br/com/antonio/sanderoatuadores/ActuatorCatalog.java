package br.com.antonio.sanderoatuadores;

/**
 * Atuadores do Sandero D4D. Teste real somente pelo plano V42
 * verificado; simulação não envia comando.
 */
public final class ActuatorCatalog {
    private ActuatorCatalog() {}

    /** Tipo de desenho animado de cada atuador. */
    public enum Kind { COIL, INJECTORS, THROTTLE, FAN, FUEL_PUMP, CANISTER }

    public static final class Actuator {
        public final Kind kind;
        public final String title;
        public final String subtitle;
        public final String workshopCode;
        public final String expected;
        public final String safety;
        public final String blockedReason;
        public final String guidedCheck;
        /** Etapas exibidas durante a simulação, uma por vez. */
        public final String[] steps;
        /** Itens de conferência. */
        public final String[] checklist;

        Actuator(Kind kind, String title, String subtitle, String workshopCode,
                 String expected, String safety, String blockedReason,
                 String guidedCheck, String[] steps, String[] checklist) {
            this.kind = kind;
            this.title = title;
            this.subtitle = subtitle;
            this.workshopCode = workshopCode;
            this.expected = expected;
            this.safety = safety;
            this.blockedReason = blockedReason;
            this.guidedCheck = guidedCheck;
            this.steps = steps;
            this.checklist = checklist;
        }
    }

    public static final Actuator[] ALL = {
        new Actuator(
            Kind.COIL,
            "Bobina de ignição",
            "Cilindros 1–4",
            "Sem teste direto",
            "Sem acionamento direto.",
            "Motor desligado. Não segurar cabo de vela.",
            "Teste direto indisponível.",
            "Falhas P0300–P0304, P0351, P0352. Resistência 1–4 e 2–3.",
            new String[]{
                "Pulso de ignição — cilindro 1",
                "Pulso de ignição — cilindro 2",
                "Pulso de ignição — cilindro 3",
                "Pulso de ignição — cilindro 4"
            },
            new String[]{
                "Sem falha P0351/P0352 gravada",
                "Resistência 1–4 ≈ 2–3",
                "Cabos de vela íntegros",
                "Marcha lenta estável"
            }
        ),
        new Actuator(
            Kind.INJECTORS,
            "Bicos injetores",
            "Bicos 1–4",
            "AC005–AC008",
            "Clique em cada bico.",
            "Sem vazamento de combustível.",
            "Teste real disponível.",
            "Falhas P0201–P0204. Comparar cliques.",
            new String[]{
                "Bico 1 — pulso e clique (AC005)",
                "Bico 2 — pulso e clique (AC006)",
                "Bico 3 — pulso e clique (AC007)",
                "Bico 4 — pulso e clique (AC008)"
            },
            new String[]{
                "Clique nos quatro bicos",
                "Sem falha P0201–P0204 gravada",
                "Sem vazamento na flauta",
                "Ajuste de combustível normal"
            }
        ),
        new Actuator(
            Kind.THROTTLE,
            "Borboleta",
            "Corpo motorizado",
            "AC027",
            "Borboleta abre e fecha.",
            "Pé fora do acelerador.",
            "Teste real disponível.",
            "Borboleta % sobe e volta sem saltos.",
            new String[]{
                "Borboleta fechando até o batente",
                "Borboleta abrindo devagar",
                "Borboleta abrindo rápido",
                "Borboleta voltando ao repouso"
            },
            new String[]{
                "Borboleta % sem saltos",
                "Retorno ao repouso",
                "Sem falha de borboleta/pedal",
                "Sem ruído anormal"
            }
        ),
        new Actuator(
            Kind.FAN,
            "Ventoinha",
            "Baixa e alta",
            "AC038 / AC039",
            "Giro em baixa e alta.",
            "Mãos e roupas longe da hélice.",
            "Teste real disponível.",
            "Temperatura de acionamento e desligamento.",
            new String[]{
                "Relé da velocidade baixa (AC038)",
                "Hélice girando em baixa",
                "Relé da velocidade alta (AC039)",
                "Hélice girando em alta"
            },
            new String[]{
                "Aciona com motor quente",
                "Desliga ao esfriar",
                "Aciona com ar-condicionado",
                "Sem ruído ou vibração anormal"
            }
        )        ,
        new Actuator(
            Kind.FUEL_PUMP,
            "Bomba de combustível",
            "Relé e bomba",
            "AC015",
            "Ruído da bomba no tanque.",
            "Sem vazamento. Não abrir a linha.",
            "Teste real disponível.",
            "Zumbido ao ligar a ignição. Falha P0230.",
            new String[]{
                "Relé da bomba acionando (AC015)",
                "Bomba girando no tanque",
                "Linha pressurizando até a flauta",
                "Relé desligando e pressão segurando"
            },
            new String[]{
                "Zumbido da bomba",
                "Sem falha P0230 gravada",
                "Sem vazamento",
                "Partida normal"
            }
        ),
        new Actuator(
            Kind.CANISTER,
            "Cânister",
            "Válvula de purga",
            "AC017",
            "Clique da válvula.",
            "Sem vazamento de combustível.",
            "Teste real disponível.",
            "Falhas P0443–P0445. Mangueiras íntegras.",
            new String[]{
                "Válvula de purga abrindo (AC017)",
                "Vapores indo para o coletor",
                "Válvula pulsando (clique)",
                "Válvula fechando"
            },
            new String[]{
                "Sem falha P0443/P0444/P0445 gravada",
                "Mangueiras íntegras",
                "Marcha lenta estável",
                "Sem pressão anormal no tanque"
            }
        )

    };
}
