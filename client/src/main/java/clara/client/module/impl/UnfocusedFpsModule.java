package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.NumberSetting;
import org.lwjgl.opengl.Display;

/**
 * Automatically throttles FPS when the Minecraft window loses focus, restoring the user's cap on focus.
 */
public final class UnfocusedFpsModule extends Module {
    private final NumberSetting unfocusedLimit = addSetting(
            new NumberSetting("limit", "Limite sem foco (FPS)", 30.0f, 10.0f, 90.0f, 5.0f));

    private boolean throttled;
    private int savedFramerate = 260;

    public UnfocusedFpsModule() {
        super("unfocused_fps", "Unfocused FPS", "Reduz o FPS quando a janela está em segundo plano para poupar GPU.", Category.PERFORMANCE, true);
    }

    @Override
    public void onTick() {
        if (!Display.isCreated()) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        boolean active = Display.isActive();
        if (!active && !throttled) {
            savedFramerate = b.getLimitFramerate();
            int target = Math.round(unfocusedLimit.getFloat());
            if (savedFramerate > target) {
                b.setLimitFramerate(target);
                throttled = true;
            }
        } else if (active && throttled) {
            b.setLimitFramerate(savedFramerate);
            throttled = false;
        }
    }

    @Override
    protected void onDisable() {
        restoreFramerate();
    }

    public void restoreOnShutdown() {
        restoreFramerate();
    }

    private void restoreFramerate() {
        if (throttled) {
            MinecraftBridge.get().setLimitFramerate(savedFramerate);
            throttled = false;
        }
    }
}
