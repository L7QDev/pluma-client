package clara.client.ui;

import clara.client.ClaraClient;
import clara.client.bridge.ClaraScreen;
import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.render.Animation;
import clara.client.render.ClaraIcons;
import clara.client.render.ClaraTextureManager;
import clara.client.render.PanoramaRenderer;
import clara.client.render.Render2D;
import org.lwjgl.input.Keyboard;

import java.util.List;

/**
 * Clara Client HUD Layout Editor — Physical-pixel glass dock matching Menu.svg and Clara.exe,
 * with magnetic screen/sibling snapping, corner handles, floating scale badges, and F11 invariance.
 */
public final class HudEditorScreen extends ClaraScreen {
    private static final String LOGO_VERTICAL = "/assets/clara/icons/logo_vertical.png";
    private static final float SNAP_THRESHOLD = 4.5f;

    // Exact Menu.svg glass palette
    private static final int DOCK_BG = 0xCC081112;
    private static final int DOCK_BORDER = 0x45EDFFF8;
    private static final int BTN_FILL_DEFAULT = 0xB00C1716;
    private static final int BTN_BORDER_DEFAULT = 0x3DEDFFF8;
    private static final int BTN_FILL_EMERALD = 0xC407754B;
    private static final int BTN_FILL_EMERALD_HOVER = 0xE609925F;
    private static final int BTN_BORDER_EMERALD = 0xE651FFA8;
    private static final int BTN_EXIT_HOVER = 0xCC731C26;
    private static final int BTN_EXIT_BORDER = 0xE6FF6B7D;

    private final ClaraScreen parent;
    private HudModule dragging;
    private HudModule hoveredHud;
    private float dragOffsetX;
    private float dragOffsetY;

    private boolean hasSnapX;
    private float snapLineX;
    private boolean hasSnapY;
    private float snapLineY;

    private final float[] btnHover = new float[4];
    private float dockFade = 1.0f;
    private long toastUntilMs;
    private String toastText = "";

    public HudEditorScreen() {
        this(null);
    }

    public HudEditorScreen(ClaraScreen parent) {
        this.parent = parent;
    }

    @Override
    public void onInit() {
        ClaraClient.get().setHudEditorOpen(true);
    }

    private static final class DockLayout {
        final int dispW, dispH;
        final float s, stroke;
        final float logoX, logoY, logoW, logoH;
        final float dockX, dockY, dockW, dockH, dockRx;
        final float modsX, modsW;
        final float cosX, cosW;
        final float resetX, resetW;
        final float sepX;
        final float closeX, closeW;
        final float btnY, btnH, btnRx;

        DockLayout(int dispW, int dispH) {
            this.dispW = Math.max(1, dispW);
            this.dispH = Math.max(1, dispH);
            this.s = Math.min(this.dispW / 1280.0f, this.dispH / 720.0f);
            this.stroke = Math.max(1.0f, 1.3f * s);

            this.logoW = 122.0f * s;
            this.logoH = 121.0f * s;

            float pad = 10.0f * s;
            float gap = 8.0f * s;
            this.btnH = 40.0f * s;
            this.btnRx = 7.0f * s;
            this.modsW = 122.0f * s;
            this.cosW = 148.0f * s;
            this.resetW = 144.0f * s;
            this.closeW = 40.0f * s;
            float sepGap = 14.0f * s;

            this.dockW = pad * 2.0f + modsW + gap + cosW + gap + resetW + sepGap + closeW;
            this.dockH = btnH + pad * 2.0f;
            this.dockRx = 11.0f * s;

            float totalGroupH = logoH + 18.0f * s + dockH;
            float groupY = (this.dispH - totalGroupH) * 0.5f - 10.0f * s;

            this.logoX = (this.dispW - logoW) * 0.5f;
            this.logoY = groupY;

            this.dockX = (this.dispW - dockW) * 0.5f;
            this.dockY = logoY + logoH + 18.0f * s;
            this.btnY = dockY + pad;

            this.modsX = dockX + pad;
            this.cosX = modsX + modsW + gap;
            this.resetX = cosX + cosW + gap;
            this.sepX = resetX + resetW + sepGap * 0.5f;
            this.closeX = resetX + resetW + sepGap;
        }
    }

