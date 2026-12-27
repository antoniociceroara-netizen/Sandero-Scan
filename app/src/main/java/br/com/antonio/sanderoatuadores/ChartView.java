package br.com.antonio.sanderoatuadores;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.List;
import java.util.Locale;

/**
 * Gráfico de linha das amostras reais de um sensor, com eixo Y
 * (mínimo/médio/máximo da escala), eixo de tempo e estado vazio
 * honesto. Não desenha nada sem amostras.
 */
public final class ChartView extends View {
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean compact;
    private ChartSeries.Series series;
    private String unit = "";
    private String emptyTitle = "Sem amostras";
    private String emptySubtitle = "conecte para ler automaticamente";
    private int decimals;

    public ChartView(Context context) {
        super(context);
        gridPaint.setColor(Color.rgb(45, 60, 82));
        gridPaint.setStrokeWidth(dp(1));
        linePaint.setColor(ActuatorVisualView.ACCENT);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dp(2.5f));
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setColor(Color.argb(38, 56, 189, 248));
        fillPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(ActuatorVisualView.AMBER);
        dotPaint.setStyle(Paint.Style.FILL);
        labelPaint.setColor(ActuatorVisualView.MUTED);
        labelPaint.setTextSize(dp(11));
        emptyPaint.setColor(ActuatorVisualView.MUTED);
        emptyPaint.setTextSize(dp(15));
        emptyPaint.setTextAlign(Paint.Align.CENTER);
    }

    /** Mini-gráfico de cartão: rótulos menores, mesma série real. */
    public void setCompact(boolean compact) {
        this.compact = compact;
        labelPaint.setTextSize(dp(compact ? 9 : 11));
        emptyPaint.setTextSize(dp(compact ? 13 : 15));
        invalidate();
    }

    public void setEmptyMessage(String title, String subtitle) {
        emptyTitle = title == null ? "Sem amostras" : title;
        emptySubtitle = subtitle == null ? "" : subtitle;
        invalidate();
    }

    public void setSeries(ChartSeries.Series series, String unit,
                          int decimals) {
        this.series = series;
        this.unit = unit == null ? "" : unit;
        this.decimals = decimals;
        invalidate();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        if (width <= 0 || height <= 0) return;

        if (series == null || series.isEmpty()) {
            canvas.drawText(emptyTitle, width / 2f,
                    height / 2f - dp(4), emptyPaint);
            Paint small = new Paint(emptyPaint);
            small.setTextSize(dp(12));
            if (!compact) {
                canvas.drawText(emptySubtitle,
                        width / 2f,
                        height / 2f + dp(18), small);
            }
            return;
        }

        // Área do gráfico: rótulos Y à esquerda, tempo embaixo.
        float left = dp(compact ? 52 : 64);
        float right = width - dp(12);
        float top = dp(compact ? 8 : 14);
        float bottom = height - dp(compact ? 18 : 26);
        if (right <= left || bottom <= top) return;

        double axisMin = series.axisMin();
        double axisMax = series.axisMax();
        double range = axisMax - axisMin;
        long firstMs = series.firstMs();
        long spanMs = Math.max(1, series.spanMs());

        // Grade horizontal + escala Y (máx / meio / mín do eixo).
        for (int i = 0; i <= 2; i++) {
            float y = top + (bottom - top) * i / 2f;
            canvas.drawLine(left, y, right, y, gridPaint);
            double value = axisMax - range * i / 2.0;
            String label = ChartSeries.format(value, decimals, unit);
            labelPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(label, left - dp(6), y + dp(4), labelPaint);
        }

        // Eixo de tempo: início relativo e "agora".
        labelPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("-" + ChartSeries.formatDuration(series.spanMs()),
                left, height - dp(8), labelPaint);
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("agora", right, height - dp(8), labelPaint);

        List<ChartSeries.Point> points = series.points;
        Path line = new Path();
        Path fill = new Path();
        float lastX = 0;
        float lastY = 0;
        for (int i = 0; i < points.size(); i++) {
            ChartSeries.Point p = points.get(i);
            float x = points.size() == 1
                    ? (left + right) / 2f
                    : left + (right - left)
                            * (p.timestampMs - firstMs) / (float) spanMs;
            float y = bottom - (float) ((p.value - axisMin) / range)
                    * (bottom - top);
            if (i == 0) {
                line.moveTo(x, y);
                fill.moveTo(x, bottom);
                fill.lineTo(x, y);
            } else {
                line.lineTo(x, y);
                fill.lineTo(x, y);
            }
            lastX = x;
            lastY = y;
        }
        if (points.size() > 1) {
            fill.lineTo(lastX, bottom);
            fill.close();
            canvas.drawPath(fill, fillPaint);
            canvas.drawPath(line, linePaint);
        }
        canvas.drawCircle(lastX, lastY, dp(4.5f), dotPaint);

        // Valor atual junto ao último ponto, sem sair da área.
        String current = ChartSeries.format(
                series.current, decimals, unit);
        Paint currentPaint = new Paint(labelPaint);
        currentPaint.setColor(ActuatorVisualView.TEXT);
        currentPaint.setFakeBoldText(true);
        float textWidth = currentPaint.measureText(current);
        float textX = Math.min(lastX + dp(8), right - textWidth);
        textX = Math.max(textX, left);
        float textY = Math.max(top + dp(12), lastY - dp(8));
        currentPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(current, textX, textY, currentPaint);
    }

    /** Descrição acessível com os números reais da série. */
    public String describe(String sensorName) {
        if (series == null || series.isEmpty()) {
            return "Gráfico de " + sensorName + ": sem amostras";
        }
        return String.format(Locale.forLanguageTag("pt-BR"),
                "Gráfico de %s: %d amostras em %s, atual %s, "
                        + "mínimo %s, média %s, máximo %s",
                sensorName, series.count(),
                ChartSeries.formatDuration(series.spanMs()),
                ChartSeries.format(series.current, decimals, unit),
                ChartSeries.format(series.min, decimals, unit),
                ChartSeries.format(series.average, decimals, unit),
                ChartSeries.format(series.max, decimals, unit));
    }
}
