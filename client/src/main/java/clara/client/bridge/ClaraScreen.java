package clara.client.bridge;

/**
 * Clean loader-agnostic UI screen abstraction wrapped at runtime into a native 1.8.9 GuiScreen.
 */
public abstract class ClaraScreen {
    protected int width;
    protected int height;
    private Object nativeHost;

    public final void attachNativeHost(Object host) {
        this.nativeHost = host;
    }

    public final Object getNativeHost() {
        return nativeHost;
    }

    public final void updateDimensions(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public void onInit() {
    }

    public abstract void render(int mouseX, int mouseY, float partialTicks);

    public void mouseClicked(int mouseX, int mouseY, int button) {
    }

    public void mouseReleased(int mouseX, int mouseY, int button) {
    }

    public void mouseScrolled(int mouseX, int mouseY, int wheelDelta) {
    }

    public void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) { // Keyboard.KEY_ESCAPE
            MinecraftBridge.get().closeScreen();
        }
    }

    public void onClose() {
    }

    public boolean pausesGame() {
        return false;
    }
}