    private float toPhysX(int mouseX, int dispW) {
        return width > 0 ? mouseX * (dispW / (float) width) : mouseX;
    }

    private float toPhysY(int mouseY, int dispH) {
        return height > 0 ? mouseY * (dispH / (float) height) : mouseY;
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTicks) {
        MinecraftBridge b = MinecraftBridge.get();
        int dispW = Math.max(1, b.getDisplayWidth());
        int dispH = Math.max(1, b.getDisplayHeight());
        float fx = width > 0 ? dispW / (float) width : 1.0f;
        float fy = height > 0 ? dispH / (float) height : 1.0f;
        float pmx = mouseX * fx;
        float pmy = mouseY * fy;
        int accent = Render2D.getAccent();
        DockLayout d = new DockLayout(dispW, dispH);
        float s = d.s;

        // 1. Backdrop (physical pixels)
        Render2D.beginPhysicalPass(dispW, dispH);
        try {
            if (!b.hasWorld()) {
                PanoramaRenderer.render(dispW, dispH, 0.0f, 0.0f);
                Render2D.drawRect(0.0f, 0.0f, dispW, dispH, 0x4A040C09);
            } else {
                Render2D.drawRect(0.0f, 0.0f, dispW, dispH, 0x56050B09);
                // Subtle edge vignette for crisp HUD contrast
                Render2D.drawGradientV(0.0f, 0.0f, dispW, dispH * 0.16f, 0x44020705, 0x00020705);
                Render2D.drawGradientV(0.0f, dispH * 0.84f, dispW, dispH * 0.16f, 0x00020705, 0x55020705);
            }
        } finally {
            Render2D.endPhysicalPass();
        }

        // 2. Update drag + magnetic snapping in Minecraft scaled coordinates
        List<HudModule> huds = ClaraClient.get().getModuleManager().getHudModules();
        hasSnapX = false;
        hasSnapY = false;

        if (dragging != null) {
            updateDragging(mouseX, mouseY, huds);
        }

        // 3. Render live HUD widgets at true in-game scale using non-destructive normalized screen anchors
        Render2D.beginUiBatch();
        try {
            for (int i = 0; i < huds.size(); i++) {
                HudModule hud = huds.get(i);
                if (!hud.isEnabled()) {
                    continue;
                }
                hud.renderForScreen(width, height, true);
            }
        } finally {
            Render2D.endUiBatch();
        }

        // 4. Physical-pixel overlay: snap lines, HUD selection frames, badges, central brand dock, bottom hint pill
        Render2D.beginPhysicalPass(dispW, dispH);
        try {
            if (hasSnapX) {
                float sx = snapLineX * fx;
                Render2D.drawRect(sx - 0.5f, 0.0f, Math.max(1.0f, 1.25f * s), dispH, Animation.withAlpha(accent, 175));
            }
            if (hasSnapY) {
                float sy = snapLineY * fy;
                Render2D.drawRect(0.0f, sy - 0.5f, dispW, Math.max(1.0f, 1.25f * s), Animation.withAlpha(accent, 175));
            }

            boolean overDock = hit(pmx, pmy, d.dockX, d.dockY, d.dockW, d.dockH);
            hoveredHud = null;

            for (int i = 0; i < huds.size(); i++) {
                HudModule hud = huds.get(i);
                if (!hud.isEnabled()) {
                    continue;
                }
                float hx = hud.getRenderX(width) * fx;
                float hy = hud.getRenderY(height) * fy;
                float hw = hud.getScaledWidth() * fx;
                float hh = hud.getScaledHeight() * fy;

                boolean over = dragging == null && !overDock && hit(pmx, pmy, hx - 3.0f * s, hy - 3.0f * s, hw + 6.0f * s, hh + 6.0f * s);
                if (over) {
                    hoveredHud = hud;
                }
                boolean selected = (dragging == hud) || over;

                float pad = 3.0f * s;
                float ox = hx - pad;
                float oy = hy - pad;
                float ow = hw + pad * 2.0f;
                float oh = hh + pad * 2.0f;
                float radius = 6.0f * s;

                if (selected) {
                    Render2D.drawRoundedRectBorderPx(ox, oy, ow, oh, radius, Math.max(1.3f, 1.6f * s),
                            Animation.withAlpha(accent, 22), Animation.withAlpha(accent, 235));
                    drawCornerHandles(ox, oy, ow, oh, s, accent);
                    drawHudBadge(hud, ox, oy, oh, dispW, dispH, s, d.stroke, accent);
                } else {
                    Render2D.drawRoundedRectBorderPx(ox, oy, ow, oh, radius, Math.max(1.0f, 1.1f * s),
                            0x00000000, 0x3AEDFFF8);
                }
            }

            // Fade center dock subtly while actively dragging a HUD so center placement is effortless
            dockFade = Animation.smooth(dockFade, dragging != null ? 0.22f : 1.0f, 14.0f);
            renderCenterDock(d, accent, pmx, pmy, dockFade);

            // Toast notification (e.g. after Resetar HUD)
            long now = System.currentTimeMillis();
            if (now < toastUntilMs && !toastText.isEmpty()) {
                renderToast(d, accent, toastText);
            }

            // Shortcut hint pill tucked cleanly beneath the center dock so bottom/hotbar HUDs stay unobstructed
            renderHintBar(d, dockFade);
        } finally {
            Render2D.endPhysicalPass();
        }
    }

