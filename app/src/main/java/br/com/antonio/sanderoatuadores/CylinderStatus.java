package br.com.antonio.sanderoatuadores;

import java.util.List;

/**
 * Estado por cilindro derivado SOMENTE do que o OBD2 padrão entrega:
 * códigos P0300 (falha genérica/múltipla) e P0301–P0304 (por cilindro),
 * confirmados (modo 03) e pendentes (modo 07).
 *
 * O D4D não tem sensor físico por cilindro; quem detecta a falha é a
 * central, pela variação de rotação do virabrequim (sensor TDC). Sem
 * leitura de falhas feita, o estado é "sem dados" — nunca "OK" chutado.
 *
 * Classe pura (sem Android) para ser testável na JVM.
 */
public final class CylinderStatus {
    private CylinderStatus() {}

    public enum State {
        NO_DATA("Sem dados"),
        OK("Sem falha"),
        PENDING("Falha pendente"),
        CONFIRMED("Falha confirmada");

        public final String label;
        State(String label) { this.label = label; }
    }

    public static final class Result {
        /** Estado de cada cilindro, índice 0 = cilindro 1. */
        public final State[] cylinders;
        /** P0300 presente (falha múltipla/aleatória, sem cilindro isolado). */
        public final boolean genericMisfire;
        /** Já houve leitura de falhas nesta sessão. */
        public final boolean hasData;

        Result(State[] cylinders, boolean genericMisfire, boolean hasData) {
            this.cylinders = cylinders;
            this.genericMisfire = genericMisfire;
            this.hasData = hasData;
        }
    }

    /**
     * @param confirmed códigos do modo 03, ou null se ainda não leu
     * @param pending   códigos do modo 07, ou null se ainda não leu
     */
    public static Result fromDtcs(List<String> confirmed, List<String> pending) {
        State[] states = new State[4];
        if (confirmed == null && pending == null) {
            for (int i = 0; i < 4; i++) states[i] = State.NO_DATA;
            return new Result(states, false, false);
        }
        boolean generic = contains(confirmed, "P0300") || contains(pending, "P0300");
        for (int i = 0; i < 4; i++) {
            String code = "P030" + (i + 1);
            if (contains(confirmed, code)) states[i] = State.CONFIRMED;
            else if (contains(pending, code)) states[i] = State.PENDING;
            else states[i] = State.OK;
        }
        return new Result(states, generic, true);
    }

    private static boolean contains(List<String> codes, String wanted) {
        if (codes == null) return false;
        for (String code : codes) {
            if (wanted.equalsIgnoreCase(code)) return true;
        }
        return false;
    }
}
