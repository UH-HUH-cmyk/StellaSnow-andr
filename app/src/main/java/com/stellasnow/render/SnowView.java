package com.stellasnow.render;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.View;
import android.view.WindowManager;

import com.stellasnow.config.SnowConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Canvas particle view. All animation runs on the main thread via Choreographer.
 */
public class SnowView extends View {

    private static final long FRAME_30 = 33_000_000L;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint testFill = new Paint();
    private final Paint testBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint testText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final Random random = new Random();
    private final ArrayList<Particle> particles = new ArrayList<Particle>();
    private final ArrayList<Bitmap> bitmaps = new ArrayList<Bitmap>();

    private SnowConfig config = new SnowConfig();
    private boolean testMode = false;
    private boolean running = false;
    private boolean attached = false;
    private long lastFrameNanos = 0L;
    private long lastDrawNanos = 0L;
    private float time = 0f;
    private float density = 1f;
    private int width;
    private int height;
    private float maxSize;
    private int particleCount = -1;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!running) return;
            if (!isShown() || getWindowVisibility() != VISIBLE) {
                stop();
                return;
            }
            if (testMode) {
                invalidate();
                running = false;
                return;
            }
            long now = frameTimeNanos;
            if (lastDrawNanos != 0L && config.fps == 30
                    && now - lastDrawNanos < FRAME_30) {
                Choreographer.getInstance().postFrameCallback(this);
                return;
            }
            lastDrawNanos = now;
            float dt;
            if (lastFrameNanos == 0L) {
                dt = 1f / 60f;
            } else {
                dt = (now - lastFrameNanos) / 1_000_000_000f;
            }
            lastFrameNanos = now;
            if (dt < 0f) dt = 0f;
            if (dt > 0.05f) dt = 0.05f;
            update(dt);
            invalidate();
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    public SnowView(Context context) {
        super(context);
        init();
    }

    public SnowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setBackgroundColor(Color.TRANSPARENT);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setSoundEffectsEnabled(false);
        paint.setFilterBitmap(true);
        testFill.setColor(0x33FF0000);
        testBorder.setColor(0xFFFF3B30);
        testBorder.setStyle(Paint.Style.STROKE);
        testBorder.setStrokeWidth(4f * density);
        testText.setColor(Color.WHITE);
        testText.setTextAlign(Paint.Align.CENTER);
        testText.setTypeface(Typeface.DEFAULT_BOLD);
    }

    public void setConfig(SnowConfig config) {
        if (config == null) return;
        SnowConfig next = config.copy();
        next.clamp();
        this.config = next;
        density = getResources().getDisplayMetrics().density;
        testBorder.setStrokeWidth(4f * density);
        particleCount = -1;
        initParticles();
        invalidate();
    }

    public void setBitmaps(List<Bitmap> newBitmaps) {
        BitmapLoader.safeRecycle(bitmaps);
        if (newBitmaps != null && !newBitmaps.isEmpty()) {
            bitmaps.addAll(newBitmaps);
            newBitmaps.clear();
        }
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            p.imageIndex = bitmaps.isEmpty() ? 0 : random.nextInt(bitmaps.size());
        }
        invalidate();
    }

    public void setTestMode(boolean testMode) {
        this.testMode = testMode;
        if (testMode) {
            stop();
            invalidate();
        } else {
            particleCount = -1;
            initParticles();
            start();
        }
    }

    public void start() {
        if (running) return;
        if (!attached || width <= 0 || height <= 0 || getVisibility() != VISIBLE) {
            return;
        }
        if (testMode) {
            invalidate();
            return;
        }
        running = true;
        lastFrameNanos = 0L;
        lastDrawNanos = 0L;
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    public void stop() {
        if (!running) return;
        running = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
    }

    public void release() {
        stop();
        BitmapLoader.safeRecycle(bitmaps);
        particles.clear();
    }

    private void initParticles() {
        particles.clear();
        if (width <= 0 || height <= 0 || testMode) {
            return;
        }
        maxSize = Math.max(1f, config.sizeDp * density * 1.35f);
        int count = Math.max(0, config.count);
        particleCount = count;
        for (int i = 0; i < count; i++) {
            Particle p = new Particle();
            spawn(p, true);
            particles.add(p);
        }
        invalidate();
    }

    private void spawn(Particle p, boolean initial) {
        float baseSize = Math.max(1f, config.sizeDp * density);
        p.size = baseSize * (0.72f + random.nextFloat() * 0.56f);
        p.baseX = random.nextFloat() * Math.max(1, width);
        if (initial) {
            p.y = random.nextFloat() * Math.max(1, height);
        } else {
            p.y = -p.size - random.nextFloat() * Math.max(1f, height * 0.2f);
        }
        p.vx = config.windDp * density * (0.75f + random.nextFloat() * 0.5f);
        p.vy = Math.max(20f, config.speedDp * density * (0.7f + random.nextFloat() * 0.6f));
        p.rotation = random.nextFloat() * 360f;
        p.rotationSpeed = config.rotate ? (-70f + random.nextFloat() * 140f) : 0f;
        p.alpha = config.opacity * (0.65f + random.nextFloat() * 0.35f);
        if (p.alpha < 0.05f) p.alpha = 0.05f;
        if (p.alpha > 1f) p.alpha = 1f;
        p.swayPhase = random.nextFloat() * (float) Math.PI * 2f;
        p.swayFreq = 0.6f + random.nextFloat() * 1.4f;
        p.swayAmp = config.sway ? baseSize * 0.45f * (0.4f + random.nextFloat()) : 0f;
        p.imageIndex = bitmaps.isEmpty() ? 0 : random.nextInt(bitmaps.size());
    }

    private void update(float dt) {
        time += dt;
        if (height <= 0) return;
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            p.baseX += p.vx * dt;
            p.y += p.vy * dt;
            p.rotation += p.rotationSpeed * dt;
            if (p.y > height + maxSize) {
                spawn(p, false);
                continue;
            }
            if (p.baseX < -maxSize * 2f) {
                p.baseX = width + maxSize;
            } else if (p.baseX > width + maxSize * 2f) {
                p.baseX = -maxSize;
            }
            if (p.rotation > 360f) p.rotation -= 360f;
            if (p.rotation < -360f) p.rotation += 360f;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (testMode) {
            drawTest(canvas);
            return;
        }
        if (bitmaps.isEmpty() || particles.isEmpty()) {
            return;
        }
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            int index = p.imageIndex % bitmaps.size();
            Bitmap bitmap = bitmaps.get(index);
            if (bitmap == null || bitmap.isRecycled() || bitmap.getHeight() <= 0) {
                continue;
            }
            float x = p.baseX + (float) Math.sin(time * p.swayFreq + p.swayPhase) * p.swayAmp;
            float y = p.y;
            float scale = p.size / bitmap.getHeight();
            matrix.reset();
            matrix.postTranslate(-bitmap.getWidth() / 2f, -bitmap.getHeight() / 2f);
            matrix.postRotate(p.rotation);
            matrix.postScale(scale, scale);
            matrix.postTranslate(x, y);
            paint.setAlpha((int) (p.alpha * 255f));
            canvas.drawBitmap(bitmap, matrix, paint);
        }
    }

    private void drawTest(Canvas canvas) {
        canvas.drawColor(0x33FF0000);
        testBorder.setStrokeWidth(4f * density);
        canvas.drawRect(3f * density, 3f * density,
                width - 3f * density, height - 3f * density, testBorder);
        testText.setTextSize(18f * density);
        canvas.drawText("STELLA SNOW", width / 2f, height / 2f - 6f * density, testText);
        testText.setTextSize(14f * density);
        canvas.drawText("锁屏测试层", width / 2f, height / 2f + 20f * density, testText);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        width = w;
        height = h;
        density = getResources().getDisplayMetrics().density;
        maxSize = Math.max(1f, config.sizeDp * density * 1.35f);
        initParticles();
        if (getVisibility() == VISIBLE) {
            start();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        if (getVisibility() == VISIBLE && width > 0 && height > 0) {
            start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && isShown()) {
            start();
        } else {
            stop();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && isShown()) {
            start();
        } else {
            stop();
        }
    }
}
