package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.KeybindSetting;
import clara.client.module.setting.MacroListSetting;
import org.lwjgl.input.Keyboard;

import java.util.List;

/**
 * Unlimited custom chat Text Macros: user defines any number of (message, keybind) entries
 * and triggers them instantaneously in-game with anti-spam protection.
 */
public final class AutoTextModule extends Module {
    private final MacroListSetting macros = addSetting(
            new MacroListSetting("macros", "Lista de macros de chat"));

    private long lastSentMs;

    public AutoTextModule() {
        super("auto_text", "Text Macro", "Crie quantos macros de mensagens e comandos quiser com tecla própria.", Category.PVP, false);
        macros.addEntry("gg", Keyboard.KEY_NONE);
    }

    public MacroListSetting getMacroSetting() {
        return macros;
    }

    public List<MacroListSetting.MacroEntry> getEntries() {
        return macros.getEntries();
    }

    @Override
    public void onTick() {
        MinecraftBridge b = MinecraftBridge.get();
        List<MacroListSetting.MacroEntry> entries = macros.getEntries();
        if (!b.inGameHasFocus() || !b.hasPlayer()) {
            for (int i = 0; i < entries.size(); i++) {
                entries.get(i).keyWasDown = false;
            }
            return;
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < entries.size(); i++) {
            MacroListSetting.MacroEntry entry = entries.get(i);
            boolean down = KeybindSetting.isInputDown(entry.keyCode);
            if (down && !entry.keyWasDown && entry.message != null && !entry.message.trim().isEmpty()) {
                if (now - lastSentMs >= 550L) {
                    b.sendChatMessage(entry.message.trim());
                    lastSentMs = now;
                }
            }
            entry.keyWasDown = down;
        }
    }
}
