package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.KeybindSetting;
import org.lwjgl.input.Keyboard;

/**
 * Lunar-style ToggleSprint & ToggleSneak HUD controller.
 */
public final class ToggleSprintModule extends HudModule {
    private final KeybindSetting toggleKey = addSetting(
            new KeybindSetting("toggle_key", "Tecla ToggleSprint", Keyboard.KEY_LCONTROL));
    private final BooleanSetting enableToggleSneak = addSetting(
            new BooleanSetting("toggle_sneak", "Ativar ToggleSneak", false));
    private final KeybindSetting sneakToggleKey = addSetting(
            new KeybindSetting("sneak_key", "Tecla ToggleSneak", Keyboard.KEY_NONE));
    private final BooleanSetting showHudText = addSetting(
            new BooleanSetting("show_hud", "Mostrar status no HUD", true));

    private boolean sprintToggled = true;
    private boolean sneakToggled = false;
    private boolean keyWasDown;
    private boolean sneakKeyWasDown;

    public ToggleSprintModule() {
        super("toggle_sprint", "ToggleSprint", "Mantém corrida ou agachamento ativos sem segurar a tecla.", true, 8.0f, 54.0f);
    }

    @Override
    public void onTick() {
        MinecraftBridge b = MinecraftBridge.get();
        if (b.inGameHasFocus()) {
            boolean down = toggleKey.isDown();
            if (down && !keyWasDown) {
                sprintToggled = !sprintToggled;
                if (!sprintToggled) {
                    b.setSprintKeyHeld(false);
                }
            }
            keyWasDown = down;

            if (enableToggleSneak.isEnabled()) {
                boolean sDown = sneakToggleKey.isDown();
                if (sDown && !sneakKeyWasDown) {
                    sneakToggled = !sneakToggled;
                    if (!sneakToggled) {
                        b.setSneakKeyHeld(false);
                    }
                }
                sneakKeyWasDown = sDown;
            } else if (sneakToggled) {
                sneakToggled = false;
                b.setSneakKeyHeld(false);
            }
        } else {
            keyWasDown = false;
            sneakKeyWasDown = false;
            if (sneakToggled) {
                b.setSneakKeyHeld(false);
            }
        }

        if (b.hasPlayer() && b.inGameHasFocus()) {
            if (sneakToggled && enableToggleSneak.isEnabled()) {
                b.setSneakKeyHeld(true);
            }
            if (sprintToggled) {
                b.setSprintKeyHeld(true);
            }
        }
    }

    @Override
    protected void onDisable() {
        MinecraftBridge b = MinecraftBridge.get();
        b.setSprintKeyHeld(false);
        if (sneakToggled) {
            sneakToggled = false;
            b.setSneakKeyHeld(false);
        }
    }

    @Override
    protected void renderHud(boolean previewMode) {
        if (!showHudText.isEnabled() && !previewMode) {
            setDimensions(96.0f, 18.0f);
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        String status;
        if (sneakToggled && enableToggleSneak.isEnabled()) {
            status = "[Sneaking (Toggled)]";
        } else if (b.isSneakDown()) {
            status = "[Sneaking (Key Held)]";
        } else if (sprintToggled) {
            status = "[Sprinting (Toggled)]";
        } else if (b.isPlayerSprinting() || b.isSprintBindDown()) {
            status = "[Sprinting (Key Held)]";
        } else {
            status = previewMode ? "[Sprinting (Toggled)]" : "";
        }
        if (status.isEmpty()) {
            setDimensions(112.0f, 18.0f);
            return;
        }
        renderPill(status);
    }
}
