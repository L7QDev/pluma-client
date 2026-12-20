package clara.client.ui;

import clara.client.ClaraClient;
import clara.client.bridge.ClaraScreen;
import clara.client.bridge.MinecraftBridge;
import clara.client.render.Animation;
import clara.client.render.ClaraTextureManager;
import clara.client.render.PanoramaRenderer;
import clara.client.render.Render2D;
import org.lwjgl.opengl.GL11;

import java.awt.Desktop;
import java.io.File;

/**
 * Clara Client 1.8.9 In-Game Main Menu — 1:1 to Menu.svg (1920x1080) and Clara-Menu.png.
 * Renders directly in physical framebuffer pixels so F11 fullscreen and Minecraft GUI scale
 * changes never distort borders, typography, hitboxes, or proportions.
 */
public final class ClaraMainMenu extends ClaraScreen {
    private static final String LOGO_VERTICAL = "/assets/clara/icons/logo_vertical.png";

    // Exact Menu.svg colors & opacities
    private static final int SHADOW_BTN = 0x40010504;       // #010504 @ 0.25
    private static final int FILL_DEFAULT = 0xA1081112;     // #081112 @ 0.63
    private static final int BORDER_DEFAULT = 0x52EDFFF8;   // #edfff8 @ 0.32
    private static final int FILL_EMERALD = 0xA607754B;     // #07754b @ 0.65
    private static final int FILL_EMERALD_HOVER = 0xCC098E5B;
    private static final int BORDER_EMERALD = 0xE651FFA8;   // #51ffa8 @ 0.90
    private static final int FILL_EXIT_HOVER = 0xB8731C26;
    private static final int BORDER_EXIT_HOVER = 0xE6FF6B7D;
    private static final int FILL_HAM = 0x87041411;         // #041411 @ 0.53
    private static final int BORDER_HAM = 0x3DFFFFFF;       // #ffffff @ 0.24
    private static final int FILL_PROF = 0x8F041411;        // #041411 @ 0.56
    private static final int BORDER_PROF = 0x40FFFFFF;      // #ffffff @ 0.25
    private static final int FILL_GLOBE = 0x82041411;       // #041411 @ 0.51
    private static final int BORDER_GLOBE = 0x3BFFFFFF;     // #ffffff @ 0.23
    private static final int STROKE_ICON = 0xFFF5FDFA;      // #f5fdfa

    // Exact 8x8 skin head pixels from Menu.svg
    private static final String[] SKIN_GRID = {
            "22411241",
            "21142214",
            "21222222",
            "12ec221e",
            "2eeeec22",
            "1wbwwew1",
            "1eeccce1",
            "ceeeeeec"
    };

    private final float[] btnHover = new float[8];
    private float parallaxX;
    private float parallaxY;
    private boolean leftDrawerOpen;
    private boolean profileMenuOpen;

    private static final class Layout {
        final int dispW, dispH;
        final float s;
        final float cx;
        final float oy;
        final float logoX, logoY, logoW, logoH;
        final float fullW, halfW, gap, btnH, rx, stroke;
        final float stackX, row1Y, row2Y, row3Y, row4Y;
        final float hamX, hamY, cornerSize;
        final float profX, profY, profW, profH;
        final float globeX, globeY;

        Layout(int dispW, int dispH, String username) {
            this.dispW = Math.max(1, dispW);
            this.dispH = Math.max(1, dispH);
            this.s = Math.min(this.dispW / 1920.0f, this.dispH / 1080.0f);
            this.cx = this.dispW * 0.5f;
            this.oy = (this.dispH - 1080.0f * s) * 0.5f;

            // Menu.svg logo: translate(853 222) scale(0.6667) -> ~214x213 centered
            this.logoW = 214.0f * s;
            this.logoH = 213.0f * s;
            this.logoX = this.cx - this.logoW * 0.5f;
            this.logoY = this.oy + 222.0f * s;

            // Menu.svg buttons: x=714..1206 (w=492), h=54, rx=6, stroke=1.3
            this.fullW = 492.0f * s;
            this.gap = 12.0f * s;
            this.halfW = 240.0f * s;
            this.btnH = 54.0f * s;
            this.rx = 6.0f * s;
            this.stroke = Math.max(1.0f, 1.3f * s);

            this.stackX = this.cx - this.fullW * 0.5f;
            this.row1Y = this.oy + 481.0f * s;
            this.row2Y = this.oy + 547.0f * s;
            this.row3Y = this.oy + 613.0f * s;
            this.row4Y = this.oy + 691.0f * s;

            // Menu.svg corners pinned 24*s from physical screen edges
            this.cornerSize = 48.0f * s;
            this.hamX = 24.0f * s;
            this.hamY = 24.0f * s;

            float nameSize = Math.max(11.0f, 19.0f * s);
            float nameW = Render2D.pxTextWidth(username, nameSize, true);
            // Menu.svg: left pad 9, head 32, gap 15, text, gap 14, chevron 24, right pad 12
            this.profW = Math.max(161.0f * s, 9.0f * s + 32.0f * s + 15.0f * s + nameW + 46.0f * s);
            this.profH = this.cornerSize;
            this.profX = this.dispW - 24.0f * s - this.profW;
            this.profY = 24.0f * s;

            this.globeX = this.dispW - 24.0f * s - this.cornerSize;
            this.globeY = this.dispH - 24.0f * s - this.cornerSize;
        }
    }

