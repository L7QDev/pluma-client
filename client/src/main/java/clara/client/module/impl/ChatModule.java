package clara.client.module.impl;

import clara.client.ClaraClient;
import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.KeybindSetting;
import clara.client.module.setting.ModeSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Native GuiNewChat (avt) + GuiChat (awv) customization layer.
 *
 * Preserves 100% of Minecraft's original chat pipeline (clickable links, hover tooltips, scroll,
 * server commands, and multiplayer compatibility) while adding:
 * - Hover-to-copy message via any configured keyboard key OR mouse button (default MOUSE 3 / middle click)
 * - Background opacity (down to 0% transparent) & Pluma dark/accent themes
 * - Text shadow toggle, vertical offset Y (pixel-aligned with link clicking & hovering)
 * - Smooth slide-in animation, 1000-line extended history, and optional persist across server switches
 */
public final class ChatModule extends Module {
    // First setting as requested: choose any keyboard key or mouse button (-98 = MOUSE 3 / middle click) to copy hovered message
    private final KeybindSetting copyKey = addSetting(
            new KeybindSetting("copy_key", "Botão/Tecla de Copiar Mensagem", -98));
    private final BooleanSetting copyFullMessage = addSetting(
            new BooleanSetting("copy_full", "Copiar mensagem completa", true));
    private final BooleanSetting stripColors = addSetting(
            new BooleanSetting("strip_colors", "Limpar códigos de cor ao copiar", true));
    private final BooleanSetting hoverHighlight = addSetting(
            new BooleanSetting("hover_highlight", "Destacar mensagem sob o cursor", true));
    private final NumberSetting bgOpacity = addSetting(
            new NumberSetting("bg_opacity", "Opacidade do fundo (%)", 50.0f, 0.0f, 100.0f, 5.0f));
    private final ModeSetting bgStyle = addSetting(
            new ModeSetting("bg_style", "Estilo do fundo", "Escuro Pluma", "Vanilla", "Escuro Pluma", "Destaque"));
    private final BooleanSetting textShadow = addSetting(
            new BooleanSetting("text_shadow", "Sombra no texto", true));
    private final NumberSetting offsetY = addSetting(
            new NumberSetting("offset_y", "Deslocamento vertical (Y)", 0.0f, -24.0f, 64.0f, 2.0f));
    private final BooleanSetting smoothChat = addSetting(
            new BooleanSetting("smooth_chat", "Animação suave (Smooth Chat)", true));
    private final BooleanSetting expandedHistory = addSetting(
            new BooleanSetting("expanded_history", "Histórico estendido (1000 linhas)", true));
    private final BooleanSetting keepHistory = addSetting(
            new BooleanSetting("keep_history", "Manter histórico ao trocar servidor", false));

    // Transient per-frame native drawChat state
    private boolean activeFrame;
    private Object activeChatGui;
    private int currentScrollPos;
    private boolean chatOpenThisFrame;
    private int hoveredDrawnIdx = -1;
    private int hoveredGroupTick = Integer.MIN_VALUE;
    private int hoveredGroupId = Integer.MIN_VALUE;
    private int drawnWidthPx;

    // Smooth chat slide-in state
    private long lastMessageAddedMs;
    private int lastAddedLineCount;

    // Copy feedback toast & line flash
    private long copiedAtMs;
    private int copiedGroupTick = Integer.MIN_VALUE;
    private int copiedGroupId = Integer.MIN_VALUE;

    public ChatModule() {
        super("chat", "Chat", "Personaliza o chat nativo: copiar mensagem com mouse/tecla, transparência, sombra, altura e histórico.", Category.HUD, true);
    }

    public int getOffsetY() {
        return isEnabled() ? Math.round(offsetY.getFloat()) : 0;
    }

    public int adjustChatMouseY(int rawMouseY) {
        if (!isEnabled()) {
            return rawMouseY;
        }
        int off = getOffsetY();
        if (off == 0) {
            return rawMouseY;
        }
        int scale = Math.max(1, MinecraftBridge.get().getScaleFactor());
        return rawMouseY - (off * scale);
    }

    public int getMaxHistory(int vanillaMax) {
        return (isEnabled() && expandedHistory.isEnabled()) ? 1000 : vanillaMax;
    }

    public boolean shouldKeepHistoryOnClear() {
        return isEnabled() && keepHistory.isEnabled();
    }

    public void onChatLineAdded(Object guiNewChat, Object chatComponent, int updateCounter) {
        if (!isEnabled()) {
            return;
        }
        lastMessageAddedMs = System.currentTimeMillis();
        lastAddedLineCount = 1;
    }

