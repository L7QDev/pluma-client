package clara.client.bench;

import clara.client.ClaraClient;
import clara.client.bridge.MinecraftBridge;
import clara.client.module.Module;
import clara.client.ui.ModMenuScreen;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Deterministic performance telemetry harness.
 * Completely inert (static final ENABLED = false -> JIT dead-code eliminated) unless -Dpluma.bench=true.
 * Runs two uncapped phases inside a fixed singleplayer world:
 *   Phase 1 (world): 120 entities (40 visible + 80 wall-occluded) + live Wither Bossbar + live Scoreboard + 11 active HUDs
 *   Phase 2 (world_ui): ModMenuScreen open over the same live world (uncapped FPS) to measure UI/Render2D/Font overhead
 */
public final class PlumaBench {
    public static final boolean ENABLED = Boolean.getBoolean("pluma.bench");
    private static final String OUT_PATH = System.getProperty("pluma.bench.out", "");
    private static final long JVM_START_MS = ManagementFactory.getRuntimeMXBean().getStartTime();

    private static long postInitMs;
    private static long firstFrameMs;
    private static boolean firstFrameRecorded;

    private static boolean setupDispatched;
    private static int worldTicks;

    // State machine: 0=wait_world, 2=warmup_world, 3=sample_world, 4=warmup_ui, 5=sample_ui, 6=done
    private static int state;
    private static long phaseStartNs;
    private static long lastFrameNs;
    private static long gcCountStart;
    private static long gcTimeStartMs;

    private static final int MAX_SAMPLES = 60000;
    private static final long[] frameNs = ENABLED ? new long[MAX_SAMPLES] : null;
    private static int sampleCount;

    private static String worldStatsJson;
    private static String uiStatsJson;

    private PlumaBench() {
    }

    public static void onPostInit() {
        if (!ENABLED) return;
        postInitMs = System.currentTimeMillis() - JVM_START_MS;
    }

    public static void onFrame() {
        if (!ENABLED || state == 6) return;
        long nowNs = System.nanoTime();
        if (!firstFrameRecorded) {
            firstFrameRecorded = true;
            firstFrameMs = System.currentTimeMillis() - JVM_START_MS;
        }

        if (state == 2) {
            if ((nowNs - phaseStartNs) >= 4000_000_000L) {
                startSampling(nowNs);
                state = 3;
            }
        } else if (state == 3) {
            recordSample(nowNs);
            if ((nowNs - phaseStartNs) >= 12000_000_000L) {
                worldStatsJson = buildPhaseJson("world");
                MinecraftBridge.get().openClaraScreen(new ModMenuScreen(null, null, false));
                phaseStartNs = nowNs;
                state = 4;
            }
        } else if (state == 4) {
            if ((nowNs - phaseStartNs) >= 2000_000_000L) {
                startSampling(nowNs);
                state = 5;
            }
        } else if (state == 5) {
            recordSample(nowNs);
            if ((nowNs - phaseStartNs) >= 8000_000_000L) {
                uiStatsJson = buildPhaseJson("world_ui");
                finishAndWrite();
            }
        }
    }