    @Override
    public void onInit() {
        leftDrawerOpen = false;
        profileMenuOpen = false;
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
        float pmx = toPhysX(mouseX, dispW);
        float pmy = toPhysY(mouseY, dispH);
        String username = ClaraClient.get().getDisplayUsername();

        float targetPx = ((pmx / dispW) - 0.5f) * 2.0f;
        float targetPy = ((pmy / dispH) - 0.5f) * 2.0f;
        parallaxX = Animation.smooth(parallaxX, targetPx, 6.0f);
        parallaxY = Animation.smooth(parallaxY, targetPy, 6.0f);

        Render2D.beginPhysicalPass(dispW, dispH);
        try {
            // 1. 360-degree equirectangular panorama with exact Menu.svg tint & vignettes
            PanoramaRenderer.render(dispW, dispH, parallaxX, parallaxY);

            Layout m = new Layout(dispW, dispH, username);
            float s = m.s;

            // 2. Centered official Clara Client vertical logo
            ClaraTextureManager.drawTexture(LOGO_VERTICAL, m.logoX, m.logoY, m.logoW, m.logoH, 0xFFFFFFFF);

            // 3. Center Menu Buttons (exact Menu.svg positions, fills, strokes, shadows, and Inter typography)
            float btnTextSize = Math.max(12.0f, 21.0f * s);
            drawMenuButton(0, m.stackX, m.row1Y, m.fullW, m.btnH, m.rx, m.stroke, s, btnTextSize,
                    "Um jogador", false, false, pmx, pmy);
            drawMenuButton(1, m.stackX, m.row2Y, m.fullW, m.btnH, m.rx, m.stroke, s, btnTextSize,
                    "Multijogador", true, false, pmx, pmy);
            drawMenuButton(2, m.stackX, m.row3Y, m.halfW, m.btnH, m.rx, m.stroke, s, btnTextSize,
                    "Mods", false, false, pmx, pmy);
            drawMenuButton(3, m.stackX + m.halfW + m.gap, m.row3Y, m.halfW, m.btnH, m.rx, m.stroke, s, btnTextSize,
                    "Apar\u00eancia", false, false, pmx, pmy);
            drawMenuButton(4, m.stackX, m.row4Y, m.halfW, m.btnH, m.rx, m.stroke, s, btnTextSize,
                    "Op\u00e7\u00f5es...", false, false, pmx, pmy);
            drawMenuButton(5, m.stackX + m.halfW + m.gap, m.row4Y, m.halfW, m.btnH, m.rx, m.stroke, s, btnTextSize,
                    "Sair do jogo", false, true, pmx, pmy);

            // 4. Top-left Hamburger Button (x=24, y=24, 48x48)
            boolean overHam = hit(pmx, pmy, m.hamX, m.hamY, m.cornerSize, m.cornerSize);
            btnHover[6] = Animation.smooth(btnHover[6], (overHam || leftDrawerOpen) ? 1.0f : 0.0f, 16.0f);
            int hamFill = Animation.lerpColor(FILL_HAM, FILL_EMERALD, btnHover[6]);
            int hamBorder = Animation.lerpColor(BORDER_HAM, BORDER_EMERALD, btnHover[6]);
            Render2D.drawRoundedRectBorderPx(m.hamX, m.hamY, m.cornerSize, m.cornerSize, m.rx, m.stroke, hamFill, hamBorder);
            drawHamburgerIcon(m.hamX + 12.0f * s, m.hamY + 12.0f * s, s);

            if (leftDrawerOpen) {
                renderLeftDrawer(m, b, pmx, pmy);
            }

            // 5. Top-right Account Pill (h=48, 32x32 8x8 skin head + Inter SemiBold 19 + stroke chevron)
            boolean overProf = hit(pmx, pmy, m.profX, m.profY, m.profW, m.profH);
            int profFill = (overProf || profileMenuOpen) ? 0xB808281D : FILL_PROF;
            int profBorder = (overProf || profileMenuOpen) ? BORDER_EMERALD : BORDER_PROF;
            Render2D.drawRoundedRectBorderPx(m.profX, m.profY, m.profW, m.profH, m.rx, m.stroke, profFill, profBorder);

            float headX = m.profX + 9.0f * s;
            float headY = m.profY + 8.0f * s;
            clara.client.cosmetics.CosmeticsManager cm = ClaraClient.get().getCosmeticsManager();
            if (cm != null && cm.isCustomSkinEnabled() && cm.getHeadPreviewTexId() != 0) {
                cm.drawHeadPreview(headX, headY, 32.0f * s);
            } else {
                drawPixelSkinHead(headX, headY, 32.0f * s);
            }

            float nameSize = Math.max(11.0f, 19.0f * s);
            float nameLineH = Render2D.pxLineHeight(nameSize, true);
            Render2D.drawPxText(username, headX + 32.0f * s + 15.0f * s,
                    m.profY + (m.profH - nameLineH) * 0.5f, nameSize, true, 0xFFFFFFFF, false);
            drawChevronStroke(m.profX + m.profW - 36.0f * s, m.profY + 13.0f * s, s, STROKE_ICON);

            if (profileMenuOpen) {
                renderProfileDropdown(m, b, pmx, pmy);
            }

            // 6. Bottom-left Version Label + mandatory Mojang non-affiliation disclaimer
            float verSize = Math.max(10.0f, 17.0f * s);
            float verAscent = Render2D.pxAscent(verSize, false);
            Render2D.drawPxText("Pluma Client 1.8.9", 28.0f * s, dispH - 31.0f * s - verAscent, verSize, false, 0xDBFFFFFF, false);

            float discSize = Math.max(9.0f, 12.5f * s);
            float discAscent = Render2D.pxAscent(discSize, false);
            Render2D.drawPxCentered(
                    "NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.",
                    m.cx, dispH - 28.0f * s - discAscent, discSize, false, 0xB8DDECE4, false);

            // 7. Bottom-right Globe Language Button (x=1848, y=1008, 48x48)
            boolean overGlobe = hit(pmx, pmy, m.globeX, m.globeY, m.cornerSize, m.cornerSize);
            btnHover[7] = Animation.smooth(btnHover[7], overGlobe ? 1.0f : 0.0f, 16.0f);
            int globeFill = Animation.lerpColor(FILL_GLOBE, FILL_EMERALD, btnHover[7]);
            int globeBorder = Animation.lerpColor(BORDER_GLOBE, BORDER_EMERALD, btnHover[7]);
            Render2D.drawRoundedRectBorderPx(m.globeX, m.globeY, m.cornerSize, m.cornerSize, m.rx, m.stroke, globeFill, globeBorder);
            drawGlobeIcon(m.globeX + 24.0f * s, m.globeY + 24.0f * s, 10.0f * s, s, STROKE_ICON);
        } finally {
            Render2D.endPhysicalPass();
        }
    }

