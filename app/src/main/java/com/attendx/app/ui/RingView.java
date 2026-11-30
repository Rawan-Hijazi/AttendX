package com.attendx.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.attendx.app.R;

/** Circular progress ring (focus score + class timer). Custom View drawn on a Canvas. */
public class RingView extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private float progress = 0f; // 0..1

    public RingView(Context context, AttributeSet attrs) {
        super(context, attrs);
        float stroke = Ui.dp(context, 10);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(stroke);
        track.setColor(ContextCompat.getColor(context, R.color.bg_muted));
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(stroke);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(ContextCompat.getColor(context, R.color.cyan));
    }

    public void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidate(); // redraw
    }

    public void setStrokeDp(int dp) {
        track.setStrokeWidth(Ui.dp(getContext(), dp));
        arc.setStrokeWidth(Ui.dp(getContext(), dp));
        invalidate();
    }

    public void setColorRes(int colorRes) {
        arc.setColor(ContextCompat.getColor(getContext(), colorRes));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float half = track.getStrokeWidth() / 2f;
        box.set(half, half, getWidth() - half, getHeight() - half);
        canvas.drawArc(box, 0, 360, false, track);
        canvas.drawArc(box, -90, 360 * progress, false, arc);
    }
}