    private void updateDragging(int mouseX, int mouseY, List<HudModule> huds) {
        float nx = mouseX - dragOffsetX;
        float ny = mouseY - dragOffsetY;
        float hw = dragging.getScaledWidth();
        float hh = dragging.getScaledHeight();

        // Screen center & margin snaps
        float centerX = (width - hw) * 0.5f;
        if (Math.abs(nx - centerX) <= SNAP_THRESHOLD) {
            nx = centerX;
            hasSnapX = true;
            snapLineX = width * 0.5f;
        } else if (Math.abs(nx - 8.0f) <= SNAP_THRESHOLD) {
            nx = 8.0f;
            hasSnapX = true;
            snapLineX = 8.0f;
        } else if (Math.abs((nx + hw) - (width - 8.0f)) <= SNAP_THRESHOLD) {
            nx = width - 8.0f - hw;
            hasSnapX = true;
            snapLineX = width - 8.0f;
        }

        float centerY = (height - hh) * 0.5f;
        if (Math.abs(ny - centerY) <= SNAP_THRESHOLD) {
            ny = centerY;
            hasSnapY = true;
            snapLineY = height * 0.5f;
        } else if (Math.abs(ny - 8.0f) <= SNAP_THRESHOLD) {
            ny = 8.0f;
            hasSnapY = true;
            snapLineY = 8.0f;
        } else if (Math.abs((ny + hh) - (height - 8.0f)) <= SNAP_THRESHOLD) {
            ny = height - 8.0f - hh;
            hasSnapY = true;
            snapLineY = height - 8.0f;
        }

        // Sibling HUD alignment snaps (left/right/center X and top/bottom/center Y)
        for (int i = 0; i < huds.size(); i++) {
            HudModule other = huds.get(i);
            if (other == dragging || !other.isEnabled()) {
                continue;
            }
            float ox = other.getRenderX(width);
            float oy = other.getRenderY(height);
            float ow = other.getScaledWidth();
            float oh = other.getScaledHeight();

            if (!hasSnapX) {
                if (Math.abs(nx - ox) <= SNAP_THRESHOLD) {
                    nx = ox;
                    hasSnapX = true;
                    snapLineX = ox;
                } else if (Math.abs((nx + hw) - (ox + ow)) <= SNAP_THRESHOLD) {
                    nx = ox + ow - hw;
                    hasSnapX = true;
                    snapLineX = ox + ow;
                } else if (Math.abs((nx + hw * 0.5f) - (ox + ow * 0.5f)) <= SNAP_THRESHOLD) {
                    nx = ox + ow * 0.5f - hw * 0.5f;
                    hasSnapX = true;
                    snapLineX = ox + ow * 0.5f;
                }
            }
            if (!hasSnapY) {
                if (Math.abs(ny - oy) <= SNAP_THRESHOLD) {
                    ny = oy;
                    hasSnapY = true;
                    snapLineY = oy;
                } else if (Math.abs((ny + hh) - (oy + oh)) <= SNAP_THRESHOLD) {
                    ny = oy + oh - hh;
                    hasSnapY = true;
                    snapLineY = oy + oh;
                } else if (Math.abs((ny + hh * 0.5f) - (oy + oh * 0.5f)) <= SNAP_THRESHOLD) {
                    ny = oy + oh * 0.5f - hh * 0.5f;
                    hasSnapY = true;
                    snapLineY = oy + oh * 0.5f;
                }
            }
        }

        dragging.setPositionForScreen(nx, ny, width, height);
    }

