package clara.client.ui;

import clara.client.ClaraClient;
import clara.client.bridge.ClaraScreen;
import clara.client.bridge.MinecraftBridge;
import clara.client.config.ProfileManager;
import clara.client.cosmetics.CosmeticsManager;
import clara.client.module.Category;
import clara.client.module.HudModule;
import clara.client.module.Module;
import clara.client.module.impl.AutoTextModule;
import clara.client.module.impl.CrosshairModule;
import clara.client.module.impl.PerformanceModule;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.KeybindSetting;
import clara.client.module.setting.MacroListSetting;
import clara.client.module.setting.ModeSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.module.setting.Setting;
import clara.client.render.Animation;
import clara.client.render.ClaraIcons;
import clara.client.render.ClaraTextureManager;
import clara.client.render.PanoramaRenderer;
import clara.client.render.Render2D;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Clara Client In-Game Mod Manager, Cosmetics (Cape + Local Skin Import), Profiles, and Settings Modal.
 * Features live Crosshair preview, bidirectional ModeSetting arrows, unlimited Text Macro editor,
 * Theme Accent selector inside Settings, and F11/GUI-scale invariant physical-pixel layout.
 */
public final class ModMenuScreen extends ClaraScreen {
    private static final String LOGO_COMPACTA = "/assets/clara/icons/logo_compacta.png";
    private static final String PIXELS_TEX = "/assets/clara/icons/pixels.png";

    private static final int NAV_MODS = 0;
    private static final int NAV_COSMETICS = 1;
    private static final int NAV_PROFILES = 2;
    private static final int NAV_HUD = 3;
    private static final int NAV_SETTINGS = 4;

    private static final int SHELL_BG = 0xF70A0E0C;
    private static final int SIDEBAR_TOP = 0xFF0B100E;
    private static final int SIDEBAR_BOT = 0xFF080C0A;
    private static final int SHELL_BORDER = 0xFF1F2D26;
    private static final int DIVIDER_COL = 0xFF15201B;
    private static final int CARD_BG = 0xFF101612;
    private static final int CARD_BG_HOVER = 0xFF151E19;
    private static final int CARD_BORDER = 0xFF222E28;
    private static final int INPUT_BG = 0xFF0D1310;
    private static final int TEXT_MAIN = 0xFFF3FAF6;
    private static final int TEXT_DIM = 0xFF7F9488;
    private static final int TEXT_SUB = 0xFFA2B8AB;
    private static final int SWITCH_OFF = 0xFF2A3731;

    private static final int[] THEME_COLORS = {
            0xFF22FF7A, // Verde Neon (Padrão)
            0xFF8FFFB7, // Menta Clara
            0xFF10B981, // Esmeralda Real
            0xFFC084FC  // Ametista End
    };
    private static final String[] THEME_NAMES = {
            "Verde Neon (Padr\u00e3o)",
            "Menta Suave",
            "Esmeralda Real",
            "Ametista End"
    };
    private static final String[] THEME_HEX = {
            "#22FF7A",
            "#8FFFB7",
            "#10B981",
            "#C084FC"
    };

    private final ClaraScreen parent;
    private int activeNav;
    private Category selectedCategory;
    private String searchQuery = "";
    private boolean searchFocused;
    private Module activeSettingsModule;
    private NumberSetting draggingSlider;
    private KeybindSetting listeningKeybind;

    // Text Macro editor state
    private String newMacroDraft = "";
    private int newMacroKey = Keyboard.KEY_NONE;
    private boolean macroInputFocused;
    private boolean listeningNewMacroKey;
    private int listeningMacroIndex = -1;

    // Profiles editor state
    private String newProfileDraft = "";
    private boolean profileInputFocused;
    private float profilesScroll;

    // Scroll states
    private float scrollOffset;
    private float targetScroll;
    private boolean draggingScrollbar;
    private float scrollbarGrabOffset;
    private float settingsScroll;
    private float clientSettingsScroll;

    private long statusToastUntilMs;
    private String statusToastText = "";

    public ModMenuScreen(ClaraScreen parent, Module initialModule) {
        this(parent, initialModule, false);
    }

    public ModMenuScreen(ClaraScreen parent, Module initialModule, boolean cosmeticsView) {
        this.parent = parent;
        this.activeSettingsModule = initialModule;
        this.activeNav = cosmeticsView ? NAV_COSMETICS : NAV_MODS;
    }

    private static final class Layout {
        final int dispW, dispH;
        final float s, stroke;
        final float modalW, modalH, mx, my, rx;
        final float sideW;
        final float mainX, mainW;
        final float headerH;
        final float padX;
        final float contentX, contentW;
        final float closeX, closeY, closeSize;
        final float searchX, searchY, searchW, searchH;

        Layout(int dispW, int dispH) {
            this.dispW = Math.max(1, dispW);
            this.dispH = Math.max(1, dispH);
            this.s = Math.min(this.dispW / 1280.0f, this.dispH / 720.0f);
            this.stroke = Math.max(1.0f, 1.3f * s);

            this.modalW = Math.min(1046.0f * s, this.dispW - 44.0f * s);
            this.modalH = Math.min(628.0f * s, this.dispH - 44.0f * s);
            this.mx = (this.dispW - this.modalW) * 0.5f;
            this.my = (this.dispH - this.modalH) * 0.5f;
            this.rx = 16.0f * s;

            this.sideW = 198.0f * s;
            this.mainX = this.mx + this.sideW;
            this.mainW = this.modalW - this.sideW;
            this.headerH = 74.0f * s;
            this.padX = 24.0f * s;
            this.contentX = this.mainX + this.padX;
            this.contentW = this.mainW - this.padX * 2.0f;

            this.closeSize = 36.0f * s;
            this.closeX = this.mx + this.modalW - this.padX - this.closeSize;
            this.closeY = this.my + (this.headerH - this.closeSize) * 0.5f;

            this.searchW = 220.0f * s;
            this.searchH = 36.0f * s;
            this.searchX = this.closeX - 10.0f * s - this.searchW;
            this.searchY = this.my + (this.headerH - this.searchH) * 0.5f;
        }
    }

    private Layout cachedLayout;
    private int cachedDispW = -1;
    private int cachedDispH = -1;

    private List<Category> cachedActiveCategories;
    private List<Module> cachedFilteredModules;
    private Category cachedFilterCat;
    private String cachedFilterQuery;
    private int cachedModuleCount = -1;

    private final java.util.Map<String, List<String>> wrapCache = new java.util.HashMap<String, List<String>>();
    private int wrapCacheMaxPx = -1;
    private int wrapCachePxSize = -1;

    private Layout getLayout(int dispW, int dispH) {
        if (cachedLayout == null || cachedDispW != dispW || cachedDispH != dispH) {
            cachedDispW = dispW;
            cachedDispH = dispH;
            cachedLayout = new Layout(dispW, dispH);
        }
        return cachedLayout;
    }

    private List<String> getWrappedDescription(Module mod, float maxPx, float pxSize) {
        int qMax = Math.round(maxPx);
        int qSize = Math.round(pxSize * 2.0f);
        if (qMax != wrapCacheMaxPx || qSize != wrapCachePxSize) {
            wrapCache.clear();
            wrapCacheMaxPx = qMax;
            wrapCachePxSize = qSize;
        }
        String id = mod.getId();
        List<String> cached = wrapCache.get(id);
        if (cached != null) {
            return cached;
        }
        List<String> computed = wrapLines(mod.getDescription(), maxPx, pxSize, 2);
        wrapCache.put(id, computed);
        return computed;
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
        int accent = Render2D.getAccent();
        Layout m = getLayout(dispW, dispH);
        float s = m.s;

        Render2D.beginPhysicalPass(dispW, dispH);
        try {
            if (!b.hasWorld()) {
                PanoramaRenderer.render(dispW, dispH, 0.0f, 0.0f);
                Render2D.drawRect(0.0f, 0.0f, dispW, dispH, 0x6A040B08);
            } else {
                Render2D.drawRect(0.0f, 0.0f, dispW, dispH, 0x82050A08);
            }

            Render2D.drawDropShadowPx(m.mx, m.my + 8.0f * s, m.modalW, m.modalH, m.rx, 28.0f * s, 0xA8010504);
            Render2D.drawRoundedRectPx(m.mx, m.my, m.modalW, m.modalH, m.rx, SHELL_BG);

            renderSidebar(m, b, accent, pmx, pmy);
            Render2D.drawRect(m.mainX, m.my + 1.0f, Math.max(1.0f, s), m.modalH - 2.0f, DIVIDER_COL);
            renderHeader(m, accent, pmx, pmy);
            Render2D.drawRect(m.mainX + 1.0f, m.my + m.headerH, m.mainW - 2.0f, Math.max(1.0f, s), DIVIDER_COL);

            if (activeSettingsModule != null) {
                if (activeSettingsModule instanceof AutoTextModule) {
                    renderTextMacroEditor(m, (AutoTextModule) activeSettingsModule, accent, pmx, pmy);
                } else {
                    renderModuleSettings(m, accent, pmx, pmy);
                }
            } else if (activeNav == NAV_COSMETICS) {
                renderCosmeticsPage(m, accent, pmx, pmy);
            } else if (activeNav == NAV_PROFILES) {
                renderProfilesPage(m, accent, pmx, pmy);
            } else if (activeNav == NAV_SETTINGS) {
                renderClientSettingsPage(m, b, accent, pmx, pmy);
            } else {
                renderModsPage(m, accent, pmx, pmy);
            }

            Render2D.drawRoundedRectBorderPx(m.mx, m.my, m.modalW, m.modalH, m.rx, m.stroke, 0x00000000, SHELL_BORDER);
        } finally {
            Render2D.endPhysicalPass();
        }
    }

    private void renderSidebar(Layout m, MinecraftBridge b, int accent, float pmx, float pmy) {
        float s = m.s;
        Render2D.pushScissorPx(m.mx, m.my, m.sideW, m.modalH, m.dispH);
        try {
            Render2D.drawRoundedRectPx(m.mx, m.my, m.sideW + m.rx, m.modalH, m.rx, SIDEBAR_TOP);
            Render2D.drawGradientV(m.mx, m.my + m.modalH * 0.45f, m.sideW, m.modalH * 0.55f, 0x00080C0A, SIDEBAR_BOT);

            float logoW = 142.0f * s;
            float logoH = logoW * (290.0f / 720.0f);
            ClaraTextureManager.drawTexture(LOGO_COMPACTA, m.mx + 22.0f * s, m.my + 20.0f * s, logoW, logoH, 0xFFFFFFFF);

            String[] labels = {"Mods", "Apar\u00eancia", "Perfis", "Editor HUD", "Ajustes"};
            float navY = m.my + 96.0f * s;
            float itemH = 40.0f * s;
            float itemGap = 6.0f * s;
            float itemX = m.mx + 10.0f * s;
            float itemW = m.sideW - 20.0f * s;
            float lblSize = Math.max(12.0f, 14.5f * s);

            for (int i = 0; i < labels.length; i++) {
                float iy = navY + i * (itemH + itemGap);
                boolean active = (activeSettingsModule == null && activeNav == i)
                        || (activeSettingsModule != null && i == NAV_MODS);
                boolean over = hit(pmx, pmy, itemX, iy, itemW, itemH);

                if (active) {
                    Render2D.drawRoundedRectPx(itemX, iy, itemW, itemH, 8.0f * s, Animation.withAlpha(accent, 22));
                    Render2D.pushScissorPx(itemX, iy, itemW, itemH, m.dispH);
                    Render2D.drawGradientH(itemX, iy, itemW, itemH,
                            Animation.withAlpha(accent, 34), Animation.withAlpha(accent, 4));
                    Render2D.popScissor();
                    Render2D.drawRoundedRectPx(itemX + 1.0f * s, iy + 5.0f * s, Math.max(2.5f, 3.2f * s),
                            itemH - 10.0f * s, 2.0f * s, accent);
                } else if (over) {
                    Render2D.drawRoundedRectPx(itemX, iy, itemW, itemH, 8.0f * s, 0x12FFFFFF);
                }

                int col = active ? accent : (over ? 0xFFFFFFFF : 0xFFD0E0D7);
                float icx = itemX + 22.0f * s;
                float icy = iy + itemH * 0.5f;
                float icSize = 17.5f * s;
                if (i == NAV_MODS) ClaraIcons.drawNavMods(icx, icy, icSize, col);
                else if (i == NAV_COSMETICS) ClaraIcons.drawNavCosmetics(icx, icy, icSize, col);
                else if (i == NAV_PROFILES) ClaraIcons.drawNavProfiles(icx, icy, icSize, col);
                else if (i == NAV_HUD) ClaraIcons.drawNavHud(icx, icy, icSize, col);
                else ClaraIcons.drawNavSettings(icx, icy, icSize, col);

                float lh = Render2D.pxLineHeight(lblSize, active);
                Render2D.drawPxText(labels[i], itemX + 42.0f * s, iy + (itemH - lh) * 0.5f, lblSize, active, col, false);
            }

            float pxSize = 54.0f * s;
            ClaraTextureManager.drawTextureClippedRounded(PIXELS_TEX, true,
                    m.mx + 1.0f, m.my + m.modalH - pxSize - 1.0f, pxSize, pxSize,
                    m.mx + 1.0f, m.my + 1.0f, m.modalW - 2.0f, m.modalH - 2.0f, Math.max(2.0f, m.rx - 1.0f),
                    0xE6FFFFFF);

            float footCenterX = m.mx + m.sideW * 0.5f + 16.0f * s;
            String loaderShort = b.isForgeLoaded() ? "Forge 2318" : (b.isOptiFineLoaded() ? "OptiFine M5" : "Standalone");
            Render2D.drawPxCentered(loaderShort, footCenterX, m.my + m.modalH - 42.0f * s, Math.max(9.5f, 10.8f * s), true,
                    Animation.withAlpha(accent, 195), false);
            Render2D.drawPxCentered("Pluma Client 1.8.9", footCenterX, m.my + m.modalH - 25.0f * s, Math.max(9.5f, 11.2f * s), false,
                    0xFF6F8277, false);
        } finally {
            Render2D.popScissor();
        }
    }

