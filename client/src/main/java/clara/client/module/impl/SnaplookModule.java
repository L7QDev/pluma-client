package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.KeybindSetting;
import clara.client.module.setting.ModeSetting;
import org.lwjgl.input.Keyboard;

/**
 * Lunar-style Snaplook: holds third-person front or back view while key is pressed, snapping back on release.
 */
public final class SnaplookModule extends Module {
    private final KeybindSetting holdKey = addSetting(
            new KeybindSetting("hold_key", "Tecla de Snaplook", Keyboard.KEY_V));
    private final ModeSetting viewSide = addSetting(
            new ModeSetting("side", "Câmera", "Traseira", "Traseira", "Frontal"));

    private boolean active;
    private int savedPerspective;

    public SnaplookModule() {
        super("snaplook", "Snaplook", "Alterna para visão traseira ou frontal enquanto segura a tecla.", Category.VISUAL, false);
    }

    @Override
    public void onFrame(float partialTicks) {
        MinecraftBridge b = MinecraftBridge.get();
        boolean down = isEnabled()
                && holdKey.isDown()
                && b.hasPlayer()
                && b.inGameHasFocus();

        if (down && !active) {
            active = true;
            savedPerspective = b.getThirdPersonView();
            b.setThirdPersonView(viewSide.is("Frontal") ? 2 : 1);
        } else if (!down && active) {
            restore();
        }
    }

    @Override
    protected void onDisable() {
        if (active) {
            restore();
        }
    }

    private void restore() {
        active = false;
        MinecraftBridge.get().setThirdPersonView(savedPerspective);
    }
}