    private void drawCornerHandles(float x, float y, float w, float h, float s, int accent) {
        float hs = Math.max(4.0f, 5.5f * s);
        float half = hs * 0.5f;
        float r = hs * 0.38f;
        float stroke = Math.max(1.0f, 1.2f * s);
        Render2D.drawRoundedRectBorderPx(x - half, y - half, hs, hs, r, stroke, 0xFFFFFFFF, accent);
        Render2D.drawRoundedRectBorderPx(x + w - half, y - half, hs, hs, r, stroke, 0xFFFFFFFF, accent);
        Render2D.drawRoundedRectBorderPx(x - half, y + h - half, hs, hs, r, stroke, 0xFFFFFFFF, accent);
        Render2D.drawRoundedRectBorderPx(x + w - half, y + h - half, hs, hs, r, stroke, 0xFFFFFFFF, accent);
    }

    private void drawHudBadge(HudModule hud, float ox, float oy, float oh, int dispW, int dispH, float s, float stroke, int accent) {
        String text = hud.getName() + String.format("  \u2022  %.2fx", hud.getScale());
        float fontSize = Math.max(11.0f, 12.5f * s);
        float tw = Render2D.pxTextWidth(text, fontSize, true);
        float lh = Render2D.pxLineHeight(fontSize, true);
        float bw = tw + 16.0f * s;
        float bh = lh + 8.0f * s;

        float bx = Animation.clamp(ox, 8.0f * s, dispW - bw - 8.0f * s);
        float by = oy - bh - 7.0f * s;
        if (by < 8.0f * s) {
            by = Math.min(dispH - bh - 8.0f * s, oy + oh + 7.0f * s);
        }

        Render2D.drawDropShadowPx(bx, by + 2.0f * s, bw, bh, 6.0f * s, 8.0f * s, 0x66000000);
        Render2D.drawRoundedRectBorderPx(bx, by, bw, bh, 6.0f * s, stroke, 0xEC0A120F, Animation.withAlpha(accent, 140));
        Render2D.drawPxText(text, bx + 8.0f * s, by + (bh - lh) * 0.5f, fontSize, true, accent, false);
    }