    private void renderHeader(Layout m, int accent, float pmx, float pmy) {
        float s = m.s;

        if (activeSettingsModule != null) {
            Module mod = activeSettingsModule;
            float backSize = 34.0f * s;
            float backX = m.contentX;
            float backY = m.my + (m.headerH - backSize) * 0.5f;
            boolean overBack = hit(pmx, pmy, backX, backY, backSize, backSize);
            Render2D.drawRoundedRectBorderPx(backX, backY, backSize, backSize, 9.0f * s, m.stroke,
                    overBack ? CARD_BG_HOVER : CARD_BG, overBack ? Animation.withAlpha(accent, 150) : CARD_BORDER);
            ClaraIcons.drawArrowLeft(backX + backSize * 0.5f, backY + backSize * 0.5f, 6.0f * s, TEXT_MAIN);

            float titleX = backX + backSize + 14.0f * s;
            float titleSize = Math.max(15.0f, 20.0f * s);
            Render2D.drawPxText(mod.getName(), titleX, m.my + 16.0f * s, titleSize, true, TEXT_MAIN, false);
            float titleW = Render2D.pxTextWidth(mod.getName(), titleSize, true);
            drawCategoryPill(titleX + titleW + 10.0f * s, m.my + 20.0f * s, shortCategoryTag(mod.getCategory()), accent, s);
            Render2D.drawPxText(mod.getDescription(), titleX, m.my + 45.0f * s, Math.max(11.0f, 12.5f * s), false, TEXT_DIM, false);

            mod.setToggleAnim(Animation.smooth(mod.getToggleAnim(), mod.isEnabled() ? 1.0f : 0.0f, 16.0f));
            float swW = 50.0f * s;
            float swH = 26.0f * s;
            drawSwitch(m.closeX - 16.0f * s - swW, m.my + (m.headerH - swH) * 0.5f, swW, swH, mod.getToggleAnim(), accent, s);
        } else {
            String title;
            String subtitle;
            if (activeNav == NAV_COSMETICS) {
                title = "Apar\u00eancia & Perfil";
                subtitle = "Temas visuais da interface Pluma e conformidade com skin/capa oficiais da Mojang.";
            } else if (activeNav == NAV_PROFILES) {
                ProfileManager pm = ClaraClient.get().getProfileManager();
                title = "Perfis";
                subtitle = "Perfil ativo: " + (pm != null ? pm.getActiveProfile() : "default")
                        + "  \u2022  Crie, selecione, importe ou exporte suas configura\u00e7\u00f5es.";
            } else if (activeNav == NAV_SETTINGS) {
                title = "Ajustes do Cliente";
                subtitle = "Tema de destaque, otimiza\u00e7\u00f5es 1.8.9 e layout do HUD.";
            } else {
                List<Module> all = ClaraClient.get().getModuleManager().getModules();
                int enabledCount = 0;
                for (int i = 0; i < all.size(); i++) {
                    if (all.get(i).isEnabled()) enabledCount++;
                }
                title = "Mods";
                subtitle = all.size() + " m\u00f3dulos nativos  \u2022  " + enabledCount + " ativos";
            }

            Render2D.drawPxText(title, m.contentX, m.my + 15.0f * s, Math.max(16.0f, 21.5f * s), true, TEXT_MAIN, false);
            Render2D.drawPxText(subtitle, m.contentX, m.my + 45.0f * s, Math.max(11.0f, 12.5f * s), false, TEXT_DIM, false);

            if (activeNav == NAV_MODS) {
                boolean overSearch = hit(pmx, pmy, m.searchX, m.searchY, m.searchW, m.searchH);
                int border = searchFocused ? accent : (overSearch ? 0xFF33473D : CARD_BORDER);
                Render2D.drawRoundedRectBorderPx(m.searchX, m.searchY, m.searchW, m.searchH, 9.0f * s, m.stroke, INPUT_BG, border);
                ClaraIcons.drawSearch(m.searchX + 17.0f * s, m.searchY + m.searchH * 0.5f, 6.2f * s,
                        searchFocused ? accent : TEXT_DIM);

                float sSize = Math.max(11.5f, 13.5f * s);
                float sLh = Render2D.pxLineHeight(sSize, false);
                String display = searchQuery.isEmpty()
                        ? (searchFocused ? "|" : "Buscar mod...")
                        : (searchQuery + (searchFocused ? "|" : ""));
                int textCol = searchQuery.isEmpty() && !searchFocused ? 0xFF6B7F73 : TEXT_MAIN;
                Render2D.pushScissorPx(m.searchX + 30.0f * s, m.searchY, m.searchW - 56.0f * s, m.searchH, m.dispH);
                Render2D.drawPxText(display, m.searchX + 32.0f * s, m.searchY + (m.searchH - sLh) * 0.5f, sSize, false, textCol, false);
                Render2D.popScissor();

                if (!searchQuery.isEmpty()) {
                    float clrCx = m.searchX + m.searchW - 16.0f * s;
                    float clrCy = m.searchY + m.searchH * 0.5f;
                    boolean overClr = hit(pmx, pmy, clrCx - 10.0f * s, clrCy - 10.0f * s, 20.0f * s, 20.0f * s);
                    ClaraIcons.drawClose(clrCx, clrCy, 4.2f * s, overClr ? TEXT_MAIN : TEXT_DIM);
                }
            }
        }

        boolean overClose = hit(pmx, pmy, m.closeX, m.closeY, m.closeSize, m.closeSize);
        Render2D.drawRoundedRectBorderPx(m.closeX, m.closeY, m.closeSize, m.closeSize, 9.0f * s, m.stroke,
                overClose ? 0xCC731C26 : CARD_BG, overClose ? 0xE6FF6B7D : CARD_BORDER);
        ClaraIcons.drawClose(m.closeX + m.closeSize * 0.5f, m.closeY + m.closeSize * 0.5f, 5.5f * s, TEXT_MAIN);
    }

    private void renderModsPage(Layout m, int accent, float pmx, float pmy) {
        float s = m.s;
        float tabY = m.my + m.headerH + 14.0f * s;
        float curX = m.contentX;
        curX += drawFilterPill(curX, tabY, "Todos", selectedCategory == null, accent, s, m.stroke, pmx, pmy) + 8.0f * s;
        List<Category> activeCats = getActiveCategories();
        for (int i = 0; i < activeCats.size(); i++) {
            Category cat = activeCats.get(i);
            curX += drawFilterPill(curX, tabY, cat.getLabel(), selectedCategory == cat, accent, s, m.stroke, pmx, pmy) + 8.0f * s;
        }

        float gridY = tabY + 44.0f * s;
        float gridH = m.my + m.modalH - gridY - 18.0f * s;
        List<Module> filtered = getFilteredModules();

        if (filtered.isEmpty()) {
            float cy = gridY + gridH * 0.44f;
            ClaraIcons.drawSearch(m.contentX + m.contentW * 0.5f, cy - 20.0f * s, 14.0f * s, 0xFF3E5247);
            Render2D.drawPxCentered("Nenhum m\u00f3dulo encontrado", m.contentX + m.contentW * 0.5f, cy + 8.0f * s,
                    15.5f * s, true, TEXT_SUB, false);
            Render2D.drawPxCentered("Tente limpar a busca ou trocar de categoria.", m.contentX + m.contentW * 0.5f, cy + 32.0f * s,
                    12.5f * s, false, TEXT_DIM, false);
            return;
        }

        int rows = (filtered.size() + 1) / 2;
        float cardH = 96.0f * s;
        float gap = 12.0f * s;
        float totalGridH = Math.max(0.0f, rows * (cardH + gap) - gap);
        float maxScroll = Math.max(0.0f, totalGridH - gridH);

        if (draggingScrollbar && maxScroll > 0.0f) {
            float thumbH = Math.max(36.0f * s, gridH * (gridH / totalGridH));
            float trackAvail = Math.max(1.0f, gridH - thumbH);
            float ratio = Animation.clamp((pmy - gridY - scrollbarGrabOffset) / trackAvail, 0.0f, 1.0f);
            targetScroll = ratio * maxScroll;
            scrollOffset = targetScroll;
        } else {
            targetScroll = Animation.clamp(targetScroll, 0.0f, maxScroll);
            scrollOffset = Animation.smooth(scrollOffset, targetScroll, 18.0f);
        }

        boolean showScroll = maxScroll > 1.0f;
        float cardsW = showScroll ? (m.contentW - 14.0f * s) : m.contentW;
        float colW = (cardsW - gap) * 0.5f;

        Render2D.pushScissorPx(m.contentX - 1.0f, gridY, cardsW + 2.0f, gridH, m.dispH);
        try {
            for (int i = 0; i < filtered.size(); i++) {
                Module mod = filtered.get(i);
                int col = i % 2;
                int row = i / 2;
                float cx = m.contentX + col * (colW + gap);
                float cy = gridY + row * (cardH + gap) - scrollOffset;
                if (cy + cardH < gridY - 4.0f || cy > gridY + gridH + 4.0f) continue;
                renderModuleCard(mod, cx, cy, colW, cardH, accent, s, m.stroke, pmx, pmy);
            }
        } finally {
            Render2D.popScissor();
        }

        if (showScroll) {
            float sbW = Math.max(4.0f, 5.5f * s);
            float sbX = m.contentX + m.contentW - sbW;
            float thumbH = Math.max(36.0f * s, gridH * (gridH / totalGridH));
            float thumbY = gridY + (gridH - thumbH) * (scrollOffset / maxScroll);
            boolean overSb = draggingScrollbar || hit(pmx, pmy, sbX - 4.0f * s, gridY, sbW + 8.0f * s, gridH);
            Render2D.drawRoundedRectPx(sbX, gridY, sbW, gridH, sbW * 0.5f, 0xFF131B17);
            Render2D.drawRoundedRectPx(sbX, thumbY, sbW, thumbH, sbW * 0.5f,
                    overSb ? Animation.withAlpha(accent, 175) : 0xFF2E3F36);
        }
    }

