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
 * Desenho dos 4 cilindros com pistões em movimento na ordem de ignição
 * 1-3-4-2. A cor de cada cilindro reflete o estado real vindo dos
 * códigos P0301–P0304 (verde sem falha, âmbar pendente, vermelho
 * confirmada, cinza sem dados). O movimento é ilustrativo: o D4D não
 * tem sensor por cilindro para medir cada pistão.
 */
public final class CylinderVisualView extends View {

    private static final int[] FIRING_ORDER = {0, 2, 3, 1}; // 1-3-4-2

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private CylinderStatus.Result result =
            CylinderStatus.fromDtcs(null, null);
    private boolean running;
    private long startMs = SystemClock.uptimeMillis();

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            invalidate();
            postDelayed(this, 16);
        }
    };

    public CylinderVisualView(Context context) {
        super(context);
    }

    public void setResult(CylinderStatus.Result result) {
        this.result = result;
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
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
                : Math.round(width * 0.78f);
        setMeasuredDimension(width, height);
    }

    private int stateColor(CylinderStatus.State state) {
        switch (state) {
            case OK: return ActuatorVisualView.GREEN;
            case PENDING: return ActuatorVisualView.AMBER;
            case CONFIRMED: return ActuatorVisualView.RED;
            default: return ActuatorVisualView.MUTED;
        }
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        // Fundo
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ActuatorVisualView.PANEL);
        c.drawRoundRect(new RectF(0, 0, w, h), 28, 28, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(Color.argb(140, 90, 112, 140));
        c.drawRoundRect(new RectF(1, 1, w - 1, h - 1), 28, 28, paint);

        float t = (SystemClock.uptimeMillis() - startMs) / 1000f;
        // Ciclo de 4 tempos: cada cilindro dispara a cada 180 graus.
        float cycle = (t * 0.9f) % 1f;
        int firing = FIRING_ORDER[(int) (cycle * 4) % 4];

        float top = h * 0.10f;
        float boreH = h * 0.62f;
        float crankY = top + boreH + h * 0.10f;

        // Virabrequim (linha + manivelas)
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(7f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(ActuatorVisualView.STROKE);
        c.drawLine(w * 0.06f, crankY, w * 0.94f, crankY, paint);

        for (int i = 0; i < 4; i++) {
            float cx = w * (0.155f + 0.23f * i);
            float boreW = w * 0.17f;
            int color = stateColor(result.cylinders[i]);
            boolean isFiring = i == firing;
            // Fase do pistão: pares 1-4 e 2-3 sobem juntos.
            double phaseAngle = cycle * Math.PI * 4
                    + (i == 0 || i == 3 ? 0 : Math.PI);
            float stroke = (float) (0.5 - 0.5 * Math.cos(phaseAngle));
            float pistonY = top + boreH * (0.08f + 0.52f * stroke);
            float pistonH = boreH * 0.20f;

            // Camisa do cilindro
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(10, 14, 20));
            c.drawRoundRect(new RectF(cx - boreW / 2, top,
                    cx + boreW / 2, top + boreH), 14, 14, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3.5f);
            paint.setColor(color);
            c.drawRoundRect(new RectF(cx - boreW / 2, top,
                    cx + boreW / 2, top + boreH), 14, 14, paint);

            // Combustão no topo quando é a vez do cilindro
            if (isFiring) {
                float flameH = Math.max(10f, pistonY - top);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(70, 251, 191, 36));
                c.drawRoundRect(new RectF(cx - boreW / 2 + 4, top + 4,
                        cx + boreW / 2 - 4, top + flameH), 10, 10, paint);
                drawFlame(c, cx, top + flameH * 0.55f, boreW * 0.30f);
            }

            // Pistão
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(ActuatorVisualView.PANEL_LIGHT);
            c.drawRoundRect(new RectF(cx - boreW / 2 + 5, pistonY,
                    cx + boreW / 2 - 5, pistonY + pistonH), 8, 8, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3f);
            paint.setColor(color);
            c.drawRoundRect(new RectF(cx - boreW / 2 + 5, pistonY,
                    cx + boreW / 2 - 5, pistonY + pistonH), 8, 8, paint);
            // Anéis
            paint.setStrokeWidth(2.5f);
            paint.setColor(ActuatorVisualView.MUTED);
            c.drawLine(cx - boreW / 2 + 8, pistonY + pistonH * 0.30f,
                    cx + boreW / 2 - 8, pistonY + pistonH * 0.30f, paint);
            c.drawLine(cx - boreW / 2 + 8, pistonY + pistonH * 0.55f,
                    cx + boreW / 2 - 8, pistonY + pistonH * 0.55f, paint);

            // Biela até o virabrequim
            float pinY = pistonY + pistonH * 0.72f;
            float crankPinX = cx + (float) Math.sin(phaseAngle) * boreW * 0.30f;
            float crankPinY = crankY + (float) Math.cos(phaseAngle) * h * 0.035f;
            paint.setStrokeWidth(8f);
            paint.setColor(ActuatorVisualView.STROKE);
            c.drawLine(cx, pinY, crankPinX, crankPinY, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            c.drawCircle(cx, pinY, 7f, paint);
            c.drawCircle(crankPinX, crankPinY, 8f, paint);

            // Número e estado
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setFakeBoldText(true);
            paint.setColor(ActuatorVisualView.TEXT);
            paint.setTextSize(38f);
            c.drawText(String.valueOf(i + 1), cx, h * 0.955f, paint);
            paint.setFakeBoldText(false);
            paint.setTextSize(24f);
            paint.setColor(color);
            c.drawText(shortState(result.cylinders[i]), cx, h * 0.885f, paint);
        }

        // Ordem de ignição
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(25f);
        paint.setColor(ActuatorVisualView.MUTED);
        c.drawText("Ordem de ignição 1-3-4-2 • cilindro 1 do lado do câmbio",
                w / 2f, h * 0.065f, paint);
    }

    private String shortState(CylinderStatus.State state) {
        switch (state) {
            case OK: return "sem falha";
            case PENDING: return "pendente";
            case CONFIRMED: return "com falha";
            default: return "sem dados";
        }
    }

    private void drawFlame(Canvas c, float x, float y, float size) {
        Path flame = new Path();
        flame.moveTo(x, y - size);
        flame.quadTo(x + size * 0.8f, y - size * 0.1f, x + size * 0.45f, y + size * 0.7f);
        flame.quadTo(x, y + size, x - size * 0.45f, y + size * 0.7f);
        flame.quadTo(x - size * 0.8f, y - size * 0.1f, x, y - size);
        flame.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(220, 251, 146, 60));
        c.drawPath(flame, paint);
        paint.setColor(Color.argb(235, 254, 240, 138));
        c.drawCircle(x, y + size * 0.35f, size * 0.34f, paint);
    }
}