    private void drawMenuButton(int idx, float x, float y, float w, float h, float rx, float stroke, float s,
                                float textSize, String label, boolean featured, boolean exitStyle, float pmx, float pmy) {
        boolean over = !leftDrawerOpen && !profileMenuOpen && hit(pmx, pmy, x, y, w, h);
        btnHover[idx] = Animation.smooth(btnHover[idx], over ? 1.0f : 0.0f, 16.0f);
        float t = btnHover[idx];

        int fill;
        int border;
        if (featured) {
            fill = Animation.lerpColor(FILL_EMERALD, FILL_EMERALD_HOVER, t);
            border = Animation.lerpColor(BORDER_EMERALD, 0xFF8FFFB7, t);
        } else if (exitStyle) {
            fill = Animation.lerpColor(FILL_DEFAULT, FILL_EXIT_HOVER, t);
            border = Animation.lerpColor(BORDER_DEFAULT, BORDER_EXIT_HOVER, t);
        } else {
            fill = Animation.lerpColor(FILL_DEFAULT, FILL_EMERALD, t);
            border = Animation.lerpColor(BORDER_DEFAULT, BORDER_EMERALD, t);
        }

        // Exact 2px subtle Menu.svg shadow underneath
        Render2D.drawRoundedRectPx(x, y + 2.0f * s, w, h, rx, SHADOW_BTN);
        Render2D.drawRoundedRectBorderPx(x, y, w, h, rx, stroke, fill, border);
        float lineH = Render2D.pxLineHeight(textSize, featured);
        Render2D.drawPxCentered(label, x + w * 0.5f, y + (h - lineH) * 0.5f, textSize, featured, 0xFFFFFFFF, false);
    }