    public void onNativeBegin(Object guiNewChat) {
        activeChatGui = guiNewChat;
        activeFrame = isEnabled() && guiNewChat != null;
        hoveredDrawnIdx = -1;
        hoveredGroupTick = Integer.MIN_VALUE;
        hoveredGroupId = Integer.MIN_VALUE;
        if (!activeFrame) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        chatOpenThisFrame = b.isChatOpen(guiNewChat);
        currentScrollPos = b.getChatScrollPos(guiNewChat);
        drawnWidthPx = b.getChatWidth(guiNewChat);
        if (chatOpenThisFrame && Mouse.isCreated()) {
            hoveredDrawnIdx = resolveHoveredDrawnIndex(guiNewChat, Mouse.getX(), Mouse.getY());
            if (hoveredDrawnIdx >= 0) {
                List<Object> drawn = b.getChatDrawnLines(guiNewChat);
                if (drawn != null && hoveredDrawnIdx < drawn.size()) {
                    Object lineObj = drawn.get(hoveredDrawnIdx);
                    hoveredGroupTick = b.getChatLineUpdateCounter(lineObj);
                    hoveredGroupId = b.getChatLineId(lineObj);
                }
            }
        }
    }

    public void onNativeTranslate(float x, float y, float z) {
        if (!activeFrame) {
            MinecraftBridge.get().glTranslatefVanilla(x, y, z);
            return;
        }
        float ty = y - getOffsetY();
        if (smoothChat.isEnabled() && currentScrollPos == 0) {
            long elapsed = System.currentTimeMillis() - lastMessageAddedMs;
            if (elapsed >= 0L && elapsed < 140L) {
                float t = elapsed / 140.0f;
                float ease = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
                ty += (1.0f - ease) * (9.0f * lastAddedLineCount);
            }
        }
        MinecraftBridge.get().glTranslatefVanilla(x, ty, z);
    }

    public void onNativeRect(int left, int top, int right, int bottom, int vanillaColor) {
        MinecraftBridge b = MinecraftBridge.get();
        if (!activeFrame) {
            b.drawVanillaRect(left, top, right, bottom, vanillaColor);
            return;
        }
        int visualRow = -bottom / 9;
        int drawnIdx = visualRow + currentScrollPos;
        boolean hovered = chatOpenThisFrame && hoverHighlight.isEnabled() && isIndexInHoveredGroup(drawnIdx);
        boolean copiedFlash = (System.currentTimeMillis() - copiedAtMs) < 380L && isIndexInCopiedGroup(drawnIdx);

        int vanillaAlpha = (vanillaColor >>> 24) & 0xFF;
        float opacityFactor = Animation.clamp(bgOpacity.getFloat() / 100.0f, 0.0f, 1.0f);
        // vanilla passes (lineAlpha / 2) in top byte; multiplying by 2*opacityFactor maps 50% -> exact vanilla, 0% -> transparent, 100% -> solid
        int bgAlpha = Math.min(255, Math.round(vanillaAlpha * 2.0f * opacityFactor));
        int accent = Render2D.getAccent();

        if (bgAlpha > 1) {
            int baseRgb;
            if (bgStyle.is("Escuro Pluma")) {
                baseRgb = 0x0A100D;
            } else if (bgStyle.is("Destaque")) {
                baseRgb = Animation.lerpColor(0xFF0A100D, accent, 0.16f) & 0xFFFFFF;
            } else {
                baseRgb = vanillaColor & 0xFFFFFF;
            }
            b.drawVanillaRect(left, top, right, bottom, (bgAlpha << 24) | baseRgb);
        }

        if (copiedFlash) {
            float pulse = 1.0f - ((System.currentTimeMillis() - copiedAtMs) / 380.0f);
            int flashAlpha = Math.max(24, Math.round(115.0f * pulse));
            b.drawVanillaRect(left, top, right, bottom, Animation.withAlpha(accent, flashAlpha));
            b.drawVanillaRect(left, top, left + 2, bottom, Animation.withAlpha(accent, 235));
        } else if (hovered) {
            b.drawVanillaRect(left, top, right, bottom, Animation.withAlpha(accent, 42));
            b.drawVanillaRect(left, top, left + 2, bottom, Animation.withAlpha(accent, 210));
        }
    }

    public int onNativeText(Object font, String text, float x, float y, int color) {
        MinecraftBridge b = MinecraftBridge.get();
        if (!activeFrame || textShadow.isEnabled()) {
            return b.drawVanillaStringShadow(font, text, x, y, color);
        }
        return b.drawVanillaStringPlain(font, text, Math.round(x), Math.round(y), color);
    }

