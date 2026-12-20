package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.HudModule;
import clara.client.module.setting.NumberSetting;

/**
 * Tracks consecutive melee hits without taking damage (Lunar Combo Counter).
 */
public final class ComboCounterModule extends HudModule {
    private final NumberSetting resetSeconds = addSetting(
            new NumberSetting("reset_secs", "Reset sem ataque (s)", 3.5f, 1.5f, 8.0f, 0.5f));

    private int combo;
    private long lastAttackMs;
    private Object lastTarget;
    private int lastHurtTime;

    public ComboCounterModule() {
        super("combo_counter", "ComboCounter", "Conta sequência de acertos consecutivos em combate.",
                Category.PVP, false, 82.0f, 74.0f);
    }

    public void onAttack(Object attacker, Object target) {
        if (!isEnabled() || attacker == null || target == null) {
            return;
        }
        if (attacker != MinecraftBridge.get().getPlayer()) {
            return;
        }
        long now = System.currentTimeMillis();
        // Debounce rapid clicks within invulnerability window (~380ms)
        if (target == lastTarget && (now - lastAttackMs) < 380L) {
            return;
        }
        if (target != lastTarget) {
            combo = 1;
            lastTarget = target;
        } else {
            combo++;
        }
        lastAttackMs = now;
    }

    @Override
    public void onTick() {
        int hurt = MinecraftBridge.get().getPlayerHurtTime();
        if (hurt > lastHurtTime && hurt > 0) {
            combo = 0;
        }
        lastHurtTime = hurt;
        if (combo > 0 && (System.currentTimeMillis() - lastAttackMs) > (long) (resetSeconds.getFloat() * 1000.0f)) {
            combo = 0;
        }
    }

    @Override
    protected void renderHud(boolean previewMode) {
        if (combo > 0) {
            renderPill(combo + (combo == 1 ? " Hit" : " Combo"));
        } else if (previewMode) {
            renderPill("4 Combo");
        } else {
            renderPill("0 Combo");
        }
    }
}
