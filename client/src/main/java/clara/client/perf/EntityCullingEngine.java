package clara.client.perf;

import clara.client.ClaraClient;
import clara.client.bridge.MinecraftBridge;
import clara.client.module.impl.FreelookModule;
import clara.client.module.impl.PerformanceModule;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

/**
 * Conservative, zero-race asynchronous Entity Occlusion Culling engine (inspired by tr7zw EntityCulling).
 *
 * Thread-safety guarantee:
 * - Only the Minecraft client thread reads World, Chunk, and Entity fields, copying primitive AABBs
 *   and ExtendedBlockStorage char[] references into a handoff TraceBatch protected by jobBusy.
 * - The background daemon worker performs pure primitive 3D Amanatides-Woo voxel DDA raymarching
 *   using a precomputed opaque-full-cube block ID table — zero Minecraft API calls off-thread.
 * - Results publish via 3 rotating preallocated open-addressed int hash tables (zero per-tick GC).
 */
public final class EntityCullingEngine {
    private static final int GRID_RADIUS = 6; // 13x13 chunks (~96 blocks radius, covers full MC 1.8 entity range)
    private static final int GRID_SIDE = GRID_RADIUS * 2 + 1;
    private static final int GRID_CHUNKS = GRID_SIDE * GRID_SIDE;
    private static final int MAX_ENTITIES = 512;
    private static final double MIN_CULL_DIST_SQ = 5.5 * 5.5;
    private static final double AABB_PAD = 0.35;
    private static final int MAX_DDA_STEPS = 192;

    private static final class TraceBatch {
        double camX, camY, camZ;
        int originChunkX, originChunkZ;
        final char[][] sections = new char[GRID_CHUNKS * 16][];
        int entityCount;
        final int[] entityIds = new int[MAX_ENTITIES];
        final boolean[] keepNametag = new boolean[MAX_ENTITIES];
        final double[] minX = new double[MAX_ENTITIES];
        final double[] minY = new double[MAX_ENTITIES];
        final double[] minZ = new double[MAX_ENTITIES];
        final double[] maxX = new double[MAX_ENTITIES];
        final double[] maxY = new double[MAX_ENTITIES];
        final double[] maxZ = new double[MAX_ENTITIES];
    }

    private static final class OccludedSet {
        private static final int EMPTY = Integer.MIN_VALUE;
        private static final int CAP = 1024; // power of 2, load factor <= 0.5 for MAX_ENTITIES=512
        private static final int MASK = CAP - 1;
        private final int[] table = new int[CAP];
        private int count;

        OccludedSet() {
            Arrays.fill(table, EMPTY);
        }

        void clear() {
            if (count > 0) {
                Arrays.fill(table, EMPTY);
                count = 0;
            }
        }

        void add(int id) {
            if (id == EMPTY || count >= MAX_ENTITIES) {
                return;
            }
            int slot = mix(id) & MASK;
            while (true) {
                int cur = table[slot];
                if (cur == EMPTY) {
                    table[slot] = id;
                    count++;
                    return;
                }
                if (cur == id) {
                    return;
                }
                slot = (slot + 1) & MASK;
            }
        }

        boolean contains(int id) {
            if (count == 0 || id == EMPTY) {
                return false;
            }
            int slot = mix(id) & MASK;
            while (true) {
                int cur = table[slot];
                if (cur == id) {
                    return true;
                }
                if (cur == EMPTY) {
                    return false;
                }
                slot = (slot + 1) & MASK;
            }
        }

        private static int mix(int x) {
            x ^= (x >>> 16);
            x *= 0x85EBCA6B;
            x ^= (x >>> 13);
            return x;
        }
    }

    private static final TraceBatch BATCH = new TraceBatch();
    private static final OccludedSet[] SET_RING = {new OccludedSet(), new OccludedSet(), new OccludedSet()};
    private static final OccludedSet[] BODY_RING = {new OccludedSet(), new OccludedSet(), new OccludedSet()};
    private static int ringIndex = 0;
    private static volatile OccludedSet activeOccluded = SET_RING[0];
    private static volatile OccludedSet activeBodyOccluded = BODY_RING[0];

    private static final boolean[] OPAQUE_BLOCKS = new boolean[4096];
    private static volatile boolean opaqueTableReady;