    private void renderModuleCard(Module mod, float x, float y, float w, float h, int accent,
                                  float s, float stroke, float pmx, float pmy) {
        boolean over = hit(pmx, pmy, x, y, w, h);
        mod.setToggleAnim(Animation.smooth(mod.getToggleAnim(), mod.isEnabled() ? 1.0f : 0.0f, 16.0f));
        float anim = mod.getToggleAnim();

        int bg = over ? CARD_BG_HOVER : CARD_BG;
        int border = Animation.lerpColor(CARD_BORDER, Animation.withAlpha(accent, 105), anim);
        if (over && !mod.isEnabled()) border = 0xFF2F4037;
        Render2D.drawRoundedRectBorderPx(x, y, w, h, 12.0f * s, stroke, bg, border);

        float tileSize = 38.0f * s;
        float tileX = x + 14.0f * s;
        float tileY = y + (h - tileSize) * 0.5f;
        int tileBg = Animation.lerpColor(0xFF0C120F, Animation.withAlpha(accent, 24), anim);
        int tileBorder = Animation.lerpColor(0xFF1E2924, Animation.withAlpha(accent, 85), anim);
        int iconCol = Animation.lerpColor(0xFF83998C, accent, anim);
        Render2D.drawRoundedRectBorderPx(tileX, tileY, tileSize, tileSize, 9.5f * s, stroke, tileBg, tileBorder);
        ClaraIcons.drawModuleIcon(mod.getId(), tileX + tileSize * 0.5f, tileY + tileSize * 0.5f, 20.0f * s, iconCol);

        float swW = 46.0f * s;
        float swH = 24.0f * s;
        float swX = x + w - swW - 14.0f * s;
        float swY = y + (h - swH) * 0.5f;
        drawSwitch(swX, swY, swW, swH, anim, accent, s);

        boolean hasSettings = !mod.getSettings().isEmpty();
        float gearSize = 30.0f * s;
        float gearX = swX - 8.0f * s - gearSize;
        float gearY = y + (h - gearSize) * 0.5f;
        if (hasSettings) {
            boolean overGear = hit(pmx, pmy, gearX, gearY, gearSize, gearSize);
            Render2D.drawRoundedRectBorderPx(gearX, gearY, gearSize, gearSize, 8.0f * s, stroke,
                    overGear ? 0xFF1A2620 : 0xFF0C120F,
                    overGear ? Animation.withAlpha(accent, 160) : CARD_BORDER);
            ClaraIcons.drawGear(gearX + gearSize * 0.5f, gearY + gearSize * 0.5f, 7.2f * s,
                    overGear ? accent : TEXT_SUB);
        }

        float textX = tileX + tileSize + 13.0f * s;
        float rightEdge = (hasSettings ? gearX : swX) - 10.0f * s;
        float textMaxW = Math.max(80.0f * s, rightEdge - textX);

        float nameSize = Math.max(12.5f, 15.0f * s);
        float nameY = y + 16.0f * s;
        Render2D.drawPxText(mod.getName(), textX, nameY, nameSize, true, TEXT_MAIN, false);

        String catTag = shortCategoryTag(mod.getCategory());
        float nameW = Render2D.pxTextWidth(mod.getName(), nameSize, true);
        float pillW = Render2D.pxTextWidth(catTag, Math.max(9.0f, 9.8f * s), true) + 12.0f * s;
        if (nameW + 8.0f * s + pillW <= textMaxW) {
            drawCategoryPill(textX + nameW + 8.0f * s, nameY + 1.5f * s, catTag, accent, s);
        }

        float descSize = Math.max(10.5f, 11.8f * s);
        List<String> lines = getWrappedDescription(mod, textMaxW, descSize);
        float descY = y + 42.0f * s;
        float lineStep = Render2D.pxLineHeight(descSize, false) + 2.0f * s;
        for (int i = 0; i < lines.size(); i++) {
            Render2D.drawPxText(lines.get(i), textX, descY + i * lineStep, descSize, false, TEXT_DIM, false);
        }
    }

    private void renderModuleSettings(Layout m, int accent, float pmx, float pmy) {
        float s = m.s;
        Module mod = activeSettingsModule;
        float listY = m.my + m.headerH + 16.0f * s;

        // Live split-background Crosshair Preview banner
        if (mod instanceof CrosshairModule) {
            CrosshairModule ch = (CrosshairModule) mod;
            float prevH = 104.0f * s;
            float halfW = m.contentW * 0.5f;

            Render2D.pushScissorPx(m.contentX, listY, m.contentW, prevH, m.dispH);
            // Left half: dark night arena background (full rounded rect)
            Render2D.drawRoundedRectPx(m.contentX, listY, m.contentW, prevH, 12.0f * s, 0xFF0A1210);
            // Right half: bright daylight sky background clipped cleanly to exact rounded right corners
            Render2D.pushScissorPx(m.contentX + halfW, listY, halfW, prevH, m.dispH);
            Render2D.drawRoundedRectPx(m.contentX, listY, m.contentW, prevH, 12.0f * s, 0xFF7BBCE6);
            Render2D.pushScissorPx(m.contentX + halfW, listY + prevH * 0.56f, halfW, prevH * 0.44f, m.dispH);
            Render2D.drawRoundedRectPx(m.contentX, listY, m.contentW, prevH, 12.0f * s, 0xFF568B61);
            Render2D.popScissor();
            Render2D.popScissor();
            // Center hairline divider
            Render2D.drawRect(m.contentX + halfW - 0.5f, listY + 1.0f, 1.0f, prevH - 2.0f, 0x55FFFFFF);

            // Live crosshair rendered on BOTH backgrounds
            ch.drawCrosshairAt(m.contentX + halfW * 0.5f, listY + prevH * 0.52f, Math.max(1.0f, s));
            ch.drawCrosshairAt(m.contentX + halfW * 1.5f, listY + prevH * 0.52f, Math.max(1.0f, s));
            Render2D.popScissor();

            Render2D.drawRoundedRectBorderPx(m.contentX, listY, m.contentW, prevH, 12.0f * s, m.stroke, 0x00000000, CARD_BORDER);
            Render2D.drawPxText("Preview \u2022 Escuro", m.contentX + 12.0f * s, listY + 9.0f * s, 11.0f * s, true, 0xAAFFFFFF, false);
            Render2D.drawPxText("Preview \u2022 Claro", m.contentX + halfW + 12.0f * s, listY + 9.0f * s, 11.0f * s, true, 0xDD0B1512, false);
            listY += prevH + 14.0f * s;
        }

        float listH = m.my + m.modalH - listY - 18.0f * s;
        float sliderW = 224.0f * s;
        float sliderX = m.contentX + m.contentW - sliderW - 18.0f * s;
        if (draggingSlider != null) {
            float t = Animation.clamp((pmx - sliderX) / sliderW, 0.0f, 1.0f);
            draggingSlider.setFloat(draggingSlider.getMin() + (draggingSlider.getMax() - draggingSlider.getMin()) * t);
        }

        List<Setting<?>> settings = mod.getSettings();
        if (settings.isEmpty()) {
            Render2D.drawPxCentered("Este m\u00f3dulo n\u00e3o possui par\u00e2metros extras.",
                    m.contentX + m.contentW * 0.5f, listY + listH * 0.42f, 14.5f * s, false, TEXT_DIM, false);
            return;
        }

        float rowH = 54.0f * s;
        float gap = 10.0f * s;
        float totalH = settings.size() * (rowH + gap) - gap;
        float maxScroll = Math.max(0.0f, totalH - listH);
        settingsScroll = Animation.clamp(settingsScroll, 0.0f, maxScroll);
        boolean showSb = maxScroll > 1.0f;
        float rowW = showSb ? (m.contentW - 12.0f * s) : m.contentW;
        float adjSliderX = m.contentX + rowW - sliderW - 18.0f * s;
        if (draggingSlider != null) {
            float t = Animation.clamp((pmx - adjSliderX) / sliderW, 0.0f, 1.0f);
            draggingSlider.setFloat(draggingSlider.getMin() + (draggingSlider.getMax() - draggingSlider.getMin()) * t);
        }

        Render2D.pushScissorPx(m.contentX - 1.0f, listY, rowW + 2.0f, listH, m.dispH);
        try {
            float sy = listY - settingsScroll;
            for (int i = 0; i < settings.size(); i++) {
                Setting<?> st = settings.get(i);
                if (sy + rowH < listY - 4.0f || sy > listY + listH + 4.0f) {
                    sy += rowH + gap;
                    continue;
                }
                boolean overRow = hit(pmx, pmy, m.contentX, sy, rowW, rowH);
                Render2D.drawRoundedRectBorderPx(m.contentX, sy, rowW, rowH, 11.0f * s, m.stroke,
                        overRow ? CARD_BG_HOVER : CARD_BG, CARD_BORDER);

                float lSize = Math.max(12.5f, 14.5f * s);
                float lH = Render2D.pxLineHeight(lSize, false);
                Render2D.drawPxText(st.getLabel(), m.contentX + 18.0f * s, sy + (rowH - lH) * 0.5f, lSize, false, TEXT_MAIN, false);

                if (st instanceof BooleanSetting) {
                    BooleanSetting bs = (BooleanSetting) st;
                    float swW = 48.0f * s;
                    float swH = 25.0f * s;
                    drawSwitch(m.contentX + rowW - swW - 18.0f * s, sy + (rowH - swH) * 0.5f,
                            swW, swH, bs.isEnabled() ? 1.0f : 0.0f, accent, s);
                } else if (st instanceof NumberSetting) {
                    NumberSetting ns = (NumberSetting) st;
                    float trackY = sy + rowH * 0.5f;
                    float trackH = 6.0f * s;
                    float ratio = Animation.clamp((ns.getFloat() - ns.getMin()) / Math.max(0.0001f, ns.getMax() - ns.getMin()), 0.0f, 1.0f);
                    Render2D.drawRoundedRectPx(adjSliderX, trackY - trackH * 0.5f, sliderW, trackH, trackH * 0.5f, 0xFF1F2B25);
                    if (ratio > 0.01f) {
                        Render2D.drawRoundedRectPx(adjSliderX, trackY - trackH * 0.5f, Math.max(trackH, sliderW * ratio), trackH, trackH * 0.5f, accent);
                    }
                    float knobX = adjSliderX + sliderW * ratio;
                    float haloR = 10.5f * s;
                    Render2D.drawRoundedRectPx(knobX - haloR, trackY - haloR, haloR * 2.0f, haloR * 2.0f, haloR,
                            Animation.withAlpha(accent, draggingSlider == ns ? 80 : 42));
                    float knobR = 7.2f * s;
                    Render2D.drawRoundedRectPx(knobX - knobR, trackY - knobR, knobR * 2.0f, knobR * 2.0f, knobR, 0xFFFFFFFF);

                    String formatted = String.format("%.2f", ns.getFloat());
                    float valW = 62.0f * s;
                    float valH = 30.0f * s;
                    float valX = adjSliderX - valW - 14.0f * s;
                    float valY = sy + (rowH - valH) * 0.5f;
                    Render2D.drawRoundedRectBorderPx(valX, valY, valW, valH, 7.0f * s, m.stroke, INPUT_BG, CARD_BORDER);
                    float vSize = Math.max(11.5f, 13.2f * s);
                    Render2D.drawPxCentered(formatted, valX + valW * 0.5f, valY + (valH - Render2D.pxLineHeight(vSize, true)) * 0.5f, vSize, true, accent, false);
                } else if (st instanceof KeybindSetting) {
                    KeybindSetting ks = (KeybindSetting) st;
                    boolean waiting = (listeningKeybind == ks);
                    String label = waiting ? "Pressione uma tecla..." : ks.getKeyName();
                    float kSize = Math.max(11.5f, 13.5f * s);
                    float bw = Math.max(122.0f * s, Render2D.pxTextWidth(label, kSize, true) + 28.0f * s);
                    float bh = 32.0f * s;
                    float bx = m.contentX + rowW - bw - 18.0f * s;
                    float by = sy + (rowH - bh) * 0.5f;
                    Render2D.drawRoundedRectBorderPx(bx, by, bw, bh, 8.0f * s, m.stroke,
                            waiting ? Animation.withAlpha(accent, 34) : INPUT_BG, waiting ? accent : CARD_BORDER);
                    Render2D.drawPxCentered(label, bx + bw * 0.5f, by + (bh - Render2D.pxLineHeight(kSize, true)) * 0.5f,
                            kSize, true, waiting ? accent : TEXT_MAIN, false);
                } else if (st instanceof ModeSetting) {
                    // Bidirectional selector with dedicated left (<) and right (>) arrow buttons
                    ModeSetting ms = (ModeSetting) st;
                    float mSize = Math.max(11.5f, 13.5f * s);
                    float arrowW = 30.0f * s;
                    float centerW = Math.max(108.0f * s, Render2D.pxTextWidth(ms.get(), mSize, true) + 22.0f * s);
                    float totalW = arrowW * 2.0f + centerW;
                    float bh = 32.0f * s;
                    float bx = m.contentX + rowW - totalW - 18.0f * s;
                    float by = sy + (rowH - bh) * 0.5f;
                    boolean overLeft = hit(pmx, pmy, bx, by, arrowW, bh);
                    boolean overRight = hit(pmx, pmy, bx + arrowW + centerW, by, arrowW, bh);

                    Render2D.drawRoundedRectBorderPx(bx, by, totalW, bh, 8.0f * s, m.stroke, INPUT_BG, Animation.withAlpha(accent, 115));
                    if (overLeft) {
                        Render2D.drawRoundedRectPx(bx + 1.5f, by + 1.5f, arrowW - 1.5f, bh - 3.0f, 6.5f * s, Animation.withAlpha(accent, 42));
                    }
                    if (overRight) {
                        Render2D.drawRoundedRectPx(bx + arrowW + centerW, by + 1.5f, arrowW - 1.5f, bh - 3.0f, 6.5f * s, Animation.withAlpha(accent, 42));
                    }
                    float mH = Render2D.pxLineHeight(mSize, true);
                    Render2D.drawPxCentered("\u2039", bx + arrowW * 0.5f, by + (bh - mH) * 0.5f, mSize + 2.0f * s, true,
                            overLeft ? 0xFFFFFFFF : accent, false);
                    Render2D.drawPxCentered(ms.get(), bx + arrowW + centerW * 0.5f, by + (bh - mH) * 0.5f, mSize, true, TEXT_MAIN, false);
                    Render2D.drawPxCentered("\u203a", bx + arrowW + centerW + arrowW * 0.5f, by + (bh - mH) * 0.5f, mSize + 2.0f * s, true,
                            overRight ? 0xFFFFFFFF : accent, false);
                }
                sy += rowH + gap;
            }
        } finally {
            Render2D.popScissor();
        }

        if (showSb) {
            float sbW = Math.max(4.0f, 5.0f * s);
            float sbX = m.contentX + m.contentW - sbW;
            float thumbH = Math.max(30.0f * s, listH * (listH / totalH));
            float thumbY = listY + (listH - thumbH) * (settingsScroll / maxScroll);
            Render2D.drawRoundedRectPx(sbX, listY, sbW, listH, sbW * 0.5f, 0xFF131B17);
            Render2D.drawRoundedRectPx(sbX, thumbY, sbW, thumbH, sbW * 0.5f, 0xFF2E3F36);
        }
    }

