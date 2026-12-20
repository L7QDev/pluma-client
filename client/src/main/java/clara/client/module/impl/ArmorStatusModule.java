package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;
import org.lwjgl.opengl.GL11;

/**
 * Lunar-style ArmorStatus HUD: renders live armor pieces + held item with real 1.8.9 item icons
 * and color-coded durability counters. Polls durability & stack info on tick (20 Hz) with zero per-frame list allocations.
 */
public final class ArmorStatusModule extends HudModule {
    private final BooleanSetting showHeld = addSetting(
            new BooleanSetting("show_held", "Mostrar item na m\u00e3o", true));
    private final BooleanSetting percentMode = addSetting(
            new BooleanSetting("percent", "Exibir em porcentagem", false));
    private final BooleanSetting horizontal = addSetting(
            new BooleanSetting("horizontal", "Layout horizontal", false));

    private static final String[] PREVIEW_LABELS = {"363", "528", "495", "429"};
    private static final String[] PREVIEW_TAGS = {"C", "P", "L", "B"};

    private final Object[] cachedStacks = new Object[5];
    private final String[] cachedLabels = new String[5];
    private final int[] cachedColors = new int[5];
    private final boolean[] cachedUseBaseColor = new boolean[5];
    private int cachedCount;

    public ArmorStatusModule() {
        super("armor_status", "ArmorStatus", "Exibe durabilidade das pe\u00e7as de armadura e item na m\u00e3o.", false, 8.0f, 198.0f);
    }

    @Override
    public void onTick() {
        MinecraftBridge b = MinecraftBridge.get();
        int count = 0;
        Object[] armor = b.getArmorInventory();
        if (armor != null) {
            for (int i = armor.length - 1; i >= 0 && count < 4; i--) {
                if (armor[i] != null) {
                    populateSlot(b, count++, armor[i]);
                }
            }
        }
        if (showHeld.isEnabled() && count < 5) {
            Object held = b.getHeldItem();
            if (held != null) {
                populateSlot(b, count++, held);
            }
        }
        for (int i = count; i < 5; i++) {
            cachedStacks[i] = null;
            cachedLabels[i] = "";
        }
        cachedCount = count;
    }

    private void populateSlot(MinecraftBridge b, int idx, Object stack) {
        cachedStacks[idx] = stack;
        if (b.isStackDamageable(stack)) {
            int max = Math.max(1, b.getStackMaxDamage(stack));
            int rem = Math.max(0, max - b.getStackDamage(stack));
            float ratio = rem / (float) max;
            cachedLabels[idx] = percentMode.isEnabled() ? (Math.round(ratio * 100.0f) + "%") : Integer.toString(rem);
            cachedColors[idx] = durabilityColor(ratio);
            cachedUseBaseColor[idx] = false;
        } else {
            int stackSize = b.getStackSize(stack);
            cachedLabels[idx] = stackSize > 1 ? ("x" + stackSize) : "";
            cachedUseBaseColor[idx] = true;
        }
    }

    @Override
    protected void renderHud(boolean previewMode) {
        if (cachedCount == 0) {
            if (!previewMode) {
                setDimensions(52.0f, 76.0f);
                return;
            }
            renderPreview();
            return;
        }

        MinecraftBridge b = MinecraftBridge.get();
        boolean horiz = horizontal.isEnabled();
        float pad = 5.0f;
        float rowH = 18.0f;
        float slotW = 46.0f;
        float w = horiz ? (pad * 2.0f + cachedCount * slotW) : 56.0f;
        float h = horiz ? (rowH + pad * 2.0f) : (pad * 2.0f + cachedCount * rowH);
        setDimensions(w, h);

        drawGlassBox(w, h);

        int baseCol = resolveTextColor();
        for (int i = 0; i < cachedCount; i++) {
            Object stack = cachedStacks[i];
            if (stack == null) {
                continue;
            }
            float ix = horiz ? (pad + i * slotW) : pad;
            float iy = horiz ? pad : (pad + i * rowH);

            Render2D.prepareForMinecraftDraw();
            b.renderItemStackGui(stack, Math.round(ix), Math.round(iy), false);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            Render2D.notifyExternalGlMutated();

            String label = cachedLabels[i];
            if (label != null && !label.isEmpty()) {
                int color = cachedUseBaseColor[i] ? baseCol : cachedColors[i];
                Render2D.drawText(label, ix + 19.0f, iy + 5.0f, color);
            }
        }
    }

    private void renderPreview() {
        boolean horiz = horizontal.isEnabled();
        float pad = 5.0f;
        float rowH = 17.0f;
        float slotW = 42.0f;
        float w = horiz ? (pad * 2.0f + 4 * slotW) : 54.0f;
        float h = horiz ? (rowH + pad * 2.0f) : (pad * 2.0f + 4 * rowH);
        setDimensions(w, h);
        drawGlassBox(w, h);
        int accent = Render2D.getAccent();
        for (int i = 0; i < 4; i++) {
            float ix = horiz ? (pad + i * slotW) : pad;
            float iy = horiz ? pad : (pad + i * rowH);
            Render2D.drawRoundedRectPx(ix, iy + 1.0f, 13.0f, 13.0f, 2.5f, Animation.withAlpha(accent, 45));
            Render2D.drawCenteredText(PREVIEW_TAGS[i], ix + 6.5f, iy + 3.5f, accent);
            String val = percentMode.isEnabled() ? "100%" : PREVIEW_LABELS[i];
            Render2D.drawText(val, ix + 17.0f, iy + 3.5f, 0xFF51FFA8);
        }
    }

    private void drawGlassBox(float w, float h) {
        if (!showBackground.isEnabled()) {
            return;
        }
        int bg = 0xAD081112;
        if (showBorder.isEnabled()) {
            int border = Animation.lerpColor(0x48EDFFF8, Animation.withAlpha(Render2D.getAccent(), 105), 0.35f);
            Render2D.drawRoundedRectBorder(0.0f, 0.0f, w, h, 4.0f, 0.75f, bg, border);
        } else {
            Render2D.drawRoundedRect(0.0f, 0.0f, w, h, 4.0f, bg);
        }
    }

    private static int durabilityColor(float ratio) {
        if (ratio > 0.55f) return 0xFF51FFA8;
        if (ratio > 0.25f) return 0xFFFFD166;
        return 0xFFFF5C70;
    }
}