    public void onNativeEnd() {
        if (activeFrame) {
            long elapsed = System.currentTimeMillis() - copiedAtMs;
            if (elapsed >= 0L && elapsed < 1600L) {
                float fade = elapsed > 1200L ? Math.max(0.0f, 1.0f - (elapsed - 1200L) / 400.0f) : 1.0f;
                int aBg = Math.round(215.0f * fade);
                int aTxt = Math.round(255.0f * fade);
                if (aTxt > 8) {
                    MinecraftBridge b = MinecraftBridge.get();
                    int accent = Render2D.getAccent();
                    String msg = "Mensagem copiada!";
                    int w = b.getStringWidth(msg) + 12;
                    int x = 2;
                    int y = 24 - getOffsetY();
                    GL11.glPushMatrix();
                    try {
                        b.drawVanillaRect(x, y, x + w, y + 13, (aBg << 24) | 0x0B130F);
                        b.drawVanillaRect(x, y, x + 2, y + 13, Animation.withAlpha(accent, aTxt));
                        b.drawString(msg, x + 6.0f, y + 2.5f, Animation.withAlpha(accent, aTxt), true);
                    } finally {
                        GL11.glPopMatrix();
                    }
                }
            }
        }
        activeFrame = false;
        activeChatGui = null;
    }

    /**
     * Handles mouse button copy inside GuiChat.mouseClicked (awv.a).
     */
    public void onChatMouseClicked(Object guiChat, int mouseX, int mouseY, int mouseButton) {
        if (!isEnabled()) {
            return;
        }
        int bind = copyKey.getKeyCode();
        if (bind >= 0) {
            return;
        }
        int expectedButton = bind + 100;
        if (mouseButton != expectedButton) {
            return;
        }
        tryCopyHoveredChatLine();
    }

    /**
     * Intercepts GuiTextField.textboxKeyTyped inside GuiChat.keyTyped (awv.a).
     * If the bound keyboard key is pressed while hovering over a chat message, copies that message
     * and consumes the key so it does not pollute the chat input box.
     */
    public boolean handleChatKeyTyped(Object textField, char typedChar, int keyCode) {
        MinecraftBridge b = MinecraftBridge.get();
        if (isEnabled() && keyCode > 0 && copyKey.getKeyCode() == keyCode) {
            if (tryCopyHoveredChatLine()) {
                return true;
            }
        }
        return b.invokeTextFieldKeyTyped(textField, typedChar, keyCode);
    }

    public boolean tryCopyHoveredChatLine() {
        if (!Mouse.isCreated()) {
            return false;
        }
        MinecraftBridge b = MinecraftBridge.get();
        Object chatGui = b.getPersistentChatGui();
        if (chatGui == null || !b.isChatOpen(chatGui)) {
            return false;
        }
        int idx = resolveHoveredDrawnIndex(chatGui, Mouse.getX(), Mouse.getY());
        if (idx < 0) {
            return false;
        }
        List<Object> drawn = b.getChatDrawnLines(chatGui);
        if (drawn == null || idx >= drawn.size()) {
            return false;
        }
        Object hoveredLine = drawn.get(idx);
        if (hoveredLine == null) {
            return false;
        }
        int tick = b.getChatLineUpdateCounter(hoveredLine);
        int id = b.getChatLineId(hoveredLine);
        String text = extractMessageText(chatGui, drawn, idx, hoveredLine, tick, id);
        if (text == null || text.isEmpty()) {
            return false;
        }
        if (stripColors.isEnabled()) {
            text = stripFormattingCodes(text);
        }
        text = text.trim();
        if (text.isEmpty()) {
            return false;
        }
        b.setClipboardString(text);
        copiedAtMs = System.currentTimeMillis();
        copiedGroupTick = tick;
        copiedGroupId = id;
        return true;
    }

