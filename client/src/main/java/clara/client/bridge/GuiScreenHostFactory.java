package clara.client.bridge;

import clara.client.render.Render2D;
import org.lwjgl.input.Mouse;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Generates a native 1.8.9 GuiScreen subclass at runtime inside LaunchClassLoader,
 * adapting either Notch (axu) or Forge SRG (net/minecraft/client/gui/GuiScreen) to ClaraScreen.
 */
public final class GuiScreenHostFactory {
    private static final String GENERATED_INTERNAL = "clara/client/bridge/GeneratedGuiScreenHost";
    private static final String GENERATED_BINARY = "clara.client.bridge.GeneratedGuiScreenHost";
    private static final String SCREEN_INTERNAL = "clara/client/bridge/ClaraScreen";
    private static final String SCREEN_DESC = "Lclara/client/bridge/ClaraScreen;";

    private static volatile Constructor<?> hostConstructor;

    private GuiScreenHostFactory() {
    }

    public static Object wrap(ClaraScreen screen, ClassLoader gameLoader, boolean obfuscated) {
        if (screen == null) {
            return null;
        }
        if (screen.getNativeHost() != null) {
            return screen.getNativeHost();
        }
        try {
            Constructor<?> ctor = ensureHostConstructor(gameLoader, obfuscated);
            Object instance = ctor.newInstance(screen);
            screen.attachNativeHost(instance);
            return instance;
        } catch (Throwable t) {
            throw new RuntimeException("Falha ao criar host nativo de GuiScreen para ClaraScreen", t);
        }
    }

    public static void renderScreenHost(ClaraScreen screen, int mouseX, int mouseY, float partialTicks) {
        if (screen == null) {
            return;
        }
        if (Mouse.isCreated()) {
            int wheel = Mouse.getDWheel();
            if (wheel != 0) {
                screen.mouseScrolled(mouseX, mouseY, wheel);
            }
        }
        try {
            screen.render(mouseX, mouseY, partialTicks);
        } finally {
            Render2D.restoreMinecraftOverlayState();
        }
    }

    private static Constructor<?> ensureHostConstructor(ClassLoader loader, boolean obfuscated) throws Exception {
        if (hostConstructor != null) {
            return hostConstructor;
        }
        synchronized (GuiScreenHostFactory.class) {
            if (hostConstructor != null) {
                return hostConstructor;
            }
            byte[] bytes = generateBytecode(obfuscated);
            Method define = ClassLoader.class.getDeclaredMethod(
                    "defineClass", String.class, byte[].class, int.class, int.class);
            define.setAccessible(true);
            Class<?> hostClass = (Class<?>) define.invoke(loader, GENERATED_BINARY, bytes, 0, bytes.length);
            Constructor<?> ctor = hostClass.getConstructor(ClaraScreen.class);
            ctor.setAccessible(true);
            hostConstructor = ctor;
            return ctor;
        }
    }

    private static byte[] generateBytecode(boolean obfuscated) {
        String superName = obfuscated ? "axu" : "net/minecraft/client/gui/GuiScreen";
        String widthField = obfuscated ? "l" : "field_146294_l";
        String heightField = obfuscated ? "m" : "field_146295_m";
        String initMethod = obfuscated ? "b" : "func_73866_w_";
        String drawMethod = obfuscated ? "a" : "func_73863_a";
        String clickMethod = obfuscated ? "a" : "func_73864_a";
        String releaseMethod = obfuscated ? "b" : "func_146286_b";
        String keyMethod = obfuscated ? "a" : "func_73869_a";
        String closeMethod = obfuscated ? "m" : "func_146281_b";
        String pauseMethod = obfuscated ? "d" : "func_73868_f";

        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER,
                GENERATED_INTERNAL, null, superName, null);

        cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, "claraScreen", SCREEN_DESC, null, null).visitEnd();

        // public GeneratedGuiScreenHost(ClaraScreen screen)
        MethodVisitor ctor = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(" + SCREEN_DESC + ")V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitVarInsn(Opcodes.ALOAD, 1);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        // public void initGui()
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, initMethod, "()V", null, null);
        init.visitCode();
        syncDimensions(init, superName, widthField, heightField);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitFieldInsn(Opcodes.GETFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        init.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SCREEN_INTERNAL, "onInit", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        // public void drawScreen(int mouseX, int mouseY, float partialTicks)
        MethodVisitor draw = cw.visitMethod(Opcodes.ACC_PUBLIC, drawMethod, "(IIF)V", null, null);
        draw.visitCode();
        syncDimensions(draw, superName, widthField, heightField);
        draw.visitVarInsn(Opcodes.ALOAD, 0);
        draw.visitFieldInsn(Opcodes.GETFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        draw.visitVarInsn(Opcodes.ILOAD, 1);
        draw.visitVarInsn(Opcodes.ILOAD, 2);
        draw.visitVarInsn(Opcodes.FLOAD, 3);
        draw.visitMethodInsn(Opcodes.INVOKESTATIC, "clara/client/bridge/GuiScreenHostFactory",
                "renderScreenHost", "(" + SCREEN_DESC + "IIF)V", false);
        draw.visitInsn(Opcodes.RETURN);
        draw.visitMaxs(0, 0);
        draw.visitEnd();

        // protected void mouseClicked(int mouseX, int mouseY, int button)
        MethodVisitor click = cw.visitMethod(Opcodes.ACC_PROTECTED, clickMethod, "(III)V", null,
                new String[]{"java/io/IOException"});
        click.visitCode();
        click.visitVarInsn(Opcodes.ALOAD, 0);
        click.visitFieldInsn(Opcodes.GETFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        click.visitVarInsn(Opcodes.ILOAD, 1);
        click.visitVarInsn(Opcodes.ILOAD, 2);
        click.visitVarInsn(Opcodes.ILOAD, 3);
        click.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SCREEN_INTERNAL, "mouseClicked", "(III)V", false);
        click.visitInsn(Opcodes.RETURN);
        click.visitMaxs(0, 0);
        click.visitEnd();

        // protected void mouseReleased(int mouseX, int mouseY, int state)
        MethodVisitor release = cw.visitMethod(Opcodes.ACC_PROTECTED, releaseMethod, "(III)V", null, null);
        release.visitCode();
        release.visitVarInsn(Opcodes.ALOAD, 0);
        release.visitFieldInsn(Opcodes.GETFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        release.visitVarInsn(Opcodes.ILOAD, 1);
        release.visitVarInsn(Opcodes.ILOAD, 2);
        release.visitVarInsn(Opcodes.ILOAD, 3);
        release.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SCREEN_INTERNAL, "mouseReleased", "(III)V", false);
        release.visitInsn(Opcodes.RETURN);
        release.visitMaxs(0, 0);
        release.visitEnd();

        // protected void keyTyped(char typedChar, int keyCode)
        MethodVisitor key = cw.visitMethod(Opcodes.ACC_PROTECTED, keyMethod, "(CI)V", null,
                new String[]{"java/io/IOException"});
        key.visitCode();
        key.visitVarInsn(Opcodes.ALOAD, 0);
        key.visitFieldInsn(Opcodes.GETFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        key.visitVarInsn(Opcodes.ILOAD, 1);
        key.visitVarInsn(Opcodes.ILOAD, 2);
        key.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SCREEN_INTERNAL, "keyTyped", "(CI)V", false);
        key.visitInsn(Opcodes.RETURN);
        key.visitMaxs(0, 0);
        key.visitEnd();

        // public void onGuiClosed()
        MethodVisitor close = cw.visitMethod(Opcodes.ACC_PUBLIC, closeMethod, "()V", null, null);
        close.visitCode();
        close.visitVarInsn(Opcodes.ALOAD, 0);
        close.visitFieldInsn(Opcodes.GETFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        close.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SCREEN_INTERNAL, "onClose", "()V", false);
        close.visitInsn(Opcodes.RETURN);
        close.visitMaxs(0, 0);
        close.visitEnd();

        // public boolean doesGuiPauseGame()
        MethodVisitor pause = cw.visitMethod(Opcodes.ACC_PUBLIC, pauseMethod, "()Z", null, null);
        pause.visitCode();
        pause.visitVarInsn(Opcodes.ALOAD, 0);
        pause.visitFieldInsn(Opcodes.GETFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        pause.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SCREEN_INTERNAL, "pausesGame", "()Z", false);
        pause.visitInsn(Opcodes.IRETURN);
        pause.visitMaxs(0, 0);
        pause.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void syncDimensions(MethodVisitor mv, String superName, String widthField, String heightField) {
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, GENERATED_INTERNAL, "claraScreen", SCREEN_DESC);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, superName, widthField, "I");
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, superName, heightField, "I");
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SCREEN_INTERNAL, "updateDimensions", "(II)V", false);
    }
}
