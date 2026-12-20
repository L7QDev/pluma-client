package clara.launch;

import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;

import java.io.File;
import java.util.List;

/**
 * Stage-2 FML ordering tweaker: runs during FML's round 2 (alongside FMLDeobfTweaker)
 * and schedules ClaraLateTweaker for round 3 so ClaraClassTransformer runs after
 * DeobfuscationTransformer and OptiFineForgeTweaker.
 */
public final class ClaraStage2Tweaker implements ITweaker {
    @Override
    @SuppressWarnings("unchecked")
    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        List<String> tweakClasses = (List<String>) Launch.blackboard.get("TweakClasses");
        if (tweakClasses != null && !tweakClasses.contains("clara.launch.ClaraLateTweaker")) {
            tweakClasses.add("clara.launch.ClaraLateTweaker");
        }
    }

    @Override
    public void injectIntoClassLoader(LaunchClassLoader classLoader) {
    }

    @Override
    public String getLaunchTarget() {
        return "net.minecraft.client.main.Main";
    }

    @Override
    public String[] getLaunchArguments() {
        return new String[0];
    }
}
