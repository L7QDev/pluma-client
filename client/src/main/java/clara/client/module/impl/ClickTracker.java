package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import org.lwjgl.input.Mouse;

/**
 * High-frequency 1000ms sliding-window physical click tracker shared by CPS and Keystrokes HUDs.
 */
public final class ClickTracker {
    private static final long WINDOW_MS = 1000L;
    private static final int CAPACITY = 128;

    private static final long[] leftTimestamps = new long[CAPACITY];
    private static final long[] rightTimestamps = new long[CAPACITY];
    private static int leftHead;
    private static int leftCount;
    private static int rightHead;
    private static int rightCount;

    private static boolean prevLeftDown;
    private static boolean prevRightDown;

    private ClickTracker() {
    }

    public static void pollFrame() {
        if (!Mouse.isCreated()) {
            return;
        }
        boolean focused = MinecraftBridge.get().inGameHasFocus();
        boolean leftDown = focused && Mouse.isButtonDown(0);
        boolean rightDown = focused && Mouse.isButtonDown(1);
        long now = System.currentTimeMillis();

        if (leftDown && !prevLeftDown) {
            pushLeft(now);
        }
        if (rightDown && !prevRightDown) {
            pushRight(now);
        }
        prevLeftDown = leftDown;
        prevRightDown = rightDown;
        evictExpired(now);
    }

    public static int getLeftCps() {
        evictExpired(System.currentTimeMillis());
        return leftCount;
    }

    public static int getRightCps() {
        evictExpired(System.currentTimeMillis());
        return rightCount;
    }

    public static boolean isLeftDown() {
        return Mouse.isCreated() && MinecraftBridge.get().inGameHasFocus() && Mouse.isButtonDown(0);
    }

    public static boolean isRightDown() {
        return Mouse.isCreated() && MinecraftBridge.get().inGameHasFocus() && Mouse.isButtonDown(1);
    }

    private static void pushLeft(long ts) {
        if (leftCount == CAPACITY) {
            leftHead = (leftHead + 1) % CAPACITY;
            leftCount--;
        }
        int tail = (leftHead + leftCount) % CAPACITY;
        leftTimestamps[tail] = ts;
        leftCount++;
    }

    private static void pushRight(long ts) {
        if (rightCount == CAPACITY) {
            rightHead = (rightHead + 1) % CAPACITY;
            rightCount--;
        }
        int tail = (rightHead + rightCount) % CAPACITY;
        rightTimestamps[tail] = ts;
        rightCount++;
    }

    private static void evictExpired(long now) {
        while (leftCount > 0 && (now - leftTimestamps[leftHead]) > WINDOW_MS) {
            leftHead = (leftHead + 1) % CAPACITY;
            leftCount--;
        }
        while (rightCount > 0 && (now - rightTimestamps[rightHead]) > WINDOW_MS) {
            rightHead = (rightHead + 1) % CAPACITY;
            rightCount--;
        }
    }
}
