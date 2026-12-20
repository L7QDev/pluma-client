package clara.client.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * Multi-option enum-like setting for crosshair styles, weather presets, hit color themes, etc.
 */
public final class ModeSetting extends Setting<String> {
    private final String[] options;

    public ModeSetting(String id, String label, String defaultValue, String... options) {
        super(id, label, defaultValue);
        this.options = options != null && options.length > 0 ? options : new String[]{defaultValue};
    }

    public String[] getOptions() {
        return options;
    }

    public int getIndex() {
        for (int i = 0; i < options.length; i++) {
            if (options[i].equalsIgnoreCase(value)) {
                return i;
            }
        }
        return 0;
    }

    public void next() {
        value = options[(getIndex() + 1) % options.length];
    }

    public void previous() {
        int idx = getIndex() - 1;
        if (idx < 0) {
            idx = options.length - 1;
        }
        value = options[idx];
    }

    public boolean is(String candidate) {
        return value != null && value.equalsIgnoreCase(candidate);
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(value);
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) {
            String raw = element.getAsString();
            for (int i = 0; i < options.length; i++) {
                if (options[i].equalsIgnoreCase(raw)) {
                    value = options[i];
                    return;
                }
            }
        }
    }
}
