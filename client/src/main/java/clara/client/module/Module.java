package clara.client.module;

import clara.client.module.setting.Setting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base Clara Client module with lifecycle hooks, category, keybind, and typed settings.
 */
public abstract class Module {
    private final String id;
    private final String name;
    private final String description;
    private final Category category;
    private boolean enabled;
    private float toggleAnim;
    private ModuleManager ownerManager;
    private final List<Setting<?>> settings = new ArrayList<Setting<?>>();

    protected Module(String id, String name, String description, Category category, boolean defaultEnabled) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category;
        this.enabled = defaultEnabled;
        this.toggleAnim = defaultEnabled ? 1.0f : 0.0f;
    }

    protected final <S extends Setting<?>> S addSetting(S setting) {
        settings.add(setting);
        return setting;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public boolean isEnabled() {
        return enabled;
    }

    void attachManager(ModuleManager manager) {
        this.ownerManager = manager;
    }

    public void setEnabled(boolean next) {
        if (this.enabled == next) {
            return;
        }
        this.enabled = next;
        if (next) {
            onEnable();
        } else {
            onDisable();
        }
        if (ownerManager != null) {
            ownerManager.markActiveListsDirty();
        }
    }

    public void toggle() {
        setEnabled(!enabled);
    }

    public float getToggleAnim() {
        return toggleAnim;
    }

    public void setToggleAnim(float toggleAnim) {
        this.toggleAnim = toggleAnim;
    }

    public List<Setting<?>> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }

    public void onTick() {
    }

    public void onFrame(float partialTicks) {
    }
}
