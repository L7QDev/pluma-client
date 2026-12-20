package clara.client.module.impl;

import clara.client.ClaraClient;
import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.ModeSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;
import org.lwjgl.opengl.GL11;

/**
 * Native in-place enhancement of Minecraft 1.8.9 GuiIngame.renderScoreboard (avo.a).
 * Preserves 100% of vanilla scoreboard data, server updates, team formatting, and native FontRenderer
 * (including Resource Pack & OptiFine HD fonts). Disabling restores pure vanilla behavior.
 */
public final class ScoreboardModule extends HudModule {
    private static final String PREVIEW_TITLE = "\u00a7a\u00a7lPLUMA CLIENT";
    private static final String[] PREVIEW_LINES = {
            "\u00a7717/12/2026  \u00a78PLM",
            " ",
            "Mapa: \u00a7aBedWars",
            "Kills: \u00a7a12",
            "Winstreak: \u00a7e8",
            "\u00a7awww.pluma.client"
    };
    private static final String[] PREVIEW_SCORES = {"\u00a7c6", "\u00a7c5", "\u00a7c4", "\u00a7c3", "\u00a7c2", "\u00a7c1"};

    private final BooleanSetting hideNumbers = addSetting(
            new BooleanSetting("hide_numbers", "Ocultar n\u00fameros vermelhos", true));
    private final BooleanSetting compactWidth = addSetting(
            new BooleanSetting("compact_width", "Compactar largura sem n\u00fameros", true));
    private final BooleanSetting textShadow = addSetting(
            new BooleanSetting("text_shadow", "Sombra no texto", true));
    private final NumberSetting bgOpacity = addSetting(
            new NumberSetting("bg_opacity", "Opacidade do fundo", 0.42f, 0.0f, 1.0f, 0.05f));
    private final ModeSetting bgStyle = addSetting(
            new ModeSetting("bg_style", "Cor do fundo", "Vanilla Escuro", "Vanilla Escuro", "Pluma Grafite", "Esmeralda Escuro"));
    private final BooleanSetting hideAll = addSetting(
            new BooleanSetting("hide_all", "Ocultar Scoreboard totalmente", false));

    // Scratch state for active native GuiIngame.renderScoreboard pass (client render thread only)
    private final int[] measureBuf = new int[6];
    private boolean nativeActive;
    private boolean nativeSuppress;
    private boolean matrixPushed;
    private boolean activeCompact;
    private int origLeft;
    private int origTop;
    private int origBottom;
    private int activeRight;
    private int displayWidth;

    public ScoreboardModule() {
        super("scoreboard", "Scoreboard", "Aprimora o Scoreboard nativo: posi\u00e7\u00e3o, escala, fundo, sombra e n\u00fameros.", Category.HUD, true, 520.0f, 130.0f);
        setNormalizedPosition(1.0f, 0.45f);
        setDimensions(118.0f, 64.0f);
    }