    private void renderLeftDrawer(Layout m, MinecraftBridge b, float pmx, float pmy) {
        float s = m.s;
        float dw = 240.0f * s;
        float itemH = 42.0f * s;
        boolean hasForge = b.isForgeLoaded();
        int count = hasForge ? 3 : 2;
        float dh = 16.0f * s + count * itemH;
        float dx = m.hamX;
        float dy = m.hamY + m.cornerSize + 8.0f * s;

        Render2D.drawDropShadowPx(dx, dy, dw, dh, m.rx, 10.0f * s, 0x77000000);
        Render2D.drawRoundedRectBorderPx(dx, dy, dw, dh, m.rx, m.stroke, 0xEE0C1612, 0x8851FFA8);

        float itemSize = Math.max(11.0f, 17.0f * s);
        float lh = Render2D.pxLineHeight(itemSize, false);
        float curY = dy + 8.0f * s;
        String[] labels = hasForge
                ? new String[]{"Editor de HUD", "Forge Mods", "Pasta do Jogo"}
                : new String[]{"Editor de HUD", "Pasta do Jogo"};
        for (int i = 0; i < labels.length; i++) {
            boolean over = hit(pmx, pmy, dx + 8.0f * s, curY, dw - 16.0f * s, itemH);
            if (over) {
                Render2D.drawRoundedRectPx(dx + 8.0f * s, curY, dw - 16.0f * s, itemH, 5.0f * s, 0x8807754B);
            }
            Render2D.drawPxText(labels[i], dx + 18.0f * s, curY + (itemH - lh) * 0.5f, itemSize, false,
                    over ? 0xFF8FFFB7 : 0xFFEAF7F0, false);
            curY += itemH;
        }
    }

