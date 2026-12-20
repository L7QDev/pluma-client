package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;

/**
 * Lunar-style DamageTint: displays a subtle crimson edge vignette when player health drops low.
 */
public final class DamageTintModule extends Module {
    private final NumberSetting thresholdHearts = addSetting(
            new NumberSetting("threshold", "Limiar de vida (corações)", 5.0f, 1.0f, 9.0f, 0.5f));
    private final NumberSetting maxIntensity = addSetting(
            new NumberSetting("intensity", "Intensidade da vinheta", 0.55f, 0.15f, 0.90f, 0.05f));

    private float smoothAlpha;

    public DamageTintModule() {
        super("damage_tint", "DamageTint", "Vinheta vermelha nas bordas quando sua vida fica baixa.", Category.VISUAL, false);
    }

    public void renderOverlay() {
        if (!isEnabled()) {
            smoothAlpha = 0.0f;
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (!b.hasPlayer()) {
            return;
        }
        float hearts = b.getPlayerHealth() * 0.5f;
        float limit = thresholdHearts.getFloat();
        float target = 0.0f;
        if (hearts > 0.0f && hearts < limit) {
            float deficit = Animation.clamp((limit - hearts) / Math.max(0.5f, limit), 0.0f, 1.0f);
            target = deficit * maxIntensity.getFloat();
        }
        smoothAlpha = Animation.smooth(smoothAlpha, target, 8.0f);
        if (smoothAlpha < 0.015f) {
            return;
        }
        int dispW = Math.max(1, b.getDisplayWidth());
        int dispH = Math.max(1, b.getDisplayHeight());
        int alpha = Math.min(200, Math.round(smoothAlpha * 255.0f));
        int edgeCol = (alpha << 24) | 0xD81B2A;
        int clear = 0x00D81B2A;
        float bandH = dispH * 0.18f;
        float bandW = dispW * 0.14f;

        Render2D.beginPhysicalPass(dispW, dispH);
        try {
            Render2D.drawGradientV(0.0f, 0.0f, dispW, bandH, edgeCol, clear);
            Render2D.drawGradientV(0.0f, dispH - bandH, dispW, bandH, clear, edgeCol);
            Render2D.drawGradientH(0.0f, 0.0f, bandW, dispH, edgeCol, clear);
            Render2D.drawGradientH(dispW - bandW, 0.0f, bandW, dispH, clear, edgeCol);
        } finally {
            Render2D.endPhysicalPass();
        }
    }
}
