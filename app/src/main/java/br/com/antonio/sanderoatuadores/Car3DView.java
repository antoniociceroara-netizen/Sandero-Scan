package br.com.antonio.sanderoatuadores;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/**
 * Modelo 3D do Sandero em Canvas, com atuadores e sensores no lugar.
 * Animação não confirma o teste; a confirmação vem da central.
 */
public final class Car3DView extends View {
    public enum VisualState { SELECTED, RUNNING, CONFIRMED, FAILED }

    public enum SensorPoint {
        RPM("Rotação / TDC"), SPEED("Velocidade"),
        COOLANT("Temperatura do motor"), INTAKE("Temperatura do ar"),
        THROTTLE("Borboleta"), PEDAL("Pedal"), MAP("MAP"),
        LAMBDA1("Sonda B1S1"), LAMBDA2("Sonda B1S2"),
        VOLTAGE("Tensão"), FUEL_TRIM("Ajuste de combustível"),
        TIMING("Avanço"), LOAD("Carga"), KNOCK("Detonação");
        public final String label;
        SensorPoint(String label) { this.label = label; }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ScaleGestureDetector scaler;
    private DdtDefinition.RealTest selected = DdtDefinition.RealTest.THROTTLE;
    private VisualState visualState = VisualState.SELECTED;
    private SensorPoint selectedSensor;
    private boolean runningTicker;
    private float yaw = 0.85f;
    private float pitch = 0.30f;
    private float zoom = 1.06f;
    private float lastX;
    private float lastY;
    private boolean scaling;
    private final long startMs = SystemClock.uptimeMillis();

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!runningTicker) return;
            invalidate();
            postDelayed(this, 33);
        }
    };

    public Car3DView(Context context) {
        super(context);
        setBackgroundColor(Color.TRANSPARENT);
        setClickable(true);
        setFocusable(true);
        setContentDescription("Modelo 3D • arrastar gira • pinça amplia");
        scaler = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                        scaling = true;
                        return true;
                    }
                    @Override public boolean onScale(ScaleGestureDetector d) {
                        zoom = Math.max(0.72f, Math.min(1.85f,
                                zoom * d.getScaleFactor()));
                        invalidate();
                        return true;
                    }
                    @Override public void onScaleEnd(ScaleGestureDetector d) {
                        scaling = false;
                    }
                });
    }

    public void setSelectedTest(DdtDefinition.RealTest test) {
        if (test != null) selected = test;
        selectedSensor = null;
        invalidate();
    }

    public void setSelectedSensor(SensorPoint sensor) {
        selectedSensor = sensor;
        visualState = VisualState.SELECTED;
        invalidate();
    }

    public DdtDefinition.RealTest selectedTest() { return selected; }

    public void setVisualState(VisualState state) {
        visualState = state == null ? VisualState.SELECTED : state;
        invalidate();
    }

    public void resetCamera() {
        yaw = 0.85f;
        pitch = 0.30f;
        zoom = 1.06f;
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        runningTicker = true;
        post(ticker);
    }

    @Override protected void onDetachedFromWindow() {
        runningTicker = false;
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

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        scaler.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!scaling && event.getPointerCount() == 1) {
                    float dx = event.getX() - lastX;
                    float dy = event.getY() - lastY;
                    yaw += dx * 0.008f;
                    pitch = Math.max(0.12f, Math.min(0.95f,
                            pitch + dy * 0.005f));
                    lastX = event.getX();
                    lastY = event.getY();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                performClick();
                return true;
            default:
                return true;
        }
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    private float elapsed() {
        return (SystemClock.uptimeMillis() - startMs) / 1000f;
    }

    private boolean animating() {
        return visualState == VisualState.RUNNING;
    }

    private PointF project(float x, float y, float z) {
        float w = getWidth();
        float h = getHeight();
        float scale = Math.min(w / 5.25f, h / 3.55f) * zoom;
        float cy = (float) Math.cos(yaw);
        float sy = (float) Math.sin(yaw);
        float cp = (float) Math.cos(pitch);
        float sp = (float) Math.sin(pitch);
        float rx = x * cy - y * sy;
        float depth = x * sy + y * cy;
        float ry = depth * sp - z * cp;
        return new PointF(w * 0.50f + rx * scale,
                h * 0.55f + ry * scale);
    }

    private void polygon(Canvas c, int fill, int stroke, float strokeWidth,
                         float[][] pts) {
        Path path = new Path();
        for (int i = 0; i < pts.length; i++) {
            PointF p = project(pts[i][0], pts[i][1], pts[i][2]);
            if (i == 0) path.moveTo(p.x, p.y);
            else path.lineTo(p.x, p.y);
        }
        path.close();
        if (fill != 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            c.drawPath(path, paint);
        }
        if (stroke != 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(strokeWidth);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(stroke);
            c.drawPath(path, paint);
        }
    }

    private void line3(Canvas c, float[] a, float[] b, int color, float width) {
        PointF pa = project(a[0], a[1], a[2]);
        PointF pb = project(b[0], b[1], b[2]);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        c.drawLine(pa.x, pa.y, pb.x, pb.y, paint);
    }

    private void box(Canvas c, float x1, float x2, float y1, float y2,
                     float z1, float z2, int top, int side, int front,
                     int stroke) {
        polygon(c, side, stroke, 2f, new float[][]{
                {x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}});
        polygon(c, front, stroke, 2f, new float[][]{
                {x2, y1, z1}, {x2, y2, z1}, {x2, y2, z2}, {x2, y1, z2}});
        polygon(c, top, stroke, 2f, new float[][]{
                {x1, y1, z2}, {x2, y1, z2}, {x2, y2, z2}, {x1, y2, z2}});
    }

    private int alpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color),
                Color.blue(color));
    }

    private int stateColor() {
        switch (visualState) {
            case CONFIRMED: return ActuatorVisualView.GREEN;
            case FAILED: return ActuatorVisualView.RED;
            case RUNNING: return ActuatorVisualView.AMBER;
            default: return ActuatorVisualView.ACCENT;
        }
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth();
        float h = getHeight();
        drawBackdrop(c, w, h);
        drawGround(c);
        drawCar(c);
        drawEngineBay(c);
        drawActuators(c);
        drawSensors(c);
        drawLabels(c, w, h);
        drawOverlay(c, w, h);
    }

    private void drawBackdrop(Canvas c, float w, float h) {
        // Estudio claro tipo visualizador 3D, sem usar modelo externo.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h,
                Color.rgb(238, 240, 242), Color.rgb(196, 201, 207),
                Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, w, h), 30, 30, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(Color.argb(150, 100, 116, 139));
        c.drawRoundRect(new RectF(1, 1, w - 1, h - 1), 30, 30, paint);
    }

    private void drawGround(Canvas c) {
        // Sombra suave de estudio sob o carro.
        PointF a = project(-2.45f, 0.35f, 0f);
        PointF b = project(2.45f, 0.35f, 0f);
        float cx = (a.x + b.x) / 2f;
        float cy = Math.max(a.y, b.y) + getHeight() * 0.035f;
        float rx = Math.abs(b.x - a.x) * 0.58f;
        float ry = Math.max(18f, getHeight() * 0.055f);
        for (int i = 5; i >= 1; i--) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(18 + (5 - i) * 12, 30, 41, 59));
            c.drawOval(new RectF(cx - rx * i / 5f, cy - ry * i / 5f,
                    cx + rx * i / 5f, cy + ry * i / 5f), paint);
        }
    }

    private float[][] profile(float y, float[][] xz) {
        float[][] out = new float[xz.length][3];
        for (int i = 0; i < xz.length; i++) {
            out[i] = new float[]{xz[i][0], y, xz[i][1]};
        }
        return out;
    }

    private void drawCar(Canvas c) {
        int silverFar = Color.rgb(24, 58, 112);
        int silver = Color.rgb(37, 91, 168);
        int silverTop = Color.rgb(82, 139, 205);
        int outline = Color.rgb(18, 35, 62);
        float[][] body = {
                {-2.22f, 0.38f}, {-2.28f, 0.78f}, {-2.12f, 1.02f},
                {-1.55f, 1.08f}, {-1.02f, 1.50f}, {-0.25f, 1.58f},
                {0.38f, 1.52f}, {0.86f, 1.08f}, {1.92f, 1.00f},
                {2.28f, 0.82f}, {2.32f, 0.48f}, {2.05f, 0.34f},
                {1.78f, 0.34f}, {1.68f, 0.62f}, {1.25f, 0.62f},
                {1.12f, 0.34f}, {-1.12f, 0.34f}, {-1.25f, 0.62f},
                {-1.68f, 0.62f}, {-1.80f, 0.34f}};
        polygon(c, silverFar, outline, 2.5f, profile(-0.84f, body));
        // Teto/capo ligando os lados.
        polygon(c, silverTop, outline, 2f, new float[][]{
                {-1.02f, -0.78f, 1.50f}, {-0.25f, -0.78f, 1.58f},
                {0.38f, -0.78f, 1.52f}, {0.38f, 0.78f, 1.52f},
                {-0.25f, 0.78f, 1.58f}, {-1.02f, 0.78f, 1.50f}});
        polygon(c, alpha(silverTop, 92), alpha(outline, 170), 2f,
                new float[][]{
                        {0.86f, -0.80f, 1.08f}, {1.92f, -0.80f, 1.00f},
                        {1.92f, 0.80f, 1.00f}, {0.86f, 0.80f, 1.08f}});
        polygon(c, silver, outline, 3f, profile(0.84f, body));

        // Vidros hatch.
        float[][] glass = {
                {-1.28f, 1.10f}, {-0.90f, 1.45f}, {-0.22f, 1.50f},
                {0.34f, 1.45f}, {0.72f, 1.10f}};
        polygon(c, Color.rgb(16, 31, 48), outline, 2.5f, profile(0.855f, glass));
        polygon(c, Color.argb(92, 186, 230, 253), 0, 0, profile(0.862f,
                new float[][]{{-0.82f, 1.42f}, {-0.28f, 1.48f},
                        {-0.62f, 1.12f}, {-1.02f, 1.12f}}));
        polygon(c, Color.argb(70, 186, 230, 253), 0, 0, profile(0.862f,
                new float[][]{{0.10f, 1.47f}, {0.34f, 1.44f},
                        {0.58f, 1.12f}, {0.28f, 1.12f}}));
        line3(c, new float[]{-0.18f, 0.865f, 1.10f},
                new float[]{-0.18f, 0.865f, 1.50f}, outline, 5f);
        line3(c, new float[]{0.34f, 0.865f, 1.10f},
                new float[]{0.34f, 0.865f, 1.45f}, outline, 4f);
        // Portas, macanetas e vincos.
        for (float x : new float[]{-0.92f, -0.12f, 0.72f}) {
            line3(c, new float[]{x, 0.855f, 0.42f},
                    new float[]{x, 0.855f, 1.08f},
                    alpha(outline, 150), 2f);
        }
        line3(c, new float[]{-0.72f, 0.86f, 0.98f},
                new float[]{-0.48f, 0.86f, 0.98f}, outline, 5f);
        line3(c, new float[]{0.08f, 0.86f, 0.98f},
                new float[]{0.32f, 0.86f, 0.98f}, outline, 5f);
        line3(c, new float[]{-2.15f, 0.855f, 0.72f},
                new float[]{2.18f, 0.855f, 0.72f},
                alpha(outline, 105), 2f);
        // Brilho metalico e vinco lateral do Sandero 2009.
        polygon(c, Color.argb(58, 191, 219, 254), 0, 0, profile(0.858f,
                new float[][]{{-2.05f, 1.00f}, {-1.20f, 1.06f},
                        {0.72f, 1.06f}, {1.95f, 0.98f},
                        {2.16f, 0.88f}, {-1.95f, 0.90f}}));
        line3(c, new float[]{-2.02f, 0.862f, 0.86f},
                new float[]{2.10f, 0.862f, 0.80f},
                Color.argb(150, 191, 219, 254), 3f);
        // Antena no teto, como no modelo de referencia visual.
        line3(c, new float[]{-0.72f, 0f, 1.57f},
                new float[]{-0.84f, 0f, 1.82f}, outline, 4f);

        // Frente/traseira e farois.
        polygon(c, Color.rgb(31, 76, 143), outline, 2.5f, new float[][]{
                {2.28f, -0.80f, 0.42f}, {2.32f, 0.84f, 0.48f},
                {2.28f, 0.84f, 0.82f}, {1.92f, -0.80f, 1.00f}});
        polygon(c, Color.rgb(190, 225, 245), outline, 2f, new float[][]{
                {2.18f, 0.38f, 0.78f}, {2.31f, 0.82f, 0.72f},
                {2.30f, 0.82f, 0.88f}, {2.02f, 0.42f, 0.96f}});
        polygon(c, Color.rgb(30, 38, 48), outline, 2f, new float[][]{
                {2.31f, -0.34f, 0.55f}, {2.32f, 0.36f, 0.55f},
                {2.31f, 0.36f, 0.72f}, {2.30f, -0.34f, 0.72f}});
        polygon(c, Color.rgb(190, 55, 55), outline, 2f, new float[][]{
                {-2.28f, 0.48f, 0.78f}, {-2.20f, 0.84f, 0.82f},
                {-2.16f, 0.84f, 0.98f}, {-2.24f, 0.50f, 0.96f}});

        // Retrovisor, spoiler, saias, arcos e detalhes da grade.
        polygon(c, Color.rgb(31, 76, 143), outline, 2f, new float[][]{
                {0.70f, 0.86f, 1.08f}, {0.88f, 1.02f, 1.10f},
                {0.88f, 1.02f, 1.24f}, {0.68f, 0.86f, 1.22f}});
        polygon(c, Color.rgb(31, 76, 143), outline, 2f, new float[][]{
                {-1.14f, -0.70f, 1.48f}, {-0.94f, -0.70f, 1.54f},
                {-0.94f, 0.70f, 1.54f}, {-1.14f, 0.70f, 1.48f}});
        polygon(c, Color.rgb(42, 54, 68), outline, 1.5f, new float[][]{
                {-1.08f, 0.855f, 0.34f}, {1.08f, 0.855f, 0.34f},
                {1.08f, 0.855f, 0.46f}, {-1.08f, 0.855f, 0.46f}});
        for (float x : new float[]{1.45f, -1.45f}) {
            PointF arch = project(x, 0.86f, 0.42f);
            float sc = Math.min(getWidth() / 5.25f, getHeight() / 3.55f) * zoom;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(7f);
            paint.setColor(Color.rgb(42, 54, 68));
            c.drawArc(new RectF(arch.x - 0.40f * sc, arch.y - 0.46f * sc,
                    arch.x + 0.40f * sc, arch.y + 0.46f * sc),
                    180, 180, false, paint);
        }
        for (int i = 0; i < 3; i++) {
            float z = 0.58f + i * 0.055f;
            line3(c, new float[]{2.325f, -0.30f, z},
                    new float[]{2.325f, 0.32f, z},
                    Color.rgb(150, 163, 176), 2.5f);
        }
        PointF logo = project(2.335f, 0.01f, 0.72f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(Color.rgb(220, 228, 236));
        Path diamond = new Path();
        diamond.moveTo(logo.x, logo.y - 13f);
        diamond.lineTo(logo.x + 10f, logo.y);
        diamond.lineTo(logo.x, logo.y + 13f);
        diamond.lineTo(logo.x - 10f, logo.y);
        diamond.close();
        c.drawPath(diamond, paint);
        polygon(c, Color.rgb(190, 225, 245), outline, 1.5f, new float[][]{
                {2.24f, 0.48f, 0.46f}, {2.32f, 0.76f, 0.48f},
                {2.32f, 0.76f, 0.60f}, {2.22f, 0.50f, 0.58f}});
        // Refletores do farol e placa dianteira.
        PointF lamp = project(2.24f, 0.62f, 0.82f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(248, 250, 252));
        c.drawCircle(lamp.x - 12f, lamp.y, 10f, paint);
        paint.setColor(Color.rgb(251, 191, 36));
        c.drawCircle(lamp.x + 14f, lamp.y - 4f, 6f, paint);
        polygon(c, Color.rgb(248, 250, 252), outline, 1.5f, new float[][]{
                {2.325f, -0.22f, 0.38f}, {2.325f, 0.24f, 0.38f},
                {2.325f, 0.24f, 0.50f}, {2.325f, -0.22f, 0.50f}});
        // Escape.
        line3(c, new float[]{-2.05f, -0.42f, 0.30f},
                new float[]{-2.36f, -0.42f, 0.30f},
                Color.rgb(100, 116, 132), 9f);

        drawWheel(c, 1.45f);
        drawWheel(c, -1.45f);
    }

    private void drawWheel(Canvas c, float x) {
        PointF center = project(x, 0.88f, 0.40f);
        float scale = Math.min(getWidth() / 5.25f, getHeight() / 3.55f) * zoom;
        float rx = 0.34f * scale;
        float ry = 0.40f * scale;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(18, 22, 28));
        c.drawOval(new RectF(center.x - rx, center.y - ry,
                center.x + rx, center.y + ry), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(Color.rgb(70, 82, 96));
        c.drawOval(new RectF(center.x - rx, center.y - ry,
                center.x + rx, center.y + ry), paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(203, 213, 225));
        c.drawOval(new RectF(center.x - rx * 0.48f, center.y - ry * 0.48f,
                center.x + rx * 0.48f, center.y + ry * 0.48f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(4f, scale * 0.045f));
        paint.setColor(Color.rgb(241, 245, 249));
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5 - Math.PI / 2;
            c.drawLine(center.x, center.y,
                    center.x + (float) Math.cos(a) * rx * 0.42f,
                    center.y + (float) Math.sin(a) * ry * 0.42f, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(71, 85, 105));
        c.drawCircle(center.x, center.y, Math.max(4f, scale * 0.045f), paint);
    }

    private void drawEngineBay(Canvas c) {
        // Compartimento aberto/transparente sobre o capo.
        polygon(c, Color.argb(38, 56, 189, 248),
                alpha(ActuatorVisualView.ACCENT, 150), 2f, new float[][]{
                        {0.62f, -0.76f, 1.10f}, {2.02f, -0.76f, 1.02f},
                        {2.02f, 0.76f, 1.02f}, {0.62f, 0.76f, 1.10f}});
        // Radiador.
        box(c, 1.94f, 2.04f, -0.62f, 0.62f, 0.42f, 0.98f,
                Color.rgb(72, 88, 104), Color.rgb(45, 58, 72),
                Color.rgb(58, 72, 88), Color.rgb(28, 38, 50));
        for (int i = 0; i < 6; i++) {
            float z = 0.50f + i * 0.08f;
            line3(c, new float[]{2.045f, -0.58f, z},
                    new float[]{2.045f, 0.58f, z},
                    Color.argb(110, 170, 190, 205), 1.4f);
        }
        // Bloco/cabecote D4D transversal.
        box(c, 0.98f, 1.66f, -0.52f, 0.52f, 0.52f, 0.92f,
                Color.rgb(92, 108, 124), Color.rgb(58, 70, 84),
                Color.rgb(72, 86, 100), Color.rgb(30, 40, 52));
        box(c, 1.04f, 1.58f, -0.46f, 0.46f, 0.92f, 1.03f,
                Color.rgb(126, 140, 154), Color.rgb(82, 96, 110),
                Color.rgb(98, 112, 126), Color.rgb(38, 50, 64));
        // Caixa de ar e duto.
        box(c, 0.58f, 0.98f, -0.72f, -0.30f, 0.78f, 1.02f,
                Color.rgb(52, 64, 78), Color.rgb(34, 44, 56),
                Color.rgb(42, 54, 68), Color.rgb(20, 30, 42));
        line3(c, new float[]{0.92f, -0.42f, 1.00f},
                new float[]{0.98f, -0.18f, 1.08f},
                Color.rgb(35, 45, 58), 13f);
        // Bateria.
        box(c, 0.62f, 0.94f, 0.38f, 0.72f, 0.72f, 0.98f,
                Color.rgb(38, 48, 60), Color.rgb(24, 32, 42),
                Color.rgb(30, 40, 52), Color.rgb(12, 18, 26));
        // Coletor de admissão, bobina/cabos e mangueiras.
        for (int i = 0; i < 4; i++) {
            float y = -0.42f + i * 0.28f;
            line3(c, new float[]{1.08f, -0.10f, 1.08f},
                    new float[]{1.30f, y, 1.04f},
                    Color.rgb(62, 76, 92), 10f);
            line3(c, new float[]{1.20f, 0.02f, 1.16f},
                    new float[]{1.34f, y, 1.10f},
                    Color.rgb(30, 38, 48), 4f);
        }
        box(c, 1.10f, 1.32f, -0.14f, 0.18f, 1.08f, 1.20f,
                Color.rgb(38, 48, 60), Color.rgb(24, 32, 42),
                Color.rgb(30, 40, 52), Color.rgb(12, 18, 26));
        // Reservatório, servo-freio, caixa de fusíveis e alternador.
        box(c, 0.66f, 0.92f, -0.70f, -0.44f, 0.96f, 1.12f,
                Color.argb(210, 186, 230, 253),
                Color.argb(190, 125, 190, 220),
                Color.argb(200, 150, 205, 235), Color.rgb(70, 110, 140));
        PointF booster = project(0.68f, 0.34f, 0.96f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(175, 30, 38, 48));
        c.drawOval(new RectF(booster.x - 22, booster.y - 28,
                booster.x + 22, booster.y + 28), paint);
        box(c, 0.58f, 0.88f, 0.52f, 0.80f, 0.94f, 1.10f,
                Color.rgb(42, 54, 68), Color.rgb(28, 38, 50),
                Color.rgb(34, 46, 60), Color.rgb(16, 24, 34));
        PointF alternator = project(1.70f, -0.48f, 0.68f);
        paint.setColor(Color.rgb(120, 136, 152));
        c.drawOval(new RectF(alternator.x - 30, alternator.y - 36,
                alternator.x + 30, alternator.y + 36), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5f);
        paint.setColor(Color.rgb(35, 45, 58));
        c.drawOval(new RectF(alternator.x - 30, alternator.y - 36,
                alternator.x + 30, alternator.y + 36), paint);
        // Coletor de escape e mangueiras do radiador.
        for (int i = 0; i < 4; i++) {
            float y = -0.42f + i * 0.28f;
            line3(c, new float[]{1.62f, y, 0.82f},
                    new float[]{1.86f, -0.18f, 0.48f},
                    Color.rgb(146, 96, 70), 7f);
        }
        line3(c, new float[]{1.62f, -0.42f, 0.94f},
                new float[]{1.98f, -0.48f, 0.94f},
                Color.rgb(35, 45, 58), 11f);
        line3(c, new float[]{1.62f, 0.42f, 0.62f},
                new float[]{1.98f, 0.48f, 0.58f},
                Color.rgb(35, 45, 58), 11f);
        // Tanque sob o banco traseiro (bomba dentro dele).
        box(c, -1.82f, -1.18f, -0.48f, 0.48f, 0.34f, 0.58f,
                Color.argb(150, 70, 84, 98), Color.argb(130, 44, 56, 68),
                Color.argb(140, 56, 68, 80), alpha(Color.rgb(30, 40, 52), 180));
    }

    private boolean isSelected(DdtDefinition.RealTest test) {
        return selected == test;
    }

    private void halo(Canvas c, float[] p, float radius, int color) {
        PointF s = project(p[0], p[1], p[2]);
        float pulse = visualState == VisualState.RUNNING
                ? 0.5f + 0.5f * (float) Math.sin(elapsed() * Math.PI * 5)
                : 0.35f;
        float outer = radius * (1.45f + 0.45f * pulse);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(alpha(color,
                visualState == VisualState.RUNNING
                        ? Math.round(55 + 75 * pulse) : 58));
        c.drawCircle(s.x, s.y, outer, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(visualState == VisualState.RUNNING
                ? 4f + 3f * pulse : 3f);
        paint.setColor(alpha(color, 235));
        c.drawCircle(s.x, s.y, radius * (1f + 0.16f * pulse), paint);
        if (visualState == VisualState.RUNNING) {
            paint.setStrokeWidth(2.5f);
            paint.setColor(alpha(Color.WHITE,
                    Math.round(120 + 110 * pulse)));
            c.drawCircle(s.x, s.y, outer, paint);
        }
    }

    private void drawActuators(Canvas c) {
        drawThrottle(c);
        drawFuelRail(c);
        drawFan(c);
        drawCanister(c);
        drawPumpAndRelay(c);
        drawOptionalActuator(c);
    }

    private void drawThrottle(Canvas c) {
        boolean on = isSelected(DdtDefinition.RealTest.THROTTLE);
        int color = on ? stateColor() : Color.rgb(148, 163, 184);
        float[] center = {1.08f, -0.16f, 1.10f};
        if (on) halo(c, center, 34f, color);
        PointF p = project(center[0], center[1], center[2]);
        float r = Math.min(getWidth(), getHeight()) * 0.048f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? alpha(color, 225) : Color.rgb(70, 84, 100));
        c.drawOval(new RectF(p.x - r, p.y - r * 0.78f,
                p.x + r, p.y + r * 0.78f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(on ? 5f : 3f);
        paint.setColor(on ? Color.WHITE : Color.rgb(180, 192, 204));
        c.drawOval(new RectF(p.x - r, p.y - r * 0.78f,
                p.x + r, p.y + r * 0.78f), paint);
        float open = on && animating()
                ? 0.15f + 0.75f * (0.5f + 0.5f *
                        (float) Math.sin(elapsed() * Math.PI * 2))
                : (on ? 0.55f : 0.12f);
        float dx = r * 0.82f;
        float dy = r * 0.62f * (1f - open);
        paint.setStrokeWidth(on ? 6f : 4f);
        paint.setColor(on ? ActuatorVisualView.AMBER : Color.rgb(203, 213, 225));
        c.drawLine(p.x - dx, p.y + dy, p.x + dx, p.y - dy, paint);
        if (on && animating()) {
            for (int i = 0; i < 4; i++) {
                float t = (elapsed() * 1.4f + i * 0.25f) % 1f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(alpha(ActuatorVisualView.ACCENT,
                        Math.round(210 * (1f - t))));
                c.drawCircle(p.x - r * 1.7f + t * r * 1.2f,
                        p.y + (i - 1.5f) * 7f, 4f, paint);
            }
        }
    }

    private float injectorY(int i) {
        // Cilindro 1 do lado do cambio; representacao aproximada na flauta.
        return -0.42f + i * 0.28f;
    }

    private void drawFuelRail(Canvas c) {
        line3(c, new float[]{1.38f, -0.50f, 1.10f},
                new float[]{1.38f, 0.50f, 1.10f},
                Color.rgb(45, 212, 191), 8f);
        for (int i = 0; i < 4; i++) {
            DdtDefinition.RealTest test = DdtDefinition.RealTest.values()[i];
            boolean on = isSelected(test);
            int color = on ? stateColor() : Color.rgb(148, 163, 184);
            float y = injectorY(i);
            float[] top = {1.38f, y, 1.10f};
            float[] tip = {1.32f, y, 0.94f};
            if (on) halo(c, new float[]{1.35f, y, 1.02f}, 30f, color);
            line3(c, top, tip, on ? color : Color.rgb(100, 116, 132),
                    on ? 11f : 8f);
            PointF p = project(tip[0], tip[1], tip[2]);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(on ? ActuatorVisualView.AMBER
                    : Color.rgb(180, 192, 204));
            c.drawCircle(p.x, p.y, on ? 7f : 5f, paint);
            labelAt(c, String.valueOf(i + 1),
                    new float[]{1.44f, y, 1.18f}, on ? color
                            : Color.rgb(203, 213, 225), on ? 17f : 14f, true);
            if (on && animating()) {
                float pulse = 0.5f + 0.5f *
                        (float) Math.sin(elapsed() * Math.PI * 7);
                for (int d = 0; d < 9; d++) {
                    float t = (elapsed() * 2.8f + d / 9f) % 1f;
                    float spread = (d % 3 - 1) * 9f * t;
                    paint.setColor(alpha(ActuatorVisualView.FUEL,
                            Math.round((70 + 170 * pulse) * (1f - t))));
                    c.drawCircle(p.x + spread, p.y + 8f + t * 48f,
                            2.5f + 3f * t, paint);
                }
            }
        }
    }

    private void drawFan(Canvas c) {
        boolean low = isSelected(DdtDefinition.RealTest.FAN_LOW);
        boolean high = isSelected(DdtDefinition.RealTest.FAN_HIGH);
        boolean on = low || high;
        int color = on ? stateColor() : Color.rgb(148, 163, 184);
        float[] center = {1.91f, 0f, 0.72f};
        if (on) halo(c, center, 58f, color);
        PointF p = project(center[0], center[1], center[2]);
        float r = Math.min(getWidth(), getHeight()) * 0.095f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(190, 22, 32, 44));
        c.drawOval(new RectF(p.x - r * 0.72f, p.y - r,
                p.x + r * 0.72f, p.y + r), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(on ? 6f : 4f);
        paint.setColor(on ? color : Color.rgb(120, 136, 152));
        c.drawOval(new RectF(p.x - r * 0.72f, p.y - r,
                p.x + r * 0.72f, p.y + r), paint);
        float speed = high ? 3.2f : 1.25f;
        float angle = animating() && on
                ? elapsed() * speed * (float) Math.PI * 2
                : 0.45f;
        for (int i = 0; i < 7; i++) {
            double a = angle + i * Math.PI * 2 / 7;
            float x2 = p.x + (float) Math.cos(a) * r * 0.62f;
            float y2 = p.y + (float) Math.sin(a) * r * 0.88f;
            paint.setStrokeWidth(on ? 9f : 7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(on ? alpha(color, 235)
                    : Color.rgb(105, 122, 140));
            c.drawLine(p.x, p.y, x2, y2, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? Color.WHITE : Color.rgb(170, 182, 196));
        c.drawCircle(p.x, p.y, r * 0.18f, paint);
        if (on && animating()) {
            for (int i = 0; i < (high ? 7 : 4); i++) {
                float t = (elapsed() * (high ? 2.4f : 1.3f) + i * 0.17f) % 1f;
                paint.setColor(alpha(ActuatorVisualView.ACCENT,
                        Math.round(190 * (1f - t))));
                c.drawCircle(p.x + r * 0.8f + t * r * 1.1f,
                        p.y + (i - 3) * r * 0.22f, 4f, paint);
            }
        }
    }

    private void drawCanister(Canvas c) {
        boolean on = isSelected(DdtDefinition.RealTest.CANISTER);
        int color = on ? stateColor() : Color.rgb(148, 163, 184);
        float[] center = {1.72f, 0.62f, 0.82f};
        if (on) halo(c, center, 34f, color);
        box(c, 1.60f, 1.84f, 0.50f, 0.74f, 0.58f, 1.02f,
                on ? alpha(color, 235) : Color.rgb(72, 86, 100),
                on ? alpha(color, 190) : Color.rgb(44, 56, 70),
                on ? alpha(color, 215) : Color.rgb(56, 70, 84),
                Color.rgb(24, 34, 46));
        line3(c, new float[]{1.66f, 0.55f, 1.02f},
                new float[]{1.10f, -0.05f, 1.12f},
                on ? ActuatorVisualView.FUEL : Color.rgb(90, 106, 122),
                on ? 6f : 4f);
        PointF valve = project(1.66f, 0.55f, 1.06f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? ActuatorVisualView.AMBER
                : Color.rgb(170, 182, 196));
        c.drawCircle(valve.x, valve.y, on ? 9f : 6f, paint);
        if (on && animating()) {
            for (int i = 0; i < 6; i++) {
                float t = (elapsed() * 1.8f + i / 6f) % 1f;
                float[] p3 = {1.66f + (1.10f - 1.66f) * t,
                        0.55f + (-0.05f - 0.55f) * t,
                        1.04f + 0.08f * t};
                PointF p = project(p3[0], p3[1], p3[2]);
                paint.setColor(alpha(ActuatorVisualView.FUEL,
                        Math.round(220 * (1f - t * 0.5f))));
                c.drawCircle(p.x, p.y, 4.5f, paint);
            }
        }
    }

    private void drawPumpAndRelay(Canvas c) {
        boolean on = isSelected(DdtDefinition.RealTest.FUEL_PUMP);
        int color = on ? stateColor() : Color.rgb(148, 163, 184);
        float vib = on && animating()
                ? (float) Math.sin(elapsed() * Math.PI * 18) * 0.012f : 0f;
        float[] pump = {-1.50f + vib, 0f, 0.62f};
        if (on) halo(c, pump, 38f, color);
        PointF p = project(pump[0], pump[1], pump[2]);
        float r = Math.min(getWidth(), getHeight()) * 0.052f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? alpha(color, 235) : Color.rgb(72, 86, 100));
        c.drawOval(new RectF(p.x - r, p.y - r * 0.72f,
                p.x + r, p.y + r * 0.72f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(on ? 5f : 3f);
        paint.setColor(Color.WHITE);
        c.drawOval(new RectF(p.x - r, p.y - r * 0.72f,
                p.x + r, p.y + r * 0.72f), paint);
        // Linha de combustivel tanque -> flauta.
        line3(c, new float[]{-1.42f, 0.18f, 0.60f},
                new float[]{0.55f, 0.48f, 0.62f},
                on ? ActuatorVisualView.FUEL : Color.rgb(80, 96, 112),
                on ? 6f : 4f);
        line3(c, new float[]{0.55f, 0.48f, 0.62f},
                new float[]{1.38f, 0.50f, 1.10f},
                on ? ActuatorVisualView.FUEL : Color.rgb(80, 96, 112),
                on ? 6f : 4f);
        if (on && animating()) {
            for (int i = 0; i < 8; i++) {
                float t = (elapsed() * 1.5f + i / 8f) % 1f;
                float x = -1.42f + (1.28f + 1.42f) * t;
                float y = t < 0.72f ? 0.18f + 0.30f * (t / 0.72f)
                        : 0.48f + 0.02f * ((t - 0.72f) / 0.28f);
                float z = t < 0.72f ? 0.60f + 0.02f * (t / 0.72f)
                        : 0.62f + 0.48f * ((t - 0.72f) / 0.28f);
                PointF fp = project(x, y, z);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(alpha(ActuatorVisualView.FUEL, 230));
                c.drawCircle(fp.x, fp.y, 4.5f, paint);
            }
        }
        // Rele na caixa de fusiveis do cofre.
        float[] relay = {0.72f, 0.68f, 1.04f};
        if (on) halo(c, relay, 26f, color);
        box(c, 0.62f, 0.84f, 0.58f, 0.78f, 0.96f, 1.10f,
                on ? alpha(color, 240) : Color.rgb(52, 64, 78),
                on ? alpha(color, 200) : Color.rgb(34, 44, 56),
                on ? alpha(color, 220) : Color.rgb(42, 54, 68),
                Color.rgb(18, 26, 36));
    }


    private void drawOptionalActuator(Canvas c) {
        if (!selected.optionalEquipment) return;
        int color = stateColor();
        float[] center;
        switch (selected) {
            case AC_RELAY:
                center = new float[]{0.72f, 0.68f, 1.04f};
                break;
            case PTC_1:
            case PTC_2:
            case PTC_3:
                center = new float[]{0.42f, 0.18f, 0.92f};
                break;
            default:
                center = new float[]{0.42f, 0.18f, 0.92f};
                break;
        }
        halo(c, center, 38f, color);
        PointF p = project(center[0], center[1], center[2]);
        float r = Math.min(getWidth(), getHeight()) * 0.052f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(alpha(color, 235));
        c.drawOval(new RectF(p.x - r, p.y - r * 0.72f,
                p.x + r, p.y + r * 0.72f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5f);
        paint.setColor(Color.WHITE);
        c.drawOval(new RectF(p.x - r, p.y - r * 0.72f,
                p.x + r, p.y + r * 0.72f), paint);
        if (animating()) {
            float pulse = 0.5f + 0.5f *
                    (float) Math.sin(elapsed() * Math.PI * 6);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(ActuatorVisualView.AMBER,
                    Math.round(90 + 150 * pulse)));
            c.drawCircle(p.x, p.y, r * (0.22f + 0.18f * pulse), paint);
        }
    }

    private float[] sensorPosition(SensorPoint sensor) {
        switch (sensor) {
            case RPM: return new float[]{0.88f, -0.56f, 0.62f};
            case SPEED: return new float[]{0.78f, -0.64f, 0.52f};
            case COOLANT: return new float[]{1.62f, -0.44f, 0.94f};
            case INTAKE: return new float[]{0.86f, -0.48f, 1.04f};
            case THROTTLE: return new float[]{1.08f, -0.16f, 1.10f};
            case PEDAL: return new float[]{0.52f, 0.42f, 0.58f};
            case MAP: return new float[]{1.22f, 0.28f, 1.12f};
            case LAMBDA1: return new float[]{1.86f, -0.18f, 0.48f};
            case LAMBDA2: return new float[]{1.55f, -0.24f, 0.24f};
            case VOLTAGE: return new float[]{0.78f, 0.56f, 1.02f};
            case FUEL_TRIM: return new float[]{1.38f, 0.10f, 1.14f};
            case TIMING: return new float[]{1.21f, 0.02f, 1.20f};
            case LOAD: return new float[]{1.32f, 0f, 0.96f};
            case KNOCK: return new float[]{1.38f, 0f, 1.02f};
            default: return new float[]{1.32f, 0f, 1.0f};
        }
    }

    private void drawSensors(Canvas c) {
        for (SensorPoint sensor : SensorPoint.values()) {
            boolean on = sensor == selectedSensor;
            float[] pos = sensorPosition(sensor);
            PointF p = project(pos[0], pos[1], pos[2]);
            if (on) halo(c, pos, 30f, ActuatorVisualView.ACCENT);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(on ? Color.WHITE
                    : alpha(ActuatorVisualView.ACCENT, 105));
            c.drawCircle(p.x, p.y, on ? 8f : 3f, paint);
            if (on) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(4f);
                paint.setColor(ActuatorVisualView.ACCENT);
                c.drawCircle(p.x, p.y, 11f, paint);
            }
        }
    }

    private void labelAt(Canvas c, String text, float[] p3, int color,
                         float size, boolean bold) {
        PointF p = project(p3[0], p3[1], p3[2]);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        paint.setFakeBoldText(bold);
        float tw = paint.measureText(text);
        paint.setColor(Color.argb(185, 10, 16, 24));
        c.drawRoundRect(new RectF(p.x - tw / 2 - 7, p.y - size - 4,
                p.x + tw / 2 + 7, p.y + 6), 8, 8, paint);
        paint.setColor(color);
        c.drawText(text, p.x, p.y, paint);
        paint.setFakeBoldText(false);
    }

    private void leaderLabel(Canvas c, String text, float[] anchor,
                             float dx, float dy, int color) {
        PointF a = project(anchor[0], anchor[1], anchor[2]);
        float lx = a.x + dx;
        float ly = a.y + dy;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(alpha(color, 210));
        c.drawLine(a.x, a.y, lx, ly, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawCircle(a.x, a.y, 4f, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(Math.max(13f, getWidth() * 0.027f));
        paint.setFakeBoldText(true);
        float tw = paint.measureText(text);
        lx = Math.max(tw / 2 + 8, Math.min(getWidth() - tw / 2 - 8, lx));
        ly = Math.max(24f, Math.min(getHeight() - 34f, ly));
        paint.setColor(Color.argb(205, 10, 16, 24));
        c.drawRoundRect(new RectF(lx - tw / 2 - 8, ly - 20,
                lx + tw / 2 + 8, ly + 7), 9, 9, paint);
        paint.setColor(color);
        c.drawText(text, lx, ly, paint);
        paint.setFakeBoldText(false);
    }

    private void drawLabels(Canvas c, float w, float h) {
        if (selectedSensor != null) {
            leaderLabel(c, selectedSensor.label,
                    sensorPosition(selectedSensor),
                    0, -h * 0.17f, ActuatorVisualView.ACCENT);
            return;
        }
        int color = stateColor();
        switch (selected) {
            case THROTTLE:
                leaderLabel(c, "Borboleta", new float[]{1.08f, -0.16f, 1.10f},
                        -w * 0.08f, -h * 0.16f, color);
                break;
            case FUEL_PUMP:
                leaderLabel(c, "Bomba", new float[]{-1.50f, 0f, 0.62f},
                        -w * 0.04f, h * 0.16f, color);
                leaderLabel(c, "Relé", new float[]{0.72f, 0.68f, 1.04f},
                        -w * 0.10f, -h * 0.10f, color);
                break;
            case FAN_LOW:
            case FAN_HIGH:
                leaderLabel(c, selected.title, new float[]{1.91f, 0f, 0.72f},
                        w * 0.10f, -h * 0.13f, color);
                break;
            case CANISTER:
                leaderLabel(c, "Cânister", new float[]{1.72f, 0.62f, 0.92f},
                        w * 0.08f, h * 0.12f, color);
                break;
            case AC_RELAY:
                leaderLabel(c, selected.title,
                        new float[]{0.72f, 0.68f, 1.04f},
                        -w * 0.08f, -h * 0.14f, color);
                break;
            case PTC_1:
            case PTC_2:
            case PTC_3:
                leaderLabel(c, selected.title,
                        new float[]{0.42f, 0.18f, 0.92f},
                        -w * 0.04f, -h * 0.16f, color);
                break;
            default:
                leaderLabel(c, selected.title,
                        new float[]{1.38f, injectorY(selected.ordinal()), 1.10f},
                        w * 0.02f, -h * 0.18f, color);
                break;
        }
    }

    private void drawOverlay(Canvas c, float w, float h) {
        String bottom;
        int color;
        if (selectedSensor != null) {
            bottom = "Sensor";
            color = Color.rgb(220, 228, 236);
        } else if (visualState == VisualState.RUNNING) {
            bottom = "● TESTANDO";
            color = ActuatorVisualView.AMBER;
        } else if (visualState == VisualState.CONFIRMED) {
            bottom = "✓ CONCLUÍDO";
            color = ActuatorVisualView.GREEN;
        } else if (visualState == VisualState.FAILED) {
            bottom = "✕ FALHA";
            color = ActuatorVisualView.RED;
        } else {
            bottom = "Atuador";
            color = Color.rgb(220, 228, 236);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setFakeBoldText(visualState != VisualState.SELECTED);
        paint.setTextSize(Math.max(13f, w * 0.032f));
        float bw = paint.measureText(bottom);
        float pulse = visualState == VisualState.RUNNING
                ? 0.5f + 0.5f * (float) Math.sin(elapsed() * Math.PI * 5)
                : 0f;
        paint.setColor(visualState == VisualState.RUNNING
                ? Color.argb(Math.round(190 + 55 * pulse), 69, 26, 3)
                : Color.argb(205, 10, 16, 24));
        c.drawRoundRect(new RectF(12, h - 48, 32 + bw, h - 12),
                12, 12, paint);
        if (visualState == VisualState.RUNNING) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f + 2f * pulse);
            paint.setColor(color);
            c.drawRoundRect(new RectF(12, h - 48, 32 + bw, h - 12),
                    12, 12, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        paint.setColor(color);
        c.drawText(bottom, 22, h - 24, paint);
        paint.setFakeBoldText(false);
    }
}