    public static void onTick() {
        if (!ENABLED || state == 6) return;
        MinecraftBridge b = MinecraftBridge.get();
        if (!b.hasWorld() || !b.hasPlayer()) {
            return;
        }
        worldTicks++;

        if (!setupDispatched && worldTicks >= 20) {
            setupDispatched = true;
            Module unf = ClaraClient.get().getModuleManager().getById("unfocused_fps");
            if (unf != null) unf.setEnabled(false);

            if (!Boolean.getBoolean("pluma.bench.keepModules")) {
                for (String id : new String[]{"fps", "cps", "toggle_sprint", "keystrokes", "coords", "clock",
                        "memory", "armor_status", "item_counter", "bossbar", "scoreboard"}) {
                    Module m = ClaraClient.get().getModuleManager().getById(id);
                    if (m != null && !m.isEnabled()) {
                        m.setEnabled(true);
                    }
                }
            }

            final List<String> cmds = new ArrayList<String>(140);
            cmds.add("gamerule sendCommandFeedback false");
            cmds.add("gamerule doDaylightCycle false");
            cmds.add("gamerule doMobSpawning false");
            cmds.add("time set 6000");
            cmds.add("weather clear 10000");
            cmds.add("fill -18 4 10 18 14 12 minecraft:stone");
            // 40 visible villagers in front of the opaque stone wall (z = 5..8)
            for (int x = -9; x <= 9; x += 2) {
                for (int z = 5; z <= 8; z++) {
                    cmds.add("summon Villager " + x + " 4 " + z + " {NoAI:1b,Silent:1b}");
                }
            }
            // 80 completely occluded villagers behind the opaque stone wall (z = 16..23)
            for (int x = -9; x <= 9; x += 2) {
                for (int z = 16; z <= 23; z++) {
                    cmds.add("summon Villager " + x + " 4 " + z + " {NoAI:1b,Silent:1b}");
                }
            }
            // Active Wither Bossbar (occluded behind wall, NoAI, Silent)
            cmds.add("summon WitherBoss 0 5 18 {NoAI:1b,Silent:1b,Invulnerable:1b,CustomName:\"Pluma Bench Boss\"}");
            // Active Scoreboard with 5 lines
            cmds.add("scoreboard objectives add pluma_b dummy \u00a7a\u00a7lPLUMA BENCH");
            cmds.add("scoreboard objectives setdisplay sidebar pluma_b");
            cmds.add("scoreboard players set \u00a7fMapa:_Arena pluma_b 5");
            cmds.add("scoreboard players set \u00a7aKills:_12 pluma_b 4");
            cmds.add("scoreboard players set \u00a7eWinstreak:_8 pluma_b 3");
            cmds.add("scoreboard players set \u00a7bEntidades:_120 pluma_b 2");
            cmds.add("scoreboard players set \u00a7apluma.client pluma_b 1");
            cmds.add("tp @p 0 5 0 0 0");

            runServerCommands(cmds);
            phaseStartNs = System.nanoTime();
            state = 2;
        }
    }

    private static void runServerCommands(final List<String> cmds) {
        try {
            ClassLoader cl = Thread.currentThread().getContextClassLoader();
            Class<?> srvClass = Class.forName("net.minecraft.server.MinecraftServer", false, cl);
            Method mGetSrv = findMethod(srvClass, new String[]{"N", "func_71276_C", "getServer"});
            final Object srv = mGetSrv.invoke(null);
            if (srv == null) {
                System.err.println("[PlumaBench] Integrated MinecraftServer is null!");
                return;
            }
            Method mGetCmdMgr = findMethod(srvClass, new String[]{"P", "func_71187_D", "getCommandManager"});
            final Object cmdMgr = mGetCmdMgr.invoke(srv);
            Class<?> senderIface = Class.forName(MinecraftBridge.get().isObfuscated() ? "m" : "net.minecraft.command.ICommandSender", false, cl);
            final Method mExec = findMethod(cmdMgr.getClass(), new String[]{"a", "func_71556_a", "executeCommand"}, senderIface, String.class);
            Method mSchedule = findMethod(srvClass, new String[]{"a", "func_152344_a", "addScheduledTask"}, Runnable.class);
            mSchedule.invoke(srv, new Runnable() {
                @Override
                public void run() {
                    int ok = 0;
                    for (int i = 0; i < cmds.size(); i++) {
                        try {
                            mExec.invoke(cmdMgr, srv, cmds.get(i));
                            ok++;
                        } catch (Throwable t) {
                            System.err.println("[PlumaBench] Cmd failed: " + cmds.get(i) + " -> " + t);
                        }
                    }
                    System.out.println("[PlumaBench] Executed " + ok + "/" + cmds.size() + " deterministic bench commands.");
                }
            });
        } catch (Throwable t) {
            System.err.println("[PlumaBench] runServerCommands failed: " + t);
            t.printStackTrace();
        }
    }

    private static Method findMethod(Class<?> cls, String[] names, Class<?>... params) throws NoSuchMethodException {
        for (int i = 0; i < names.length; i++) {
            Class<?> c = cls;
            while (c != null) {
                try {
                    Method m = c.getDeclaredMethod(names[i], params);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException ignored) {
                    c = c.getSuperclass();
                }
            }
        }
        throw new NoSuchMethodException(cls.getName() + "." + Arrays.toString(names));
    }

    private static void startSampling(long nowNs) {
        phaseStartNs = nowNs;
        sampleCount = 0;
        lastFrameNs = nowNs;
        gcCountStart = totalGcCount();
        gcTimeStartMs = totalGcTimeMs();
    }

    private static void recordSample(long nowNs) {
        long dt = nowNs - lastFrameNs;
        lastFrameNs = nowNs;
        if (dt > 0L && sampleCount < MAX_SAMPLES) {
            frameNs[sampleCount++] = dt;
        }
    }

