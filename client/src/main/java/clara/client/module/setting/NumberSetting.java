package clara.client.module.setting;

import clara.client.render.Animation;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class NumberSetting extends Setting<Float> {
    private final float min;
    private final float max;
    private final float step;

    public NumberSetting(String id, String label, float defaultValue, float min, float max, float step) {
        super(id, label, defaultValue);
        this.min = min;
        this.max = max;
        this.step = step;
    }

    public float getFloat() {
        return value != null ? value : getDefault();
    }

    public void setFloat(float next) {
        float clamped = Animation.clamp(next, min, max);
        if (step > 0.0f) {
            clamped = Math.round(clamped / step) * step;
        }
        this.value = Animation.clamp(clamped, min, max);
    }

    public float getMin() {
        return min;
    }

    public float getMax() {
        return max;
    }

    public float getStep() {
        return step;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(getFloat());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) {
            setFloat(element.getAsFloat());
        }
    }
}
