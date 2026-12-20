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
 * Native in-place enhancement of Minecraft 1.8.9 GuiIngame.renderBossHealth (avo.j).
 * Preserves 100% of vanilla BossStatus timers, server boss updates, Resource Pack icons.png textures,
 * and native FontRenderer rendering. Disabling restores pure vanilla behavior.
 */
public final class BossbarModule extends HudModule {
    private static final int BAR_W = 182;
    private static final int BAR_H = 5;

    private final ModeSetting barTint = addSetting(
            new ModeSetting("bar_tint", "Cor da barra nativa", "Vanilla (Pack)", "Vanilla (Pack)", "Pluma Accent", "Chroma RGB"));
    private final NumberSetting barOpacity = addSetting(
            new NumberSetting("bar_opacity", "Opacidade da barra", 1.0f, 0.15f, 1.0f, 0.05f));
    private final NumberSetting bgOpacity = addSetting(
            new NumberSetting("bg_opacity", "Opacidade do fundo", 0.45f, 0.0f, 1.0f, 0.05f));
    private final BooleanSetting showBar = addSetting(
            new BooleanSetting("show_bar", "Mostrar barra de vida", true));
    private final BooleanSetting showText = addSetting(
            new BooleanSetting("show_text", "Mostrar t\u00edtulo", true));
    private final BooleanSetting textShadow = addSetting(
            new BooleanSetting("text_shadow", "Sombra no t\u00edtulo", true));
    private final BooleanSetting hideAll = addSetting(
            new BooleanSetting("hide_all", "Ocultar Bossbar totalmente", false));

    // Scratch state for active native GuiIngame.renderBossHealth pass (client render thread only)
    private boolean nativeActive;
    private boolean nativeSuppress;
    private boolean matrixPushed;

    public BossbarModule() {
        super("bossbar", "Bossbar", "Aprimora a Bossbar nativa preservando Resource Pack, posi\u00e7\u00e3o e escala.", Category.HUD, true, 220.0f, 6.0f);
        this.showBackground.set(false);
        this.showBorder.set(false);
        setNormalizedPosition(0.5f, 0.015f);
        setDimensions(BAR_W, 15.0f);
    }