    /**
     * Unlimited Text Macro editor: input bar + keybind button + "+ Adicionar" + scrollable list of macros.
     */
    private void renderTextMacroEditor(Layout m, AutoTextModule mod, int accent, float pmx, float pmy) {
        float s = m.s;
        float topY = m.my + m.headerH + 16.0f * s;

        // Creation form card
        float formH = 88.0f * s;
        Render2D.drawRoundedRectBorderPx(m.contentX, topY, m.contentW, formH, 12.0f * s, m.stroke, CARD_BG, CARD_BORDER);
        Render2D.drawPxText("Novo Macro de Mensagem", m.contentX + 16.0f * s, topY + 12.0f * s, 13.5f * s, true, TEXT_SUB, false);

        float rowY = topY + 38.0f * s;
        float rowH = 36.0f * s;
        float addW = 114.0f * s;
        float keyW = 128.0f * s;
        float msgX = m.contentX + 16.0f * s;
        float msgW = m.contentW - 32.0f * s - keyW - addW - 18.0f * s;
        float keyX = msgX + msgW + 9.0f * s;
        float addX = keyX + keyW + 9.0f * s;

        // Message input box
        Render2D.drawRoundedRectBorderPx(msgX, rowY, msgW, rowH, 8.0f * s, m.stroke, INPUT_BG,
                macroInputFocused ? accent : CARD_BORDER);
        float iSize = Math.max(11.5f, 13.5f * s);
        float iH = Render2D.pxLineHeight(iSize, false);
        String msgDisp = newMacroDraft.isEmpty()
                ? (macroInputFocused ? "|" : "Digite a mensagem ou comando (ex: gg, /play)...")
                : (newMacroDraft + (macroInputFocused ? "|" : ""));
        Render2D.pushScissorPx(msgX + 10.0f * s, rowY, msgW - 20.0f * s, rowH, m.dispH);
        Render2D.drawPxText(msgDisp, msgX + 12.0f * s, rowY + (rowH - iH) * 0.5f, iSize, false,
                newMacroDraft.isEmpty() && !macroInputFocused ? TEXT_DIM : TEXT_MAIN, false);
        Render2D.popScissor();

        // Keybind capture button for new macro
        String keyLabel = listeningNewMacroKey
                ? "Pressione..."
                : (newMacroKey != 0 ? ("Tecla: " + KeybindSetting.formatKeyName(newMacroKey)) : "Escolher tecla");
        boolean overKey = hit(pmx, pmy, keyX, rowY, keyW, rowH);
        Render2D.drawRoundedRectBorderPx(keyX, rowY, keyW, rowH, 8.0f * s, m.stroke,
                listeningNewMacroKey ? Animation.withAlpha(accent, 34) : (overKey ? CARD_BG_HOVER : INPUT_BG),
                listeningNewMacroKey ? accent : CARD_BORDER);
        Render2D.drawPxCentered(keyLabel, keyX + keyW * 0.5f, rowY + (rowH - Render2D.pxLineHeight(12.5f * s, true)) * 0.5f,
                12.5f * s, true, listeningNewMacroKey ? accent : TEXT_MAIN, false);

        // "+ Adicionar" button
        boolean canAdd = !newMacroDraft.trim().isEmpty();
        boolean overAdd = canAdd && hit(pmx, pmy, addX, rowY, addW, rowH);
        Render2D.drawRoundedRectBorderPx(addX, rowY, addW, rowH, 8.0f * s, m.stroke,
                canAdd ? (overAdd ? Animation.lerpColor(accent, 0xFFFFFFFF, 0.14f) : accent) : 0xFF17201B,
                canAdd ? accent : CARD_BORDER);
        Render2D.drawPxCentered("+ Adicionar", addX + addW * 0.5f, rowY + (rowH - Render2D.pxLineHeight(13.0f * s, true)) * 0.5f,
                13.0f * s, true, canAdd ? 0xFF04130A : TEXT_DIM, false);

        // Scrollable list of existing macros
        float listY = topY + formH + 14.0f * s;
        float listH = m.my + m.modalH - listY - 18.0f * s;
        List<MacroListSetting.MacroEntry> entries = mod.getEntries();
        if (entries.isEmpty()) {
            Render2D.drawPxCentered("Nenhum macro cadastrado ainda. Digite acima e clique em + Adicionar.",
                    m.contentX + m.contentW * 0.5f, listY + listH * 0.40f, 13.5f * s, false, TEXT_DIM, false);
            return;
        }

        float itemH = 50.0f * s;
        float gap = 8.0f * s;
        float totalH = entries.size() * (itemH + gap) - gap;
        float maxScroll = Math.max(0.0f, totalH - listH);
        settingsScroll = Animation.clamp(settingsScroll, 0.0f, maxScroll);

        Render2D.pushScissorPx(m.contentX - 1.0f, listY, m.contentW + 2.0f, listH, m.dispH);
        try {
            float ey = listY - settingsScroll;
            for (int i = 0; i < entries.size(); i++) {
                MacroListSetting.MacroEntry entry = entries.get(i);
                if (ey + itemH < listY - 4.0f || ey > listY + listH + 4.0f) {
                    ey += itemH + gap;
                    continue;
                }
                Render2D.drawRoundedRectBorderPx(m.contentX, ey, m.contentW, itemH, 10.0f * s, m.stroke, CARD_BG, CARD_BORDER);

                float delSize = 30.0f * s;
                float delX = m.contentX + m.contentW - delSize - 14.0f * s;
                float delY = ey + (itemH - delSize) * 0.5f;
                boolean overDel = hit(pmx, pmy, delX, delY, delSize, delSize);
                Render2D.drawRoundedRectBorderPx(delX, delY, delSize, delSize, 7.5f * s, m.stroke,
                        overDel ? 0xCC731C26 : INPUT_BG, overDel ? 0xE6FF6B7D : CARD_BORDER);
                ClaraIcons.drawClose(delX + delSize * 0.5f, delY + delSize * 0.5f, 4.5f * s, TEXT_MAIN);

                boolean waitThis = (listeningMacroIndex == i);
                String kLbl = waitThis ? "Pressione..." : entry.getKeyName();
                float kbW = Math.max(108.0f * s, Render2D.pxTextWidth(kLbl, 12.5f * s, true) + 24.0f * s);
                float kbH = 30.0f * s;
                float kbX = delX - kbW - 10.0f * s;
                float kbY = ey + (itemH - kbH) * 0.5f;
                boolean overKb = hit(pmx, pmy, kbX, kbY, kbW, kbH);
                Render2D.drawRoundedRectBorderPx(kbX, kbY, kbW, kbH, 7.5f * s, m.stroke,
                        waitThis ? Animation.withAlpha(accent, 34) : (overKb ? CARD_BG_HOVER : INPUT_BG),
                        waitThis ? accent : CARD_BORDER);
                Render2D.drawPxCentered(kLbl, kbX + kbW * 0.5f, kbY + (kbH - Render2D.pxLineHeight(12.5f * s, true)) * 0.5f,
                        12.5f * s, true, waitThis ? accent : TEXT_MAIN, false);

                float textMax = kbX - (m.contentX + 26.0f * s);
                String shown = fitWithEllipsis(entry.message, Math.max(60.0f * s, textMax), 14.0f * s);
                Render2D.drawPxText(shown, m.contentX + 16.0f * s, ey + (itemH - Render2D.pxLineHeight(14.0f * s, false)) * 0.5f,
                        14.0f * s, false, TEXT_MAIN, false);
                ey += itemH + gap;
            }
        } finally {
            Render2D.popScissor();
        }
    }

    /**
     * Appearance Page (EULA-Compliant): HUD/Menu Theme Accent presets + Official Mojang Profile notice.
     * Strictly preserves official Mojang skins and official Mojang capes without override.
     */
    private void renderCosmeticsPage(Layout m, int accent, float pmx, float pmy) {
        float s = m.s;
        float topY = m.my + m.headerH + 18.0f * s;
        float availH = m.my + m.modalH - topY - 22.0f * s;
        float gap = 16.0f * s;
        float leftW = Math.round(m.contentW * 0.48f);
        float rightX = m.contentX + leftW + gap;
        float rightW = m.contentW - leftW - gap;

        // LEFT CARD: Official Mojang Profile Compliance Notice
        Render2D.drawRoundedRectBorderPx(m.contentX, topY, leftW, availH, 13.0f * s, m.stroke, CARD_BG, CARD_BORDER);
        Render2D.drawPxText("Perfil Oficial Mojang", m.contentX + 20.0f * s, topY + 18.0f * s, 16.5f * s, true, TEXT_MAIN, false);
        Render2D.drawPxText("Conformidade com Minecraft EULA e Diretrizes de Uso.", m.contentX + 20.0f * s, topY + 42.0f * s,
                12.0f * s, false, TEXT_DIM, false);

        float boxX = m.contentX + 20.0f * s;
        float boxY = topY + 74.0f * s;
        float boxW = leftW - 40.0f * s;
        float boxH = 140.0f * s;
        Render2D.drawRoundedRectBorderPx(boxX, boxY, boxW, boxH, 11.0f * s, m.stroke, 0xFF0C1310, 0xFF1D3A2C);
        Render2D.drawPxText("Conta autenticada:", boxX + 16.0f * s, boxY + 18.0f * s, 12.2f * s, false, TEXT_DIM, false);
        Render2D.drawPxText(ClaraClient.get().getDisplayUsername(), boxX + 16.0f * s, boxY + 38.0f * s, 17.5f * s, true, accent, false);
        Render2D.drawPxText("Skin e capa oficiais s\u00e3o carregadas diretamente", boxX + 16.0f * s, boxY + 74.0f * s, 12.0f * s, false, TEXT_SUB, false);
        Render2D.drawPxText("da sua conta Microsoft/Mojang sem sobrescrita.", boxX + 16.0f * s, boxY + 94.0f * s, 12.0f * s, false, TEXT_SUB, false);

        Render2D.drawPxText("NOT AN OFFICIAL MINECRAFT PRODUCT.", boxX, topY + availH - 42.0f * s, 11.0f * s, true, TEXT_DIM, false);
        Render2D.drawPxText("NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.", boxX, topY + availH - 25.0f * s, 10.5f * s, false, TEXT_DIM, false);

        // RIGHT CARD: UI & HUD Accent Themes
        Render2D.drawRoundedRectBorderPx(rightX, topY, rightW, availH, 13.0f * s, m.stroke, CARD_BG, CARD_BORDER);
        Render2D.drawPxText("Tema da Interface Pluma", rightX + 22.0f * s, topY + 18.0f * s, 16.5f * s, true, TEXT_MAIN, false);
        Render2D.drawPxText("Escolha a cor de destaque dos menus e m\u00f3dulos HUD.", rightX + 22.0f * s, topY + 42.0f * s,
                12.0f * s, false, TEXT_DIM, false);

        float rx = rightX + 22.0f * s;
        float rw = rightW - 44.0f * s;
        float ry = topY + 74.0f * s;
        float rH = 54.0f * s;
        int curCol = Render2D.getAccent() & 0xFFFFFF;
        for (int i = 0; i < THEME_COLORS.length; i++) {
            boolean active = (THEME_COLORS[i] & 0xFFFFFF) == curCol;
            boolean over = hit(pmx, pmy, rx, ry, rw, rH);
            Render2D.drawRoundedRectBorderPx(rx, ry, rw, rH, 10.0f * s, m.stroke,
                    active ? 0xFF0E2118 : (over ? CARD_BG_HOVER : 0xFF0D130F),
                    active ? THEME_COLORS[i] : CARD_BORDER);
            Render2D.drawRoundedRectPx(rx + 14.0f * s, ry + (rH - 22.0f * s) * 0.5f, 22.0f * s, 22.0f * s, 5.0f * s, THEME_COLORS[i]);
            Render2D.drawPxText(THEME_NAMES[i], rx + 48.0f * s, ry + (rH - Render2D.pxLineHeight(13.8f * s, true)) * 0.5f,
                    13.8f * s, true, active ? THEME_COLORS[i] : TEXT_MAIN, false);
            Render2D.drawPxText(active ? "Ativo" : THEME_HEX[i], rx + rw - 72.0f * s,
                    ry + (rH - Render2D.pxLineHeight(12.2f * s, false)) * 0.5f, 12.2f * s, false,
                    active ? THEME_COLORS[i] : TEXT_DIM, false);
            ry += rH + 10.0f * s;
        }
    }

