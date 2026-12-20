package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies Lunar-style competitive FPS settings to optionsof.txt (Fast Math, Fast Render,
 * Smart Animations, Smooth World, Lazy Chunk Loading) cleanly on enable.
 */
public final class OptiFineBoostModule extends Module {
    public OptiFineBoostModule() {
        super("optifine_boost", "OptiFine FPS Preset", "Aplica preset competitivo (Fast Math/Render/SmartAnim) no OptiFine.", Category.PERFORMANCE, false);
    }

    @Override
    protected void onEnable() {
        applyPreset();
    }

    public void applyPreset() {
        try {
            File gameDir = MinecraftBridge.get().getGameDir();
            if (gameDir == null) {
                return;
            }
            Path ofFile = gameDir.toPath().resolve("optionsof.txt");
            Map<String, String> props = new LinkedHashMap<String, String>();
            if (Files.isRegularFile(ofFile)) {
                List<String> lines = Files.readAllLines(ofFile, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    int sep = line.indexOf(':');
                    if (sep > 0) {
                        props.put(line.substring(0, sep), line.substring(sep + 1));
                    }
                }
            }
            // Competitive Lunar-aligned OptiFine 1.8.9 FPS tuning
            props.put("ofFastMath", "true");
            props.put("ofFastRender", "true");
            props.put("ofSmoothWorld", "true");
            props.put("ofLazyChunkLoading", "true");
            props.put("ofSmartAnimations", "true");
            props.put("ofDynamicUpdates", "true");
            props.put("ofChunkUpdates", "1");
            props.put("ofFogType", "3"); // Fog OFF
            props.put("ofClouds", "3");  // Clouds OFF

            StringBuilder out = new StringBuilder();
            for (Map.Entry<String, String> e : props.entrySet()) {
                out.append(e.getKey()).append(':').append(e.getValue()).append('\n');
            }
            Files.write(ofFile, out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            System.err.println("[ClaraOptiFine] Failed to apply FPS preset: " + t);
        }
    }
}