    private void renderProfileDropdown(Layout m, MinecraftBridge b, float pmx, float pmy) {
        float s = m.s;
        float dw = Math.max(246.0f * s, m.profW + 52.0f * s);
        float dx = m.profX + m.profW - dw;
        float dy = m.profY + m.profH + 8.0f * s;
        float itemH = 40.0f * s;
        float dh = 46.0f * s + 2.0f * itemH;

        Render2D.drawDropShadowPx(dx, dy, dw, dh, m.rx, 10.0f * s, 0x77000000);
        Render2D.drawRoundedRectBorderPx(dx, dy, dw, dh, m.rx, m.stroke, 0xEE0C1612, 0x8851FFA8);

        float badgeSize = Math.max(10.0f, 14.0f * s);
        Render2D.drawPxText(b.getLoaderDisplayBadge(), dx + 16.0f * s, dy + 13.0f * s, badgeSize, true, Render2D.getAccent(), false);

        float itemSize = Math.max(11.0f, 16.5f * s);
        float lh = Render2D.pxLineHeight(itemSize, false);
        float y1 = dy + 38.0f * s;
        boolean over1 = hit(pmx, pmy, dx + 8.0f * s, y1, dw - 16.0f * s, itemH);
        if (over1) {
            Render2D.drawRoundedRectPx(dx + 8.0f * s, y1, dw - 16.0f * s, itemH, 5.0f * s, 0x8807754B);
        }
        Render2D.drawPxText("Apar\u00eancia & Temas", dx + 16.0f * s, y1 + (itemH - lh) * 0.5f, itemSize, false, 0xFFEAF7F0, false);

        float y2 = y1 + itemH;
        boolean over2 = hit(pmx, pmy, dx + 8.0f * s, y2, dw - 16.0f * s, itemH);
        if (over2) {
            Render2D.drawRoundedRectPx(dx + 8.0f * s, y2, dw - 16.0f * s, itemH, 5.0f * s, 0x8807754B);
        }
        Render2D.drawPxText("Editor de HUD", dx + 16.0f * s, y2 + (itemH - lh) * 0.5f, itemSize, false, 0xFFEAF7F0, false);
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        int dispW = Math.max(1, b.getDisplayWidth());
        int dispH = Math.max(1, b.getDisplayHeight());
        float pmx = toPhysX(mouseX, dispW);
        float pmy = toPhysY(mouseY, dispH);
        Layout m = new Layout(dispW, dispH, ClaraClient.get().getDisplayUsername());
        float s = m.s;

        if (leftDrawerOpen) {
            float dw = 240.0f * s;
            float itemH = 42.0f * s;
            float dx = m.hamX;
            float dy = m.hamY + m.cornerSize + 8.0f * s;
            boolean hasForge = b.isForgeLoaded();
            float curY = dy + 8.0f * s;
            if (hit(pmx, pmy, dx + 8.0f * s, curY, dw - 16.0f * s, itemH)) {
                leftDrawerOpen = false;
                b.openClaraScreen(new HudEditorScreen(this));
                return;
            }
            curY += itemH;
            if (hasForge) {
                if (hit(pmx, pmy, dx + 8.0f * s, curY, dw - 16.0f * s, itemH)) {
                    leftDrawerOpen = false;
                    b.openForgeModList(this);
                    return;
                }
                curY += itemH;
            }
            if (hit(pmx, pmy, dx + 8.0f * s, curY, dw - 16.0f * s, itemH)) {
                leftDrawerOpen = false;
                openGameDirectory(b.getGameDir());
                return;
            }
            leftDrawerOpen = false;
            if (hit(pmx, pmy, m.hamX, m.hamY, m.cornerSize, m.cornerSize)) {
                return;
            }
        }

        if (profileMenuOpen) {
            float dw = Math.max(246.0f * s, m.profW + 52.0f * s);
            float dx = m.profX + m.profW - dw;
            float dy = m.profY + m.profH + 8.0f * s;
            float itemH = 40.0f * s;
            float y1 = dy + 38.0f * s;
            if (hit(pmx, pmy, dx + 8.0f * s, y1, dw - 16.0f * s, itemH)) {
                profileMenuOpen = false;
                b.openClaraScreen(new ModMenuScreen(this, null, true));
                return;
            }
            float y2 = y1 + itemH;
            if (hit(pmx, pmy, dx + 8.0f * s, y2, dw - 16.0f * s, itemH)) {
                profileMenuOpen = false;
                b.openClaraScreen(new HudEditorScreen(this));
                return;
            }
            profileMenuOpen = false;
            if (hit(pmx, pmy, m.profX, m.profY, m.profW, m.profH)) {
                return;
            }
        }

        if (hit(pmx, pmy, m.hamX, m.hamY, m.cornerSize, m.cornerSize)) {
            leftDrawerOpen = true;
            profileMenuOpen = false;
            return;
        }
        if (hit(pmx, pmy, m.profX, m.profY, m.profW, m.profH)) {
            profileMenuOpen = true;
            leftDrawerOpen = false;
            return;
        }
        if (hit(pmx, pmy, m.globeX, m.globeY, m.cornerSize, m.cornerSize)) {
            b.openLanguage(this);
            return;
        }

        // Center menu buttons
        if (hit(pmx, pmy, m.stackX, m.row1Y, m.fullW, m.btnH)) {
            b.openSingleplayer(this);
            return;
        }
        if (hit(pmx, pmy, m.stackX, m.row2Y, m.fullW, m.btnH)) {
            b.openMultiplayer(this);
            return;
        }
        if (hit(pmx, pmy, m.stackX, m.row3Y, m.halfW, m.btnH)) {
            b.openClaraScreen(new ModMenuScreen(this, null));
            return;
        }
        if (hit(pmx, pmy, m.stackX + m.halfW + m.gap, m.row3Y, m.halfW, m.btnH)) {
            b.openClaraScreen(new ModMenuScreen(this, null, true));
            return;
        }
        if (hit(pmx, pmy, m.stackX, m.row4Y, m.halfW, m.btnH)) {
            b.openOptions(this);
            return;
        }
        if (hit(pmx, pmy, m.stackX + m.halfW + m.gap, m.row4Y, m.halfW, m.btnH)) {
            ClaraClient.get().saveConfig();
            b.shutdownGame();
        }
    }