    /**
     * Profiles Page: Create, Select, Import (.json), Export (.json), and Delete profiles.
     */
    private void renderProfilesPage(Layout m, int accent, float pmx, float pmy) {
        float s = m.s;
        ProfileManager pm = ClaraClient.get().getProfileManager();
        float topY = m.my + m.headerH + 16.0f * s;

        // Top action bar: New profile input + Criar + Importar + Exportar Atual
        float barH = 74.0f * s;
        Render2D.drawRoundedRectBorderPx(m.contentX, topY, m.contentW, barH, 12.0f * s, m.stroke, CARD_BG, CARD_BORDER);
        float iy = topY + (barH - 36.0f * s) * 0.5f;
        float ih = 36.0f * s;

        float expW = 124.0f * s;
        float impW = 122.0f * s;
        float crtW = 104.0f * s;
        float inpX = m.contentX + 16.0f * s;
        float inpW = m.contentW - 32.0f * s - crtW - impW - expW - 24.0f * s;
        float crtX = inpX + inpW + 8.0f * s;
        float impX = crtX + crtW + 8.0f * s;
        float expX = impX + impW + 8.0f * s;

        Render2D.drawRoundedRectBorderPx(inpX, iy, inpW, ih, 8.0f * s, m.stroke, INPUT_BG,
                profileInputFocused ? accent : CARD_BORDER);
        String pDisp = newProfileDraft.isEmpty()
                ? (profileInputFocused ? "|" : "Nome do novo perfil (ex: BedWars)...")
                : (newProfileDraft + (profileInputFocused ? "|" : ""));
        Render2D.pushScissorPx(inpX + 8.0f * s, iy, inpW - 16.0f * s, ih, m.dispH);
        Render2D.drawPxText(pDisp, inpX + 12.0f * s, iy + (ih - Render2D.pxLineHeight(13.0f * s, false)) * 0.5f,
                13.0f * s, false, newProfileDraft.isEmpty() && !profileInputFocused ? TEXT_DIM : TEXT_MAIN, false);
        Render2D.popScissor();

        boolean canCrt = !newProfileDraft.trim().isEmpty();
        boolean overCrt = canCrt && hit(pmx, pmy, crtX, iy, crtW, ih);
        Render2D.drawRoundedRectBorderPx(crtX, iy, crtW, ih, 8.0f * s, m.stroke,
                canCrt ? (overCrt ? Animation.lerpColor(accent, 0xFFFFFFFF, 0.14f) : accent) : 0xFF17201B,
                canCrt ? accent : CARD_BORDER);
        Render2D.drawPxCentered("+ Criar", crtX + crtW * 0.5f, iy + (ih - Render2D.pxLineHeight(13.0f * s, true)) * 0.5f,
                13.0f * s, true, canCrt ? 0xFF04130A : TEXT_DIM, false);

        boolean overImp = hit(pmx, pmy, impX, iy, impW, ih);
        Render2D.drawRoundedRectBorderPx(impX, iy, impW, ih, 8.0f * s, m.stroke,
                overImp ? CARD_BG_HOVER : 0xFF151E19, overImp ? Animation.withAlpha(accent, 140) : CARD_BORDER);
        Render2D.drawPxCentered("Importar .json", impX + impW * 0.5f, iy + (ih - Render2D.pxLineHeight(12.5f * s, true)) * 0.5f,
                12.5f * s, true, TEXT_MAIN, false);

        boolean overExp = hit(pmx, pmy, expX, iy, expW, ih);
        Render2D.drawRoundedRectBorderPx(expX, iy, expW, ih, 8.0f * s, m.stroke,
                overExp ? CARD_BG_HOVER : 0xFF151E19, overExp ? Animation.withAlpha(accent, 140) : CARD_BORDER);
        Render2D.drawPxCentered("Exportar Atual", expX + expW * 0.5f, iy + (ih - Render2D.pxLineHeight(12.5f * s, true)) * 0.5f,
                12.5f * s, true, TEXT_MAIN, false);

        // Profiles list
        float listY = topY + barH + 14.0f * s;
        float listH = m.my + m.modalH - listY - 38.0f * s;
        List<String> profiles = pm != null ? pm.listProfiles() : new ArrayList<String>();
        String active = pm != null ? pm.getActiveProfile() : "default";

        float rowH = 58.0f * s;
        float gap = 10.0f * s;
        float totalH = Math.max(0.0f, profiles.size() * (rowH + gap) - gap);
        profilesScroll = Animation.clamp(profilesScroll, 0.0f, Math.max(0.0f, totalH - listH));

        Render2D.pushScissorPx(m.contentX - 1.0f, listY, m.contentW + 2.0f, listH, m.dispH);
        try {
            float ry = listY - profilesScroll;
            for (int i = 0; i < profiles.size(); i++) {
                String name = profiles.get(i);
                boolean isCur = name.equalsIgnoreCase(active);
                boolean isDef = "default".equalsIgnoreCase(name);
                Render2D.drawRoundedRectBorderPx(m.contentX, ry, m.contentW, rowH, 11.0f * s, m.stroke,
                        CARD_BG, isCur ? accent : CARD_BORDER);

                Render2D.drawPxText(name, m.contentX + 18.0f * s, ry + 12.0f * s, 15.2f * s, true, TEXT_MAIN, false);
                Render2D.drawPxText("config/clara/profiles/" + name + ".json", m.contentX + 18.0f * s, ry + 34.0f * s,
                        11.5f * s, false, TEXT_DIM, false);

                float rightCursor = m.contentX + m.contentW - 14.0f * s;
                float bH = 30.0f * s;
                float bY = ry + (rowH - bH) * 0.5f;

                if (!isDef) {
                    float delW = 30.0f * s;
                    rightCursor -= delW;
                    boolean overDel = hit(pmx, pmy, rightCursor, bY, delW, bH);
                    Render2D.drawRoundedRectBorderPx(rightCursor, bY, delW, bH, 7.5f * s, m.stroke,
                            overDel ? 0xCC731C26 : INPUT_BG, overDel ? 0xE6FF6B7D : CARD_BORDER);
                    ClaraIcons.drawClose(rightCursor + delW * 0.5f, bY + bH * 0.5f, 4.5f * s, TEXT_MAIN);
                    rightCursor -= 8.0f * s;
                }

                float exW = 86.0f * s;
                rightCursor -= exW;
                boolean overEx = hit(pmx, pmy, rightCursor, bY, exW, bH);
                Render2D.drawRoundedRectBorderPx(rightCursor, bY, exW, bH, 7.5f * s, m.stroke,
                        overEx ? CARD_BG_HOVER : INPUT_BG, overEx ? Animation.withAlpha(accent, 140) : CARD_BORDER);
                Render2D.drawPxCentered("Exportar", rightCursor + exW * 0.5f, bY + (bH - Render2D.pxLineHeight(12.2f * s, true)) * 0.5f,
                        12.2f * s, true, TEXT_SUB, false);
                rightCursor -= 8.0f * s;

                float selW = 94.0f * s;
                rightCursor -= selW;
                boolean overSel = !isCur && hit(pmx, pmy, rightCursor, bY, selW, bH);
                Render2D.drawRoundedRectBorderPx(rightCursor, bY, selW, bH, 7.5f * s, m.stroke,
                        isCur ? accent : (overSel ? CARD_BG_HOVER : 0xFF16201B),
                        isCur ? accent : CARD_BORDER);
                Render2D.drawPxCentered(isCur ? "Ativo" : "Selecionar", rightCursor + selW * 0.5f,
                        bY + (bH - Render2D.pxLineHeight(12.5f * s, true)) * 0.5f, 12.5f * s, true,
                        isCur ? 0xFF04130A : TEXT_MAIN, false);

                ry += rowH + gap;
            }
        } finally {
            Render2D.popScissor();
        }

        if (pm != null && !pm.getStatusMessage().isEmpty()) {
            Render2D.drawPxText(pm.getStatusMessage(), m.contentX, m.my + m.modalH - 28.0f * s, 12.5f * s, true, accent, false);
        }
    }