    public void onNativeBegin(Object guiIngame) {
        nativeActive = false;
        nativeSuppress = false;
        matrixPushed = false;
        if (!isEnabled()) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        String bossName = b.getBossName();
        int barTime = b.getBossStatusBarTime();
        // Match vanilla GuiIngame.renderBossHealth early-return guard so GL matrix stack stays strictly balanced.
        if (bossName == null || barTime <= 0) {
            return;
        }
        if (hideAll.isEnabled() || ClaraClient.get().isHudEditorOpen()) {
            nativeActive = true;
            nativeSuppress = true;
            return;
        }
        boolean drawBar = showBar.isEnabled();
        boolean drawText = showText.isEnabled();
        if (!drawBar && !drawText) {
            nativeActive = true;
            nativeSuppress = true;
            return;
        }

        int[] metrics = b.getScaledMetrics();
        int sw = metrics[0];
        int sh = metrics[1];

        int origLeft = sw / 2 - BAR_W / 2;
        int origTop = drawText ? 2 : 12;
        int rawH = (drawText && drawBar) ? 15 : (drawText ? 10 : BAR_H);
        setDimensions(BAR_W, rawH);

        float targetX = getRenderX(sw);
        float targetY = getRenderY(sh);
        float s = getScale();

        GL11.glPushMatrix();
        GL11.glTranslatef(targetX, targetY, 0.0f);
        GL11.glScalef(s, s, 1.0f);
        GL11.glTranslatef(-origLeft, -origTop, 0.0f);
        matrixPushed = true;
        nativeActive = true;

        if (showBackground.isEnabled() && bgOpacity.getFloat() > 0.01f) {
            int titleW = drawText ? b.getStringWidth(bossName) : 0;
            int boxHalfW = Math.max(BAR_W / 2, titleW / 2 + 2) + 4;
            int cx = sw / 2;
            int bl = cx - boxHalfW;
            int br = cx + boxHalfW;
            int bt = origTop - 2;
            int bb = origTop + rawH + 2;
            int alpha = Math.max(0, Math.min(255, Math.round(bgOpacity.getFloat() * 255.0f)));
            b.drawVanillaRect(bl, bt, br, bb, (alpha << 24) | 0x081112);
            if (showBorder.isEnabled()) {
                int borderCol = Animation.withAlpha(Render2D.getAccent(), Math.min(200, alpha + 45));
                drawThinBorder(b, bl, bt, br, bb, borderCol);
            }
            // Gui.drawRect disables blend at exit; restore blend for textured bossbar pass (icons.png stays bound).
            b.glStateEnableBlend();
            b.glStateTryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            b.setGlStateColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    public void onNativeBar(Object guiIngame, int x, int y, int u, int v, int w, int h, int callIdx) {
        MinecraftBridge b = MinecraftBridge.get();
        if (!nativeActive) {
            b.drawVanillaTexturedModalRect(guiIngame, x, y, u, v, w, h);
            return;
        }
        if (nativeSuppress || !showBar.isEnabled()) {
            return;
        }
        // Vanilla 1.8.9 draws the empty bossbar (u=0,v=74) twice consecutively (callIdx 0 & 1).
        // Skip the redundant duplicate draw for cleaner transparency and one fewer GPU draw call.
        if (callIdx == 1) {
            return;
        }
        applyNativeBarColor(b);
        b.drawVanillaTexturedModalRect(guiIngame, x, y, u, v, w, h);
        b.setGlStateColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    public int onNativeText(Object font, String text, float x, float y, int vanillaColor) {
        MinecraftBridge b = MinecraftBridge.get();
        if (!nativeActive) {
            return b.drawVanillaStringShadow(font, text, x, y, vanillaColor);
        }
        if (nativeSuppress || !showText.isEnabled()) {
            return 0;
        }
        int col = resolveTitleColor(vanillaColor);
        return b.drawVanillaString(font, text, x, y, col, textShadow.isEnabled());
    }

    public void onNativeEnd() {
        if (matrixPushed) {
            GL11.glPopMatrix();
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
        // Live rendering is performed natively inside GuiIngame.renderBossHealth (avo.j).
        if (!previewMode) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        boolean drawText = showText.isEnabled();
        boolean drawBar = showBar.isEnabled();
        if (!drawText && !drawBar) {
            drawText = true;
            drawBar = true;
        }

        String previewName = "\u00a7a\u00a7lWither \u00a77(Bossbar Nativa)";
        int rawH = (drawText && drawBar) ? 15 : (drawText ? 10 : BAR_H);
        setDimensions(BAR_W, rawH);

        if (showBackground.isEnabled() && bgOpacity.getFloat() > 0.01f) {
            Render2D.prepareForMinecraftDraw();
            int alpha = Math.max(0, Math.min(255, Math.round(bgOpacity.getFloat() * 255.0f)));
            b.drawVanillaRect(-4, -2, BAR_W + 4, rawH + 2, (alpha << 24) | 0x081112);
            if (showBorder.isEnabled()) {
                drawThinBorder(b, -4, -2, BAR_W + 4, rawH + 2, Animation.withAlpha(Render2D.getAccent(), Math.min(200, alpha + 45)));
            }
            Render2D.notifyExternalGlMutated();
        }

        int barY = drawText ? 10 : 0;
        if (drawBar) {
            Render2D.prepareForMinecraftDraw();
            boolean bound = b.bindGuiIcons();
            if (bound) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                b.glStateEnableBlend();
                b.glStateTryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
                applyNativeBarColor(b);
                drawIconsUvQuad(0, barY, 0, 74, BAR_W, BAR_H);
                drawIconsUvQuad(0, barY, 0, 79, Math.round(BAR_W * 0.78f), BAR_H);
                b.setGlStateColor(1.0f, 1.0f, 1.0f, 1.0f);
                Render2D.notifyExternalGlMutated();
            } else {
                Render2D.notifyExternalGlMutated();
                Render2D.drawRect(0.0f, barY, BAR_W, BAR_H, 0xFF421647);
                Render2D.drawRect(0.0f, barY, BAR_W * 0.78f, BAR_H, 0xFFD92BE3);
            }
        }

        if (drawText) {
            int tw = b.getStringWidth(previewName);
            Render2D.prepareForMinecraftDraw();
            b.drawString(previewName, (BAR_W - tw) * 0.5f, 0.0f, resolveTitleColor(0xFFFFFF), textShadow.isEnabled());
            Render2D.notifyExternalGlMutated();
        }
        b.setGlStateColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private void applyNativeBarColor(MinecraftBridge b) {
        float alpha = Animation.clamp(barOpacity.getFloat(), 0.10f, 1.0f);
        float r = 1.0f;
        float g = 1.0f;
        float bl = 1.0f;
        if (barTint.is("Pluma Accent")) {
            int acc = Render2D.getAccent();
            r = ((acc >>> 16) & 0xFF) / 255.0f;
            g = ((acc >>> 8) & 0xFF) / 255.0f;
            bl = (acc & 0xFF) / 255.0f;
        } else if (barTint.is("Chroma RGB")) {
            int ch = Animation.chromaColor(1.0f, 0.72f, 1.0f, 0L);
            r = ((ch >>> 16) & 0xFF) / 255.0f;
            g = ((ch >>> 8) & 0xFF) / 255.0f;
            bl = (ch & 0xFF) / 255.0f;
        }
        b.glStateEnableBlend();
        b.glStateTryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        b.setGlStateColor(r, g, bl, alpha);
    }

    private int resolveTitleColor(int vanillaColor) {
        if (chromaText.isEnabled()) {
            return 0xFF000000 | (Animation.chromaColor(1.0f, 0.65f, 1.0f, 0L) & 0x00FFFFFF);
        }
        return 0xFF000000 | (vanillaColor & 0x00FFFFFF);
    }

    private static void drawIconsUvQuad(float x, float y, int u, int v, int w, int h) {
        float f = 1.0f / 256.0f;
        float u0 = u * f;
        float v0 = v * f;
        float u1 = (u + w) * f;
        float v1 = (v + h) * f;
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(u0, v1);
        GL11.glVertex2f(x, y + h);
        GL11.glTexCoord2f(u1, v1);
        GL11.glVertex2f(x + w, y + h);
        GL11.glTexCoord2f(u1, v0);
        GL11.glVertex2f(x + w, y);
        GL11.glTexCoord2f(u0, v0);
        GL11.glVertex2f(x, y);
        GL11.glEnd();
    }

    private static void drawThinBorder(MinecraftBridge b, int l, int t, int r, int bot, int color) {
        b.drawVanillaRect(l, t, r, t + 1, color);
        b.drawVanillaRect(l, bot - 1, r, bot, color);
        b.drawVanillaRect(l, t + 1, l + 1, bot - 1, color);
        b.drawVanillaRect(r - 1, t + 1, r, bot - 1, color);
    }
}