    private String extractMessageText(Object chatGui, List<Object> drawn, int idx, Object hoveredLine, int tick, int id) {
        MinecraftBridge b = MinecraftBridge.get();
        String lineUnformatted = b.getChatLineText(hoveredLine, false);
        String lineFormatted = b.getChatLineText(hoveredLine, true);
        if (!copyFullMessage.isEnabled()) {
            return stripColors.isEnabled() ? lineUnformatted : lineFormatted;
        }

        // 1. Match full original unwrapped ChatLine in GuiNewChat.chatLines (avt.h) by (updateCounter, id) + content match
        List<Object> originals = b.getChatLines(chatGui);
        String cleanNeedle = stripFormattingCodes(lineUnformatted).trim();
        if (originals != null && !cleanNeedle.isEmpty()) {
            for (int i = 0; i < originals.size(); i++) {
                Object orig = originals.get(i);
                if (orig == null) continue;
                if (b.getChatLineUpdateCounter(orig) == tick && b.getChatLineId(orig) == id) {
                    String fullUnf = b.getChatLineText(orig, false);
                    if (fullUnf != null && stripFormattingCodes(fullUnf).contains(cleanNeedle)) {
                        return stripColors.isEnabled() ? fullUnf : b.getChatLineText(orig, true);
                    }
                }
            }
        }

        // 2. Fallback: stitch consecutive wrapped lines sharing exact (tick, id) in top-to-bottom reading order
        int topIdx = idx;
        int bottomIdx = idx;
        while (topIdx + 1 < drawn.size() && sameGroup(drawn.get(topIdx + 1), tick, id)) {
            topIdx++;
        }
        while (bottomIdx - 1 >= 0 && sameGroup(drawn.get(bottomIdx - 1), tick, id)) {
            bottomIdx--;
        }
        if (topIdx == bottomIdx) {
            return stripColors.isEnabled() ? lineUnformatted : lineFormatted;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = topIdx; i >= bottomIdx; i--) {
            String part = b.getChatLineText(drawn.get(i), !stripColors.isEnabled());
            if (part != null && !part.isEmpty()) {
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ' && part.charAt(0) != ' ') {
                    sb.append(' ');
                }
                sb.append(part);
            }
        }
        return sb.toString();
    }

    private boolean isIndexInHoveredGroup(int drawnIdx) {
        if (hoveredDrawnIdx < 0) {
            return false;
        }
        if (drawnIdx == hoveredDrawnIdx) {
            return true;
        }
        if (!copyFullMessage.isEnabled() || activeChatGui == null) {
            return false;
        }
        List<Object> drawn = MinecraftBridge.get().getChatDrawnLines(activeChatGui);
        if (drawn == null || drawnIdx < 0 || drawnIdx >= drawn.size()) {
            return false;
        }
        return sameGroup(drawn.get(drawnIdx), hoveredGroupTick, hoveredGroupId);
    }

    private boolean isIndexInCopiedGroup(int drawnIdx) {
        if (activeChatGui == null || copiedGroupTick == Integer.MIN_VALUE) {
            return false;
        }
        List<Object> drawn = MinecraftBridge.get().getChatDrawnLines(activeChatGui);
        if (drawn == null || drawnIdx < 0 || drawnIdx >= drawn.size()) {
            return false;
        }
        return sameGroup(drawn.get(drawnIdx), copiedGroupTick, copiedGroupId);
    }

    private static boolean sameGroup(Object chatLine, int tick, int id) {
        if (chatLine == null) {
            return false;
        }
        MinecraftBridge b = MinecraftBridge.get();
        return b.getChatLineUpdateCounter(chatLine) == tick && b.getChatLineId(chatLine) == id;
    }

    /**
     * Mirrors GuiNewChat.getChatComponent (avt.a(II)) coordinate math with our Offset Y applied.
     */
    private int resolveHoveredDrawnIndex(Object chatGui, int rawMouseX, int rawMouseY) {
        MinecraftBridge b = MinecraftBridge.get();
        int scaleFactor = Math.max(1, b.getScaleFactor());
        float chatScale = Math.max(0.1f, b.getChatScale(chatGui));
        int adjY = adjustChatMouseY(rawMouseY);

        int x = (int) Math.floor(((rawMouseX / scaleFactor) - 3) / chatScale);
        int y = (int) Math.floor(((adjY / scaleFactor) - 27) / chatScale);
        if (x < 0 || y < 0) {
            return -1;
        }
        int maxWidth = (int) Math.floor(b.getChatWidth(chatGui) / chatScale) + 4;
        if (x > maxWidth) {
            return -1;
        }
        List<Object> drawn = b.getChatDrawnLines(chatGui);
        if (drawn == null || drawn.isEmpty()) {
            return -1;
        }
        int lineCount = Math.min(b.getChatLineCount(chatGui), drawn.size());
        int fontH = Math.max(1, b.getFontHeight());
        if (y >= fontH * lineCount + lineCount) {
            return -1;
        }
        int idx = y / fontH + b.getChatScrollPos(chatGui);
        return (idx >= 0 && idx < drawn.size()) ? idx : -1;
    }

    private static String stripFormattingCodes(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\u00a7' && i + 1 < input.length()) {
                i++;
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
