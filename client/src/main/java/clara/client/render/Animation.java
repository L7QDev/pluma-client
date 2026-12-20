package clara.client.render;

import java.awt.Color;

/**
 * Frame-time independent easing, spring smoothing, and color utilities.
 */
public final class Animation {
    private static long lastFrameNanos = System.nanoTime();
    private static float deltaSeconds = 1.0f / 60.0f;

    private Animation() {
    }

    public static void tickFrame() {
        long now = System.nanoTime();
        float dt = (now - lastFrameNanos) / 1_000_000_000.0f;
        lastFrameNanos = now;
        if (dt <= 0.0f || Float.isNaN(dt)) {
            dt = 1.0f / 240.0f;
        } else if (dt > 0.1f) {
            dt = 0.1f;
        }
        deltaSeconds = dt;
    }

    public static float getDeltaSeconds() {
        return deltaSeconds;
    }

    public static float smooth(float current, float target, float speed) {
        float factor = 1.0f - (float) Math.exp(-speed * deltaSeconds);
        float next = current + (target - current) * factor;
        return Math.abs(target - next) < 0.0005f ? target : next;
    }

    public static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    public static int withAlpha(int rgb, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    public static int lerpColor(int fromArgb, int toArgb, float t) {
        float k = clamp(t, 0.0f, 1.0f);
        int fa = (fromArgb >>> 24) & 0xFF;
        int fr = (fromArgb >>> 16) & 0xFF;
        int fg = (fromArgb >>> 8) & 0xFF;
        int fb = fromArgb & 0xFF;

        int ta = (toArgb >>> 24) & 0xFF;
        int tr = (toArgb >>> 16) & 0xFF;
        int tg = (toArgb >>> 8) & 0xFF;
        int tb = toArgb & 0xFF;

        int a = Math.round(fa + (ta - fa) * k);
        int r = Math.round(fr + (tr - fr) * k);
        int g = Math.round(fg + (tg - fg) * k);
        int b = Math.round(fb + (tb - fb) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int chromaColor(float speed, float saturation, float brightness, long offsetMs) {
        long cycle = (long) (4000.0f / Math.max(0.1f, speed));
        float hue = ((System.currentTimeMillis() + offsetMs) % cycle) / (float) cycle;
        return Color.HSBtoRGB(hue, clamp(saturation, 0f, 1f), clamp(brightness, 0f, 1f));
    }
}
