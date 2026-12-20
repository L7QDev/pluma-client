package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;

/**
 * Animated Keystrokes HUD (W/A/S/D + LMB/RMB with CPS + Spacebar).
 */
public final class KeystrokesModule extends HudModule {
    private final BooleanSetting showMouse = addSetting(
            new BooleanSetting("mouse_buttons", "Botões LMB / RMB", true));
    private final BooleanSetting showCpsOnMouse = addSetting(
            new BooleanSetting("mouse_cps", "CPS nos botões do mouse", true));
    private final BooleanSetting showSpace = addSetting(
            new BooleanSetting("space_bar", "Barra de espaço", true));

    private float animW;
    private float animA;
    private float animS;
    private float animD;
    private float animLmb;
    private float animRmb;
    private float animSpace;
    private int lastLmbCps = -1;
    private int lastRmbCps = -1;
    private String cachedLmbCps = "0 CPS";
    private String cachedRmbCps = "0 CPS";

    public KeystrokesModule() {
        super("keystrokes", "Keystrokes", "Teclas WASD, cliques LMB/RMB e barra de espaço.", true, 8.0f, 82.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        MinecraftBridge b = MinecraftBridge.get();
        animW = Animation.smooth(animW, b.isForwardDown() ? 1.0f : 0.0f, 18.0f);
        animA = Animation.smooth(animA, b.isLeftDown() ? 1.0f : 0.0f, 18.0f);
        animS = Animation.smooth(animS, b.isBackDown() ? 1.0f : 0.0f, 18.0f);
        animD = Animation.smooth(animD, b.isRightDown() ? 1.0f : 0.0f, 18.0f);
        animLmb = Animation.smooth(animLmb, ClickTracker.isLeftDown() ? 1.0f : 0.0f, 22.0f);
        animRmb = Animation.smooth(animRmb, ClickTracker.isRightDown() ? 1.0f : 0.0f, 22.0f);
        animSpace = Animation.smooth(animSpace, b.isJumpDown() ? 1.0f : 0.0f, 18.0f);

        float keySize = 22.0f;
        float gap = 2.0f;
        float totalW = keySize * 3.0f + gap * 2.0f;
        float curY = 0.0f;

        drawKey(keySize + gap, curY, keySize, keySize, "W", null, animW);
        curY += keySize + gap;
        drawKey(0.0f, curY, keySize, keySize, "A", null, animA);
        drawKey(keySize + gap, curY, keySize, keySize, "S", null, animS);
        drawKey((keySize + gap) * 2.0f, curY, keySize, keySize, "D", null, animD);
        curY += keySize + gap;

        if (showMouse.isEnabled()) {
            float halfW = (totalW - gap) * 0.5f;
            boolean showCps = showCpsOnMouse.isEnabled();
            float mouseH = showCps ? 22.0f : 18.0f;
            String lSub = null;
            String rSub = null;
            if (showCps) {
                int lc = ClickTracker.getLeftCps();
                if (lc != lastLmbCps) {
                    lastLmbCps = lc;
                    cachedLmbCps = lc + " CPS";
                }
                int rc = ClickTracker.getRightCps();
                if (rc != lastRmbCps) {
                    lastRmbCps = rc;
                    cachedRmbCps = rc + " CPS";
                }
                lSub = cachedLmbCps;
                rSub = cachedRmbCps;
            }
            drawKey(0.0f, curY, halfW, mouseH, "LMB", lSub, animLmb);
            drawKey(halfW + gap, curY, halfW, mouseH, "RMB", rSub, animRmb);
            curY += mouseH + gap;
        }

        if (showSpace.isEnabled()) {
            float spaceH = 12.0f;
            drawSpaceBar(0.0f, curY, totalW, spaceH, animSpace);
            curY += spaceH;
        } else {
            curY -= gap;
        }

        setDimensions(totalW, curY);
    }

    private void drawKey(float kx, float ky, float kw, float kh, String label, String subLabel, float press) {
        int accent = Render2D.getAccent();
        int activeBg = Animation.withAlpha(accent, 215);
        int bg = Animation.lerpColor(0xAD081112, activeBg, press);
        int textColor = Animation.lerpColor(resolveTextColor(), 0xFF04130A, press);
        if (showBackground.isEnabled()) {
            if (showBorder.isEnabled()) {
                int idleBorder = Animation.lerpColor(0x42EDFFF8, Animation.withAlpha(accent, 90), 0.25f);
                int border = Animation.lerpColor(idleBorder, Animation.withAlpha(accent, 230), press);
                Render2D.drawRoundedRectBorder(kx, ky, kw, kh, 3.8f, 0.75f, bg, border);
            } else {
                Render2D.drawRoundedRect(kx, ky, kw, kh, 3.8f, bg);
            }
        }
        if (subLabel == null) {
            Render2D.drawCenteredText(label, kx + kw * 0.5f, ky + (kh - 8.0f) * 0.5f, textColor);
        } else {
            Render2D.drawCenteredText(label, kx + kw * 0.5f, ky + 3.0f, textColor);
            Render2D.drawScaledText(subLabel, kx + kw * 0.5f, ky + 13.0f, 0.72f, textColor, true);
        }
    }

    private void drawSpaceBar(float kx, float ky, float kw, float kh, float press) {
        int accent = Render2D.getAccent();
        int activeBg = Animation.withAlpha(accent, 215);
        int bg = Animation.lerpColor(0xAD081112, activeBg, press);
        int lineColor = Animation.lerpColor(resolveTextColor(), 0xFF04130A, press);
        if (showBackground.isEnabled()) {
            if (showBorder.isEnabled()) {
                int idleBorder = Animation.lerpColor(0x42EDFFF8, Animation.withAlpha(accent, 90), 0.25f);
                int border = Animation.lerpColor(idleBorder, Animation.withAlpha(accent, 230), press);
                Render2D.drawRoundedRectBorder(kx, ky, kw, kh, 3.8f, 0.75f, bg, border);
            } else {
                Render2D.drawRoundedRect(kx, ky, kw, kh, 3.8f, bg);
            }
        }
        float barW = kw * 0.42f;
        Render2D.drawRoundedRect(kx + (kw - barW) * 0.5f, ky + kh * 0.5f - 1.0f, barW, 2.0f, 1.0f, lineColor);
    }
}
