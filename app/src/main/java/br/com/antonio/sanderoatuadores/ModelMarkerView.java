package br.com.antonio.sanderoatuadores;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/**
 * Pino do atuador/sensor sobre o modelo 3D. Fica por cima do GLB local
 * e do embed online, entao o item selecionado/testando aparece sempre,
 * na posicao da peca na camera inicial (frente 3/4).
 */
public class ModelMarkerView extends View {
    private String key = "THROTTLE";
    private String label = "Borboleta";
    private Car3DView.VisualState state = Car3DView.VisualState.SELECTED;
    private boolean pulse;
    private float projectedX = -1f;
    private float projectedY = -1f;
    private boolean projectedVisible;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ModelMarkerView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setMarker(String key, String label,
                          Car3DView.VisualState state) {
        this.key = key == null ? "" : key;
        this.label = label == null ? "" : label;
        this.state = state == null
                ? Car3DView.VisualState.SELECTED : state;
        setContentDescription(this.label);
        setVisibility(VISIBLE);
        invalidate();
    }

    /** Posicao projetada da camera atual (GLB ou embed), em fracao. */
    public void setProjectedPosition(float x, float y, boolean visible) {
        projectedX = x;
        projectedY = y;
        projectedVisible = visible;
        invalidate();
    }

    public void clearProjectedPosition() {
        projectedVisible = false;
        projectedX = -1f;
        projectedY = -1f;
        invalidate();
    }

    public void setPulse(boolean pulse) {
        this.pulse = pulse;
        invalidate();
    }

    /** Posicao da peca em fracao da area do modelo (camera inicial). */
    private float[] position() {
        switch (key) {
            case "FAN_LOW":
            case "FAN_HIGH": return new float[]{0.20f, 0.53f};
            case "THROTTLE":
            case "THROTTLE_SENSOR":
            case "LOAD": return new float[]{0.35f, 0.41f};
            case "INJECTOR_1": return new float[]{0.27f, 0.38f};
            case "INJECTOR_2": return new float[]{0.31f, 0.38f};
            case "INJECTOR_3": return new float[]{0.35f, 0.38f};
            case "INJECTOR_4": return new float[]{0.39f, 0.38f};
            case "CANISTER": return new float[]{0.25f, 0.45f};
            case "AC_RELAY":
            case "VOLTAGE": return new float[]{0.23f, 0.43f};
            case "FUEL_PUMP": return new float[]{0.84f, 0.58f};
            case "PTC_1": return new float[]{0.52f, 0.45f};
            case "PTC_2": return new float[]{0.56f, 0.45f};
            case "PTC_3": return new float[]{0.60f, 0.45f};
            case "RPM":
            case "TIMING": return new float[]{0.25f, 0.42f};
            case "SPEED": return new float[]{0.30f, 0.68f};
            case "COOLANT": return new float[]{0.22f, 0.50f};
            case "INTAKE":
            case "MAP": return new float[]{0.34f, 0.36f};
            case "PEDAL": return new float[]{0.48f, 0.62f};
            case "LAMBDA1": return new float[]{0.30f, 0.58f};
            case "LAMBDA2": return new float[]{0.62f, 0.72f};
            case "FUEL_TRIM": return new float[]{0.33f, 0.38f};
            case "KNOCK": return new float[]{0.33f, 0.46f};
            case "UCH": return new float[]{0.50f, 0.50f};
            default: return new float[]{0.50f, 0.45f};
        }
    }

    private int stateColor() {
        switch (state) {
            case RUNNING: return Color.rgb(245, 158, 11);
            case CONFIRMED: return Color.rgb(34, 197, 94);
            case FAILED: return Color.rgb(239, 68, 68);
            default: return Color.rgb(56, 189, 248);
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() == 0 || getHeight() == 0) return;
        float[] pos = position();
        float fx = projectedX >= 0f ? projectedX : pos[0];
        float fy = projectedY >= 0f ? projectedY : pos[1];
        if (projectedX >= 0f && !projectedVisible) return;
        float x = fx * getWidth();
        float y = fy * getHeight();
        int color = stateColor();
        boolean running = state == Car3DView.VisualState.RUNNING;
        float grow = running && pulse ? dp(5) : 0f;

        // Aneis concentricos e ponto central sobre a peca.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.5f));
        paint.setColor(Color.argb(120, Color.red(color),
                Color.green(color), Color.blue(color)));
        canvas.drawCircle(x, y, dp(24) + grow, paint);
        paint.setColor(Color.argb(190, Color.red(color),
                Color.green(color), Color.blue(color)));
        canvas.drawCircle(x, y, dp(16) + grow * 0.6f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawCircle(x, y, dp(8), paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, dp(3.5f), paint);

    }
}