    /**
     * Client Settings Page: Theme Accent selector (moved from Cosmetics) + Engine 1.8.9 + Session & HUD Layout.
     */
    private void renderClientSettingsPage(Layout m, MinecraftBridge b, int accent, float pmx, float pmy) {
        float s = m.s;
        float viewY = m.my + m.headerH + 14.0f * s;
        float viewH = m.my + m.modalH - viewY - 16.0f * s;

        PerformanceModule perf = ClaraClient.get().getPerformanceModule();
        List<Setting<?>> perfSettings = perf != null ? perf.getSettings() : new ArrayList<Setting<?>>();

        float themeCardH = 176.0f * s;
        float perfRowH = 42.0f * s;
        float engineCardH = 56.0f * s + perfSettings.size() * perfRowH;
        float sessionCardH = 120.0f * s;
        float cardGap = 10.0f * s;
        float totalH = themeCardH + cardGap + engineCardH + cardGap + sessionCardH;
        float maxScroll = Math.max(0.0f, totalH - viewH);
        clientSettingsScroll = Animation.clamp(clientSettingsScroll, 0.0f, maxScroll);
        boolean showSb = maxScroll > 1.0f;
        float cW = showSb ? (m.contentW - 12.0f * s) : m.contentW;

        Render2D.pushScissorPx(m.contentX - 1.0f, viewY, cW + 2.0f, viewH, m.dispH);
        try {
            float curY = viewY - clientSettingsScroll;

            // CARD 1: Tema de Destaque (2x2 grid)
            Render2D.drawRoundedRectBorderPx(m.contentX, curY, cW, themeCardH, 13.0f * s, m.stroke, CARD_BG, CARD_BORDER);
            Render2D.drawPxText("Tema de Destaque", m.contentX + 20.0f * s, curY + 13.0f * s, 15.5f * s, true, TEXT_MAIN, false);
            Render2D.drawPxText("Cor aplicada em tempo real nos menus, bot\u00f5es e HUDs.", m.contentX + 20.0f * s, curY + 34.0f * s,
                    11.8f * s, false, TEXT_DIM, false);

            float tGap = 8.0f * s;
            float tColW = (cW - 40.0f * s - tGap) * 0.5f;
            float tRowH = 48.0f * s;
            float tStartY = curY + 56.0f * s;
            for (int i = 0; i < THEME_COLORS.length; i++) {
                int col = THEME_COLORS[i];
                int tc = i % 2;
                int tr = i / 2;
                float tx = m.contentX + 20.0f * s + tc * (tColW + tGap);
                float ty = tStartY + tr * (tRowH + tGap);
                boolean active = (col & 0x00FFFFFF) == (accent & 0x00FFFFFF);
                boolean over = hit(pmx, pmy, tx, ty, tColW, tRowH);
                Render2D.drawRoundedRectBorderPx(tx, ty, tColW, tRowH, 10.0f * s, m.stroke,
                        over ? CARD_BG_HOVER : 0xFF0D130F, active ? col : CARD_BORDER);
                Render2D.drawRoundedRectPx(tx + 12.0f * s, ty + 12.0f * s, 24.0f * s, 24.0f * s, 6.0f * s, col);
                Render2D.drawPxText(THEME_NAMES[i], tx + 46.0f * s, ty + 9.0f * s, 13.2f * s, true, TEXT_MAIN, false);
                Render2D.drawPxText(THEME_HEX[i], tx + 46.0f * s, ty + 27.0f * s, 10.8f * s, false, TEXT_DIM, false);

                float bw = 70.0f * s;
                float bh = 26.0f * s;
                float bx = tx + tColW - bw - 12.0f * s;
                float by = ty + (tRowH - bh) * 0.5f;
                Render2D.drawRoundedRectBorderPx(bx, by, bw, bh, 7.0f * s, m.stroke,
                        active ? col : 0xFF17201B, active ? col : 0xFF2B3932);
                Render2D.drawPxCentered(active ? "Ativo" : "Aplicar", bx + bw * 0.5f,
                        by + (bh - Render2D.pxLineHeight(11.8f * s, true)) * 0.5f, 11.8f * s, true,
                        active ? 0xFF04130A : TEXT_MAIN, false);
            }

            curY += themeCardH + cardGap;

            // CARD 2: Engine & Performance 1.8.9
            Render2D.drawRoundedRectBorderPx(m.contentX, curY, cW, engineCardH, 13.0f * s, m.stroke, CARD_BG, CARD_BORDER);
            Render2D.drawPxText("Engine & Performance 1.8.9", m.contentX + 20.0f * s, curY + 13.0f * s, 15.5f * s, true, TEXT_MAIN, false);
            Render2D.drawPxText("Otimiza\u00e7\u00f5es de combate, rede e interface integradas ao runtime.", m.contentX + 20.0f * s, curY + 34.0f * s,
                    11.8f * s, false, TEXT_DIM, false);

            float ry = curY + 54.0f * s;
            for (int i = 0; i < perfSettings.size(); i++) {
                Setting<?> st = perfSettings.get(i);
                Render2D.drawRect(m.contentX + 20.0f * s, ry, cW - 40.0f * s, Math.max(1.0f, s), DIVIDER_COL);
                Render2D.drawPxText(st.getLabel(), m.contentX + 20.0f * s,
                        ry + (perfRowH - Render2D.pxLineHeight(13.5f * s, false)) * 0.5f, 13.5f * s, false, TEXT_MAIN, false);
                if (st instanceof BooleanSetting) {
                    BooleanSetting bs = (BooleanSetting) st;
                    drawSwitch(m.contentX + cW - 66.0f * s, ry + (perfRowH - 22.0f * s) * 0.5f,
                            44.0f * s, 22.0f * s, bs.isEnabled() ? 1.0f : 0.0f, accent, s);
                }
                ry += perfRowH;
            }

            curY += engineCardH + cardGap;

            // CARD 3: Sessão & Layout do HUD
            Render2D.drawRoundedRectBorderPx(m.contentX, curY, cW, sessionCardH, 13.0f * s, m.stroke, CARD_BG, CARD_BORDER);
            Render2D.drawPxText("Sess\u00e3o & Layout do HUD", m.contentX + 20.0f * s, curY + 13.0f * s, 15.5f * s, true, TEXT_MAIN, false);
            String info = "Loader: " + b.getLoaderDisplayBadge()
                    + "   \u2022   Conta: " + ClaraClient.get().getDisplayUsername()
                    + "   \u2022   Resolu\u00e7\u00e3o: " + m.dispW + " \u00d7 " + m.dispH;
            Render2D.drawPxText(info, m.contentX + 20.0f * s, curY + 38.0f * s, 12.2f * s, false, TEXT_SUB, false);

            float btnY = curY + 66.0f * s;
            float btnH = 36.0f * s;
            float btn1W = 186.0f * s;
            float btn2W = 196.0f * s;
            float btn1X = m.contentX + 20.0f * s;
            float btn2X = btn1X + btn1W + 12.0f * s;
            boolean overB1 = hit(pmx, pmy, btn1X, btnY, btn1W, btnH);
            Render2D.drawRoundedRectBorderPx(btn1X, btnY, btn1W, btnH, 9.0f * s, m.stroke,
                    overB1 ? Animation.lerpColor(accent, 0xFFFFFFFF, 0.14f) : accent, accent);
            Render2D.drawPxCentered("Abrir Editor de HUD", btn1X + btn1W * 0.5f,
                    btnY + (btnH - Render2D.pxLineHeight(13.5f * s, true)) * 0.5f, 13.5f * s, true, 0xFF04130A, false);

            boolean overB2 = hit(pmx, pmy, btn2X, btnY, btn2W, btnH);
            Render2D.drawRoundedRectBorderPx(btn2X, btnY, btn2W, btnH, 9.0f * s, m.stroke,
                    overB2 ? 0xFF1D2923 : 0xFF141C18, overB2 ? Animation.withAlpha(accent, 140) : 0xFF2B3932);
            Render2D.drawPxCentered("Resetar Posi\u00e7\u00f5es HUD", btn2X + btn2W * 0.5f,
                    btnY + (btnH - Render2D.pxLineHeight(13.5f * s, true)) * 0.5f, 13.5f * s, true, TEXT_MAIN, false);

            if (System.currentTimeMillis() < statusToastUntilMs && !statusToastText.isEmpty()) {
                Render2D.drawPxText(statusToastText, btn2X + btn2W + 16.0f * s,
                        btnY + (btnH - Render2D.pxLineHeight(13.0f * s, true)) * 0.5f, 13.0f * s, true, accent, false);
            }
        } finally {
            Render2D.popScissor();
        }

        if (showSb) {
            float sbW = Math.max(4.0f, 5.0f * s);
            float sbX = m.contentX + m.contentW - sbW;
            float thumbH = Math.max(30.0f * s, viewH * (viewH / totalH));
            float thumbY = viewY + (viewH - thumbH) * (clientSettingsScroll / maxScroll);
            Render2D.drawRoundedRectPx(sbX, viewY, sbW, viewH, sbW * 0.5f, 0xFF131B17);
            Render2D.drawRoundedRectPx(sbX, thumbY, sbW, thumbH, sbW * 0.5f, 0xFF2E3F36);
        }
    }

    private float drawFilterPill(float x, float y, String label, boolean selected, int accent,
                                 float s, float stroke, float pmx, float pmy) {
        float fontSize = Math.max(11.5f, 13.2f * s);
        float w = Render2D.pxTextWidth(label, fontSize, true) + 24.0f * s;
        float h = 32.0f * s;
        boolean over = hit(pmx, pmy, x, y, w, h);
        int fill = selected ? accent : (over ? CARD_BG_HOVER : CARD_BG);
        int border = selected ? accent : (over ? 0xFF33473D : CARD_BORDER);
        int text = selected ? 0xFF04130A : (over ? TEXT_MAIN : TEXT_SUB);
        Render2D.drawRoundedRectBorderPx(x, y, w, h, 8.5f * s, stroke, fill, border);
        Render2D.drawPxCentered(label, x + w * 0.5f, y + (h - Render2D.pxLineHeight(fontSize, true)) * 0.5f, fontSize, true, text, false);
        return w;
    }

    private static void drawCategoryPill(float x, float y, String tag, int accent, float s) {
        float fontSize = Math.max(9.0f, 9.8f * s);
        float tw = Render2D.pxTextWidth(tag, fontSize, true);
        float lh = Render2D.pxLineHeight(fontSize, true);
        float pw = tw + 11.0f * s;
        float ph = lh + 5.0f * s;
        Render2D.drawRoundedRectPx(x, y, pw, ph, 4.5f * s, Animation.withAlpha(accent, 30));
        Render2D.drawPxCentered(tag, x + pw * 0.5f, y + (ph - lh) * 0.5f, fontSize, true, accent, false);
    }

    private static void drawSwitch(float x, float y, float w, float h, float anim, int accent, float s) {
        int bg = Animation.lerpColor(SWITCH_OFF, accent, anim);
        Render2D.drawRoundedRectPx(x, y, w, h, h * 0.5f, bg);
        float pad = 3.0f * s;
        float knob = h - pad * 2.0f;
        float kx = x + pad + (w - h) * anim;
        int knobCol = Animation.lerpColor(0xFFDBE6DF, 0xFF04130A, anim);
        Render2D.drawRoundedRectPx(kx, y + pad, knob, knob, knob * 0.5f, knobCol);
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        if (button >= 1) {
            int mouseCode = button - 100;
            if (listeningKeybind != null) {
                listeningKeybind.set(mouseCode);
                listeningKeybind = null;
                ClaraClient.get().saveConfig();
                return;
            }
            if (listeningNewMacroKey) {
                newMacroKey = mouseCode;
                listeningNewMacroKey = false;
                return;
            }
            if (listeningMacroIndex >= 0 && activeSettingsModule instanceof AutoTextModule) {
                List<MacroListSetting.MacroEntry> entries = ((AutoTextModule) activeSettingsModule).getEntries();
                if (listeningMacroIndex < entries.size()) {
                    entries.get(listeningMacroIndex).keyCode = mouseCode;
                    ClaraClient.get().saveConfig();
                }
                listeningMacroIndex = -1;
                return;
            }
        }
        MinecraftBridge b = MinecraftBridge.get();
        int dispW = Math.max(1, b.getDisplayWidth());
        int dispH = Math.max(1, b.getDisplayHeight());
        float pmx = toPhysX(mouseX, dispW);
        float pmy = toPhysY(mouseY, dispH);
        Layout m = getLayout(dispW, dispH);
        float s = m.s;

        if (button == 0 && hit(pmx, pmy, m.closeX, m.closeY, m.closeSize, m.closeSize)) {
            closeBack();
            return;
        }

        // Sidebar clicks (5 items)
        if (button == 0 && hit(pmx, pmy, m.mx, m.my, m.sideW, m.modalH)) {
            float navY = m.my + 96.0f * s;
            float itemH = 40.0f * s;
            float itemGap = 6.0f * s;
            float itemX = m.mx + 10.0f * s;
            float itemW = m.sideW - 20.0f * s;
            for (int i = 0; i < 5; i++) {
                float iy = navY + i * (itemH + itemGap);
                if (hit(pmx, pmy, itemX, iy, itemW, itemH)) {
                    if (i == NAV_HUD) {
                        ClaraClient.get().saveConfig();
                        b.openClaraScreen(new HudEditorScreen(parent));
                        return;
                    }
                    activeNav = i;
                    clearTransientInputState();
                    activeSettingsModule = null;
                    scrollOffset = 0.0f;
                    targetScroll = 0.0f;
                    return;
                }
            }
            return;
        }

        if (activeSettingsModule != null) {
            if (activeSettingsModule instanceof AutoTextModule) {
                handleTextMacroClick(m, (AutoTextModule) activeSettingsModule, pmx, pmy, button);
            } else {
                handleSettingsClick(m, pmx, pmy, button);
            }
            return;
        }

        if (activeNav == NAV_COSMETICS) {
            if (button == 0) handleCosmeticsClick(m, pmx, pmy);
            return;
        }
        if (activeNav == NAV_PROFILES) {
            if (button == 0) handleProfilesClick(m, pmx, pmy);
            return;
        }
        if (activeNav == NAV_SETTINGS) {
            if (button == 0) handleClientSettingsClick(m, b, pmx, pmy);
            return;
        }

        // Mods page clicks
        if (hit(pmx, pmy, m.searchX, m.searchY, m.searchW, m.searchH)) {
            if (!searchQuery.isEmpty() && button == 0) {
                float clrCx = m.searchX + m.searchW - 16.0f * s;
                float clrCy = m.searchY + m.searchH * 0.5f;
                if (hit(pmx, pmy, clrCx - 12.0f * s, clrCy - 12.0f * s, 24.0f * s, 24.0f * s)) {
                    searchQuery = "";
                    targetScroll = 0.0f;
                    scrollOffset = 0.0f;
                    searchFocused = true;
                    return;
                }
            }
            searchFocused = true;
            if (button == 1) {
                searchQuery = "";
                targetScroll = 0.0f;
                scrollOffset = 0.0f;
            }
            return;
        } else {
            searchFocused = false;
        }

        float tabY = m.my + m.headerH + 14.0f * s;
        float fontSize = Math.max(11.5f, 13.2f * s);
        float curX = m.contentX;
        float allW = Render2D.pxTextWidth("Todos", fontSize, true) + 24.0f * s;
        if (button == 0 && hit(pmx, pmy, curX, tabY, allW, 32.0f * s)) {
            selectedCategory = null;
            targetScroll = 0.0f;
            scrollOffset = 0.0f;
            return;
        }
        curX += allW + 8.0f * s;
        List<Category> activeCats = getActiveCategories();
        for (int i = 0; i < activeCats.size(); i++) {
            Category cat = activeCats.get(i);
            float tw = Render2D.pxTextWidth(cat.getLabel(), fontSize, true) + 24.0f * s;
            if (button == 0 && hit(pmx, pmy, curX, tabY, tw, 32.0f * s)) {
                selectedCategory = cat;
                targetScroll = 0.0f;
                scrollOffset = 0.0f;
                return;
            }
            curX += tw + 8.0f * s;
        }

        float gridY = tabY + 44.0f * s;
        float gridH = m.my + m.modalH - gridY - 18.0f * s;
        List<Module> filtered = getFilteredModules();
        int rows = (filtered.size() + 1) / 2;
        float cardH = 96.0f * s;
        float gap = 12.0f * s;
        float totalGridH = Math.max(0.0f, rows * (cardH + gap) - gap);
        float maxScroll = Math.max(0.0f, totalGridH - gridH);
        boolean showScroll = maxScroll > 1.0f;

        if (showScroll && button == 0) {
            float sbW = Math.max(4.0f, 5.5f * s);
            float sbX = m.contentX + m.contentW - sbW;
            if (hit(pmx, pmy, sbX - 6.0f * s, gridY, sbW + 12.0f * s, gridH)) {
                float thumbH = Math.max(36.0f * s, gridH * (gridH / totalGridH));
                float thumbY = gridY + (gridH - thumbH) * (scrollOffset / maxScroll);
                scrollbarGrabOffset = (pmy >= thumbY && pmy <= thumbY + thumbH) ? (pmy - thumbY) : (thumbH * 0.5f);
                draggingScrollbar = true;
                return;
            }
        }

        float cardsW = showScroll ? (m.contentW - 14.0f * s) : m.contentW;
        if (!hit(pmx, pmy, m.contentX, gridY, cardsW, gridH)) return;

        float colW = (cardsW - gap) * 0.5f;
        float swW = 46.0f * s;
        float gearSize = 30.0f * s;
        for (int i = 0; i < filtered.size(); i++) {
            Module mod = filtered.get(i);
            int col = i % 2;
            int row = i / 2;
            float cx = m.contentX + col * (colW + gap);
            float cy = gridY + row * (cardH + gap) - scrollOffset;
            if (hit(pmx, pmy, cx, cy, colW, cardH)) {
                float swX = cx + colW - swW - 14.0f * s;
                float gearX = swX - 8.0f * s - gearSize;
                float gearY = cy + (cardH - gearSize) * 0.5f;
                if (button == 1 || (!mod.getSettings().isEmpty() && hit(pmx, pmy, gearX, gearY, gearSize, gearSize))) {
                    activeSettingsModule = mod;
                    settingsScroll = 0.0f;
                    clearTransientInputState();
                } else if (button == 0) {
                    mod.toggle();
                    ClaraClient.get().saveConfig();
                }
                return;
            }
        }
    }