    private void renderCenterDock(DockLayout d, int accent, float pmx, float pmy, float alphaMul) {
        float s = d.s;
        int logoTint = scaleAlpha(0xFFFFFFFF, alphaMul);
        ClaraTextureManager.drawTexture(LOGO_VERTICAL, d.logoX, d.logoY, d.logoW, d.logoH, logoTint);

        // Soft diffused shadow (zero hard edges) + Menu.svg glass dock container
        Render2D.drawDropShadowPx(d.dockX, d.dockY + 5.0f * s, d.dockW, d.dockH, d.dockRx, 18.0f * s,
                scaleAlpha(0x8A010504, alphaMul));
        Render2D.drawRoundedRectBorderPx(d.dockX, d.dockY, d.dockW, d.dockH, d.dockRx, d.stroke,
                scaleAlpha(DOCK_BG, alphaMul), scaleAlpha(DOCK_BORDER, alphaMul));

        boolean interactive = dragging == null;
        boolean overMods = interactive && hit(pmx, pmy, d.modsX, d.btnY, d.modsW, d.btnH);
        boolean overCos = interactive && hit(pmx, pmy, d.cosX, d.btnY, d.cosW, d.btnH);
        boolean overReset = interactive && hit(pmx, pmy, d.resetX, d.btnY, d.resetW, d.btnH);
        boolean overClose = interactive && hit(pmx, pmy, d.closeX, d.btnY, d.closeW, d.btnH);

        btnHover[0] = Animation.smooth(btnHover[0], overMods ? 1.0f : 0.0f, 16.0f);
        btnHover[1] = Animation.smooth(btnHover[1], overCos ? 1.0f : 0.0f, 16.0f);
        btnHover[2] = Animation.smooth(btnHover[2], overReset ? 1.0f : 0.0f, 16.0f);
        btnHover[3] = Animation.smooth(btnHover[3], overClose ? 1.0f : 0.0f, 16.0f);

        float textSize = Math.max(12.0f, 14.5f * s);
        float textH = Render2D.pxLineHeight(textSize, true);
        float iconSize = 15.5f * s;

        // 1. Primary emerald button: Mods
        int modsFill = Animation.lerpColor(BTN_FILL_EMERALD, BTN_FILL_EMERALD_HOVER, btnHover[0]);
        int modsBorder = Animation.lerpColor(BTN_BORDER_EMERALD, 0xFF8FFFB7, btnHover[0]);
        Render2D.drawRoundedRectBorderPx(d.modsX, d.btnY, d.modsW, d.btnH, d.btnRx, d.stroke,
                scaleAlpha(modsFill, alphaMul), scaleAlpha(modsBorder, alphaMul));
        float modsLblW = Render2D.pxTextWidth("Mods", textSize, true);
        float modsContentW = iconSize + 9.0f * s + modsLblW;
        float modsStartX = d.modsX + (d.modsW - modsContentW) * 0.5f;
        ClaraIcons.drawNavMods(modsStartX + iconSize * 0.5f, d.btnY + d.btnH * 0.5f, iconSize, scaleAlpha(0xFFFFFFFF, alphaMul));
        Render2D.drawPxText("Mods", modsStartX + iconSize + 9.0f * s, d.btnY + (d.btnH - textH) * 0.5f,
                textSize, true, scaleAlpha(0xFFFFFFFF, alphaMul), false);

        // 2. Cosmetics button
        int cosFill = Animation.lerpColor(BTN_FILL_DEFAULT, BTN_FILL_EMERALD, btnHover[1]);
        int cosBorder = Animation.lerpColor(BTN_BORDER_DEFAULT, BTN_BORDER_EMERALD, btnHover[1]);
        int cosIconCol = Animation.lerpColor(0xFFCDE2D6, 0xFFFFFFFF, btnHover[1]);
        Render2D.drawRoundedRectBorderPx(d.cosX, d.btnY, d.cosW, d.btnH, d.btnRx, d.stroke,
                scaleAlpha(cosFill, alphaMul), scaleAlpha(cosBorder, alphaMul));
        String cosLabel = "Apar\u00eancia";
        float cosLblW = Render2D.pxTextWidth(cosLabel, textSize, false);
        float cosContentW = iconSize + 8.0f * s + cosLblW;
        float cosStartX = d.cosX + (d.cosW - cosContentW) * 0.5f;
        ClaraIcons.drawNavCosmetics(cosStartX + iconSize * 0.5f, d.btnY + d.btnH * 0.5f, iconSize, scaleAlpha(cosIconCol, alphaMul));
        Render2D.drawPxText(cosLabel, cosStartX + iconSize + 8.0f * s, d.btnY + (d.btnH - Render2D.pxLineHeight(textSize, false)) * 0.5f,
                textSize, false, scaleAlpha(0xFFF3FAF6, alphaMul), false);

        // 3. Reset HUD button
        int rstFill = Animation.lerpColor(BTN_FILL_DEFAULT, 0xD8192A23, btnHover[2]);
        int rstBorder = Animation.lerpColor(BTN_BORDER_DEFAULT, Animation.withAlpha(accent, 190), btnHover[2]);
        int rstIconCol = Animation.lerpColor(0xFFCDE2D6, accent, btnHover[2]);
        Render2D.drawRoundedRectBorderPx(d.resetX, d.btnY, d.resetW, d.btnH, d.btnRx, d.stroke,
                scaleAlpha(rstFill, alphaMul), scaleAlpha(rstBorder, alphaMul));
        String rstLabel = "Resetar HUD";
        float rstLblW = Render2D.pxTextWidth(rstLabel, textSize, false);
        float rstContentW = iconSize + 8.0f * s + rstLblW;
        float rstStartX = d.resetX + (d.resetW - rstContentW) * 0.5f;
        ClaraIcons.drawReset(rstStartX + iconSize * 0.5f, d.btnY + d.btnH * 0.5f, iconSize * 0.48f, scaleAlpha(rstIconCol, alphaMul));
        Render2D.drawPxText(rstLabel, rstStartX + iconSize + 8.0f * s, d.btnY + (d.btnH - Render2D.pxLineHeight(textSize, false)) * 0.5f,
                textSize, false, scaleAlpha(0xFFF3FAF6, alphaMul), false);

        // Vertical separator
        Render2D.drawRect(d.sepX - 0.5f, d.btnY + 7.0f * s, Math.max(1.0f, s), d.btnH - 14.0f * s,
                scaleAlpha(0x45EDFFF8, alphaMul));

        // 4. Close button (X)
        int clsFill = Animation.lerpColor(BTN_FILL_DEFAULT, BTN_EXIT_HOVER, btnHover[3]);
        int clsBorder = Animation.lerpColor(BTN_BORDER_DEFAULT, BTN_EXIT_BORDER, btnHover[3]);
        Render2D.drawRoundedRectBorderPx(d.closeX, d.btnY, d.closeW, d.btnH, d.btnRx, d.stroke,
                scaleAlpha(clsFill, alphaMul), scaleAlpha(clsBorder, alphaMul));
        ClaraIcons.drawClose(d.closeX + d.closeW * 0.5f, d.btnY + d.btnH * 0.5f, 5.8f * s,
                scaleAlpha(0xFFF3FAF6, alphaMul));
    }

