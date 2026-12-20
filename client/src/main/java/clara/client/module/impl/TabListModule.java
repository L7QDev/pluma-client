package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.ModeSetting;
import org.lwjgl.opengl.GL11;

/**
 * Native GuiPlayerTabOverlay (awh) enhancement delivering exact order:
 *   skin > nick > health (server scoreboard) > ping (numeric ms + optional bars)
 *
 * - Displays official player skin heads cleanly alongside username, health, and numeric ping.
 * - Expands the native ping column width automatically so server health/scoreboard values never overlap numeric ping.
 * - Restores 100% vanilla behavior when disabled.
 */
public final class TabListModule extends Module {
    private static final String[] PING_MS_CACHE = new String[1000];
    private static final String[] PING_NUM_CACHE = new String[1000];

    static {
        for (int i = 0; i < 1000; i++) {
            PING_NUM_CACHE[i] = Integer.toString(i);
            PING_MS_CACHE[i] = i + "ms";
        }
    }

    private final BooleanSetting showHeads = addSetting(
            new BooleanSetting("show_heads", "Cabeça das skins no Tab", true));
    private final ModeSetting pingMode = addSetting(
            new ModeSetting("ping_mode", "Exibição do ping", "Números", "Números", "Números + Barras", "Barras (Vanilla)"));
    private final BooleanSetting showMsSuffix = addSetting(
            new BooleanSetting("show_ms", "Mostrar sufixo 'ms'", true));
    private final BooleanSetting colorByLatency = addSetting(
            new BooleanSetting("color_ping", "Colorir ping por latência", true));
    private final BooleanSetting compactPing = addSetting(
            new BooleanSetting("compact_ping", "Texto compacto no ping", true));

    public TabListModule() {
        super("tab_list", "Tab List", "Mostra cabeça da skin, nick, vida e ping numérico em ms na lista do TAB.", Category.HUD, true);
    }

    public boolean modifyShowHeads(boolean original) {
        if (!isEnabled()) {
            return original;
        }
        return showHeads.isEnabled() || original;
    }

    public int getPingColumnWidth(int vanillaWidth) {
        if (!isEnabled() || pingMode.is("Barras (Vanilla)")) {
            return vanillaWidth;
        }
        boolean compact = compactPing.isEnabled();
        boolean withMs = showMsSuffix.isEnabled();
        if (pingMode.is("Números + Barras")) {
            return compact ? (withMs ? 40 : 32) : (withMs ? 48 : 38);
        }
        return compact ? (withMs ? 28 : 20) : (withMs ? 36 : 26);
    }

    public void renderPing(Object tabOverlay, int colWidth, int rowX, int rowY, Object playerInfo) {
        MinecraftBridge b = MinecraftBridge.get();
        if (!isEnabled() || pingMode.is("Barras (Vanilla)")) {
            b.invokeVanillaTabDrawPing(tabOverlay, colWidth, rowX, rowY, playerInfo);
            return;
        }

        int ping = b.getPlayerInfoPing(playerInfo);
        String text;
        if (ping < 0) {
            text = "--";
        } else if (ping < 1000) {
            text = showMsSuffix.isEnabled() ? PING_MS_CACHE[ping] : PING_NUM_CACHE[ping];
        } else {
            text = showMsSuffix.isEnabled() ? (ping + "ms") : Integer.toString(ping);
        }

        int color = resolvePingColor(ping);
        boolean withBars = pingMode.is("Números + Barras");
        if (withBars) {
            b.invokeVanillaTabDrawPing(tabOverlay, colWidth, rowX, rowY, playerInfo);
        }

        float scale = compactPing.isEnabled() ? 0.8f : 1.0f;
        int rawTextW = b.getStringWidth(text);
        float drawnW = rawTextW * scale;
        int rightPadding = withBars ? 13 : 2;
        float drawX = (rowX + colWidth - rightPadding) - drawnW;
        float drawY = rowY + (compactPing.isEnabled() ? 0.8f : 0.0f);

        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(drawX, drawY, 0.0f);
            if (scale != 1.0f) {
                GL11.glScalef(scale, scale, 1.0f);
            }
            b.drawString(text, 0.0f, 0.0f, color, true);
        } finally {
            GL11.glPopMatrix();
            b.setGlStateColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    private int resolvePingColor(int ping) {
        if (!colorByLatency.isEnabled()) {
            return 0xFFE6EEE9;
        }
        if (ping < 0) {
            return 0xFF9AA7A0;
        }
        if (ping < 80) {
            return 0xFF55FF55;
        }
        if (ping < 150) {
            return 0xFFFFFF55;
        }
        if (ping < 250) {
            return 0xFFFFAA00;
        }
        return 0xFFFF5555;
    }
}
