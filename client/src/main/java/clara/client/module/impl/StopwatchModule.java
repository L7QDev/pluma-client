package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.KeybindSetting;
import org.lwjgl.input.Keyboard;

/**
 * Manual in-game Stopwatch HUD with start/pause and reset hotkeys (tenth-of-second cached formatting).
 */
public final class StopwatchModule extends HudModule {
    private final KeybindSetting toggleKey = addSetting(
            new KeybindSetting("toggle_key", "Iniciar / Pausar", Keyboard.KEY_NONE));
    private final KeybindSetting resetKey = addSetting(
            new KeybindSetting("reset_key", "Zerar cron\u00f4metro", Keyboard.KEY_NONE));

    private boolean running;
    private long accumulatedMs;
    private long startedAtMs;
    private boolean toggleWasDown;
    private boolean resetWasDown;
    private long lastTenths = Long.MIN_VALUE;
    private String cachedText = "00:00.0";

    public StopwatchModule() {
        super("stopwatch", "Stopwatch", "Cron\u00f4metro manual com teclas de iniciar, pausar e zerar.", false, 154.0f, 52.0f);
    }

    @Override
    public void onTick() {
        if (!MinecraftBridge.get().inGameHasFocus()) {
            toggleWasDown = false;
            resetWasDown = false;
            return;
        }
        boolean tDown = toggleKey.isDown();
        if (tDown && !toggleWasDown) {
            if (running) {
                accumulatedMs += System.currentTimeMillis() - startedAtMs;
                running = false;
            } else {
                startedAtMs = System.currentTimeMillis();
                running = true;
            }
        }
        toggleWasDown = tDown;

        boolean rDown = resetKey.isDown();
        if (rDown && !resetWasDown) {
            running = false;
            accumulatedMs = 0L;
        }
        resetWasDown = rDown;
    }

    @Override
    protected void renderHud(boolean previewMode) {
        long elapsed = accumulatedMs + (running ? (System.currentTimeMillis() - startedAtMs) : 0L);
        if (elapsed == 0L && previewMode) {
            elapsed = 84300L;
        }
        long totalTenths = elapsed / 100L;
        if (totalTenths != lastTenths) {
            lastTenths = totalTenths;
            long mins = totalTenths / 600L;
            long secs = (totalTenths / 10L) % 60L;
            long tenths = totalTenths % 10L;
            cachedText = String.format("%02d:%02d.%d", mins, secs, tenths);
        }
        renderPill(cachedText);
    }
}
