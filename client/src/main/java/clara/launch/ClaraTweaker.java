package clara.launch;

import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Primary/secondary LaunchWrapper Tweaker for Clara Client 1.8.9.
 * Works standalone alongside OptiFineTweaker (no Forge required) OR chained after FMLTweaker on Forge 2318.
 */
public final class ClaraTweaker implements ITweaker {
    private final List<String> standaloneArgs = new ArrayList<String>();
    private boolean forgeDetected;

    @Override
    @SuppressWarnings("unchecked")
    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        if (args != null) {
            standaloneArgs.addAll(args);
        }
        if (gameDir != null && !containsOption(standaloneArgs, "--gameDir")) {
            standaloneArgs.add("--gameDir");
            standaloneArgs.add(gameDir.getAbsolutePath());
        }
        if (assetsDir != null && !containsOption(standaloneArgs, "--assetsDir")) {
            standaloneArgs.add("--assetsDir");
            standaloneArgs.add(assetsDir.getAbsolutePath());
        }
        if (profile != null && !containsOption(standaloneArgs, "--version")) {
            standaloneArgs.add("--version");
            standaloneArgs.add(profile);
        }

        forgeDetected = isForgePresent();
        if (forgeDetected) {
            List<String> tweakClasses = (List<String>) Launch.blackboard.get("TweakClasses");
            if (tweakClasses != null && !tweakClasses.contains("clara.launch.ClaraStage2Tweaker")) {
                tweakClasses.add("clara.launch.ClaraStage2Tweaker");
            }
        }
    }

    @Override
    public void injectIntoClassLoader(LaunchClassLoader classLoader) {
        classLoader.addTransformerExclusion("clara.launch.");
        classLoader.addTransformerExclusion("clara.client.");
        if (!forgeDetected) {
            classLoader.registerTransformer("clara.launch.ClaraClassTransformer");
        }
    }

    @Override
    public String getLaunchTarget() {
        return "net.minecraft.client.main.Main";
    }

    @Override
    @SuppressWarnings("unchecked")
    public String[] getLaunchArguments() {
        if (forgeDetected) {
            return new String[0];
        }
        List<String> existingArgs = (List<String>) Launch.blackboard.get("ArgumentList");
        if (existingArgs != null && !existingArgs.isEmpty()) {
            return new String[0];
        }
        return standaloneArgs.toArray(new String[standaloneArgs.size()]);
    }

    @SuppressWarnings("unchecked")
    private static boolean isForgePresent() {
        List<String> pending = (List<String>) Launch.blackboard.get("TweakClasses");
        if (pending != null) {
            for (String name : pending) {
                if (name != null && name.startsWith("net.minecraftforge.fml.")) {
                    return true;
                }
            }
        }
        List<ITweaker> active = (List<ITweaker>) Launch.blackboard.get("Tweaks");
        if (active != null) {
            for (ITweaker tweaker : active) {
                if (tweaker != null && tweaker.getClass().getName().startsWith("net.minecraftforge.fml.")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsOption(List<String> list, String key) {
        for (int i = 0; i < list.size(); i++) {
            if (key.equals(list.get(i))) {
                return true;
            }
        }
        return false;
    }
}