    private void renderToast(DockLayout d, int accent, String text) {
        float s = d.s;
        float fontSize = Math.max(11.5f, 13.0f * s);
        float tw = Render2D.pxTextWidth(text, fontSize, true);
        float lh = Render2D.pxLineHeight(fontSize, true);
        float pw = tw + 28.0f * s;
        float ph = 30.0f * s;
        float px = (d.dispW - pw) * 0.5f;
        float py = d.dockY + d.dockH + 54.0f * s;
        Render2D.drawDropShadowPx(px, py + 3.0f * s, pw, ph, 8.0f * s, 10.0f * s, 0x66000000);
        Render2D.drawRoundedRectBorderPx(px, py, pw, ph, 8.0f * s, d.stroke, 0xE60B1813, Animation.withAlpha(accent, 175));
        Render2D.drawPxCentered(text, px + pw * 0.5f, py + (ph - lh) * 0.5f, fontSize, true, accent, false);
    }

    private void renderHintBar(DockLayout d, float alphaMul) {
        float s = d.s;
        String hint = "Arrastar move   \u2022   Scroll ajusta escala   \u2022   Clique direito configura   \u2022   ESC fecha";
        float fontSize = Math.max(10.8f, 12.2f * s);
        float tw = Render2D.pxTextWidth(hint, fontSize, false);
        float lh = Render2D.pxLineHeight(fontSize, false);
        float pw = tw + 26.0f * s;
        float ph = 28.0f * s;
        float px = (d.dispW - pw) * 0.5f;
        float py = d.dockY + d.dockH + 14.0f * s;

        Render2D.drawDropShadowPx(px, py + 3.0f * s, pw, ph, 7.0f * s, 10.0f * s, scaleAlpha(0x4D000000, alphaMul));
        Render2D.drawRoundedRectBorderPx(px, py, pw, ph, 7.0f * s, d.stroke,
                scaleAlpha(0xB0081112, alphaMul), scaleAlpha(0x30EDFFF8, alphaMul));
        Render2D.drawPxCentered(hint, px + pw * 0.5f, py + (ph - lh) * 0.5f, fontSize, false,
                scaleAlpha(0xFFD0E3D8, alphaMul), false);
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        MinecraftBridge b = MinecraftBridge.get();
        int dispW = Math.max(1, b.getDisplayWidth());
        int dispH = Math.max(1, b.getDisplayHeight());
        float pmx = toPhysX(mouseX, dispW);
        float pmy = toPhysY(mouseY, dispH);
        DockLayout d = new DockLayout(dispW, dispH);

        if (button == 0 && hit(pmx, pmy, d.dockX, d.dockY, d.dockW, d.dockH)) {
            if (hit(pmx, pmy, d.modsX, d.btnY, d.modsW, d.btnH)) {
                b.openClaraScreen(new ModMenuScreen(this, null, false));
                return;
            }
            if (hit(pmx, pmy, d.cosX, d.btnY, d.cosW, d.btnH)) {
                b.openClaraScreen(new ModMenuScreen(this, null, true));
                return;
            }
            if (hit(pmx, pmy, d.resetX, d.btnY, d.resetW, d.btnH)) {
                resetAllHuds();
                return;
            }
            if (hit(pmx, pmy, d.closeX, d.btnY, d.closeW, d.btnH)) {
                closeEditor();
                return;
            }
            return;
        }

        List<HudModule> huds = ClaraClient.get().getModuleManager().getHudModules();
        for (int i = huds.size() - 1; i >= 0; i--) {
            HudModule hud = huds.get(i);
            if (!hud.isEnabled()) {
                continue;
            }
            float hx = hud.getRenderX(width);
            float hy = hud.getRenderY(height);
            float hw = hud.getScaledWidth();
            float hh = hud.getScaledHeight();
            if (mouseX >= hx - 2.0f && mouseX <= hx + hw + 2.0f && mouseY >= hy - 2.0f && mouseY <= hy + hh + 2.0f) {
                if (button == 0) {
                    dragging = hud;
                    dragOffsetX = mouseX - hx;
                    dragOffsetY = mouseY - hy;
                } else if (button == 1) {
                    b.openClaraScreen(new ModMenuScreen(this, hud, false));
                }
                return;
            }
        }
    }

