package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.HudModule;
import clara.client.module.setting.NumberSetting;

/**
 * Measures and displays the exact block distance of the player's latest hit on an entity.
 */
public final class ReachDisplayModule extends HudModule {
    private final NumberSetting holdSeconds = addSetting(
            new NumberSetting("hold_secs", "Tempo de exibição (s)", 3.0f, 1.0f, 8.0f, 0.5f));

    private float lastReach;
    private long lastHitMs;

    public ReachDisplayModule() {
        super("reach_display", "ReachDisplay", "Exibe a distância exata em blocos do último golpe.",
                Category.PVP, false, 82.0f, 52.0f);
    }

    public void onAttack(Object attacker, Object target) {
        if (!isEnabled() || attacker == null || target == null) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (attacker != b.getPlayer()) {
            return;
        }
        float rawDist = b.getDistanceBetweenEntities(attacker, target);
        // Approximate hitbox surface distance (entity center minus typical target half-width ~0.3)
        float surfaceDist = Math.max(0.0f, Math.min(6.0f, rawDist - 0.30f));
        this.lastReach = surfaceDist;
        this.lastHitMs = System.currentTimeMillis();
    }

    @Override
    protected void renderHud(boolean previewMode) {
        long age = System.currentTimeMillis() - lastHitMs;
        boolean fresh = lastHitMs > 0 && age <= (long) (holdSeconds.getFloat() * 1000.0f);
        if (fresh) {
            renderPill(String.format("%.2f blocos", lastReach));
        } else if (previewMode) {
            renderPill("2.84 blocos");
        } else {
            renderPill("0.00 blocos");
        }
    }
}
