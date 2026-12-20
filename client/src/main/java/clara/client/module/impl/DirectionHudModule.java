package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;

/**
 * Lunar-style continuous top DirectionHUD compass bar with zero-allocation yaw access and degree text caching.
 */
public final class DirectionHudModule extends HudModule {
    private static final String[] CARDINALS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    private final NumberSetting barWidth = addSetting(
            new NumberSetting("bar_width", "Largura da b\u00fassola", 150.0f, 100.0f, 240.0f, 10.0f));
    private final BooleanSetting showDegrees = addSetting(
            new BooleanSetting("degrees", "Mostrar graus num\u00e9ricos", false));

    private int lastRoundedDeg = -1;
    private String cachedDegText = "180\u00b0";

    public DirectionHudModule() {
        super("direction_hud", "DirectionHUD", "B\u00fassola horizontal estilo Lunar com pontos cardeais.", false, 245.0f, 8.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        MinecraftBridge b = MinecraftBridge.get();
        float yaw = b.hasPlayer() ? b.getPlayerYaw() : 180.0f;
        float normYaw = ((yaw % 360.0f) + 360.0f) % 360.0f;

        float w = barWidth.getFloat();
        boolean degOn = showDegrees.isEnabled();
        float h = degOn ? 24.0f : 18.0f;
        setDimensions(w, h);

        int accent = Render2D.getAccent();
        if (showBackground.isEnabled()) {
            int bg = 0xAD081112;
            if (showBorder.isEnabled()) {
                int border = Animation.lerpColor(0x48EDFFF8, Animation.withAlpha(accent, 105), 0.35f);
                Render2D.drawRoundedRectBorder(0.0f, 0.0f, w, h, 4.0f, 0.75f, bg, border);
            } else {
                Render2D.drawRoundedRect(0.0f, 0.0f, w, h, 4.0f, bg);
            }
        }

        float pxPerDeg = w / 160.0f;
        float centerX = w * 0.5f;
        int baseTextCol = resolveTextColor();

        for (int deg = 0; deg < 360; deg += 15) {
            float delta = deg - normYaw;
            while (delta > 180.0f) delta -= 360.0f;
            while (delta < -180.0f) delta += 360.0f;
            float lx = centerX + delta * pxPerDeg;
            if (lx < 8.0f || lx > w - 8.0f) {
                continue;
            }
            if (deg % 45 == 0) {
                String lbl = CARDINALS[(deg / 45) & 7];
                int col = (deg % 90 == 0) ? accent : baseTextCol;
                Render2D.drawCenteredText(lbl, lx, 4.5f, col);
            } else {
                Render2D.drawRect(lx - 0.5f, 7.0f, 1.0f, 4.0f, 0x66A7CDB2);
            }
        }

        Render2D.drawRoundedRect(centerX - 1.0f, 1.0f, 2.0f, 3.0f, 1.0f, accent);

        if (degOn) {
            int rDeg = Math.round(normYaw);
            if (rDeg != lastRoundedDeg) {
                lastRoundedDeg = rDeg;
                cachedDegText = rDeg + "\u00b0";
            }
            Render2D.drawScaledText(cachedDegText, centerX, 15.5f, 0.75f, 0xFFA7CDB2, true);
        }
    }
}
