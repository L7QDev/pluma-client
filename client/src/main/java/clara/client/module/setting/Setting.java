package clara.client.module.setting;

import com.google.gson.JsonElement;

public abstract class Setting<T> {
    private final String id;
    private final String label;
    protected T value;
    private final T defaultValue;

    protected Setting(String id, String label, T defaultValue) {
        this.id = id;
        this.label = label;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public T get() {
        return value;
    }

    public void set(T value) {
        this.value = value;
    }

    public T getDefault() {
        return defaultValue;
    }

    public abstract JsonElement toJson();

    public abstract void fromJson(JsonElement element);
}
