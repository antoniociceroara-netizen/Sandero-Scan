package br.com.antonio.sanderoatuadores;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * Desenho animado de cada atuador, feito só com Canvas (sem imagens).
 *
 * A animação representa a SIMULAÇÃO VISUAL do teste. Ela nunca deve ser
 * lida como "a peça do carro foi acionada": quem controla isso é a tela,
 * que rotula a simulação e mantém o acionamento real bloqueado enquanto
 * não houver comando Renault/V42 documentado.
 */
public final class ActuatorVisualView extends View {

    // Paleta automotiva escura, compartilhada com a tela principal.
    static final int BG = Color.rgb(13, 17, 23);
    static final int PANEL = Color.rgb(24, 32, 44);
    static final int PANEL_LIGHT = Color.rgb(38, 50, 68);
    static final int STROKE = Color.rgb(90, 112, 140);
    static final int TEXT = Color.rgb(232, 238, 245);
    static final int MUTED = Color.rgb(148, 163, 184);
    static final int ACCENT = Color.rgb(56, 189, 248);   // azul elétrico
    static final int AMBER = Color.rgb(251, 191, 36);    // faísca/alerta
    static final int GREEN = Color.rgb(74, 222, 128);
    static final int RED = Color.rgb(248, 113, 113);
    static final int FUEL = Color.rgb(45, 212, 191);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ActuatorCatalog.Kind kind = ActuatorCatalog.Kind.COIL;
    private TestSession.State state = TestSession.State.IDLE;
    private int activeIndex = -1;      // cilindro/bico/etapa em destaque
    private float intensity = 0.35f;   // 0..1 força da animação
    private boolean running;
    private long startMs = SystemClock.uptimeMillis();
    private float fanAngle;
    private long lastFrameMs;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            invalidate();
            postDelayed(this, 16);
        }
    };

    public ActuatorVisualView(Context context) {
        super(context);
        setBackgroundColor(Color.TRANSPARENT);
    }

    public void setKind(ActuatorCatalog.Kind kind) {
        this.kind = kind;
        invalidate();
    }

    public void setState(TestSession.State state) {
        this.state = state;
        invalidate();
    }

    public void setActiveIndex(int index) {
        this.activeIndex = index;
    }

    public void setIntensity(float value) {
        this.intensity = Math.max(0f, Math.min(1f, value));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        lastFrameMs = SystemClock.uptimeMillis();
        post(ticker);
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightSpec)
                : Math.round(width * 0.72f);
        setMeasuredDimension(width, height);
    }

    private float phase(float cyclesPerSecond) {
        float t = (SystemClock.uptimeMillis() - startMs) / 1000f;
        float speed = state == TestSession.State.TESTING ? 1f : 0.35f;
        return (t * cyclesPerSecond * speed) % 1f;
    }

    private boolean active() {
        return state == TestSession.State.TESTING
                || state == TestSession.State.PREPARING;
    }

    private int dim(int color, float factor) {
        return Color.argb(
                Math.round(Color.alpha(color) * factor),
                Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        drawBackdrop(canvas, w, h);
        switch (kind) {
            case COIL: drawCoil(canvas, w, h); break;
            case INJECTORS: drawInjectors(canvas, w, h); break;
            case THROTTLE: drawThrottle(canvas, w, h); break;
            case FAN: drawFan(canvas, w, h); break;
            case FUEL_PUMP: drawFuelPump(canvas, w, h); break;
            case CANISTER: drawCanister(canvas, w, h); break;
        }
        drawStateOverlay(canvas, w, h);
    }

    private void drawBackdrop(Canvas c, float w, float h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL);
        c.drawRoundRect(new RectF(0, 0, w, h), 28, 28, paint);
        // Grade de pontos sutil, clima de painel de diagnóstico.
        paint.setColor(Color.argb(36, 148, 163, 184));
        float step = w / 14f;
        for (float x = step; x < w; x += step) {
            for (float y = step; y < h; y += step) {
                c.drawCircle(x, y, 2.2f, paint);
            }
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(dim(STROKE, 0.55f));
        c.drawRoundRect(new RectF(1, 1, w - 1, h - 1), 28, 28, paint);
    }

    private void drawStateOverlay(Canvas c, float w, float h) {
        if (state == TestSession.State.DONE) {
            float cx = w - 44, cy = 44, r = 26;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(225, 22, 101, 52));
            c.drawCircle(cx, cy, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(6f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(GREEN);
            Path check = new Path();
            check.moveTo(cx - 12, cy);
            check.lineTo(cx - 3, cy + 10);
            check.lineTo(cx + 13, cy - 11);
            c.drawPath(check, paint);
        } else if (state == TestSession.State.BLOCKED
                || state == TestSession.State.ERROR) {
            float cx = w - 44, cy = 44;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(225, 69, 26, 3));
            c.drawCircle(cx, cy, 26, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5f);
            paint.setColor(state == TestSession.State.ERROR ? RED : AMBER);
            c.drawRect(cx - 10, cy - 2, cx + 10, cy + 13, paint);
            c.drawArc(new RectF(cx - 8, cy - 16, cx + 8, cy + 2),
                    180, 180, false, paint);
        }
    }

    // ---------- Bobina: módulo quádruplo, cabos e faísca ----------

    private void drawCoil(Canvas c, float w, float h) {
        float bodyW = w * 0.46f, bodyH = h * 0.30f;
        float bx = (w - bodyW) / 2f, by = h * 0.16f;
        // Corpo da bobina
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawRoundRect(new RectF(bx, by, bx + bodyW, by + bodyH), 22, 22, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(STROKE);
        c.drawRoundRect(new RectF(bx, by, bx + bodyW, by + bodyH), 22, 22, paint);
        label(c, "BOBINA", w / 2f, by + bodyH / 2f + 7, 30f, MUTED, true);
        // Conector
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(STROKE);
        c.drawRoundRect(new RectF(bx + bodyW * 0.42f, by - h * 0.055f,
                bx + bodyW * 0.58f, by + 4), 8, 8, paint);

        float plugY = h * 0.80f;
        for (int i = 0; i < 4; i++) {
            float towerX = bx + bodyW * (0.16f + 0.227f * i);
            float plugX = w * (0.16f + 0.227f * i);
            boolean on = isHighlighted(i);
            float pulse = on ? pulseStrength() : 0f;
            // Cabo de vela (curva)
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(on ? 9f : 7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(on ? AMBER : dim(STROKE, 0.8f));
            Path cable = new Path();
            cable.moveTo(towerX, by + bodyH);
            cable.cubicTo(towerX, by + bodyH + h * 0.16f,
                    plugX, plugY - h * 0.20f, plugX, plugY - h * 0.10f);
            c.drawPath(cable, paint);
            // Torre
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(on ? AMBER : PANEL_LIGHT);
            c.drawCircle(towerX, by + bodyH - 2, 13, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3f);
            paint.setColor(STROKE);
            c.drawCircle(towerX, by + bodyH - 2, 13, paint);
            // Vela
            drawSparkPlug(c, plugX, plugY, h);
            // Faísca
            if (pulse > 0.15f) {
                drawSpark(c, plugX, plugY + h * 0.055f, h * 0.075f, pulse);
            }
            label(c, String.valueOf(i + 1), plugX, h * 0.955f, 30f,
                    on ? AMBER : MUTED, true);
        }
    }

    private void drawSparkPlug(Canvas c, float x, float y, float h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(226, 232, 240));
        c.drawRoundRect(new RectF(x - 9, y - h * 0.10f, x + 9, y), 6, 6, paint);
        paint.setColor(STROKE);
        c.drawRect(x - 13, y, x + 13, y + h * 0.035f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5f);
        paint.setColor(Color.rgb(203, 213, 225));
        c.drawLine(x, y + h * 0.035f, x, y + h * 0.085f, paint);
        c.drawLine(x, y + h * 0.085f, x + 12, y + h * 0.085f, paint);
    }

    private void drawSpark(Canvas c, float x, float y, float size, float strength) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        // Halo
        paint.setStrokeWidth(size * 0.55f);
        paint.setColor(dim(AMBER, 0.25f * strength));
        c.drawLine(x, y - size * 0.4f, x, y + size * 0.5f, paint);
        // Raio
        paint.setStrokeWidth(5f);
        paint.setColor(dim(Color.rgb(254, 240, 138), strength));
        Path bolt = new Path();
        bolt.moveTo(x + size * 0.18f, y - size * 0.55f);
        bolt.lineTo(x - size * 0.22f, y + size * 0.05f);
        bolt.lineTo(x + size * 0.05f, y + size * 0.05f);
        bolt.lineTo(x - size * 0.18f, y + size * 0.62f);
        c.drawPath(bolt, paint);
    }

    // ---------- Bicos: flauta, injetores e spray ----------

    private void drawInjectors(Canvas c, float w, float h) {
        float railY = h * 0.20f;
        // Flauta de combustível
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawRoundRect(new RectF(w * 0.07f, railY - h * 0.045f,
                w * 0.93f, railY + h * 0.045f), 20, 20, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(STROKE);
        c.drawRoundRect(new RectF(w * 0.07f, railY - h * 0.045f,
                w * 0.93f, railY + h * 0.045f), 20, 20, paint);
        // Combustível fluindo na flauta
        if (active()) {
            paint.setStyle(Paint.Style.FILL);
            float p = phase(0.8f);
            for (int i = 0; i < 6; i++) {
                float fx = w * 0.10f + ((p + i / 6f) % 1f) * w * 0.80f;
                paint.setColor(dim(FUEL, 0.75f));
                c.drawCircle(fx, railY, 5f, paint);
            }
        }
        label(c, "FLAUTA", w / 2f, railY - h * 0.085f, 26f, MUTED, true);

        for (int i = 0; i < 4; i++) {
            float x = w * (0.185f + 0.21f * i);
            boolean on = isHighlighted(i);
            float pulse = on ? pulseStrength() : 0f;
            float top = railY + h * 0.045f;
            float tip = h * 0.52f;
            // Corpo do bico
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(on ? Color.rgb(19, 78, 94) : PANEL_LIGHT);
            Path body = new Path();
            body.moveTo(x - w * 0.045f, top);
            body.lineTo(x + w * 0.045f, top);
            body.lineTo(x + w * 0.026f, tip);
            body.lineTo(x - w * 0.026f, tip);
            body.close();
            c.drawPath(body, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3f);
            paint.setColor(on ? FUEL : STROKE);
            c.drawPath(body, paint);
            // Conector elétrico
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(on ? FUEL : STROKE);
            c.drawRoundRect(new RectF(x - w * 0.030f, top + h * 0.02f,
                    x + w * 0.030f, top + h * 0.075f), 7, 7, paint);
            // Spray
            if (pulse > 0.1f) {
                drawSpray(c, x, tip, w, h, pulse);
            }
            label(c, String.valueOf(i + 1), x, h * 0.955f, 30f,
                    on ? FUEL : MUTED, true);
        }
    }

    private void drawSpray(Canvas c, float x, float tip, float w, float h,
                           float strength) {
        float len = h * 0.34f * (0.55f + 0.45f * strength);
        float spread = w * 0.085f;
        // Cone translúcido
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(dim(FUEL, 0.16f * strength));
        Path cone = new Path();
        cone.moveTo(x, tip);
        cone.lineTo(x - spread, tip + len);
        cone.lineTo(x + spread, tip + len);
        cone.close();
        c.drawPath(cone, paint);
        // Gotas
        float p = phase(2.2f);
        paint.setColor(dim(Color.rgb(153, 246, 228), 0.9f * strength));
        for (int i = 0; i < 26; i++) {
            float frac = (p + (i * 0.618f) % 1f) % 1f;
            float angle = ((i * 37) % 11 - 5) / 5f; // -1..1 determinístico
            float dx = angle * spread * frac;
            float dy = len * frac;
            float r = 2.5f + 3.5f * frac;
            paint.setColor(dim(Color.rgb(153, 246, 228),
                    (1f - frac * 0.6f) * strength));
            c.drawCircle(x + dx, tip + dy, r, paint);
        }
    }

    // ---------- Borboleta: corpo, placa e fluxo de ar ----------

    private void drawThrottle(Canvas c, float w, float h) {
        float cx = w / 2f, cy = h * 0.52f;
        float r = Math.min(w, h) * 0.34f;
        // Abertura: oscila conforme a etapa (fecha, abre devagar, abre
        // rápido, repouso) ou respiração lenta fora do teste.
        float open;
        if (state == TestSession.State.TESTING) {
            float p = phase(0.55f);
            float wave = (float) (0.5 - 0.5 * Math.cos(p * Math.PI * 2));
            open = 0.08f + 0.84f * wave * (0.45f + 0.55f * intensity);
        } else if (state == TestSession.State.DONE) {
            open = 0.12f;
        } else {
            open = 0.18f + 0.10f * (float) Math.sin(phase(0.25f) * Math.PI * 2);
        }
        // Fluxo de ar (setas laterais, opacidade pela abertura)
        drawAirflow(c, w, cy, r, open);
        // Corpo (anel)
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(10, 14, 20));
        c.drawCircle(cx, cy, r * 0.86f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4f);
        paint.setColor(STROKE);
        c.drawCircle(cx, cy, r, paint);
        c.drawCircle(cx, cy, r * 0.86f, paint);
        // Parafusos do flange
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(STROKE);
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            c.drawCircle(cx + (float) Math.cos(a) * r * 0.93f,
                    cy + (float) Math.sin(a) * r * 0.93f, 6f, paint);
        }
        // Placa da borboleta: elipse cuja largura cai ao abrir
        float plateW = r * 0.86f * (1f - open * 0.92f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(251, 191, 36));
        c.drawOval(new RectF(cx - plateW, cy - r * 0.84f,
                cx + plateW, cy + r * 0.84f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(Color.rgb(180, 120, 20));
        c.drawOval(new RectF(cx - plateW, cy - r * 0.84f,
                cx + plateW, cy + r * 0.84f), paint);
        // Eixo
        paint.setStrokeWidth(7f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Color.rgb(203, 213, 225));
        c.drawLine(cx, cy - r * 0.86f, cx, cy + r * 0.86f, paint);
        // Motorzinho lateral
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawRoundRect(new RectF(cx + r * 0.92f, cy - r * 0.34f,
                cx + r * 1.38f, cy + r * 0.34f), 16, 16, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(STROKE);
        c.drawRoundRect(new RectF(cx + r * 0.92f, cy - r * 0.34f,
                cx + r * 1.38f, cy + r * 0.34f), 16, 16, paint);
        label(c, "MOTOR", cx + r * 1.15f, cy + 6, 22f, MUTED, true);
        // Percentual de abertura
        label(c, Math.round(open * 100) + "%", cx, h * 0.955f, 34f,
                ACCENT, true);
    }

    private void drawAirflow(Canvas c, float w, float cy, float r, float open) {
        float alpha = 0.15f + 0.75f * open;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(6f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float p = phase(1.4f);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                float frac = (p + i / 3f) % 1f;
                float x = w / 2f + side * (r * 1.15f + frac * w * 0.16f);
                float y = cy + (i - 1) * r * 0.42f;
                paint.setColor(dim(ACCENT, alpha * (1f - frac * 0.5f)));
                float len = 26f;
                Path arrow = new Path();
                arrow.moveTo(x - side * len, y);
                arrow.lineTo(x, y);
                arrow.lineTo(x - side * 12, y - 9);
                arrow.moveTo(x, y);
                arrow.lineTo(x - side * 12, y + 9);
                c.drawPath(arrow, paint);
            }
        }
    }

    // ---------- Ventoinha: radiador, aro e hélice ----------

    private void drawFan(Canvas c, float w, float h) {
        float cx = w / 2f, cy = h * 0.50f;
        float r = Math.min(w, h) * 0.36f;
        // Radiador atrás (aletas verticais)
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(dim(STROKE, 0.35f));
        for (float x = cx - r * 1.25f; x <= cx + r * 1.25f; x += w * 0.045f) {
            c.drawLine(x, cy - r * 1.12f, x, cy + r * 1.12f, paint);
        }
        // Velocidade conforme estado/etapa: baixa nas etapas 0-1, alta 2-3
        float speed;
        if (state == TestSession.State.TESTING) {
            speed = activeIndex >= 2 ? 1f : 0.38f;
        } else if (active()) {
            speed = 0.25f;
        } else {
            speed = 0.06f;
        }
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.05f, (now - lastFrameMs) / 1000f);
        lastFrameMs = now;
        fanAngle = (fanAngle + dt * 540f * speed) % 360f;

        // Borrao de movimento em alta
        if (speed > 0.6f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(r * 0.30f);
            paint.setColor(dim(ACCENT, 0.10f));
            c.drawCircle(cx, cy, r * 0.72f, paint);
        }
        // Aro
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(10f);
        paint.setColor(STROKE);
        c.drawCircle(cx, cy, r, paint);
        // Pás
        for (int i = 0; i < 7; i++) {
            double a = Math.toRadians(fanAngle + i * (360f / 7f));
            Path blade = new Path();
            float inner = r * 0.30f, outer = r * 0.92f;
            float spread = 0.42f;
            blade.moveTo(cx + (float) Math.cos(a - spread * 0.4) * inner,
                    cy + (float) Math.sin(a - spread * 0.4) * inner);
            blade.quadTo(
                    cx + (float) Math.cos(a + spread) * outer * 0.75f,
                    cy + (float) Math.sin(a + spread) * outer * 0.75f,
                    cx + (float) Math.cos(a + spread * 0.55) * outer,
                    cy + (float) Math.sin(a + spread * 0.55) * outer);
            blade.quadTo(
                    cx + (float) Math.cos(a - spread * 0.15) * outer * 0.72f,
                    cy + (float) Math.sin(a - spread * 0.15) * outer * 0.72f,
                    cx + (float) Math.cos(a - spread * 0.4) * inner,
                    cy + (float) Math.sin(a - spread * 0.4) * inner);
            blade.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(speed > 0.6f
                    ? Color.rgb(56, 130, 180) : PANEL_LIGHT);
            c.drawPath(blade, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f);
            paint.setColor(dim(ACCENT, 0.8f));
            c.drawPath(blade, paint);
        }
        // Cubo/motor
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawCircle(cx, cy, r * 0.30f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(STROKE);
        c.drawCircle(cx, cy, r * 0.30f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ACCENT);
        c.drawCircle(cx, cy, r * 0.09f, paint);
        // Rótulo de velocidade
        String label = state == TestSession.State.TESTING
                ? (activeIndex >= 2 ? "ALTA" : "BAIXA") : "VENTOINHA";
        label(c, label, cx, h * 0.955f, 32f,
                state == TestSession.State.TESTING ? ACCENT : MUTED, true);
    }

    private void drawFuelPump(Canvas c, float w, float h) {
        float pulse = pulseStrength();
        // Tanque
        float tx = w * 0.16f, ty = h * 0.52f, tw = w * 0.52f, th = h * 0.34f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawRoundRect(new RectF(tx, ty, tx + tw, ty + th), 26, 26, paint);
        // Combustivel dentro do tanque, ondulando
        float level = ty + th * 0.38f;
        Path fuel = new Path();
        fuel.moveTo(tx + 6, ty + th - 6);
        fuel.lineTo(tx + 6, level);
        for (float x = tx + 6; x <= tx + tw - 6; x += 18f) {
            float wave = (float) Math.sin((x / w) * 9f
                    + phase(1f) * Math.PI * 2) * h * 0.012f;
            fuel.lineTo(x, level + wave);
        }
        fuel.lineTo(tx + tw - 6, ty + th - 6);
        fuel.close();
        paint.setColor(dim(FUEL, 0.55f));
        c.drawPath(fuel, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(STROKE);
        c.drawRoundRect(new RectF(tx, ty, tx + tw, ty + th), 26, 26, paint);
        label(c, "TANQUE", tx + tw / 2f, ty + th + h * 0.085f, 28f, MUTED, true);
        // Bomba (cilindro) dentro do tanque
        float px = tx + tw * 0.5f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(active() || state == TestSession.State.DONE
                ? ACCENT : STROKE);
        c.drawRoundRect(new RectF(px - w * 0.045f, ty + th * 0.18f,
                px + w * 0.045f, ty + th * 0.82f), 14, 14, paint);
        // Linha de combustivel subindo e indo para a flauta
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(9f);
        paint.setColor(dim(FUEL, 0.35f + 0.6f * pulse));
        Path line = new Path();
        line.moveTo(px, ty + th * 0.18f);
        line.lineTo(px, h * 0.20f);
        line.lineTo(w * 0.88f, h * 0.20f);
        c.drawPath(line, paint);
        // Gotas correndo pela linha quando "testando"
        if (active() || state == TestSession.State.DONE) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(FUEL);
            for (int i = 0; i < 4; i++) {
                float t = (phase(0.55f) + i * 0.25f) % 1f;
                float x, y;
                if (t < 0.45f) { x = px; y = ty + th * 0.18f
                        - (t / 0.45f) * (ty + th * 0.18f - h * 0.20f); }
                else { x = px + ((t - 0.45f) / 0.55f) * (w * 0.88f - px);
                        y = h * 0.20f; }
                c.drawCircle(x, y, 7f + 4f * pulse, paint);
            }
        }
        // Flauta dos bicos no fim da linha
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawRoundRect(new RectF(w * 0.80f, h * 0.13f, w * 0.94f, h * 0.27f),
                14, 14, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(STROKE);
        c.drawRoundRect(new RectF(w * 0.80f, h * 0.13f, w * 0.94f, h * 0.27f),
                14, 14, paint);
        label(c, "FLAUTA", w * 0.87f, h * 0.345f, 26f, MUTED, true);
        label(c, state == TestSession.State.TESTING ? "BOMBA LIGADA" : "BOMBA",
                w / 2f, h * 0.955f, 32f,
                state == TestSession.State.TESTING ? FUEL : MUTED, true);
    }

    private void drawCanister(Canvas c, float w, float h) {
        float pulse = pulseStrength();
        // Canister (caixa de carvao)
        float bx = w * 0.12f, by = h * 0.38f, bw = w * 0.34f, bh = h * 0.42f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawRoundRect(new RectF(bx, by, bx + bw, by + bh), 22, 22, paint);
        // Graos de carvao
        paint.setColor(dim(STROKE, 0.8f));
        for (int i = 0; i < 26; i++) {
            float gx = bx + bw * (0.12f + 0.76f * ((i * 37) % 10) / 9f);
            float gy = by + bh * (0.16f + 0.68f * ((i * 53) % 10) / 9f);
            c.drawCircle(gx, gy, 5f, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(STROKE);
        c.drawRoundRect(new RectF(bx, by, bx + bw, by + bh), 22, 22, paint);
        label(c, "CÂNISTER", bx + bw / 2f, by + bh + h * 0.085f, 28f, MUTED, true);
        // Valvula de purga (solenoide) no meio
        float vx = w * 0.60f, vy = h * 0.34f;
        boolean open = active() && pulse > 0.35f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(open ? GREEN : ACCENT);
        c.drawRoundRect(new RectF(vx - w * 0.055f, vy - h * 0.11f,
                vx + w * 0.055f, vy + h * 0.11f), 16, 16, paint);
        paint.setColor(PANEL);
        c.drawCircle(vx, vy, h * 0.045f, paint);
        label(c, open ? "ABERTA" : "VÁLVULA", vx, vy + h * 0.20f, 28f,
                open ? GREEN : MUTED, true);
        // Mangueira canister -> valvula -> coletor
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8f);
        paint.setColor(dim(AMBER, 0.30f + 0.55f * pulse));
        Path hose = new Path();
        hose.moveTo(bx + bw, by + bh * 0.25f);
        hose.quadTo(w * 0.52f, h * 0.30f, vx - w * 0.055f, vy);
        hose.moveTo(vx + w * 0.055f, vy);
        hose.quadTo(w * 0.78f, h * 0.30f, w * 0.88f, h * 0.42f);
        c.drawPath(hose, paint);
        // Coletor
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PANEL_LIGHT);
        c.drawRoundRect(new RectF(w * 0.80f, h * 0.42f, w * 0.95f, h * 0.62f),
                16, 16, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(STROKE);
        c.drawRoundRect(new RectF(w * 0.80f, h * 0.42f, w * 0.95f, h * 0.62f),
                16, 16, paint);
        label(c, "COLETOR", w * 0.875f, h * 0.70f, 26f, MUTED, true);
        // Vapores subindo quando a valvula abre
        if (open || state == TestSession.State.DONE) {
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 5; i++) {
                float t = (phase(0.7f) + i * 0.2f) % 1f;
                float x = bx + bw + t * (w * 0.88f - bx - bw);
                float y = by + bh * 0.25f - (float) Math.sin(t * Math.PI)
                        * h * 0.10f;
                paint.setColor(dim(AMBER, 0.75f * (1f - t * 0.5f)));
                c.drawCircle(x, y, 6f + 5f * t, paint);
            }
        }
        label(c, state == TestSession.State.TESTING ? "PURGANDO" : "PURGA EVAP",
                w / 2f, h * 0.955f, 32f,
                state == TestSession.State.TESTING ? AMBER : MUTED, true);
    }

    // ---------- Auxiliares ----------

    private boolean isHighlighted(int index) {
        if (state == TestSession.State.TESTING) return index == activeIndex;
        if (state == TestSession.State.DONE) return true;
        // Fora do teste, um destaque passeando devagar dá vida ao cartão.
        return index == (int) (phase(0.5f) * 4) % 4;
    }

    private float pulseStrength() {
        if (state == TestSession.State.DONE) return 0.55f;
        float p = phase(2.4f);
        // Pulso curto e forte, como o clique/faísca real.
        return p < 0.35f ? (float) Math.sin(p / 0.35f * Math.PI) : 0.08f;
    }

    private void label(Canvas c, String text, float x, float y, float size,
                       int color, boolean bold) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(bold);
        c.drawText(text, x, y, paint);
        paint.setFakeBoldText(false);
    }
}
