package clara.client.event;

import java.util.Arrays;

/**
 * Zero-reflection high-frequency event bus using typed array snapshots.
 */
public final class EventBus {
    public interface TickListener {
        void onClientTick();
    }

    public interface FrameListener {
        void onFrame(float partialTicks);
    }

    public interface Render2DListener {
        void onRender2D(int scaledWidth, int scaledHeight, float partialTicks);
    }

    private TickListener[] tickListeners = new TickListener[0];
    private FrameListener[] frameListeners = new FrameListener[0];
    private Render2DListener[] render2DListeners = new Render2DListener[0];

    public synchronized void register(Object subscriber) {
        if (subscriber instanceof TickListener) {
            tickListeners = append(tickListeners, (TickListener) subscriber);
        }
        if (subscriber instanceof FrameListener) {
            frameListeners = append(frameListeners, (FrameListener) subscriber);
        }
        if (subscriber instanceof Render2DListener) {
            render2DListeners = append(render2DListeners, (Render2DListener) subscriber);
        }
    }

    public void postTick() {
        TickListener[] list = tickListeners;
        for (int i = 0; i < list.length; i++) {
            list[i].onClientTick();
        }
    }

    public void postFrame(float partialTicks) {
        FrameListener[] list = frameListeners;
        for (int i = 0; i < list.length; i++) {
            list[i].onFrame(partialTicks);
        }
    }

    public void postRender2D(int scaledWidth, int scaledHeight, float partialTicks) {
        Render2DListener[] list = render2DListeners;
        for (int i = 0; i < list.length; i++) {
            list[i].onRender2D(scaledWidth, scaledHeight, partialTicks);
        }
    }

    private static <T> T[] append(T[] array, T item) {
        for (int i = 0; i < array.length; i++) {
            if (array[i] == item) {
                return array;
            }
        }
        T[] next = Arrays.copyOf(array, array.length + 1);
        next[array.length] = item;
        return next;
    }
}