    private static final AtomicBoolean JOB_BUSY = new AtomicBoolean(false);
    private static volatile boolean hasJob;
    private static volatile boolean shutdownRequested;
    private static volatile boolean cullingActive;
    private static Thread workerThread;

    private static final double[] BB_SCRATCH = new double[6];
    private static final char[][] CHUNK_SEC_SCRATCH = new char[16][];
    private static Object lastWorldRef;
    private static double lastSnapX = Double.NaN;
    private static double lastSnapY = Double.NaN;
    private static double lastSnapZ = Double.NaN;
    private static long lastSnapTimeMs;
    private static int chunkRefreshCountdown;
    private static int lastChunkOriginX = Integer.MIN_VALUE;
    private static int lastChunkOriginZ = Integer.MIN_VALUE;
    private static int lastMinRelX, lastMaxRelX, lastMinRelZ, lastMaxRelZ;

    private EntityCullingEngine() {
    }

    public static synchronized void ensureStarted() {
        if (workerThread != null) {
            return;
        }
        shutdownRequested = false;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                workerLoop();
            }
        }, "Pluma-EntityCuller");
        t.setDaemon(true);
        t.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
        workerThread = t;
        t.start();
    }

    public static void shutdown() {
        shutdownRequested = true;
        cullingActive = false;
        Thread t = workerThread;
        if (t != null) {
            LockSupport.unpark(t);
        }
    }

    public static void onClientTick() {
        captureSnapshot(true);
    }

    public static void onFrameStart() {
        if (!cullingActive) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (b.getThirdPersonView() != 0 || isFreelookActive()) {
            cullingActive = false;
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastSnapTimeMs < 16L) {
            return;
        }
        double px = b.getPlayerX();
        double py = b.getPlayerY() + b.getPlayerEyeHeight();
        double pz = b.getPlayerZ();
        double dx = px - lastSnapX;
        double dy = py - lastSnapY;
        double dz = pz - lastSnapZ;
        if ((dx * dx + dy * dy + dz * dz) >= 0.0625) { // moved >= 0.25 blocks -> instant peek refresh
            captureSnapshot(false);
        }
    }

    private static boolean isEnabledByConfig() {
        PerformanceModule pm = ClaraClient.get().getPerformanceModule();
        return pm == null || pm.isEntityCullingActive();
    }

    private static boolean isFreelookActive() {
        FreelookModule fl = ClaraClient.get().getFreelookModule();
        return fl != null && fl.isFreelookActive();
    }

    private static void captureSnapshot(boolean isTick) {
        if (!isEnabledByConfig()) {
            cullingActive = false;
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        Object world = b.getWorld();
        Object player = b.getPlayer();
        if (world == null || player == null || b.getThirdPersonView() != 0 || isFreelookActive()) {
            cullingActive = false;
            lastWorldRef = world;
            return;
        }

        if (!opaqueTableReady) {
            b.buildOpaqueBlockTable(OPAQUE_BLOCKS);
            opaqueTableReady = true;
        }
        ensureStarted();

        if (world != lastWorldRef) {
            lastWorldRef = world;
            lastChunkOriginX = Integer.MIN_VALUE;
            lastChunkOriginZ = Integer.MIN_VALUE;
            chunkRefreshCountdown = 0;
            // Clear stale entity IDs immediately on world/dimension change
            int nextIdx = (ringIndex + 1) % 3;
            SET_RING[nextIdx].clear();
            BODY_RING[nextIdx].clear();
            activeOccluded = SET_RING[nextIdx];
            activeBodyOccluded = BODY_RING[nextIdx];
            ringIndex = nextIdx;
        }

        if (!JOB_BUSY.compareAndSet(false, true)) {
            cullingActive = true;
            return;
        }

        try {
            double camX = b.getPlayerX();
            double camY = b.getPlayerY() + b.getPlayerEyeHeight();
            double camZ = b.getPlayerZ();

            // If player teleported > 12 blocks since last snapshot, clear active set so nothing flickers
            if (!Double.isNaN(lastSnapX)) {
                double tdx = camX - lastSnapX;
                double tdy = camY - lastSnapY;
                double tdz = camZ - lastSnapZ;
                if (tdx * tdx + tdy * tdy + tdz * tdz > 144.0) {
                    int nextIdx = (ringIndex + 1) % 3;
                    SET_RING[nextIdx].clear();
                    BODY_RING[nextIdx].clear();
                    activeOccluded = SET_RING[nextIdx];
                    activeBodyOccluded = BODY_RING[nextIdx];
                    ringIndex = nextIdx;
                }
            }

            lastSnapX = camX;
            lastSnapY = camY;
            lastSnapZ = camZ;
            lastSnapTimeMs = System.currentTimeMillis();

            int camChunkX = fastFloor(camX) >> 4;
            int camChunkZ = fastFloor(camZ) >> 4;
            int originX = camChunkX - GRID_RADIUS;
            int originZ = camChunkZ - GRID_RADIUS;

            BATCH.camX = camX;
            BATCH.camY = camY;
            BATCH.camZ = camZ;
            BATCH.originChunkX = originX;
            BATCH.originChunkZ = originZ;

            // 1. Snapshot candidate entities first to compute exact tight chunk bounding box
            int minRelX = GRID_RADIUS;
            int maxRelX = GRID_RADIUS;
            int minRelZ = GRID_RADIUS;
            int maxRelZ = GRID_RADIUS;

            List<Object> loaded = b.getLoadedEntities();
            int count = 0;
            if (loaded != null) {
                int total = loaded.size();
                for (int i = 0; i < total && count < MAX_ENTITIES; i++) {
                    Object ent = loaded.get(i);
                    if (ent == null || ent == player || b.isBossEntity(ent)) {
                        continue;
                    }
                    if (!b.getEntityBoundingBox(ent, BB_SCRATCH)) {
                        continue;
                    }
                    double x0 = BB_SCRATCH[0];
                    double y0 = BB_SCRATCH[1];
                    double z0 = BB_SCRATCH[2];
                    double x1 = BB_SCRATCH[3];
                    double y1 = BB_SCRATCH[4];
                    double z1 = BB_SCRATCH[5];
                    if ((x1 - x0) > 4.0 || (y1 - y0) > 4.5 || (z1 - z0) > 4.0) {
                        continue;
                    }
                    double ex = (x0 + x1) * 0.5;
                    double ey = (y0 + y1) * 0.5;
                    double ez = (z0 + z1) * 0.5;
                    double ddx = ex - camX;
                    double ddy = ey - camY;
                    double ddz = ez - camZ;
                    double d2 = ddx * ddx + ddy * ddy + ddz * ddz;
                    if (d2 < MIN_CULL_DIST_SQ || d2 > 96.0 * 96.0) {
                        continue;
                    }
                    int id = b.getEntityId(ent);
                    if (id < 0) {
                        continue;
                    }
                    BATCH.entityIds[count] = id;
                    BATCH.keepNametag[count] = (d2 < 64.0 * 64.0) && b.isThroughWallNametagEntity(ent);
                    BATCH.minX[count] = x0;
                    BATCH.minY[count] = y0;
                    BATCH.minZ[count] = z0;
                    BATCH.maxX[count] = x1;
                    BATCH.maxY[count] = y1;
                    BATCH.maxZ[count] = z1;
                    count++;

                    int ec0x = Math.max(0, Math.min(GRID_SIDE - 1, (fastFloor(x0 - AABB_PAD) >> 4) - originX));
                    int ec1x = Math.max(0, Math.min(GRID_SIDE - 1, (fastFloor(x1 + AABB_PAD) >> 4) - originX));
                    int ec0z = Math.max(0, Math.min(GRID_SIDE - 1, (fastFloor(z0 - AABB_PAD) >> 4) - originZ));
                    int ec1z = Math.max(0, Math.min(GRID_SIDE - 1, (fastFloor(z1 + AABB_PAD) >> 4) - originZ));
                    if (ec0x < minRelX) minRelX = ec0x;
                    if (ec1x > maxRelX) maxRelX = ec1x;
                    if (ec0z < minRelZ) minRelZ = ec0z;
                    if (ec1z > maxRelZ) maxRelZ = ec1z;
                }
            }
            BATCH.entityCount = count;

            // 2. Refresh only chunks inside the tight camera-to-entities bounding box (and at most every 4 ticks unless origin/bounds expanded)
            boolean originChanged = (originX != lastChunkOriginX || originZ != lastChunkOriginZ);
            boolean boundsExpanded = (minRelX < lastMinRelX || maxRelX > lastMaxRelX || minRelZ < lastMinRelZ || maxRelZ > lastMaxRelZ);
            if (count > 0 && (originChanged || boundsExpanded || chunkRefreshCountdown <= 0)) {
                if (originChanged) {
                    Arrays.fill(BATCH.sections, null);
                    lastChunkOriginX = originX;
                    lastChunkOriginZ = originZ;
                    lastMinRelX = minRelX;
                    lastMaxRelX = maxRelX;
                    lastMinRelZ = minRelZ;
                    lastMaxRelZ = maxRelZ;
                } else {
                    if (minRelX < lastMinRelX) lastMinRelX = minRelX;
                    if (maxRelX > lastMaxRelX) lastMaxRelX = maxRelX;
                    if (minRelZ < lastMinRelZ) lastMinRelZ = minRelZ;
                    if (maxRelZ > lastMaxRelZ) lastMaxRelZ = maxRelZ;
                }
                chunkRefreshCountdown = 4;
                for (int dz = minRelZ; dz <= maxRelZ; dz++) {
                    int cz = originZ + dz;
                    int rowBase = dz * GRID_SIDE;
                    for (int dx = minRelX; dx <= maxRelX; dx++) {
                        int cx = originX + dx;
                        int dstBase = (rowBase + dx) * 16;
                        if (b.fillChunkSectionData(world, cx, cz, CHUNK_SEC_SCRATCH)) {
                            System.arraycopy(CHUNK_SEC_SCRATCH, 0, BATCH.sections, dstBase, 16);
                        } else {
                            for (int s = 0; s < 16; s++) {
                                BATCH.sections[dstBase + s] = null;
                            }
                        }
                    }
                }
            } else if (isTick && chunkRefreshCountdown > 0) {
                chunkRefreshCountdown--;
            }

            cullingActive = true;
            hasJob = true;
            LockSupport.unpark(workerThread);
        } catch (Throwable t) {
            hasJob = false;
            JOB_BUSY.set(false);
        }
    }

    /**
     * Hot-path O(1) filter invoked from RenderManager.shouldRender (biu.a) on the client render thread.
     */
    public static boolean filterEntityRender(boolean originalResult, Object entity) {
        if (!originalResult || !cullingActive || entity == null) {
            return originalResult;
        }
        OccludedSet set = activeOccluded;
        if (set.count == 0) {
            return true;
        }
        int id = MinecraftBridge.get().getEntityId(entity);
        return !set.contains(id);
    }

    /**
     * Hot-path O(1) check invoked from RenderManager.doRenderEntity (biu.a) to skip 3D model/armor/shadow
     * for occluded players while still rendering their vanilla translucent through-wall nametag.
     */
    public static boolean isBodyOccludedNametagOnly(Object entity) {
        if (!cullingActive || entity == null) {
            return false;
        }
        OccludedSet set = activeBodyOccluded;
        if (set.count == 0) {
            return false;
        }
        int id = MinecraftBridge.get().getEntityId(entity);
        return set.contains(id);
    }

    private static void workerLoop() {
        while (!shutdownRequested) {
            if (!hasJob) {
                LockSupport.parkNanos(25_000_000L);
                continue;
            }
            try {
                int buildIdx = (ringIndex + 1) % 3;
                OccludedSet targetFull = SET_RING[buildIdx];
                OccludedSet targetBody = BODY_RING[buildIdx];
                targetFull.clear();
                targetBody.clear();

                double camX = BATCH.camX;
                double camY = BATCH.camY;
                double camZ = BATCH.camZ;
                int count = BATCH.entityCount;

                for (int i = 0; i < count; i++) {
                    if (isEntityOccluded(camX, camY, camZ,
                            BATCH.minX[i], BATCH.minY[i], BATCH.minZ[i],
                            BATCH.maxX[i], BATCH.maxY[i], BATCH.maxZ[i])) {
                        if (BATCH.keepNametag[i]) {
                            targetBody.add(BATCH.entityIds[i]);
                        } else {
                            targetFull.add(BATCH.entityIds[i]);
                        }
                    }
                }
                activeOccluded = targetFull;
                activeBodyOccluded = targetBody;
                ringIndex = buildIdx;
            } catch (Throwable ignored) {
            } finally {
                hasJob = false;
                JOB_BUSY.set(false);
            }
        }
    }

    private static boolean isEntityOccluded(double camX, double camY, double camZ,
                                            double x0, double y0, double z0,
                                            double x1, double y1, double z1) {
        double px0 = x0 - AABB_PAD;
        double pz0 = z0 - AABB_PAD;
        double px1 = x1 + AABB_PAD;
        double py1 = y1 + AABB_PAD;
        double pz1 = z1 + AABB_PAD;

        double cx = (px0 + px1) * 0.5;
        double cy = (y0 + py1) * 0.5;
        double cz = (pz0 + pz1) * 0.5;

        // Early-out visible on the very first unobstructed ray
        if (!isRayBlocked(camX, camY, camZ, cx, cy, cz)) return false;
        if (!isRayBlocked(camX, camY, camZ, cx, py1, cz)) return false;
        if (!isRayBlocked(camX, camY, camZ, px0, cy, pz0)) return false;
        if (!isRayBlocked(camX, camY, camZ, px1, cy, pz1)) return false;
        if (!isRayBlocked(camX, camY, camZ, px0, cy, pz1)) return false;
        if (!isRayBlocked(camX, camY, camZ, px1, cy, pz0)) return false;
        if (!isRayBlocked(camX, camY, camZ, cx, y0 + 0.1, cz)) return false;
        return true;
    }

    private static boolean isRayBlocked(double sx, double sy, double sz, double tx, double ty, double tz) {
        int bx = fastFloor(sx);
        int by = fastFloor(sy);
        int bz = fastFloor(sz);
        int ex = fastFloor(tx);
        int ey = fastFloor(ty);
        int ez = fastFloor(tz);
        if (bx == ex && by == ey && bz == ez) {
            return false;
        }

        double dx = tx - sx;
        double dy = ty - sy;
        double dz = tz - sz;

        int stepX = dx > 0.0 ? 1 : (dx < 0.0 ? -1 : 0);
        int stepY = dy > 0.0 ? 1 : (dy < 0.0 ? -1 : 0);
        int stepZ = dz > 0.0 ? 1 : (dz < 0.0 ? -1 : 0);

        double tDeltaX = stepX != 0 ? Math.abs(1.0 / dx) : 1.0e30;
        double tDeltaY = stepY != 0 ? Math.abs(1.0 / dy) : 1.0e30;
        double tDeltaZ = stepZ != 0 ? Math.abs(1.0 / dz) : 1.0e30;

        double tMaxX = stepX > 0 ? (bx + 1.0 - sx) * tDeltaX : (stepX < 0 ? (sx - bx) * tDeltaX : 1.0e30);
        double tMaxY = stepY > 0 ? (by + 1.0 - sy) * tDeltaY : (stepY < 0 ? (sy - by) * tDeltaY : 1.0e30);
        double tMaxZ = stepZ > 0 ? (bz + 1.0 - sz) * tDeltaZ : (stepZ < 0 ? (sz - bz) * tDeltaZ : 1.0e30);

        int maxSteps = Math.abs(ex - bx) + Math.abs(ey - by) + Math.abs(ez - bz) + 2;
        if (maxSteps > MAX_DDA_STEPS) {
            maxSteps = MAX_DDA_STEPS;
        }

        int originX = BATCH.originChunkX;
        int originZ = BATCH.originChunkZ;
        char[][] sections = BATCH.sections;

        for (int s = 0; s < maxSteps; s++) {
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                if (tMaxX > 1.0) return false;
                bx += stepX;
                tMaxX += tDeltaX;
            } else if (tMaxY <= tMaxZ) {
                if (tMaxY > 1.0) return false;
                by += stepY;
                tMaxY += tDeltaY;
            } else {
                if (tMaxZ > 1.0) return false;
                bz += stepZ;
                tMaxZ += tDeltaZ;
            }

            if (bx == ex && by == ey && bz == ez) {
                return false;
            }
            if (by < 0 || by > 255) {
                continue;
            }
            int cx = (bx >> 4) - originX;
            int cz = (bz >> 4) - originZ;
            if (cx < 0 || cx >= GRID_SIDE || cz < 0 || cz >= GRID_SIDE) {
                return false;
            }
            char[] sec = sections[(cz * GRID_SIDE + cx) * 16 + (by >> 4)];
            if (sec == null) {
                continue;
            }
            int blockId = (sec[((by & 15) << 8) | ((bz & 15) << 4) | (bx & 15)] & 0xFFFF) >>> 4;
            if (blockId > 0 && blockId < 4096 && OPAQUE_BLOCKS[blockId]) {
                return true;
            }
        }
        return false;
    }

    private static int fastFloor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