    public void resetAllHuds() {
        List<HudModule> huds = ClaraClient.get().getModuleManager().getHudModules();
        for (int i = 0; i < huds.size(); i++) {
            huds.get(i).resetLayout(width, height);
        }
        ClaraClient.get().saveConfig();
        toastText = "Layout dos HUDs restaurado";
        toastUntilMs = System.currentTimeMillis() + 2400L;
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY, int button) {
        if (button == 0 && dragging != null) {
            dragging = null;
            ClaraClient.get().saveConfig();
        }
    }

    @Override
    public void mouseScrolled(int mouseX, int mouseY, int wheelDelta) {
        HudModule target = dragging != null ? dragging : hoveredHud;
        if (target != null) {
            float step = wheelDelta > 0 ? 0.05f : -0.05f;
            target.setScale(target.getScale() + step);
            ClaraClient.get().saveConfig();
        }
    }

    @Override
    public void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            closeEditor();
        }
    }

    private void closeEditor() {
        ClaraClient.get().saveConfig();
        MinecraftBridge b = MinecraftBridge.get();
        if (parent != null && !b.hasWorld()) {
            b.openClaraScreen(parent);
        } else {
            b.closeScreen();
        }
    }

    @Override
    public void onClose() {
        ClaraClient.get().setHudEditorOpen(false);
        dragging = null;
        ClaraClient.get().saveConfig();
    }

    private static int scaleAlpha(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int na = Math.max(0, Math.min(255, Math.round(a * factor)));
        return (na << 24) | (argb & 0x00FFFFFF);
    }

    private static boolean hit(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
