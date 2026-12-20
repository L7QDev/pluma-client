package clara.client.module;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Central registry for all Pluma Client modules and HUD widgets.
 * Partitions enabled modules that actually override onTick() / onFrame() into dense arrays
 * so disabled or passive modules incur zero per-frame/per-tick dispatch cost.
 */
public final class ModuleManager {
    private static final Module[] EMPTY_MODULES = new Module[0];
    private static final HudModule[] EMPTY_HUDS = new HudModule[0];

    private final List<Module> modules = new ArrayList<Module>();
    private final List<HudModule> hudModules = new ArrayList<HudModule>();
    private final List<Module> tickCapable = new ArrayList<Module>();
    private final List<Module> frameCapable = new ArrayList<Module>();
    private final Map<String, Module> byId = new HashMap<String, Module>();

    private boolean activeDirty = true;
    private Module[] activeTick = EMPTY_MODULES;
    private Module[] activeFrame = EMPTY_MODULES;
    private HudModule[] activeHuds = EMPTY_HUDS;

    public <M extends Module> M register(M module) {
        modules.add(module);
        byId.put(module.getId().toLowerCase(), module);
        module.attachManager(this);
        if (module instanceof HudModule) {
            hudModules.add((HudModule) module);
        }
        if (overridesMethod(module.getClass(), "onTick")) {
            tickCapable.add(module);
        }
        if (overridesMethod(module.getClass(), "onFrame", float.class)) {
            frameCapable.add(module);
        }
        activeDirty = true;
        return module;
    }

    void markActiveListsDirty() {
        activeDirty = true;
    }

    private void ensureActiveLists() {
        if (!activeDirty) {
            return;
        }
        activeDirty = false;

        int tc = 0;
        for (int i = 0; i < tickCapable.size(); i++) {
            if (tickCapable.get(i).isEnabled()) tc++;
        }
        Module[] nextTick = tc == 0 ? EMPTY_MODULES : new Module[tc];
        int idx = 0;
        for (int i = 0; i < tickCapable.size(); i++) {
            Module m = tickCapable.get(i);
            if (m.isEnabled()) nextTick[idx++] = m;
        }
        activeTick = nextTick;

        int fc = 0;
        for (int i = 0; i < frameCapable.size(); i++) {
            if (frameCapable.get(i).isEnabled()) fc++;
        }
        Module[] nextFrame = fc == 0 ? EMPTY_MODULES : new Module[fc];
        idx = 0;
        for (int i = 0; i < frameCapable.size(); i++) {
            Module m = frameCapable.get(i);
            if (m.isEnabled()) nextFrame[idx++] = m;
        }
        activeFrame = nextFrame;

        int hc = 0;
        for (int i = 0; i < hudModules.size(); i++) {
            if (hudModules.get(i).isEnabled()) hc++;
        }
        HudModule[] nextHuds = hc == 0 ? EMPTY_HUDS : new HudModule[hc];
        idx = 0;
        for (int i = 0; i < hudModules.size(); i++) {
            HudModule h = hudModules.get(i);
            if (h.isEnabled()) nextHuds[idx++] = h;
        }
        activeHuds = nextHuds;
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public List<HudModule> getHudModules() {
        return Collections.unmodifiableList(hudModules);
    }

    public HudModule[] getActiveHudModules() {
        ensureActiveLists();
        return activeHuds;
    }

    public Module getById(String id) {
        if (id == null) {
            return null;
        }
        return byId.get(id.toLowerCase());
    }

    public void onTick() {
        ensureActiveLists();
        Module[] list = activeTick;
        for (int i = 0; i < list.length; i++) {
            list[i].onTick();
        }
    }

    public void onFrame(float partialTicks) {
        ensureActiveLists();
        Module[] list = activeFrame;
        for (int i = 0; i < list.length; i++) {
            list[i].onFrame(partialTicks);
        }
    }

    private static boolean overridesMethod(Class<?> cls, String name, Class<?>... params) {
        Class<?> cur = cls;
        while (cur != null && cur != Module.class && cur != Object.class) {
            try {
                Method m = cur.getDeclaredMethod(name, params);
                if (m != null) {
                    return true;
                }
            } catch (NoSuchMethodException ignored) {
            }
            cur = cur.getSuperclass();
        }
        return false;
    }
}
