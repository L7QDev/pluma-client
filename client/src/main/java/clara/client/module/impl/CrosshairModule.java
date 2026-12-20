package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.ModeSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;

/**
 * Custom vector crosshair rendered in physical pixels with separate horizontal/vertical arms
 * and a live preview renderer shared with ModMenuScreen.
 */
public final class CrosshairModule extends Module {
    private final ModeSetting style = addSetting(
            new ModeSetting("style", "Estilo da mira", "Cruz", "Cruz", "Cruz + Ponto", "Ponto", "C\u00edrculo"));
    private final ModeSetting colorMode = addSetting(
            new ModeSetting("color", "Cor da mira", "Branco", "Branco", "Tema Pluma", "Ciano", "Vermelho", "Chroma"));
    private final NumberSetting widthH = addSetting(
            new NumberSetting("width_h", "Comprimento horizontal", 5.5f, 0.0f, 18.0f, 0.5f));
    private final NumberSetting heightV = addSetting(
            new NumberSetting("height_v", "Comprimento vertical", 5.5f, 0.0f, 18.0f, 0.5f));
    private final NumberSetting thicknessH = addSetting(
            new NumberSetting("thickness_h", "Espessura horizontal", 2.0f, 1.0f, 5.0f, 0.5f));
    private final NumberSetting thicknessV = addSetting(
            new NumberSetting("thickness_v", "Espessura vertical", 2.0f, 1.0f, 5.0f, 0.5f));
    private final NumberSetting gap = addSetting(
            new NumberSetting("gap", "Abertura central", 3.0f, 0.0f, 12.0f, 0.5f));
    private final BooleanSetting outline = addSetting(
            new BooleanSetting("outline", "Contorno escuro", true));

    public CrosshairModule() {
        super("custom_crosshair", "Crosshair", "Mira vetorial com ajustes horizontais, verticais e preview ao vivo.", Category.PVP, false);
    }

    public boolean shouldHideVanillaCrosshair() {
        return isEnabled();
    }

    public void renderOverlay() {
        if (!isEnabled()) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (!b.hasWorld() || b.getCurrentScreen() != null || b.getThirdPersonView() != 0) {
            return;
        }
        int dispW = Math.max(1, b.getDisplayWidth());
        int dispH = Math.max(1, b.getDisplayHeight());
        float scale = Math.max(1.0f, Math.min(dispW / 1280.0f, dispH / 720.0f));

        Render2D.beginPhysicalPass(dispW, dispH);
        try {
            drawCrosshairAt(dispW * 0.5f, dispH * 0.5f, scale);
        } finally {
            Render2D.endPhysicalPass();
        }
    }

    /**
     * Renders the configured crosshair centered at physical pixel coordinates (cx, cy).
     * Used both in-game and in the live settings preview card.
     */
    public void drawCrosshairAt(float cx, float cy, float scale) {
        float wH = widthH.getFloat() * scale * 1.4f;
        float hV = heightV.getFloat() * scale * 1.4f;
        float tH = Math.max(1.0f, thicknessH.getFloat() * scale);
        float tV = Math.max(1.0f, thicknessV.getFloat() * scale);
        float gp = gap.getFloat() * scale * 1.2f;
        int col = resolveColor();
        boolean drawOutline = outline.isEnabled();

        if (style.is("C\u00edrculo")) {
            float r = Math.max(2.0f, (wH + hV) * 0.5f + gp);
            float th = (tH + tV) * 0.5f;
            if (drawOutline) {
                Render2D.drawRoundedRectBorderPx(cx - r - 1.0f, cy - r - 1.0f, (r + 1.0f) * 2.0f, (r + 1.0f) * 2.0f,
                        r + 1.0f, th + 2.0f, 0x00000000, 0xCC000000);
            }
            Render2D.drawRoundedRectBorderPx(cx - r, cy - r, r * 2.0f, r * 2.0f, r, th, 0x00000000, col);
            drawDot(cx, cy, Math.max(2.0f, th), col, drawOutline);
            return;
        }

        if (style.is("Ponto")) {
            float d = Math.max(2.5f, ((tH + tV) * 0.5f) * 1.6f);
            drawDot(cx, cy, d, col, drawOutline);
            return;
        }

        // Cruz / Cruz + Ponto with independent horizontal and vertical dimensions
        if (wH > 0.2f) {
            drawBar(cx - gp - wH, cy - tH * 0.5f, wH, tH, col, drawOutline);
            drawBar(cx + gp, cy - tH * 0.5f, wH, tH, col, drawOutline);
        }
        if (hV > 0.2f) {
            drawBar(cx - tV * 0.5f, cy - gp - hV, tV, hV, col, drawOutline);
            drawBar(cx - tV * 0.5f, cy + gp, tV, hV, col, drawOutline);
        }
        if (style.is("Cruz + Ponto")) {
            drawDot(cx, cy, Math.max(2.0f, Math.min(tH, tV)), col, drawOutline);
        }
    }

    private static void drawBar(float x, float y, float w, float h, int col, boolean outline) {
        if (outline) {
            Render2D.drawRect(x - 1.0f, y - 1.0f, w + 2.0f, h + 2.0f, 0xCC000000);
        }
        Render2D.drawRect(x, y, w, h, col);
    }

    private static void drawDot(float cx, float cy, float d, int col, boolean outline) {
        float h = d * 0.5f;
        if (outline) {
            Render2D.drawRect(cx - h - 1.0f, cy - h - 1.0f, d + 2.0f, d + 2.0f, 0xCC000000);
        }
        Render2D.drawRect(cx - h, cy - h, d, d, col);
    }

    private int resolveColor() {
        if (colorMode.is("Tema Pluma")) return Render2D.getAccent();
        if (colorMode.is("Ciano")) return 0xFF38BDF8;
        if (colorMode.is("Vermelho")) return 0xFFFF4D6D;
        if (colorMode.is("Chroma")) return 0xFF000000 | (Animation.chromaColor(1.0f, 0.75f, 1.0f, 0L) & 0x00FFFFFF);
        return 0xFFFFFFFF;
    }
}
