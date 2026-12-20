package clara.client.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Unified keyboard and mouse keybind setting using Minecraft's native keycode convention:
 *   0           = unbound
 *   > 0         = LWJGL Keyboard keycode (e.g. Keyboard.KEY_C = 46)
 *   -100 .. -85 = LWJGL Mouse button (buttonIndex = keyCode + 100; e.g. -98 = Mouse 3, -97 = Mouse 4, -96 = Mouse 5)
 */
public final class KeybindSetting extends Setting<Integer> {
    public KeybindSetting(String id, String label, int defaultKeyCode) {
        super(id, label, defaultKeyCode);
    }

    public int getKeyCode() {
        return value != null ? value : 0;
    }

    public boolean isDown() {
        return isInputDown(getKeyCode());
    }

    public String getKeyName() {
        return formatKeyName(getKeyCode());
    }

    public static boolean isInputDown(int code) {
        if (code == 0) {
            return false;
        }
        if (code < 0) {
            int btn = code + 100;
            return btn >= 0 && Mouse.isCreated() && btn < Mouse.getButtonCount() && Mouse.isButtonDown(btn);
        }
        return Keyboard.isCreated() && Keyboard.isKeyDown(code);
    }

    public static String formatKeyName(int code) {
        if (code == 0) {
            return "NENHUMA";
        }
        if (code < 0) {
            int btn = code + 100;
            if (btn >= 0) {
                return "MOUSE " + (btn + 1);
            }
            return "NENHUMA";
        }
        String name = Keyboard.getKeyName(code);
        return name != null ? name : ("KEY_" + code);
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(getKeyCode());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) {
            int code = element.getAsInt();
            if (code >= -100 && code <= 255) {
                this.value = code;
            } else {
                this.value = 0;
            }
        }
    }
}
