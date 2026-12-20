package clara.client.module.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic list of user-defined chat text macros (message + keyCode) persisted inside profile JSON.
 */
public final class MacroListSetting extends Setting<List<MacroListSetting.MacroEntry>> {

    public static final class MacroEntry {
        public String message;
        public int keyCode;
        public transient boolean keyWasDown;

        public MacroEntry(String message, int keyCode) {
            this.message = message != null ? message : "";
            this.keyCode = keyCode;
        }

        public String getKeyName() {
            if (keyCode == 0) {
                return "SEM TECLA";
            }
            return KeybindSetting.formatKeyName(keyCode);
        }
    }

    public MacroListSetting(String id, String label) {
        super(id, label, new ArrayList<MacroEntry>());
        this.value = new ArrayList<MacroEntry>();
    }

    public List<MacroEntry> getEntries() {
        return value;
    }

    public void addEntry(String message, int keyCode) {
        if (message == null || message.trim().isEmpty()) {
            return;
        }
        value.add(new MacroEntry(message.trim(), keyCode));
    }

    public void removeAt(int index) {
        if (index >= 0 && index < value.size()) {
            value.remove(index);
        }
    }

    @Override
    public JsonElement toJson() {
        JsonArray arr = new JsonArray();
        for (int i = 0; i < value.size(); i++) {
            MacroEntry e = value.get(i);
            JsonObject o = new JsonObject();
            o.addProperty("message", e.message);
            o.addProperty("key", e.keyCode);
            arr.add(o);
        }
        return arr;
    }

    @Override
    public void fromJson(JsonElement element) {
        value.clear();
        if (element == null || !element.isJsonArray()) {
            return;
        }
        JsonArray arr = element.getAsJsonArray();
        for (int i = 0; i < arr.size(); i++) {
            JsonElement el = arr.get(i);
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject o = el.getAsJsonObject();
            String msg = o.has("message") ? o.get("message").getAsString() : "";
            int key = o.has("key") ? o.get("key").getAsInt() : 0;
            if (!msg.trim().isEmpty()) {
                value.add(new MacroEntry(msg.trim(), key));
            }
        }
    }
}