    private void handleSettingsClick(Layout m, float pmx, float pmy, int button) {
        float s = m.s;
        if (handleSettingsHeaderClick(m, pmx, pmy, button)) return;

        float listY = m.my + m.headerH + 16.0f * s;
        if (activeSettingsModule instanceof CrosshairModule) {
            listY += 104.0f * s + 14.0f * s;
        }
        float listH = m.my + m.modalH - listY - 18.0f * s;
        if (!hit(pmx, pmy, m.contentX, listY, m.contentW, listH)) return;

        List<Setting<?>> settings = activeSettingsModule.getSettings();
        float rowH = 54.0f * s;
        float gap = 10.0f * s;
        float totalH = settings.size() * (rowH + gap) - gap;
        boolean showSb = totalH - listH > 1.0f;
        float rowW = showSb ? (m.contentW - 12.0f * s) : m.contentW;

        float sy = listY - settingsScroll;
        for (int i = 0; i < settings.size(); i++) {
            Setting<?> st = settings.get(i);
            if (hit(pmx, pmy, m.contentX, sy, rowW, rowH)) {
                if (st instanceof BooleanSetting && button == 0) {
                    ((BooleanSetting) st).toggle();
                    ClaraClient.get().saveConfig();
                } else if (st instanceof NumberSetting && button == 0) {
                    draggingSlider = (NumberSetting) st;
                    float sliderW = 224.0f * s;
                    float sliderX = m.contentX + rowW - sliderW - 18.0f * s;
                    float t = Animation.clamp((pmx - sliderX) / sliderW, 0.0f, 1.0f);
                    draggingSlider.setFloat(draggingSlider.getMin() + (draggingSlider.getMax() - draggingSlider.getMin()) * t);
                } else if (st instanceof KeybindSetting) {
                    if (button == 1) {
                        ((KeybindSetting) st).set(0);
                        listeningKeybind = null;
                        ClaraClient.get().saveConfig();
                    } else if (button == 0) {
                        listeningKeybind = (KeybindSetting) st;
                    }
                } else if (st instanceof ModeSetting) {
                    ModeSetting ms = (ModeSetting) st;
                    float mSize = Math.max(11.5f, 13.5f * s);
                    float arrowW = 30.0f * s;
                    float centerW = Math.max(108.0f * s, Render2D.pxTextWidth(ms.get(), mSize, true) + 22.0f * s);
                    float totalW = arrowW * 2.0f + centerW;
                    float bx = m.contentX + rowW - totalW - 18.0f * s;
                    if (button == 1 || pmx < bx + arrowW + centerW * 0.35f) {
                        ms.previous();
                    } else {
                        ms.next();
                    }
                    ClaraClient.get().saveConfig();
                }
                return;
            }
            sy += rowH + gap;
        }
    }

    private boolean handleSettingsHeaderClick(Layout m, float pmx, float pmy, int button) {
        float s = m.s;
        float backSize = 34.0f * s;
        float backX = m.contentX;
        float backY = m.my + (m.headerH - backSize) * 0.5f;
        if (button == 0 && hit(pmx, pmy, backX, backY, backSize, backSize)) {
            activeSettingsModule = null;
            clearTransientInputState();
            ClaraClient.get().saveConfig();
            return true;
        }
        float swW = 50.0f * s;
        float swH = 26.0f * s;
        float swX = m.closeX - 16.0f * s - swW;
        float swY = m.my + (m.headerH - swH) * 0.5f;
        if (button == 0 && hit(pmx, pmy, swX, swY, swW, swH)) {
            activeSettingsModule.toggle();
            ClaraClient.get().saveConfig();
            return true;
        }
        return false;
    }

    private void handleTextMacroClick(Layout m, AutoTextModule mod, float pmx, float pmy, int button) {
        float s = m.s;
        if (handleSettingsHeaderClick(m, pmx, pmy, button)) return;

        float topY = m.my + m.headerH + 16.0f * s;
        float formH = 88.0f * s;
        float rowY = topY + 38.0f * s;
        float rowH = 36.0f * s;
        float addW = 114.0f * s;
        float keyW = 128.0f * s;
        float msgX = m.contentX + 16.0f * s;
        float msgW = m.contentW - 32.0f * s - keyW - addW - 18.0f * s;
        float keyX = msgX + msgW + 9.0f * s;
        float addX = keyX + keyW + 9.0f * s;

        if (hit(pmx, pmy, msgX, rowY, msgW, rowH)) {
            macroInputFocused = true;
            listeningNewMacroKey = false;
            listeningMacroIndex = -1;
            if (button == 1) newMacroDraft = "";
            return;
        }
        macroInputFocused = false;

        if (hit(pmx, pmy, keyX, rowY, keyW, rowH)) {
            if (button == 1) {
                newMacroKey = 0;
                listeningNewMacroKey = false;
            } else if (button == 0) {
                listeningNewMacroKey = true;
                listeningMacroIndex = -1;
            }
            return;
        }

        if (button == 0 && hit(pmx, pmy, addX, rowY, addW, rowH)) {
            if (!newMacroDraft.trim().isEmpty()) {
                mod.getMacroSetting().addEntry(newMacroDraft.trim(), newMacroKey);
                newMacroDraft = "";
                newMacroKey = 0;
                listeningNewMacroKey = false;
                ClaraClient.get().saveConfig();
            }
            return;
        }

        float listY = topY + formH + 14.0f * s;
        float listH = m.my + m.modalH - listY - 18.0f * s;
        if (!hit(pmx, pmy, m.contentX, listY, m.contentW, listH)) return;

        List<MacroListSetting.MacroEntry> entries = mod.getEntries();
        float itemH = 50.0f * s;
        float gap = 8.0f * s;
        float ey = listY - settingsScroll;
        for (int i = 0; i < entries.size(); i++) {
            MacroListSetting.MacroEntry entry = entries.get(i);
            if (hit(pmx, pmy, m.contentX, ey, m.contentW, itemH)) {
                float delSize = 30.0f * s;
                float delX = m.contentX + m.contentW - delSize - 14.0f * s;
                float delY = ey + (itemH - delSize) * 0.5f;
                if (button == 0 && hit(pmx, pmy, delX, delY, delSize, delSize)) {
                    mod.getMacroSetting().removeAt(i);
                    listeningMacroIndex = -1;
                    ClaraClient.get().saveConfig();
                    return;
                }
                String kLbl = entry.getKeyName();
                float kbW = Math.max(108.0f * s, Render2D.pxTextWidth(kLbl, 12.5f * s, true) + 24.0f * s);
                float kbH = 30.0f * s;
                float kbX = delX - kbW - 10.0f * s;
                float kbY = ey + (itemH - kbH) * 0.5f;
                if (hit(pmx, pmy, kbX, kbY, kbW, kbH)) {
                    if (button == 1) {
                        entry.keyCode = 0;
                        listeningMacroIndex = -1;
                        ClaraClient.get().saveConfig();
                    } else if (button == 0) {
                        listeningMacroIndex = i;
                        listeningNewMacroKey = false;
                    }
                }
                return;
            }
            ey += itemH + gap;
        }
    }

    private void handleCosmeticsClick(Layout m, float pmx, float pmy) {
        float s = m.s;
        float topY = m.my + m.headerH + 18.0f * s;
        float gap = 16.0f * s;
        float leftW = Math.round(m.contentW * 0.48f);
        float rightX = m.contentX + leftW + gap;
        float rightW = m.contentW - leftW - gap;
        float rx = rightX + 22.0f * s;
        float rw = rightW - 44.0f * s;
        float ry = topY + 74.0f * s;
        float rH = 54.0f * s;
        for (int i = 0; i < THEME_COLORS.length; i++) {
            if (hit(pmx, pmy, rx, ry, rw, rH)) {
                Render2D.setAccent(THEME_COLORS[i]);
                ClaraClient.get().saveConfig();
                statusToastText = "Tema aplicado: " + THEME_NAMES[i];
                statusToastUntilMs = System.currentTimeMillis() + 2400L;
                return;
            }
            ry += rH + 10.0f * s;
        }
    }

    private void handleProfilesClick(Layout m, float pmx, float pmy) {
        float s = m.s;
        ProfileManager pm = ClaraClient.get().getProfileManager();
        if (pm == null) return;
        float topY = m.my + m.headerH + 16.0f * s;
        float barH = 74.0f * s;
        float iy = topY + (barH - 36.0f * s) * 0.5f;
        float ih = 36.0f * s;

        float expW = 124.0f * s;
        float impW = 122.0f * s;
        float crtW = 104.0f * s;
        float inpX = m.contentX + 16.0f * s;
        float inpW = m.contentW - 32.0f * s - crtW - impW - expW - 24.0f * s;
        float crtX = inpX + inpW + 8.0f * s;
        float impX = crtX + crtW + 8.0f * s;
        float expX = impX + impW + 8.0f * s;

        if (hit(pmx, pmy, inpX, iy, inpW, ih)) {
            profileInputFocused = true;
            return;
        }
        profileInputFocused = false;

        if (hit(pmx, pmy, crtX, iy, crtW, ih)) {
            if (!newProfileDraft.trim().isEmpty()) {
                pm.createProfile(newProfileDraft.trim(), ClaraClient.get().getModuleManager());
                newProfileDraft = "";
            }
            return;
        }
        if (hit(pmx, pmy, impX, iy, impW, ih)) {
            pm.importProfileDialogAsync(ClaraClient.get().getModuleManager());
            return;
        }
        if (hit(pmx, pmy, expX, iy, expW, ih)) {
            pm.exportProfileDialogAsync(pm.getActiveProfile(), ClaraClient.get().getModuleManager());
            return;
        }

        float listY = topY + barH + 14.0f * s;
        float listH = m.my + m.modalH - listY - 38.0f * s;
        if (!hit(pmx, pmy, m.contentX, listY, m.contentW, listH)) return;

        List<String> profiles = pm.listProfiles();
        float rowH = 58.0f * s;
        float gap = 10.0f * s;
        float ry = listY - profilesScroll;
        for (int i = 0; i < profiles.size(); i++) {
            String name = profiles.get(i);
            boolean isDef = "default".equalsIgnoreCase(name);
            if (hit(pmx, pmy, m.contentX, ry, m.contentW, rowH)) {
                float rightCursor = m.contentX + m.contentW - 14.0f * s;
                float bH = 30.0f * s;
                float bY = ry + (rowH - bH) * 0.5f;
                if (!isDef) {
                    float delW = 30.0f * s;
                    rightCursor -= delW;
                    if (hit(pmx, pmy, rightCursor, bY, delW, bH)) {
                        pm.deleteProfile(name, ClaraClient.get().getModuleManager());
                        return;
                    }
                    rightCursor -= 8.0f * s;
                }
                float exW = 86.0f * s;
                rightCursor -= exW;
                if (hit(pmx, pmy, rightCursor, bY, exW, bH)) {
                    pm.exportProfileDialogAsync(name, ClaraClient.get().getModuleManager());
                    return;
                }
                rightCursor -= 8.0f * s;
                float selW = 94.0f * s;
                rightCursor -= selW;
                if (hit(pmx, pmy, rightCursor, bY, selW, bH)) {
                    pm.switchProfile(name, ClaraClient.get().getModuleManager());
                    return;
                }
                return;
            }
            ry += rowH + gap;
        }
    }