    private static String buildPhaseJson(String scenario) {
        int n = sampleCount;
        long gcCount = totalGcCount() - gcCountStart;
        long gcTimeMs = totalGcTimeMs() - gcTimeStartMs;
        Runtime rt = Runtime.getRuntime();
        double heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0);
        double heapTotalMb = rt.totalMemory() / (1024.0 * 1024.0);

        double avgMs = 0.0, avgFps = 0.0, low1Fps = 0.0, low01Fps = 0.0, p95Ms = 0.0, p99Ms = 0.0, maxMs = 0.0;
        if (n > 10) {
            long sumNs = 0L;
            for (int i = 0; i < n; i++) sumNs += frameNs[i];
            avgMs = (sumNs / (double) n) / 1_000_000.0;
            avgFps = 1000.0 / Math.max(0.001, avgMs);

            long[] sorted = Arrays.copyOf(frameNs, n);
            Arrays.sort(sorted);
            p95Ms = sorted[(int) Math.min(n - 1, Math.floor(n * 0.95))] / 1_000_000.0;
            p99Ms = sorted[(int) Math.min(n - 1, Math.floor(n * 0.99))] / 1_000_000.0;
            maxMs = sorted[n - 1] / 1_000_000.0;

            int c1 = Math.max(1, n / 100);
            long sum1 = 0L;
            for (int i = n - c1; i < n; i++) sum1 += sorted[i];
            low1Fps = 1000.0 / Math.max(0.001, (sum1 / (double) c1) / 1_000_000.0);

            int c01 = Math.max(1, n / 1000);
            long sum01 = 0L;
            for (int i = n - c01; i < n; i++) sum01 += sorted[i];
            low01Fps = 1000.0 / Math.max(0.001, (sum01 / (double) c01) / 1_000_000.0);
        }

        return String.format(java.util.Locale.US,
                "{\n"
                        + "    \"scenario\": \"%s\",\n"
                        + "    \"frames\": %d,\n"
                        + "    \"avgFps\": %.2f,\n"
                        + "    \"low1Fps\": %.2f,\n"
                        + "    \"low01Fps\": %.2f,\n"
                        + "    \"avgFrameMs\": %.3f,\n"
                        + "    \"p95FrameMs\": %.3f,\n"
                        + "    \"p99FrameMs\": %.3f,\n"
                        + "    \"maxFrameMs\": %.3f,\n"
                        + "    \"gcCount\": %d,\n"
                        + "    \"gcTimeMs\": %d,\n"
                        + "    \"heapUsedMb\": %.2f,\n"
                        + "    \"heapTotalMb\": %.2f\n"
                        + "  }",
                scenario, n, avgFps, low1Fps, low01Fps,
                avgMs, p95Ms, p99Ms, maxMs, gcCount, gcTimeMs, heapUsedMb, heapTotalMb);
    }

    private static void finishAndWrite() {
        state = 6;
        String json = String.format(java.util.Locale.US,
                "{\n"
                        + "  \"postInitMs\": %d,\n"
                        + "  \"firstFrameMs\": %d,\n"
                        + "  \"world\": %s,\n"
                        + "  \"world_ui\": %s\n"
                        + "}\n",
                postInitMs, firstFrameMs, worldStatsJson, uiStatsJson);

        System.out.println("[PlumaBench] RESULT:\n" + json);
        if (OUT_PATH != null && !OUT_PATH.isEmpty()) {
            try {
                File f = new File(OUT_PATH);
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8);
                try {
                    w.write(json);
                } finally {
                    w.close();
                }
            } catch (Throwable t) {
                t.printStackTrace();
            }
        }
        MinecraftBridge.get().shutdownGame();
    }

    private static long totalGcCount() {
        long c = 0L;
        List<GarbageCollectorMXBean> beans = ManagementFactory.getGarbageCollectorMXBeans();
        for (int i = 0; i < beans.size(); i++) {
            long v = beans.get(i).getCollectionCount();
            if (v > 0L) c += v;
        }
        return c;
    }

    private static long totalGcTimeMs() {
        long t = 0L;
        List<GarbageCollectorMXBean> beans = ManagementFactory.getGarbageCollectorMXBeans();
        for (int i = 0; i < beans.size(); i++) {
            long v = beans.get(i).getCollectionTime();
            if (v > 0L) t += v;
        }
        return t;
    }
}
