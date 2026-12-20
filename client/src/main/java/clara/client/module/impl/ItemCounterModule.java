package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;

/**
 * Counts key PvP consumables across the player's inventory (Gapples, Potions, Arrows, Ender Pearls).
 * Polls inventory on client tick (20 Hz) and caches the formatted label to avoid per-frame scans/allocations.
 */
public final class ItemCounterModule extends HudModule {
    private static final int ID_ARROW = 262;
    private static final int ID_GOLDEN_APPLE = 322;
    private static final int ID_ENDER_PEARL = 368;
    private static final int ID_POTION = 373;

    private final BooleanSetting countGapples = addSetting(
            new BooleanSetting("gapples", "Contar Ma\u00e7\u00e3s Douradas", true));
    private final BooleanSetting countPotions = addSetting(
            new BooleanSetting("potions", "Contar Po\u00e7\u00f5es", true));
    private final BooleanSetting countPearls = addSetting(
            new BooleanSetting("pearls", "Contar P\u00e9rolas do End", true));
    private final BooleanSetting countArrows = addSetting(
            new BooleanSetting("arrows", "Contar Flechas", false));

    private final StringBuilder sb = new StringBuilder(64);
    private int gaps, pots, pearls, arrows;
    private int lastMask = -1;
    private int lastGaps = -1, lastPots = -1, lastPearls = -1, lastArrows = -1;
    private boolean hasInvData;
    private String cachedText = "Gap: 0";

    public ItemCounterModule() {
        super("item_counter", "ItemCounter", "Conta ma\u00e7\u00e3s douradas, po\u00e7\u00f5es, p\u00e9rolas e flechas no invent\u00e1rio.", false, 154.0f, 162.0f);
    }

    @Override
    public void onTick() {
        MinecraftBridge b = MinecraftBridge.get();
        Object[] main = b.getMainInventory();
        if (main == null) {
            hasInvData = false;
            return;
        }
        hasInvData = true;
        int g = 0, p = 0, pe = 0, a = 0;
        for (int i = 0; i < main.length; i++) {
            Object st = main[i];
            if (st == null) {
                continue;
            }
            int id = b.getStackItemId(st);
            int qty = Math.max(0, b.getStackSize(st));
            if (id == ID_GOLDEN_APPLE) g += qty;
            else if (id == ID_POTION) p += qty;
            else if (id == ID_ENDER_PEARL) pe += qty;
            else if (id == ID_ARROW) a += qty;
        }
        gaps = g;
        pots = p;
        pearls = pe;
        arrows = a;
    }

    @Override
    protected void renderHud(boolean previewMode) {
        int g = hasInvData ? gaps : (previewMode ? 8 : 0);
        int p = hasInvData ? pots : (previewMode ? 12 : 0);
        int pe = hasInvData ? pearls : (previewMode ? 4 : 0);
        int a = hasInvData ? arrows : (previewMode ? 32 : 0);

        int mask = (countGapples.isEnabled() ? 1 : 0)
                | (countPotions.isEnabled() ? 2 : 0)
                | (countPearls.isEnabled() ? 4 : 0)
                | (countArrows.isEnabled() ? 8 : 0);

        if (mask != lastMask || g != lastGaps || p != lastPots || pe != lastPearls || a != lastArrows) {
            lastMask = mask;
            lastGaps = g;
            lastPots = p;
            lastPearls = pe;
            lastArrows = a;
            sb.setLength(0);
            if ((mask & 1) != 0) appendPart(sb, "Gap: ", g);
            if ((mask & 2) != 0) appendPart(sb, "Pot: ", p);
            if ((mask & 4) != 0) appendPart(sb, "Pearl: ", pe);
            if ((mask & 8) != 0) appendPart(sb, "Flecha: ", a);
            cachedText = sb.length() > 0 ? sb.toString() : ("Gap: " + g);
        }
        renderPill(cachedText);
    }

    private static void appendPart(StringBuilder sb, String prefix, int val) {
        if (sb.length() > 0) {
            sb.append("  \u2022  ");
        }
        sb.append(prefix).append(val);
    }
}