    private void handleClientSettingsClick(Layout m, MinecraftBridge b, float pmx, float pmy) {
        float s = m.s;
        float viewY = m.my + m.headerH + 14.0f * s;
        float viewH = m.my + m.modalH - viewY - 16.0f * s;
        if (!hit(pmx, pmy, m.contentX, viewY, m.contentW, viewH)) return;

        PerformanceModule perf = ClaraClient.get().getPerformanceModule();
        List<Setting<?>> perfSettings = perf != null ? perf.getSettings() : new ArrayList<Setting<?>>();
        float themeCardH = 176.0f * s;
        float perfRowH = 42.0f * s;
        float engineCardH = 56.0f * s + perfSettings.size() * perfRowH;
        float sessionCardH = 120.0f * s;
        float cardGap = 10.0f * s;
        float totalH = themeCardH + cardGap + engineCardH + cardGap + sessionCardH;
        boolean showSb = totalH - viewH > 1.0f;
        float cW = showSb ? (m.contentW - 12.0f * s) : m.contentW;

        float curY = viewY - clientSettingsScroll;

        // Theme cards
        float tGap = 8.0f * s;
        float tColW = (cW - 40.0f * s - tGap) * 0.5f;
        float tRowH = 48.0f * s;
        float tStartY = curY + 56.0f * s;
        for (int i = 0; i < THEME_COLORS.length; i++) {
            float tx = m.contentX + 20.0f * s + (i % 2) * (tColW + tGap);
            float ty = tStartY + (i / 2) * (tRowH + tGap);
            if (hit(pmx, pmy, tx, ty, tColW, tRowH)) {
                Render2D.setAccent(THEME_COLORS[i]);
                ClaraClient.get().saveConfig();
                return;
            }
        }

        curY += themeCardH + cardGap;

        // Engine switches
        float ry = curY + 54.0f * s;
        for (int i = 0; i < perfSettings.size(); i++) {
            Setting<?> st = perfSettings.get(i);
            if (st instanceof BooleanSetting && hit(pmx, pmy, m.contentX, ry, cW, perfRowH)) {
                ((BooleanSetting) st).toggle();
                ClaraClient.get().saveConfig();
                return;
            }
            ry += perfRowH;
        }

        curY += engineCardH + cardGap;

        // Session & HUD buttons
        float btnY = curY + 66.0f * s;
        float btnH = 36.0f * s;
        float btn1W = 186.0f * s;
        float btn2W = 196.0f * s;
        float btn1X = m.contentX + 20.0f * s;
        float btn2X = btn1X + btn1W + 12.0f * s;
        if (hit(pmx, pmy, btn1X, btnY, btn1W, btnH)) {
            ClaraClient.get().saveConfig();
            b.openClaraScreen(new HudEditorScreen(parent));
            return;
        }
        if (hit(pmx, pmy, btn2X, btnY, btn2W, btnH)) {
            List<HudModule> huds = ClaraClient.get().getModuleManager().getHudModules();
            for (int i = 0; i < huds.size(); i++) {
                huds.get(i).resetLayout(width, height);
            }
            ClaraClient.get().saveConfig();
            statusToastText = "HUDs restaurados";
            statusToastUntilMs = System.currentTimeMillis() + 2400L;
        }
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY, int button) {
        if (draggingSlider != null) {
            draggingSlider = null;
            ClaraClient.get().saveConfig();
        }
        draggingScrollbar = false;
    }

    @Override
    public void mouseScrolled(int mouseX, int mouseY, int wheelDelta) {
        float step = wheelDelta > 0 ? 44.0f : -44.0f;
        if (activeSettingsModule != null) {
            settingsScroll -= step;
        } else if (activeNav == NAV_MODS) {
            targetScroll -= (wheelDelta > 0 ? 64.0f : -64.0f);
        } else if (activeNav == NAV_PROFILES) {
            profilesScroll -= step;
        } else if (activeNav == NAV_SETTINGS) {
            clientSettingsScroll -= step;
        }
    }

    @Override
    public void keyTyped(char typedChar, int keyCode) {
        if (listeningKeybind != null) {
            listeningKeybind.set((keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_BACK || keyCode == Keyboard.KEY_DELETE) ? 0 : keyCode);
            listeningKeybind = null;
            ClaraClient.get().saveConfig();
            return;
        }
        if (listeningNewMacroKey) {
            newMacroKey = (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_BACK || keyCode == Keyboard.KEY_DELETE) ? 0 : keyCode;
            listeningNewMacroKey = false;
            return;
        }
        if (listeningMacroIndex >= 0 && activeSettingsModule instanceof AutoTextModule) {
            List<MacroListSetting.MacroEntry> entries = ((AutoTextModule) activeSettingsModule).getEntries();
            if (listeningMacroIndex < entries.size()) {
                entries.get(listeningMacroIndex).keyCode =
                        (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_BACK || keyCode == Keyboard.KEY_DELETE) ? 0 : keyCode;
                ClaraClient.get().saveConfig();
            }
            listeningMacroIndex = -1;
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (activeSettingsModule != null) {
                activeSettingsModule = null;
                clearTransientInputState();
            } else {
                closeBack();
            }
            return;
        }

        if (macroInputFocused && activeSettingsModule instanceof AutoTextModule) {
            if (keyCode == Keyboard.KEY_BACK && !newMacroDraft.isEmpty()) {
                newMacroDraft = newMacroDraft.substring(0, newMacroDraft.length() - 1);
            } else if ((keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) && !newMacroDraft.trim().isEmpty()) {
                ((AutoTextModule) activeSettingsModule).getMacroSetting().addEntry(newMacroDraft.trim(), newMacroKey);
                newMacroDraft = "";
                newMacroKey = 0;
                ClaraClient.get().saveConfig();
            } else if (typedChar >= 32 && typedChar != 127 && newMacroDraft.length() < 96) {
                newMacroDraft += typedChar;
            }
            return;
        }

        if (profileInputFocused && activeNav == NAV_PROFILES && activeSettingsModule == null) {
            if (keyCode == Keyboard.KEY_BACK && !newProfileDraft.isEmpty()) {
                newProfileDraft = newProfileDraft.substring(0, newProfileDraft.length() - 1);
            } else if ((keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) && !newProfileDraft.trim().isEmpty()) {
                ProfileManager pm = ClaraClient.get().getProfileManager();
                if (pm != null) {
                    pm.createProfile(newProfileDraft.trim(), ClaraClient.get().getModuleManager());
                }
                newProfileDraft = "";
            } else if (typedChar >= 32 && typedChar != 127 && newProfileDraft.length() < 24) {
                newProfileDraft += typedChar;
            }
            return;
        }

        if (searchFocused && activeNav == NAV_MODS && activeSettingsModule == null) {
            if (keyCode == Keyboard.KEY_BACK) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    targetScroll = 0.0f;
                    scrollOffset = 0.0f;
                }
            } else if (typedChar >= 32 && typedChar != 127 && searchQuery.length() < 24) {
                searchQuery += typedChar;
                targetScroll = 0.0f;
                scrollOffset = 0.0f;
            }
        }
    }

    private void clearTransientInputState() {
        draggingSlider = null;
        listeningKeybind = null;
        searchFocused = false;
        macroInputFocused = false;
        listeningNewMacroKey = false;
        listeningMacroIndex = -1;
        profileInputFocused = false;
    }

    @Override
    public void onClose() {
        clearTransientInputState();
        draggingScrollbar = false;
        ClaraClient.get().saveConfig();
    }

    private void closeBack() {
        ClaraClient.get().saveConfig();
        MinecraftBridge b = MinecraftBridge.get();
        if (parent != null && (!b.hasWorld() || parent instanceof HudEditorScreen)) {
            b.openClaraScreen(parent);
        } else {
            b.closeScreen();
        }
    }

    private List<Category> getActiveCategories() {
        List<Module> all = ClaraClient.get().getModuleManager().getModules();
        if (cachedActiveCategories != null && cachedModuleCount == all.size()) {
            return cachedActiveCategories;
        }
        List<Category> out = new ArrayList<Category>();
        Category[] cats = Category.values();
        for (int i = 0; i < cats.length; i++) {
            for (int j = 0; j < all.size(); j++) {
                if (all.get(j).getCategory() == cats[i]) {
                    out.add(cats[i]);
                    break;
                }
            }
        }
        cachedActiveCategories = out;
        cachedModuleCount = all.size();
        return out;
    }

    private List<Module> getFilteredModules() {
        List<Module> all = ClaraClient.get().getModuleManager().getModules();
        if (cachedFilteredModules != null
                && cachedFilterCat == selectedCategory
                && searchQuery.equals(cachedFilterQuery)
                && cachedModuleCount == all.size()) {
            return cachedFilteredModules;
        }
        List<Module> out = new ArrayList<Module>(all.size());
        String q = searchQuery.trim().toLowerCase();
        for (int i = 0; i < all.size(); i++) {
            Module mod = all.get(i);
            if (selectedCategory != null && mod.getCategory() != selectedCategory) continue;
            if (!q.isEmpty()
                    && !mod.getName().toLowerCase().contains(q)
                    && !mod.getDescription().toLowerCase().contains(q)) continue;
            out.add(mod);
        }
        cachedFilteredModules = out;
        cachedFilterCat = selectedCategory;
        cachedFilterQuery = searchQuery;
        cachedModuleCount = all.size();
        return out;
    }

    private static String shortCategoryTag(Category cat) {
        if (cat == Category.HUD) return "HUD";
        if (cat == Category.PVP) return "PVP";
        if (cat == Category.VISUAL) return "VISUAL";
        return "ENGINE";
    }

    private static List<String> wrapLines(String text, float maxPx, float pxSize, int maxLines) {
        List<String> lines = new ArrayList<String>(maxLines);
        if (text == null || text.trim().isEmpty()) return lines;
        String[] words = text.trim().split("\\s+");
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            String candidate = current.length() == 0 ? word : (current + " " + word);
            if (Render2D.pxTextWidth(candidate, pxSize, false) <= maxPx) {
                current.setLength(0);
                current.append(candidate);
            } else {
                if (lines.size() + 1 >= maxLines) {
                    StringBuilder rest = new StringBuilder(current);
                    for (int k = i; k < words.length; k++) {
                        if (rest.length() > 0) rest.append(' ');
                        rest.append(words[k]);
                    }
                    lines.add(fitWithEllipsis(rest.toString(), maxPx, pxSize));
                    return lines;
                }
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                current.append(word);
            }
        }
        if (current.length() > 0 && lines.size() < maxLines) {
            lines.add(fitWithEllipsis(current.toString(), maxPx, pxSize));
        }
        return lines;
    }

    private static String fitWithEllipsis(String text, float maxPx, float pxSize) {
        if (Render2D.pxTextWidth(text, pxSize, false) <= maxPx) return text;
        String ellipsis = "\u2026";
        int len = text.length();
        while (len > 1 && Render2D.pxTextWidth(text.substring(0, len).trim() + ellipsis, pxSize, false) > maxPx) {
            len--;
        }
        return text.substring(0, Math.max(1, len)).trim() + ellipsis;
    }

    private static boolean hit(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