    @Override
    public void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1 && (leftDrawerOpen || profileMenuOpen)) {
            leftDrawerOpen = false;
            profileMenuOpen = false;
            return;
        }
        if (keyCode == 54) { // Right Shift
            MinecraftBridge.get().openClaraScreen(new ModMenuScreen(this, null));
        }
    }

    // Menu.svg: translate(36 36) -> M3 5H21 M3 12H21 M3 19H21, stroke #f5fdfa width 2
    private static void drawHamburgerIcon(float ox, float oy, float s) {
        float h = Math.max(1.4f, 2.0f * s);
        float x = ox + 3.0f * s;
        float w = 18.0f * s;
        float r = h * 0.5f;
        Render2D.drawRoundedRectPx(x, oy + 5.0f * s - r, w, h, r, STROKE_ICON);
        Render2D.drawRoundedRectPx(x, oy + 12.0f * s - r, w, h, r, STROKE_ICON);
        Render2D.drawRoundedRectPx(x, oy + 19.0f * s - r, w, h, r, STROKE_ICON);
    }

    private static void drawPixelSkinHead(float x, float y, float size) {
        float cell = size / 8.0f;
        for (int row = 0; row < 8; row++) {
            String line = SKIN_GRID[row];
            for (int col = 0; col < 8; col++) {
                Render2D.drawRect(x + col * cell, y + row * cell, cell + 0.15f, cell + 0.15f, skinPalette(line.charAt(col)));
            }
        }
    }

    private static int skinPalette(char c) {
        switch (c) {
            case '1':
                return 0xFF171819;
            case '2':
                return 0xFF2F2624;
            case '4':
                return 0xFF4A3731;
            case 'e':
                return 0xFFECBF99;
            case 'c':
                return 0xFFC68864;
            case 'w':
                return 0xFFFFFFFF;
            default:
                return 0xFF23314A;
        }
    }

    // Menu.svg stroke chevron: M6 9 L12 15 L18 9, stroke-width 2
    private static void drawChevronStroke(float ox, float oy, float s, int argb) {
        Render2D.useProgramState(0);
        Render2D.setTexture2DState(false);
        Render2D.setBlendState(true);
        Render2D.setLineSmoothState(true);
        GL11.glLineWidth(Math.max(1.5f, 2.0f * s));
        GL11.glColor4f(((argb >>> 16) & 0xFF) / 255.0f, ((argb >>> 8) & 0xFF) / 255.0f,
                (argb & 0xFF) / 255.0f, ((argb >>> 24) & 0xFF) / 255.0f);
        GL11.glBegin(GL11.GL_LINE_STRIP);
        GL11.glVertex2f(ox + 6.0f * s, oy + 9.0f * s);
        GL11.glVertex2f(ox + 12.0f * s, oy + 15.0f * s);
        GL11.glVertex2f(ox + 18.0f * s, oy + 9.0f * s);
        GL11.glEnd();
        Render2D.setLineSmoothState(false);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
    }

    // Menu.svg globe: circle r=10, ellipse rx=4.5 ry=10, equator line M2 12H22, stroke-width 2
    private static void drawGlobeIcon(float cx, float cy, float r, float s, int argb) {
        Render2D.useProgramState(0);
        Render2D.setTexture2DState(false);
        Render2D.setBlendState(true);
        Render2D.setLineSmoothState(true);
        GL11.glLineWidth(Math.max(1.5f, 2.0f * s));
        GL11.glColor4f(((argb >>> 16) & 0xFF) / 255.0f, ((argb >>> 8) & 0xFF) / 255.0f,
                (argb & 0xFF) / 255.0f, ((argb >>> 24) & 0xFF) / 255.0f);

        int segs = 32;
        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int i = 0; i < segs; i++) {
            double ang = (i / (double) segs) * Math.PI * 2.0;
            GL11.glVertex2f(cx + (float) Math.cos(ang) * r, cy + (float) Math.sin(ang) * r);
        }
        GL11.glEnd();

        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int i = 0; i < segs; i++) {
            double ang = (i / (double) segs) * Math.PI * 2.0;
            GL11.glVertex2f(cx + (float) Math.cos(ang) * (r * 0.45f), cy + (float) Math.sin(ang) * r);
        }
        GL11.glEnd();

        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2f(cx - r, cy);
        GL11.glVertex2f(cx + r, cy);
        GL11.glEnd();

        Render2D.setLineSmoothState(false);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static void openGameDirectory(File dir) {
        if (dir == null) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(dir);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean hit(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
