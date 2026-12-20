package clara.client.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String id, String label, boolean defaultValue) {
        super(id, label, defaultValue);
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(value);
    }

    public void toggle() {
        this.value = !isEnabled();
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(isEnabled());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) {
            this.value = element.getAsBoolean();
        }
    }
}
