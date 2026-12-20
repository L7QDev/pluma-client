package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;

/**
 * Restores classic 1.7 PvP visuals and smooth animations in Minecraft 1.8.9:
 * - 1.7 first-person block-hit sword swing animation
 * - Smooth Sneak camera eye-height interpolation (purely visual in EntityRenderer.orientCamera, zero hitbox/packet impact)
 */
public final class OldVisualsModule extends Module {
    private final BooleanSetting blockHit = addSetting(
            new BooleanSetting("block_hit", "Animação 1.7 Block-Hit", true));
    private final BooleanSetting smoothSneak = addSetting(
            new BooleanSetting("smooth_sneak", "Agachar suave (Smooth Sneak)", true));
    private final NumberSetting sneakSpeed = addSetting(
            new NumberSetting("sneak_speed", "Velocidade do Shift", 14.0f, 6.0f, 28.0f, 1.0f));

    private Object lastCameraEntity;
    private float currentEyeHeight = -1.0f;

    public OldVisualsModule() {
        super("old_visuals", "1.7 Visuals", "Animação clássica 1.7 de block-hit e transição suave ao agachar (Shift).", Category.PVP, true);
    }

    public float resolveSwingProgress(float originalSwing, float liveSwing) {
        if (isEnabled() && blockHit.isEnabled() && originalSwing == 0.0f && liveSwing > 0.0f) {
            return liveSwing;
        }
        return originalSwing;
    }

    /**
     * Smoothly interpolates the camera eye height between standing (1.62f) and sneaking (1.54f)
     * using framerate-independent exponential smoothing. Purely visual inside orientCamera.
     */
    public float resolveCameraEyeHeight(Object entity) {
        float target = MinecraftBridge.get().getEntityEyeHeight(entity);
        if (!isEnabled() || !smoothSneak.isEnabled() || entity == null) {
            lastCameraEntity = entity;
            currentEyeHeight = target;
            return target;
        }
        if (entity != lastCameraEntity || currentEyeHeight < 0.0f || Math.abs(target - currentEyeHeight) > 0.35f) {
            lastCameraEntity = entity;
            currentEyeHeight = target;
            return target;
        }
        currentEyeHeight = Animation.smooth(currentEyeHeight, target, sneakSpeed.getFloat());
        if (Math.abs(target - currentEyeHeight) < 0.0004f) {
            currentEyeHeight = target;
        }
        return currentEyeHeight;
    }
}
