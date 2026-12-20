package clara.client.module.impl;

import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Real-time system clock HUD widget with cached SimpleDateFormat and 1-second formatting cache.
 */
public final class ClockModule extends HudModule {
    private final BooleanSetting showSeconds = addSetting(
            new BooleanSetting("seconds", "Mostrar segundos", false));
    private final BooleanSetting format12h = addSetting(
            new BooleanSetting("format_12h", "Formato 12 horas", false));

    private final Date reusableDate = new Date();
    private SimpleDateFormat cachedFmt;
    private String cachedPattern = "";
    private long lastFormattedSec = Long.MIN_VALUE;
    private String cachedText = "00:00";

    public ClockModule() {
        super("clock", "Clock", "Exibe a hora real do sistema diretamente no HUD.", false, 154.0f, 8.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        String pattern;
        if (format12h.isEnabled()) {
            pattern = showSeconds.isEnabled() ? "hh:mm:ss a" : "hh:mm a";
        } else {
            pattern = showSeconds.isEnabled() ? "HH:mm:ss" : "HH:mm";
        }
        long nowMs = System.currentTimeMillis();
        long nowSec = nowMs / 1000L;
        if (!pattern.equals(cachedPattern) || cachedFmt == null) {
            cachedPattern = pattern;
            cachedFmt = new SimpleDateFormat(pattern);
            lastFormattedSec = Long.MIN_VALUE;
        }
        if (nowSec != lastFormattedSec) {
            lastFormattedSec = nowSec;
            reusableDate.setTime(nowMs);
            cachedText = cachedFmt.format(reusableDate);
        }
        renderPill(cachedText);
    }
}
