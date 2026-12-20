package clara.launch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

/**
 * Lightweight Java instrumentation agent that patches the notorious LWJGL 2.9.4 WindowsDisplay
 * WM_XBUTTONDOWN bug before org.lwjgl.opengl.WindowsDisplay is loaded by AppClassLoader.
 *
 * Root cause in LWJGL 2.9.4-nightly-20150209:
 *   WM_XBUTTONUP   checks (wParam >>> 16) == 1L        (correct: HIWORD(wParam) == XBUTTON1)
 *   WM_XBUTTONDOWN checks (wParam & 0xFFL) == 32L      (broken: LOWORD is a bitmask of ALL held
 *                                                       modifiers/buttons: LMB/RMB/Shift/Ctrl/X1/X2!)
 *
 * Whenever Ctrl (sprint), Shift (sneak), LMB, or RMB is held while pressing Mouse 4 (XBUTTON1),
 * LWJGL 2.9.4 misroutes press to button 4 (Mouse 5) while releasing button 3 (Mouse 4), leaving
 * side buttons stuck or dead in combat. Replacing the 5-instruction bitmask check with
 * ((wParam >>> 16) & 0xFFFFL) == 1L fixes Mouse 4 & Mouse 5 globally with zero added branches.
 */
public final class PlumaAgent {
    private static volatile boolean patchedWindowsDisplay;

    private PlumaAgent() {
    }

    public static void premain(String agentArgs, Instrumentation inst) {
        if (inst == null) {
            return;
        }
        inst.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                                    ProtectionDomain protectionDomain, byte[] classfileBuffer) {
                if (!"org/lwjgl/opengl/WindowsDisplay".equals(className) || classfileBuffer == null) {
                    return null;
                }
                try {
                    return patchWindowsDisplay(classfileBuffer);
                } catch (Throwable t) {
                    System.err.println("[PlumaAgent] Failed to patch WindowsDisplay XBUTTON handler: " + t);
                    return null;
                }
            }
        }, false);
    }

    public static boolean isWindowsDisplayPatched() {
        return patchedWindowsDisplay;
    }

    static byte[] patchWindowsDisplay(byte[] raw) {
        ClassReader cr = new ClassReader(raw);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        final boolean[] hit = {false};
        cr.accept(new ClassVisitor(Opcodes.ASM5, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if ("doHandleMessage".equals(name) && "(JIJJJ)J".equals(desc)) {
                    return new XButtonFixMethodVisitor(mv, hit);
                }
                return mv;
            }
        }, 0);
        if (hit[0]) {
            patchedWindowsDisplay = true;
            System.out.println("[PlumaAgent] Patched LWJGL 2.9.4 WindowsDisplay WM_XBUTTONDOWN (Mouse 4/5 fix)");
            return cw.toByteArray();
        }
        return null;
    }

    /**
     * Exact 5-instruction sliding matcher for:
     *   LLOAD 4          (wParam)
     *   LDC 255L         (0xFFL)
     *   LAND
     *   LDC 32L          (MK_XBUTTON1)
     *   LCMP
     * Replaced branchlessly with:
     *   LLOAD 4          (wParam)
     *   BIPUSH 16
     *   LUSHR
     *   LDC 65535L       (0xFFFFL)
     *   LAND
     *   LCONST_1         (XBUTTON1 == 1)
     *   LCMP
     */
    private static final class XButtonFixMethodVisitor extends MethodVisitor {
        private final boolean[] hit;
        // state: 0=idle, 1=seen LLOAD 4, 2=seen LDC 255L, 3=seen LAND, 4=seen LDC 32L
        private int state = 0;

        XButtonFixMethodVisitor(MethodVisitor mv, boolean[] hit) {
            super(Opcodes.ASM5, mv);
            this.hit = hit;
        }

        private void flush() {
            if (state >= 1) super.visitVarInsn(Opcodes.LLOAD, 4);
            if (state >= 2) super.visitLdcInsn(255L);
            if (state >= 3) super.visitInsn(Opcodes.LAND);
            if (state >= 4) super.visitLdcInsn(32L);
            state = 0;
        }

        @Override
        public void visitVarInsn(int opcode, int var) {
            if (state == 0 && opcode == Opcodes.LLOAD && var == 4) {
                state = 1;
                return;
            }
            flush();
            if (opcode == Opcodes.LLOAD && var == 4) {
                state = 1;
                return;
            }
            super.visitVarInsn(opcode, var);
        }

        @Override
        public void visitLdcInsn(Object cst) {
            if (state == 1 && Long.valueOf(255L).equals(cst)) {
                state = 2;
                return;
            }
            if (state == 3 && Long.valueOf(32L).equals(cst)) {
                state = 4;
                return;
            }
            flush();
            super.visitLdcInsn(cst);
        }

        @Override
        public void visitInsn(int opcode) {
            if (state == 2 && opcode == Opcodes.LAND) {
                state = 3;
                return;
            }
            if (state == 4 && opcode == Opcodes.LCMP) {
                // Emit exact HIWORD(wParam) == XBUTTON1 (1L)
                super.visitVarInsn(Opcodes.LLOAD, 4);
                super.visitIntInsn(Opcodes.BIPUSH, 16);
                super.visitInsn(Opcodes.LUSHR);
                super.visitLdcInsn(0xFFFFL);
                super.visitInsn(Opcodes.LAND);
                super.visitInsn(Opcodes.LCONST_1);
                super.visitInsn(Opcodes.LCMP);
                state = 0;
                hit[0] = true;
                return;
            }
            flush();
            super.visitInsn(opcode);
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            flush();
            super.visitIntInsn(opcode, operand);
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            flush();
            super.visitTypeInsn(opcode, type);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            flush();
            super.visitFieldInsn(opcode, owner, name, desc);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            flush();
            super.visitMethodInsn(opcode, owner, name, desc, itf);
        }

        @Override
        public void visitJumpInsn(int opcode, org.objectweb.asm.Label label) {
            flush();
            super.visitJumpInsn(opcode, label);
        }

        @Override
        public void visitLabel(org.objectweb.asm.Label label) {
            flush();
            super.visitLabel(label);
        }

        @Override
        public void visitIincInsn(int var, int increment) {
            flush();
            super.visitIincInsn(var, increment);
        }

        @Override
        public void visitTableSwitchInsn(int min, int max, org.objectweb.asm.Label dflt, org.objectweb.asm.Label... labels) {
            flush();
            super.visitTableSwitchInsn(min, max, dflt, labels);
        }

        @Override
        public void visitLookupSwitchInsn(org.objectweb.asm.Label dflt, int[] keys, org.objectweb.asm.Label[] labels) {
            flush();
            super.visitLookupSwitchInsn(dflt, keys, labels);
        }

        @Override
        public void visitMultiANewArrayInsn(String desc, int dims) {
            flush();
            super.visitMultiANewArrayInsn(desc, dims);
        }

        @Override
        public void visitFrame(int type, int nLocal, Object[] local, int nStack, Object[] stack) {
            flush();
            super.visitFrame(type, nLocal, local, nStack, stack);
        }

        @Override
        public void visitMaxs(int maxStack, int maxLocals) {
            flush();
            super.visitMaxs(maxStack, maxLocals);
        }
    }
}
