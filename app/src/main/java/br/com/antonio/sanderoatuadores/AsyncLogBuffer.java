package br.com.antonio.sanderoatuadores;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Fila de log desacoplada da interface: quem comunica com o ELM327
 * apenas enfileira linhas; a tela drena em lote (throttle no
 * MainActivity) e mantem no maximo MAX_UI_LINES linhas (ring
 * buffer), sem redesenhar o texto inteiro a cada linha.
 */
public final class AsyncLogBuffer {
    public static final int MAX_UI_LINES = 400;
    public static final long FLUSH_INTERVAL_MS = 300L;

    /** Resultado de uma drenagem para a tela. */
    public static final class Drain {
        /** true: substituir o texto; false: apenas acrescentar. */
        public final boolean reset;
        public final String text;

        Drain(boolean reset, String text) {
            this.reset = reset;
            this.text = text;
        }
    }

    private final ConcurrentLinkedQueue<String> pending =
            new ConcurrentLinkedQueue<>();
    private final Deque<String> lines = new ArrayDeque<>(MAX_UI_LINES);
    private boolean uiPrimed;

    /** Nao bloqueia o loop Bluetooth/ELM327. */
    public void log(String line) {
        if (line == null || line.isEmpty()) return;
        for (String part : line.split("\\r?\\n", -1)) {
            pending.offer(part);
        }
    }

    /**
     * Move as linhas pendentes para o ring buffer. Se nada foi
     * descartado e a tela ja tem o texto anterior, devolve so o
     * acrescimo para append(); caso contrario devolve o texto
     * completo limitado as ultimas MAX_UI_LINES linhas.
     */
    public synchronized Drain drain() { return drainLocked(true); }

    private Drain drainLocked(boolean forUi) {
        StringBuilder appended = new StringBuilder();
        boolean trimmed = false;
        String line;
        while ((line = pending.poll()) != null) {
            lines.addLast(line);
            appended.append(line).append('\n');
            while (lines.size() > MAX_UI_LINES) {
                lines.removeFirst();
                trimmed = true;
            }
        }
        if (appended.length() == 0) {
            return new Drain(!uiPrimed, uiPrimed ? "" : snapshotLocked());
        }
        if (trimmed || !uiPrimed) {
            if (forUi) uiPrimed = true;
            return new Drain(true, snapshotLocked());
        }
        return new Drain(false, appended.toString());
    }

    /** Texto completo atual (copiar/compartilhar), ja drenado. */
    public synchronized String snapshot() {
        drainLocked(false);
        return snapshotLocked();
    }

    public synchronized void clear() {
        pending.clear();
        lines.clear();
        uiPrimed = false;
    }

    public synchronized int lineCount() {
        return lines.size() + pending.size();
    }

    private String snapshotLocked() {
        StringBuilder out = new StringBuilder();
        for (String line : lines) out.append(line).append('\n');
        return out.toString();
    }
}
