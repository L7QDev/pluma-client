package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.NumberSetting;

/**
 * Lunar-style FOV Modifier: disables or scales dynamic sprint/speed/bow FOV changes.
 */
public final class FovModifierModule extends Module {
    private final BooleanSetting staticFov = addSetting(
            new BooleanSetting("static_fov", "FOV totalmente estático", true));
    private final NumberSetting dynamicScale = addSetting(
            new NumberSetting("dynamic_scale", "Força do FOV dinâmico", 0.35f, 0.0f, 1.5f, 0.05f));

    public FovModifierModule() {
        super("fov_modifier", "FOV Modifier", "Remove ou suaviza a alteração de FOV ao correr ou usar arco.", Category.VISUAL, false);
    }

    public float applyFov(float vanillaFov, boolean useSetting) {
        if (!isEnabled() || !useSetting) {
            return vanillaFov;
        }
        float base = MinecraftBridge.get().getFovSetting();
        if (staticFov.isEnabled()) {
            return base;
        }
        return base + (vanillaFov - base) * dynamicScale.getFloat();
    }
}
