package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.KeybindSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Smooth exponential FOV Zoom with scroll-wheel dynamic magnification.
 */
public final class ZoomModule extends Module {
    private final KeybindSetting zoomKey = addSetting(
            new KeybindSetting("zoom_key", "Tecla de Zoom", Keyboard.KEY_C));
    private final NumberSetting defaultDivisor = addSetting(
            new NumberSetting("zoom_factor", "Nível base de Zoom", 4.0f, 2.0f, 10.0f, 0.5f));
    private final BooleanSetting scrollZoom = addSetting(
            new BooleanSetting("scroll_zoom", "Ajustar Zoom no scroll", true));
    private final BooleanSetting smoothTransition = addSetting(
            new BooleanSetting("smooth", "Transição suave", true));

    private float currentDivisor = 1.0f;
    private float scrollExtra = 0.0f;
    private boolean activeLastFrame;

    public ZoomModule() {
        super("zoom", "Smooth Zoom", "Zoom progressivo com interpolação suave e controle na roda do mouse.", Category.VISUAL, true);
    }

    public boolean isZooming() {
        if (!isEnabled() || !MinecraftBridge.get().inGameHasFocus()) {
            return false;
        }
        return zoomKey.isDown();
    }

    @Override
    public void onFrame(float partialTicks) {
        boolean zooming = isZooming();
        if (zooming) {
            if (!activeLastFrame) {
                scrollExtra = 0.0f;
            }
            if (scrollZoom.isEnabled() && Mouse.isCreated()) {
                int wheel = Mouse.getDWheel();
                if (wheel != 0) {
                    scrollExtra = Animation.clamp(scrollExtra + (wheel > 0 ? 1.0f : -1.0f), -2.0f, 12.0f);
                }
            }
        } else {
            scrollExtra = 0.0f;
        }
        activeLastFrame = zooming;

        float target = zooming ? Animation.clamp(defaultDivisor.getFloat() + scrollExtra, 1.5f, 18.0f) : 1.0f;
        if (smoothTransition.isEnabled()) {
            currentDivisor = Animation.smooth(currentDivisor, target, 16.0f);
        } else {
            currentDivisor = target;
        }
    }

    public float applyFov(float baseFov) {
        if (!isEnabled() || currentDivisor <= 1.005f) {
            return baseFov;
        }
        return Animation.clamp(baseFov / currentDivisor, 5.0f, 170.0f);
    }
}
