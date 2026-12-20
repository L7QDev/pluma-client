package clara.client.config;

import clara.client.module.HudModule;
import clara.client.module.Module;
import clara.client.module.ModuleManager;
import clara.client.module.setting.Setting;
import clara.client.render.Render2D;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.io.FilenameFilter;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Atomic JSON profile persistence with multi-profile switching, creation, deletion,
 * native import/export dialogs, and resolution-independent normalized HUD coordinates (nx, ny).
 */
public final class ProfileManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path claraDir;
    private final Path profilesDir;
    private final Path activePointerFile;
    private String activeProfile = "default";

    private volatile boolean dialogBusy;
    private volatile String statusMessage = "";
    private volatile long statusUntilMs;

    public ProfileManager(File gameDir) {
        this.claraDir = gameDir.toPath().resolve("config").resolve("clara");
        this.profilesDir = claraDir.resolve("profiles");
        this.activePointerFile = claraDir.resolve("active_profile.txt");
        loadActivePointer();
    }

    private void loadActivePointer() {
        try {
            if (Files.isRegularFile(activePointerFile)) {
                String raw = new String(Files.readAllBytes(activePointerFile), StandardCharsets.UTF_8).trim();
                String cleaned = sanitizeName(raw);
                if (Files.isRegularFile(profilesDir.resolve(cleaned + ".json"))) {
                    activeProfile = cleaned;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void saveActivePointer() {
        try {
            Files.createDirectories(claraDir);
            Files.write(activePointerFile, activeProfile.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
        }
    }

    public String getActiveProfile() {
        return activeProfile;
    }

    public String getStatusMessage() {
        return System.currentTimeMillis() < statusUntilMs ? statusMessage : "";
    }

    private void showStatus(String msg) {
        this.statusMessage = msg;
        this.statusUntilMs = System.currentTimeMillis() + 3200L;
    }

    public List<String> listProfiles() {
        List<String> names = new ArrayList<String>();
        names.add("default");
        try {
            Files.createDirectories(profilesDir);
            DirectoryStream<Path> stream = Files.newDirectoryStream(profilesDir, "*.json");
            try {
                for (Path p : stream) {
                    String fn = p.getFileName().toString();
                    if (fn.startsWith(".")) {
                        continue;
                    }
                    String base = fn.substring(0, fn.length() - 5);
                    if (!base.isEmpty() && !names.contains(base)) {
                        names.add(base);
                    }
                }
            } finally {
                stream.close();
            }
        } catch (Throwable ignored) {
        }
        Collections.sort(names);
        // Keep "default" first
        if (names.remove("default")) {
            names.add(0, "default");
        }
        return names;
    }

    public boolean hasActiveProfileFile() {
        return Files.isRegularFile(profilesDir.resolve(activeProfile + ".json"));
    }

    public void load(ModuleManager manager) {
        loadProfile(activeProfile, manager);
    }

    public void save(ModuleManager manager) {
        saveProfile(activeProfile, manager);
    }

    public boolean switchProfile(String profileName, ModuleManager manager) {
        String safe = sanitizeName(profileName);
        if (safe.equals(activeProfile)) {
            return true;
        }
        save(manager);
        loadProfile(safe, manager);
        saveActivePointer();
        showStatus("Perfil ativo: " + safe);
        return true;
    }

    public boolean createProfile(String profileName, ModuleManager manager) {
        String safe = sanitizeName(profileName);
        if (safe.isEmpty()) {
            return false;
        }
        save(manager);
        this.activeProfile = safe;
        saveProfile(safe, manager);
        saveActivePointer();
        showStatus("Perfil criado: " + safe);
        return true;
    }

    public boolean deleteProfile(String profileName, ModuleManager manager) {
        String safe = sanitizeName(profileName);
        if ("default".equalsIgnoreCase(safe)) {
            showStatus("O perfil default n\u00e3o pode ser exclu\u00eddo");
            return false;
        }
        try {
            Files.deleteIfExists(profilesDir.resolve(safe + ".json"));
            if (safe.equals(activeProfile)) {
                loadProfile("default", manager);
                saveActivePointer();
            }
            showStatus("Perfil exclu\u00eddo: " + safe);
            return true;
        } catch (Throwable t) {
            showStatus("Falha ao excluir perfil");
            return false;
        }
    }

    public void exportProfileDialogAsync(final String profileName, final ModuleManager manager) {
        if (dialogBusy) {
            return;
        }
        dialogBusy = true;
        final String safe = sanitizeName(profileName);
        if (safe.equals(activeProfile)) {
            save(manager);
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                Frame owner = null;
                try {
                    Path src = profilesDir.resolve(safe + ".json");
                    if (!Files.isRegularFile(src)) {
                        showStatus("Perfil n\u00e3o encontrado");
                        return;
                    }
                    owner = new Frame();
                    owner.setAlwaysOnTop(true);
                    FileDialog dialog = new FileDialog(owner, "Exportar Perfil Pluma Client (.json)", FileDialog.SAVE);
                    dialog.setFile(safe + ".json");
                    dialog.setVisible(true);
                    String dir = dialog.getDirectory();
                    String file = dialog.getFile();
                    if (dir != null && file != null) {
                        if (!file.toLowerCase().endsWith(".json")) {
                            file = file + ".json";
                        }
                        Path dest = new File(dir, file).toPath();
                        Files.copy(src, dest, StandardCopyOption.REPLACE_EXISTING);
                        showStatus("Exportado: " + file);
                    }
                } catch (Throwable ex) {
                    showStatus("Erro ao exportar perfil");
                } finally {
                    if (owner != null) {
                        owner.dispose();
                    }
                    dialogBusy = false;
                }
            }
        }, "Clara-ProfileExport");
        t.setDaemon(true);
        t.start();
    }

    public void importProfileDialogAsync(final ModuleManager manager) {
        if (dialogBusy) {
            return;
        }
        dialogBusy = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                Frame owner = null;
                try {
                    owner = new Frame();
                    owner.setAlwaysOnTop(true);
                    FileDialog dialog = new FileDialog(owner, "Importar Perfil Pluma Client (.json)", FileDialog.LOAD);
                    dialog.setFilenameFilter(new FilenameFilter() {
                        @Override
                        public boolean accept(File dir, String name) {
                            return name != null && name.toLowerCase().endsWith(".json");
                        }
                    });
                    dialog.setFile("*.json");
                    dialog.setVisible(true);
                    String dir = dialog.getDirectory();
                    String file = dialog.getFile();
                    if (dir != null && file != null) {
                        importProfileFile(new File(dir, file), manager);
                    }
                } catch (Throwable ex) {
                    showStatus("Erro ao importar perfil");
                } finally {
                    if (owner != null) {
                        owner.dispose();
                    }
                    dialogBusy = false;
                }
            }
        }, "Clara-ProfileImport");
        t.setDaemon(true);
        t.start();
    }

    public synchronized boolean importProfileFile(File source, ModuleManager manager) {
        if (source == null || !source.isFile()) {
            showStatus("Arquivo inv\u00e1lido");
            return false;
        }
        try {
            String raw = new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8);
            JsonElement parsed = new JsonParser().parse(raw);
            if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has("modules")) {
                showStatus("JSON n\u00e3o \u00e9 um perfil Pluma v\u00e1lido");
                return false;
            }
            String fileName = source.getName();
            if (fileName.toLowerCase().endsWith(".json")) {
                fileName = fileName.substring(0, fileName.length() - 5);
            }
            String baseName = sanitizeName(fileName);
            if ("default".equalsIgnoreCase(baseName)) {
                baseName = "importado";
            }
            String finalName = baseName;
            int suffix = 2;
            while (Files.isRegularFile(profilesDir.resolve(finalName + ".json"))) {
                finalName = baseName + "_" + suffix;
                suffix++;
            }
            Files.createDirectories(profilesDir);
            Files.write(profilesDir.resolve(finalName + ".json"), raw.getBytes(StandardCharsets.UTF_8));
            loadProfile(finalName, manager);
            saveProfile(finalName, manager);
            saveActivePointer();
            showStatus("Perfil importado: " + finalName);
            return true;
        } catch (Throwable t) {
            showStatus("Falha ao importar JSON");
            System.err.println("[ClaraConfig] Import failed: " + t);
            return false;
        }
    }

    public synchronized void loadProfile(String profileName, ModuleManager manager) {
        String safeName = sanitizeName(profileName);
        Path target = profilesDir.resolve(safeName + ".json");
        if (!Files.isRegularFile(target)) {
            this.activeProfile = safeName;
            return;
        }
        try {
            String content = new String(Files.readAllBytes(target), StandardCharsets.UTF_8);
            JsonElement parsed = new JsonParser().parse(content);
            if (!parsed.isJsonObject()) {
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (root.has("accentColor")) {
                Render2D.setAccent(root.get("accentColor").getAsInt());
            }
            JsonObject modsObj = root.has("modules") && root.get("modules").isJsonObject()
                    ? root.getAsJsonObject("modules")
                    : null;
            if (modsObj == null) {
                return;
            }
            for (Module module : manager.getModules()) {
                if (!modsObj.has(module.getId()) || !modsObj.get(module.getId()).isJsonObject()) {
                    continue;
                }
                JsonObject mObj = modsObj.getAsJsonObject(module.getId());
                if (mObj.has("enabled")) {
                    module.setEnabled(mObj.get("enabled").getAsBoolean());
                    module.setToggleAnim(module.isEnabled() ? 1.0f : 0.0f);
                }
                if (module instanceof HudModule) {
                    HudModule hud = (HudModule) module;
                    if (mObj.has("nx") && mObj.has("ny")) {
                        hud.setNormalizedPosition(mObj.get("nx").getAsFloat(), mObj.get("ny").getAsFloat());
                    } else if (mObj.has("x") && mObj.has("y")) {
                        hud.setLegacyAbsolutePosition(mObj.get("x").getAsFloat(), mObj.get("y").getAsFloat());
                    }
                }
                if (mObj.has("settings") && mObj.get("settings").isJsonObject()) {
                    JsonObject sObj = mObj.getAsJsonObject("settings");
                    for (Setting<?> setting : module.getSettings()) {
                        if (sObj.has(setting.getId())) {
                            setting.fromJson(sObj.get(setting.getId()));
                        }
                    }
                }
            }
            this.activeProfile = safeName;
        } catch (Throwable t) {
            System.err.println("[ClaraConfig] Failed to load profile " + safeName + ": " + t);
        }
    }

    public synchronized void saveProfile(String profileName, ModuleManager manager) {
        String safeName = sanitizeName(profileName);
        try {
            Files.createDirectories(profilesDir);
            JsonObject root = new JsonObject();
            root.addProperty("format", "clara-client-v1");
            root.addProperty("profile", safeName);
            root.addProperty("accentColor", Render2D.getAccent());

            JsonObject modsObj = new JsonObject();
            for (Module module : manager.getModules()) {
                JsonObject mObj = new JsonObject();
                mObj.addProperty("enabled", module.isEnabled());
                if (module instanceof HudModule) {
                    HudModule hud = (HudModule) module;
                    mObj.addProperty("x", hud.getX());
                    mObj.addProperty("y", hud.getY());
                    if (hud.hasNormalizedPosition()) {
                        mObj.addProperty("nx", hud.getNormX());
                        mObj.addProperty("ny", hud.getNormY());
                    }
                }
                JsonObject sObj = new JsonObject();
                for (Setting<?> setting : module.getSettings()) {
                    sObj.add(setting.getId(), setting.toJson());
                }
                mObj.add("settings", sObj);
                modsObj.add(module.getId(), mObj);
            }
            root.add("modules", modsObj);

            byte[] bytes = GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
            Path temp = profilesDir.resolve("." + safeName + ".tmp");
            Path target = profilesDir.resolve(safeName + ".json");
            Files.write(temp, bytes);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            this.activeProfile = safeName;
            saveActivePointer();
        } catch (Throwable t) {
            System.err.println("[ClaraConfig] Failed to save profile " + safeName + ": " + t);
        }
    }

    public static String sanitizeName(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "default";
        }
        String cleaned = raw.trim().replaceAll("[^A-Za-z0-9_-]", "_");
        return cleaned.isEmpty() ? "default" : cleaned;
    }
}
