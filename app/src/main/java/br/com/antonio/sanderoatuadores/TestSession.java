package br.com.antonio.sanderoatuadores;

/**
 * Maquina de estados de uma sessao de teste de atuador.
 *
 * SIMULACAO e animacao/checklist, sem comando ao carro. REAL so pode
 * ser criado com plano executavel de definicao DDT2000 importada e
 * verificada; sem isso, a construcao e recusada.
 *
 * Classe pura (sem Android) para ser testavel na JVM.
 */
public final class TestSession {

    public enum Mode {
        /** Animacao + checklist. Nenhum comando enviado ao carro. */
        SIMULATION,
        /** Teste real com plano DDT executavel verificado. */
        REAL
    }

    public enum State {
        IDLE("Pronto para começar"),
        PREPARING("Preparando"),
        WAITING_CONFIRMATION("Aguardando confirmação"),
        TESTING("Testando"),
        DONE("Concluído"),
        BLOCKED("Bloqueado"),
        ERROR("Erro");

        public final String label;
        State(String label) { this.label = label; }
    }

    private final Mode mode;
    private final int stepCount;
    private State state = State.IDLE;
    private double progress; // 0..1 apenas durante TESTING

    public TestSession(Mode mode, int stepCount) {
        this(mode, stepCount, false);
    }

    public TestSession(Mode mode, int stepCount,
                       boolean documentedDdtPlanExecutable) {
        if (mode == Mode.REAL && !documentedDdtPlanExecutable) {
            throw new IllegalStateException(
                    "Teste real bloqueado: plano sem definicao verificada.");
        }
        this.mode = mode;
        this.stepCount = Math.max(1, stepCount);
    }

    public Mode mode() { return mode; }
    public State state() { return state; }
    public double progress() { return progress; }
    public int stepCount() { return stepCount; }

    /** Etapa atual (0-based) derivada do progresso; -1 fora de TESTING. */
    public int currentStep() {
        if (state != State.TESTING) return -1;
        int step = (int) (progress * stepCount);
        return Math.min(stepCount - 1, Math.max(0, step));
    }

    public void prepare() {
        require(State.IDLE, State.DONE, State.BLOCKED, State.ERROR);
        progress = 0;
        state = State.PREPARING;
    }

    public void readyForConfirmation() {
        require(State.PREPARING);
        state = State.WAITING_CONFIRMATION;
    }

    public void confirmAndStart() {
        require(State.WAITING_CONFIRMATION);
        progress = 0;
        state = State.TESTING;
    }

    /** Avanca o progresso da fase de teste; conclui ao chegar em 1. */
    public void advanceTo(double newProgress) {
        require(State.TESTING);
        progress = Math.max(progress, Math.min(1.0, Math.max(0.0, newProgress)));
        if (progress >= 1.0) state = State.DONE;
    }

    public void cancel() {
        if (state == State.TESTING || state == State.PREPARING
                || state == State.WAITING_CONFIRMATION) {
            progress = 0;
            state = State.IDLE;
        }
    }

    public void block() { state = State.BLOCKED; }
    public void fail() { state = State.ERROR; }

    public boolean isRunning() {
        return state == State.PREPARING
                || state == State.WAITING_CONFIRMATION
                || state == State.TESTING;
    }

    private void require(State... allowed) {
        for (State s : allowed) if (state == s) return;
        throw new IllegalStateException(
                "Transicao invalida a partir de " + state);
    }
}