    public void onNativeBegin(Object guiIngame, Object scoreObjective, Object scaledRes) {
        nativeActive = false;
        nativeSuppress = false;
        matrixPushed = false;
        if (!isEnabled()) {
            return;
        }
        if (hideAll.isEnabled() || ClaraClient.get().isHudEditorOpen()) {
            nativeActive = true;
            nativeSuppress = true;
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (!b.measureNativeScoreboard(scoreObjective, scaledRes, measureBuf)) {
            return;
        }
        int lineCount = measureBuf[0];
        int fullMaxW = measureBuf[1];
        int noNumMaxW = measureBuf[2];
        int sw = measureBuf[3];
        int sh = measureBuf[4];
        int fontH = Math.max(8, measureBuf[5]);
        if (lineCount <= 0) {
            return;
        }

        int j1 = lineCount * fontH;
        origBottom = sh / 2 + j1 / 3;
        origTop = origBottom - (lineCount + 1) * fontH - 1;
        origLeft = sw - fullMaxW - 5;

        activeCompact = hideNumbers.isEnabled() && compactWidth.isEnabled();
        displayWidth = (activeCompact ? noNumMaxW : fullMaxW) + 4;
        activeRight = origLeft + displayWidth;
        int totalH = origBottom - origTop;

        setDimensions(displayWidth, totalH);

        float targetX = getRenderX(sw);
        float targetY = getRenderY(sh);
        float s = getScale();

        GL11.glPushMatrix();
        GL11.glTranslatef(targetX, targetY, 0.0f);
        GL11.glScalef(s, s, 1.0f);
        GL11.glTranslatef(-origLeft, -origTop, 0.0f);
        matrixPushed = true;
        nativeActive = true;
    }

    public void onNativeRect(int left, int top, int right, int bottom, int vanillaColor, int role) {
        MinecraftBridge b = MinecraftBridge.get();
        if (!nativeActive) {
            b.drawVanillaRect(left, top, right, bottom, vanillaColor);
            return;
        }
        if (nativeSuppress) {
            return;
        }
        if (!showBackground.isEnabled() || bgOpacity.getFloat() <= 0.01f) {
            return;
        }
        int adjRight = activeCompact ? activeRight : right;
        int col = resolveBackgroundColor(role == 1);
        b.drawVanillaRect(left, top, adjRight, bottom, col);
    }

    public int onNativeText(Object font, String text, int x, int y, int vanillaColor, int role) {
        MinecraftBridge b = MinecraftBridge.get();
        if (!nativeActive) {
            return b.drawVanillaStringPlain(font, text, x, y, vanillaColor);
        }
        if (nativeSuppress) {
            return 0;
        }
        if (role == 1 && hideNumbers.isEnabled()) {
            return 0;
        }
        int drawX = x;
        if (role == 2 && activeCompact) {
            int tw = b.getVanillaStringWidth(font, text);
            drawX = (origLeft + 2) + ((displayWidth - 4) - tw) / 2;
        }
        int textCol = resolveNativeTextColor();
        return b.drawVanillaString(font, text, drawX, y, textCol, textShadow.isEnabled());
    }

    public void onNativeEnd() {
        if (matrixPushed) {
            MinecraftBridge b = MinecraftBridge.get();
            if (showBorder.isEnabled() && showBackground.isEnabled() && bgOpacity.getFloat() > 0.01f) {
                int borderCol = Animation.withAlpha(Render2D.getAccent(), 135);
                drawThinBorder(b, origLeft, origTop, activeRight, origBottom, borderCol);
            }
            GL11.glPopMatrix();
            b.setGlStateColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        nativeActive = false;
        nativeSuppress = false;
        matrixPushed = false;
    }

    @Override
    protected boolean isNativeLiveRendered() {
        return true;
    }

    @Override
    protected void renderHud(boolean previewMode) {
        // Live rendering is performed natively inside GuiIngame.renderScoreboard (avo.a).
        if (!previewMode) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        boolean showNums = !hideNumbers.isEnabled();
        boolean compact = hideNumbers.isEnabled() && compactWidth.isEnabled();
        boolean shadow = textShadow.isEnabled();

        int titleW = b.getStringWidth(PREVIEW_TITLE);
        int fullMaxW = titleW;
        int noNumMaxW = titleW;
        int colonW = b.getStringWidth(": ");
        for (int i = 0; i < PREVIEW_LINES.length; i++) {
            int lw = b.getStringWidth(PREVIEW_LINES[i]);
            if (lw > noNumMaxW) {
                noNumMaxW = lw;
            }
            int fw = lw + colonW + b.getStringWidth(PREVIEW_SCORES[i]);
            if (fw > fullMaxW) {
                fullMaxW = fw;
            }
        }

        int fontH = 9;
        int w = (compact ? noNumMaxW : fullMaxW) + 4;
        int h = (PREVIEW_LINES.length + 1) * fontH + 1;
        setDimensions(w, h);

        Render2D.prepareForMinecraftDraw();
        if (showBackground.isEnabled() && bgOpacity.getFloat() > 0.01f) {
            b.drawVanillaRect(0, 0, w, fontH, resolveBackgroundColor(true));
            b.drawVanillaRect(0, fontH, w, h, resolveBackgroundColor(false));
            if (showBorder.isEnabled()) {
                drawThinBorder(b, 0, 0, w, h, Animation.withAlpha(Render2D.getAccent(), 135));
            }
        }

        int textCol = resolveNativeTextColor();
        b.drawString(PREVIEW_TITLE, (w - titleW) * 0.5f, 1.0f, textCol, shadow);
        for (int i = 0; i < PREVIEW_LINES.length; i++) {
            int ly = fontH + 1 + i * fontH;
            b.drawString(PREVIEW_LINES[i], 2.0f, ly, textCol, shadow);
            if (showNums) {
                String num = PREVIEW_SCORES[i];
                int nw = b.getStringWidth(num);
                b.drawString(num, w - nw, ly, 0xFFFFFFFF, shadow);
            }
        }
        b.setGlStateColor(1.0f, 1.0f, 1.0f, 1.0f);
        Render2D.notifyExternalGlMutated();
    }

    private int resolveBackgroundColor(boolean isHeader) {
        int baseAlpha = Math.max(0, Math.min(255, Math.round(bgOpacity.getFloat() * 255.0f)));
        int alpha = isHeader ? Math.min(255, baseAlpha + 24) : baseAlpha;
        int rgb;
        if (bgStyle.is("Pluma Grafite")) {
            rgb = isHeader ? 0x0B1815 : 0x081112;
        } else if (bgStyle.is("Esmeralda Escuro")) {
            rgb = isHeader ? 0x0A241A : 0x061611;
        } else {
            rgb = 0x000000;
        }
        return (alpha << 24) | rgb;
    }

    private int resolveNativeTextColor() {
        if (chromaText.isEnabled()) {
            return 0xFF000000 | (Animation.chromaColor(1.0f, 0.65f, 1.0f, 0L) & 0x00FFFFFF);
        }
        return 0xFFFFFFFF;
    }

    private static void drawThinBorder(MinecraftBridge b, int l, int t, int r, int bot, int color) {
        b.drawVanillaRect(l, t, r, t + 1, color);
        b.drawVanillaRect(l, bot - 1, r, bot, color);
        b.drawVanillaRect(l, t + 1, l + 1, bot - 1, color);
        b.drawVanillaRect(r - 1, t + 1, r, bot - 1, color);
    }
}
