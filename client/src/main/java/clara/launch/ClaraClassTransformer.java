package clara.launch;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Branchless ASM 5.0.3 bytecode transformer supporting both:
 * 1) Standalone Notch-obfuscated 1.8.9 + OptiFine HD U M5
 * 2) Forge 11.15.1.2318 SRG runtime
 *
 * Every injection is strictly linear (zero conditional branches added), preserving Java 8 StackMapTables.
 */
public final class ClaraClassTransformer implements IClassTransformer {
    private static final String HOOKS = "clara/client/hooks/ClaraHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if (isClass(name, transformedName, "ave", "net.minecraft.client.Minecraft")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new MinecraftVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "avo", "net.minecraft.client.gui.GuiIngame")
                || "net.minecraftforge.client.GuiIngameForge".equals(transformedName)
                || "net.minecraftforge.client.GuiIngameForge".equals(name)) {
            final boolean isBaseGuiIngame = isClass(name, transformedName, "avo", "net.minecraft.client.gui.GuiIngame");
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new GuiIngameVisitor(cw, isBaseGuiIngame);
                }
            });
        }
        if (isClass(name, transformedName, "bfk", "net.minecraft.client.renderer.EntityRenderer")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new EntityRendererVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "bfn", "net.minecraft.client.renderer.ItemRenderer")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new ItemRendererVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "bfr", "net.minecraft.client.renderer.RenderGlobal")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new RenderGlobalVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "bjl", "net.minecraft.client.renderer.entity.RendererLivingEntity")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new RendererLivingEntityVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "bda", "net.minecraft.client.multiplayer.PlayerControllerMP")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new PlayerControllerVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "adm", "net.minecraft.world.World")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new WorldVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "pk", "net.minecraft.entity.Entity")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new EntityVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "bet", "net.minecraft.client.entity.AbstractClientPlayer")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new AbstractClientPlayerVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "bnm", "net.minecraft.client.resources.ResourcePackRepository")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new ResourcePackRepoVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "biu", "net.minecraft.client.renderer.entity.RenderManager")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new RenderManagerVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "ayl", "net.minecraft.client.gui.inventory.GuiContainer")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new GuiContainerVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "awh", "net.minecraft.client.gui.GuiPlayerTabOverlay")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new GuiPlayerTabOverlayVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "avt", "net.minecraft.client.gui.GuiNewChat")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new GuiNewChatVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "awv", "net.minecraft.client.gui.GuiChat")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new GuiChatVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "bec", "net.minecraft.client.particle.EffectRenderer")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new EffectRendererVisitor(cw);
                }
            });
        }
        if (isClass(name, transformedName, "ek", "net.minecraft.network.NetworkManager")) {
            return transformClass(basicClass, new VisitorFactory() {
                @Override
                public ClassVisitor create(ClassVisitor cw) {
                    return new NetworkManagerVisitor(cw);
                }
            });
        }
        return basicClass;
    }

    private static boolean isClass(String name, String transformedName, String notch, String mcp) {
        return notch.equals(name) || mcp.equals(transformedName) || mcp.equals(name);
    }

    private interface VisitorFactory {
        ClassVisitor create(ClassVisitor cw);
    }

    private static byte[] transformClass(byte[] basicClass, VisitorFactory factory) {
        try {
            ClassReader reader = new ClassReader(basicClass);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            reader.accept(factory.create(writer), 0);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.err.println("[ClaraASM] Failed to instrument class: " + t);
            t.printStackTrace();
            return basicClass;
        }
    }

    private static final class MinecraftVisitor extends ClassVisitor {
        MinecraftVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            if ("()V".equals(desc) && ("am".equals(name) || "func_71384_a".equals(name) || "startGame".equals(name))) {
                return new ReturnHookVisitor(mv, "onPostInit");
            }
            if ("()V".equals(desc) && ("s".equals(name) || "func_71407_l".equals(name) || "runTick".equals(name))) {
                return new ReturnHookVisitor(mv, "onClientTick");
            }
            if ("()V".equals(desc) && ("aw".equals(name) || "func_147116_af".equals(name) || "clickMouse".equals(name))) {
                return new HeadHookVisitor(mv, "onLeftClick");
            }
            if ("()V".equals(desc) && ("g".equals(name) || "func_71405_e".equals(name) || "shutdownMinecraftApplet".equals(name))) {
                return new HeadHookVisitor(mv, "onShutdown");
            }
            if ("(Laxu;)V".equals(desc) && "a".equals(name)) {
                return new DisplayGuiVisitor(mv, "axu");
            }
            if ("(Lnet/minecraft/client/gui/GuiScreen;)V".equals(desc)
                    && ("func_147108_a".equals(name) || "displayGuiScreen".equals(name) || "a".equals(name))) {
                return new DisplayGuiVisitor(mv, "net/minecraft/client/gui/GuiScreen");
            }
            return mv;
        }
    }

    private static final class GuiIngameVisitor extends ClassVisitor {
        private final boolean isBaseGuiIngame;

        GuiIngameVisitor(ClassVisitor cv, boolean isBaseGuiIngame) {
            super(Opcodes.ASM5, cv);
            this.isBaseGuiIngame = isBaseGuiIngame;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // renderGameOverlay: Notch a(F)V | SRG func_175180_a(F)V
            if ("(F)V".equals(desc) && ("a".equals(name) || "func_175180_a".equals(name) || "renderGameOverlay".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.FLOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onPreRender2D", "(F)V", false);
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitVarInsn(Opcodes.FLOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onRender2D", "(F)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            // In-place native Scoreboard & Bossbar enhancement strictly on GuiIngame (avo).
            // GuiIngameForge inherits renderScoreboard and delegates renderBossHealth via super.j(),
            // preserving 100% of Forge RenderGameOverlayEvent.Pre/Post and avoiding re-entrancy.
            if (isBaseGuiIngame) {
                // renderScoreboard: Notch a(Lauk;Lavr;)V | SRG func_180475_a(...)V
                if (("(Lauk;Lavr;)V".equals(desc) && "a".equals(name))
                        || ("(Lnet/minecraft/scoreboard/ScoreObjective;Lnet/minecraft/client/gui/ScaledResolution;)V".equals(desc)
                        && ("func_180475_a".equals(name) || "renderScoreboard".equals(name) || "a".equals(name)))) {
                    return new MethodVisitor(Opcodes.ASM5, mv) {
                        private int rectRole;
                        private int textRole;

                        @Override
                        public void visitCode() {
                            super.visitCode();
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitVarInsn(Opcodes.ALOAD, 2);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeScoreboardBegin",
                                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", false);
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            // Gui.drawRect(IIIII)V: role 0 = line bg, role 1 = header bg, role 2 = divider
                            if (opcode == Opcodes.INVOKESTATIC && "(IIIII)V".equals(mDesc)
                                    && ("a".equals(mName) || "func_73734_a".equals(mName) || "drawRect".equals(mName))) {
                                super.visitIntInsn(Opcodes.BIPUSH, rectRole++);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeScoreboardRect",
                                        "(IIIIII)V", false);
                                return;
                            }
                            // FontRenderer.drawString(String,III)I: role 0 = line text, role 1 = red score, role 2 = header title
                            if (opcode == Opcodes.INVOKEVIRTUAL && "(Ljava/lang/String;III)I".equals(mDesc)
                                    && ("a".equals(mName) || "func_78276_b".equals(mName) || "drawString".equals(mName))) {
                                super.visitIntInsn(Opcodes.BIPUSH, textRole++);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeScoreboardText",
                                        "(Ljava/lang/Object;Ljava/lang/String;IIII)I", false);
                                return;
                            }
                            super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                        }

                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.RETURN) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeScoreboardEnd", "()V", false);
                            }
                            super.visitInsn(opcode);
                        }
                    };
                }
                // renderBossHealth: Notch j()V | SRG func_73828_d()V
                if ("()V".equals(desc) && ("j".equals(name) || "func_73828_d".equals(name) || "renderBossHealth".equals(name))) {
                    return new MethodVisitor(Opcodes.ASM5, mv) {
                        private int barCallIdx;

                        @Override
                        public void visitCode() {
                            super.visitCode();
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeBossbarBegin",
                                    "(Ljava/lang/Object;)V", false);
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            // Gui.drawTexturedModalRect(IIIIII)V: idx 0 = empty bar, idx 1 = vanilla dup, idx 2 = filled bar
                            if (opcode == Opcodes.INVOKEVIRTUAL && "(IIIIII)V".equals(mDesc)
                                    && ("b".equals(mName) || "func_73729_b".equals(mName) || "drawTexturedModalRect".equals(mName))) {
                                super.visitIntInsn(Opcodes.BIPUSH, barCallIdx++);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeBossbarBar",
                                        "(Ljava/lang/Object;IIIIIII)V", false);
                                return;
                            }
                            // FontRenderer.drawStringWithShadow(String,FFI)I
                            if (opcode == Opcodes.INVOKEVIRTUAL && "(Ljava/lang/String;FFI)I".equals(mDesc)
                                    && ("a".equals(mName) || "func_175063_a".equals(mName) || "drawStringWithShadow".equals(mName))) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeBossbarText",
                                        "(Ljava/lang/Object;Ljava/lang/String;FFI)I", false);
                                return;
                            }
                            super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                        }

                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.RETURN) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeBossbarEnd", "()V", false);
                            }
                            super.visitInsn(opcode);
                        }
                    };
                }
            }
            // showCrosshair: Notch b()Z | SRG func_175183_b()Z
            if ("()Z".equals(desc) && ("b".equals(name) || "func_175183_b".equals(name) || "showCrosshair".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.IRETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyShowCrosshair", "(Z)Z", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            return mv;
        }
    }

    private static final class EntityRendererVisitor extends ClassVisitor {
        EntityRendererVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            if ("(FJ)V".equals(desc) && ("a".equals(name) || "func_181560_a".equals(name) || "updateCameraAndRender".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.FLOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onFrameStart", "(F)V", false);
                    }
                };
            }
            if ("(FZ)F".equals(desc) && ("a".equals(name) || "func_78481_a".equals(name) || "getFOVModifier".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.FRETURN) {
                            super.visitVarInsn(Opcodes.ILOAD, 2);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyFov", "(FZ)F", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            if ("(F)V".equals(desc) && ("f".equals(name) || "func_78467_g".equals(name) || "orientCamera".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onOrientCameraPre", "()V", false);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        // Smooth Sneak: interpolate Entity.getEyeHeight() purely for camera placement inside orientCamera
                        if (opcode == Opcodes.INVOKEVIRTUAL && "()F".equals(mDesc)
                                && ("pk".equals(owner) || "net/minecraft/entity/Entity".equals(owner))
                                && ("aS".equals(mName) || "func_70047_e".equals(mName) || "getEyeHeight".equals(mName))) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "resolveCameraEyeHeight",
                                    "(Ljava/lang/Object;)F", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onOrientCameraPost", "()V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            if ("(F)V".equals(desc) && ("d".equals(name) || "func_78482_e".equals(name) || "hurtCameraEffect".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        if (opcode == Opcodes.INVOKESTATIC && "(FFFF)V".equals(mDesc)
                                && ("bfl".equals(owner) || "net/minecraft/client/renderer/GlStateManager".equals(owner))
                                && ("b".equals(mName) || "func_179114_b".equals(mName) || "rotate".equals(mName))) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "hurtCamRotate", "(FFFF)V", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            if ("(IF)V".equals(desc) && ("a".equals(name) || "func_78468_a".equals(name) || "setupFog".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitVarInsn(Opcodes.ILOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onPostSetupFog", "(I)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            return mv;
        }
    }

    private static final class ItemRendererVisitor extends ClassVisitor {
        ItemRendererVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            if ("(F)V".equals(desc) && ("f".equals(name) || "func_78442_d".equals(name) || "renderFireInFirstPerson".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        if (opcode == Opcodes.INVOKESTATIC && "(FFF)V".equals(mDesc)
                                && ("bfl".equals(owner) || "net/minecraft/client/renderer/GlStateManager".equals(owner))
                                && ("b".equals(mName) || "func_179109_b".equals(mName) || "translate".equals(mName))) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "lowFireTranslate", "(FFF)V", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            if ("(F)V".equals(desc) && ("a".equals(name) || "func_78440_a".equals(name) || "renderItemInFirstPerson".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        if ((opcode == Opcodes.INVOKESPECIAL || opcode == Opcodes.INVOKEVIRTUAL)
                                && "(FF)V".equals(mDesc)
                                && ("bfn".equals(owner) || "net/minecraft/client/renderer/ItemRenderer".equals(owner))
                                && ("b".equals(mName) || "func_178096_b".equals(mName) || "transformFirstPersonItem".equals(mName))) {
                            super.visitVarInsn(Opcodes.FLOAD, 4);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "resolveOldAnimSwing", "(FF)F", false);
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            return mv;
        }
    }

    private static final class RenderGlobalVisitor extends ClassVisitor {
        RenderGlobalVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // drawSelectionBox: Notch a(Lwn;Lauh;IF)V | SRG func_72731_b(...)
            if (("a".equals(name) && "(Lwn;Lauh;IF)V".equals(desc))
                    || (("func_72731_b".equals(name) || "drawSelectionBox".equals(name))
                    && "(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/MovingObjectPosition;IF)V".equals(desc))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        if (opcode == Opcodes.INVOKESTATIC
                                && "org/lwjgl/opengl/GL11".equals(owner)
                                && "glLineWidth".equals(mName)
                                && "(F)V".equals(mDesc)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "applyBlockOutline", "(F)V", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            // setupTerrain: Notch a(Lpk;DLbia;IZ)V | SRG func_174970_a(...)
            // Ensures chunk culling & visibility updates follow Freelook camera yaw/pitch even when standing still
            if (("a".equals(name) && "(Lpk;DLbia;IZ)V".equals(desc))
                    || (("func_174970_a".equals(name) || "setupTerrain".equals(name))
                    && "(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V".equals(desc))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onOrientCameraPre", "()V", false);
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onOrientCameraPost", "()V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            return mv;
        }
    }

    private static final class RendererLivingEntityVisitor extends ClassVisitor {
        RendererLivingEntityVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            if (("a".equals(name) && "(Lpr;FZ)Z".equals(desc))
                    || (("func_177092_a".equals(name) || "setBrightness".equals(name))
                    && "(Lnet/minecraft/entity/EntityLivingBase;FZ)Z".equals(desc))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        if (opcode == Opcodes.INVOKESTATIC
                                && "org/lwjgl/opengl/GL11".equals(owner)
                                && "glTexEnv".equals(mName)
                                && "(IILjava/nio/FloatBuffer;)V".equals(mDesc)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "applyHitColorTexEnv", "(IILjava/nio/FloatBuffer;)V", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            return mv;
        }
    }

    private static final class PlayerControllerVisitor extends ClassVisitor {
        PlayerControllerVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            if (("a".equals(name) && "(Lwn;Lpk;)V".equals(desc))
                    || (("func_78764_a".equals(name) || "attackEntity".equals(name))
                    && "(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/entity/Entity;)V".equals(desc))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitVarInsn(Opcodes.ALOAD, 2);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onAttackEntity", "(Ljava/lang/Object;Ljava/lang/Object;)V", false);
                    }
                };
            }
            return mv;
        }
    }

    private static final class WorldVisitor extends ClassVisitor {
        WorldVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            if ("()J".equals(desc) && ("L".equals(name) || "func_72820_D".equals(name) || "getWorldTime".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.LRETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyWorldTime", "(J)J", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            if ("(F)F".equals(desc) && ("j".equals(name) || "func_72867_j".equals(name) || "getRainStrength".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.FRETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyRainStrength", "(F)F", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            if ("(F)F".equals(desc) && ("h".equals(name) || "func_72819_i".equals(name) || "getThunderStrength".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.FRETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyThunderStrength", "(F)F", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            return mv;
        }
    }

    private static final class EntityVisitor extends ClassVisitor {
        EntityVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            if ("(FF)V".equals(desc) && ("c".equals(name) || "func_70082_c".equals(name) || "setAngles".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitVarInsn(Opcodes.FLOAD, 1);
                        super.visitVarInsn(Opcodes.FLOAD, 2);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "consumeFreelookYaw", "(Ljava/lang/Object;FF)F", false);
                        super.visitVarInsn(Opcodes.FSTORE, 1);
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitVarInsn(Opcodes.FLOAD, 2);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "consumeFreelookPitch", "(Ljava/lang/Object;F)F", false);
                        super.visitVarInsn(Opcodes.FSTORE, 2);
                    }
                };
            }
            return mv;
        }
    }

    private static final class AbstractClientPlayerVisitor extends ClassVisitor {
        AbstractClientPlayerVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // getLocationSkin: Notch i()Ljy; | SRG func_110306_p()Lnet/minecraft/util/ResourceLocation;
            if (("i".equals(name) && "()Ljy;".equals(desc))
                    || (("func_110306_p".equals(name) || "getLocationSkin".equals(name))
                    && "()Lnet/minecraft/util/ResourceLocation;".equals(desc))) {
                final String castType = "()Ljy;".equals(desc) ? "jy" : "net/minecraft/util/ResourceLocation";
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.ARETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyPlayerSkin",
                                    "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
                            super.visitTypeInsn(Opcodes.CHECKCAST, castType);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            // getLocationCape: Notch k()Ljy; | SRG func_110303_q()Lnet/minecraft/util/ResourceLocation;
            if (("k".equals(name) && "()Ljy;".equals(desc))
                    || (("func_110303_q".equals(name) || "getLocationCape".equals(name))
                    && "()Lnet/minecraft/util/ResourceLocation;".equals(desc))) {
                final String castType = "()Ljy;".equals(desc) ? "jy" : "net/minecraft/util/ResourceLocation";
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.ARETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyPlayerCape",
                                    "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
                            super.visitTypeInsn(Opcodes.CHECKCAST, castType);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            // getSkinType: Notch l()Ljava/lang/String; | SRG func_175154_l()Ljava/lang/String;
            if ("()Ljava/lang/String;".equals(desc)
                    && ("l".equals(name) || "func_175154_l".equals(name) || "getSkinType".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.ARETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyPlayerSkinType",
                                    "(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/String;", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            // hasPlayerInfo: Notch a()Z | SRG func_152122_n()Z
            if ("()Z".equals(desc)
                    && ("a".equals(name) || "func_152122_n".equals(name) || "hasPlayerInfo".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.IRETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyHasPlayerInfo",
                                    "(ZLjava/lang/Object;)Z", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            return mv;
        }
    }

    private static final class ResourcePackRepoVisitor extends ClassVisitor {
        ResourcePackRepoVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // getResourcePackFiles: Notch h()Ljava/util/List; | SRG func_110614_g()Ljava/util/List;
            if ("()Ljava/util/List;".equals(desc)
                    && ("h".equals(name) || "func_110614_g".equals(name) || "getResourcePackFiles".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.ARETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "expandResourcePackFiles",
                                    "(Ljava/util/List;Ljava/lang/Object;)Ljava/util/List;", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            return mv;
        }
    }

    private static final class RenderManagerVisitor extends ClassVisitor {
        RenderManagerVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // shouldRender: Notch a(Lpk;Lbia;DDD)Z | SRG func_178635_a(...)Z
            if (("(Lpk;Lbia;DDD)Z".equals(desc) && "a".equals(name))
                    || ("(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/renderer/culling/ICamera;DDD)Z".equals(desc)
                    && ("func_178635_a".equals(name) || "shouldRender".equals(name) || "a".equals(name)))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.IRETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "filterEntityRender",
                                    "(ZLjava/lang/Object;)Z", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            // doRenderEntity: Notch a(Lpk;DDDFFZ)Z | SRG func_147939_a(...)Z
            // Allows culling 3D player body behind blocks while still rendering vanilla translucent through-wall nametags.
            if (("(Lpk;DDDFFZ)Z".equals(desc) && "a".equals(name))
                    || ("(Lnet/minecraft/entity/Entity;DDDFFZ)Z".equals(desc)
                    && ("func_147939_a".equals(name) || "doRenderEntity".equals(name) || "a".equals(name)))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        if (opcode == Opcodes.INVOKEVIRTUAL
                                && ("biv".equals(owner) || "net/minecraft/client/renderer/entity/Render".equals(owner))) {
                            if (("(Lpk;DDDFF)V".equals(mDesc) && "a".equals(mName))
                                    || ("(Lnet/minecraft/entity/Entity;DDDFF)V".equals(mDesc)
                                    && ("func_76986_a".equals(mName) || "doRender".equals(mName) || "a".equals(mName)))) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "dispatchEntityDoRender",
                                        "(Ljava/lang/Object;Ljava/lang/Object;DDDFF)V", false);
                                return;
                            }
                            if (("(Lpk;DDDFF)V".equals(mDesc) && "b".equals(mName))
                                    || ("(Lnet/minecraft/entity/Entity;DDDFF)V".equals(mDesc)
                                    && ("func_76979_b".equals(mName) || "doRenderShadowAndFire".equals(mName) || "b".equals(mName)))) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "dispatchEntityPostRender",
                                        "(Ljava/lang/Object;Ljava/lang/Object;DDDFF)V", false);
                                return;
                            }
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            return mv;
        }
    }

    private static final class GuiContainerVisitor extends ClassVisitor {
        GuiContainerVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // mouseClicked: Notch a(III)V | SRG func_73864_a(III)V
            if ("(III)V".equals(desc) && ("a".equals(name) || "func_73864_a".equals(name) || "mouseClicked".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ILOAD, 1);
                            super.visitVarInsn(Opcodes.ILOAD, 2);
                            super.visitVarInsn(Opcodes.ILOAD, 3);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onContainerMouseClicked",
                                    "(Ljava/lang/Object;III)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            return mv;
        }
    }

    private static final class GuiPlayerTabOverlayVisitor extends ClassVisitor {
        GuiPlayerTabOverlayVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // renderPlayerlist: Notch a(ILauo;Lauk;)V | SRG func_175249_a(...)V
            if (("(ILauo;Lauk;)V".equals(desc) && "a".equals(name))
                    || ("(ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreObjective;)V".equals(desc)
                    && ("func_175249_a".equals(name) || "renderPlayerlist".equals(name) || "a".equals(name)))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitIntInsn(int opcode, int operand) {
                        // Ping column width (vanilla 13px) expanded dynamically for numeric ping without overlapping health
                        if (opcode == Opcodes.BIPUSH && operand == 13) {
                            super.visitIntInsn(opcode, operand);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "getTabPingColumnWidth", "(I)I", false);
                            return;
                        }
                        super.visitIntInsn(opcode, operand);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        // Preserve player skin head visibility in multiplayer tab overlay
                        if (opcode == Opcodes.INVOKEVIRTUAL && "()Z".equals(mDesc)
                                && ("ek".equals(owner) || "net/minecraft/network/NetworkManager".equals(owner))
                                && ("f".equals(mName) || "func_179292_f".equals(mName) || "getIsencrypted".equals(mName))) {
                            super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyTabShowHeads", "(Z)Z", false);
                            return;
                        }
                        // Allow local player's custom Pluma skin to appear on their Tab head
                        if (opcode == Opcodes.INVOKEVIRTUAL
                                && ("bdc".equals(owner) || "net/minecraft/client/network/NetworkPlayerInfo".equals(owner))
                                && (("()Ljy;".equals(mDesc) && "g".equals(mName))
                                || ("()Lnet/minecraft/util/ResourceLocation;".equals(mDesc)
                                && ("func_178837_g".equals(mName) || "getLocationSkin".equals(mName) || "g".equals(mName))))) {
                            String castType = "()Ljy;".equals(mDesc) ? "jy" : "net/minecraft/util/ResourceLocation";
                            super.visitInsn(Opcodes.DUP);
                            super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "modifyTabPlayerSkin",
                                    "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
                            super.visitTypeInsn(Opcodes.CHECKCAST, castType);
                            return;
                        }
                        // Replace drawPing with numeric ms + optional bars (exact order: skin > nick > vida > ping)
                        if (opcode == Opcodes.INVOKEVIRTUAL
                                && ("awh".equals(owner) || "net/minecraft/client/gui/GuiPlayerTabOverlay".equals(owner))
                                && (("(IIILbdc;)V".equals(mDesc) && "a".equals(mName))
                                || ("(IIILnet/minecraft/client/network/NetworkPlayerInfo;)V".equals(mDesc)
                                && ("func_175245_a".equals(mName) || "drawPing".equals(mName) || "a".equals(mName))))) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "renderTabPing",
                                    "(Ljava/lang/Object;IIILjava/lang/Object;)V", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            return mv;
        }
    }

    private static final class GuiNewChatVisitor extends ClassVisitor {
        GuiNewChatVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // drawChat: Notch a(I)V | SRG func_146230_a(I)V
            if ("(I)V".equals(desc) && ("a".equals(name) || "func_146230_a".equals(name) || "drawChat".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    private int translateIdx;
                    private int rectIdx;

                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeChatBegin", "(Ljava/lang/Object;)V", false);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        // First GlStateManager.translate(2.0f, 20.0f, 0.0f) controls chat origin Y + smooth slide
                        if (opcode == Opcodes.INVOKESTATIC && "(FFF)V".equals(mDesc)
                                && ("bfl".equals(owner) || "net/minecraft/client/renderer/GlStateManager".equals(owner))
                                && ("b".equals(mName) || "func_179109_b".equals(mName) || "translate".equals(mName))) {
                            if (translateIdx++ == 0) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeChatTranslate", "(FFF)V", false);
                                return;
                            }
                        }
                        // First Gui.drawRect(IIIII)V is chat line background (subsequent two are scrollbar)
                        if (opcode == Opcodes.INVOKESTATIC && "(IIIII)V".equals(mDesc)
                                && ("a".equals(mName) || "func_73734_a".equals(mName) || "drawRect".equals(mName))) {
                            if (rectIdx++ == 0) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeChatRect", "(IIIII)V", false);
                                return;
                            }
                        }
                        // FontRenderer.drawStringWithShadow(String,FFI)I for chat message line
                        if (opcode == Opcodes.INVOKEVIRTUAL && "(Ljava/lang/String;FFI)I".equals(mDesc)
                                && ("a".equals(mName) || "func_175063_a".equals(mName) || "drawStringWithShadow".equals(mName))) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeChatText",
                                    "(Ljava/lang/Object;Ljava/lang/String;FFI)I", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onNativeChatEnd", "()V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            // getChatComponent: Notch a(II)Leu; | SRG func_146236_a(II)Lnet/minecraft/util/IChatComponent;
            if (("(II)Leu;".equals(desc) && "a".equals(name))
                    || ("(II)Lnet/minecraft/util/IChatComponent;".equals(desc)
                    && ("func_146236_a".equals(name) || "getChatComponent".equals(name) || "a".equals(name)))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ILOAD, 2);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "adjustChatMouseY", "(I)I", false);
                        super.visitVarInsn(Opcodes.ISTORE, 2);
                    }
                };
            }
            // setChatLine: Notch a(Leu;IIZ)V | SRG func_146237_a(Lnet/minecraft/util/IChatComponent;IIZ)V
            if (("(Leu;IIZ)V".equals(desc) && "a".equals(name))
                    || ("(Lnet/minecraft/util/IChatComponent;IIZ)V".equals(desc)
                    && ("func_146237_a".equals(name) || "setChatLine".equals(name) || "a".equals(name)))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitIntInsn(int opcode, int operand) {
                        if (opcode == Opcodes.BIPUSH && operand == 100) {
                            super.visitIntInsn(opcode, operand);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "getChatMaxHistory", "(I)I", false);
                            return;
                        }
                        super.visitIntInsn(opcode, operand);
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitVarInsn(Opcodes.ILOAD, 3);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onChatLineAdded",
                                    "(Ljava/lang/Object;Ljava/lang/Object;I)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            // clearChatMessages: Notch a()V | SRG func_146231_a()V
            if ("()V".equals(desc) && ("a".equals(name) || "func_146231_a".equals(name) || "clearChatMessages".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        if (opcode == Opcodes.INVOKEINTERFACE && "java/util/List".equals(owner)
                                && "clear".equals(mName) && "()V".equals(mDesc)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onChatClearList",
                                    "(Ljava/util/List;)V", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            return mv;
        }
    }

    private static final class GuiChatVisitor extends ClassVisitor {
        GuiChatVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // mouseClicked: Notch a(III)V | SRG func_73864_a(III)V
            if ("(III)V".equals(desc) && ("a".equals(name) || "func_73864_a".equals(name) || "mouseClicked".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ILOAD, 1);
                            super.visitVarInsn(Opcodes.ILOAD, 2);
                            super.visitVarInsn(Opcodes.ILOAD, 3);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onChatMouseClicked",
                                    "(Ljava/lang/Object;III)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
            // keyTyped: Notch a(CI)V | SRG func_73869_a(CI)V
            if ("(CI)V".equals(desc) && ("a".equals(name) || "func_73869_a".equals(name) || "keyTyped".equals(name))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        // Intercept GuiTextField.textboxKeyTyped so copy keybind copies hovered message without typing into input box
                        if (opcode == Opcodes.INVOKEVIRTUAL && "(CI)Z".equals(mDesc)
                                && ("avw".equals(owner) || "net/minecraft/client/gui/GuiTextField".equals(owner))
                                && ("a".equals(mName) || "func_146201_a".equals(mName) || "textboxKeyTyped".equals(mName))) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "dispatchChatKeyTyped",
                                    "(Ljava/lang/Object;CI)Z", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            return mv;
        }
    }

    private static final class EffectRendererVisitor extends ClassVisitor {
        EffectRendererVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            // renderParticles: Notch a(Lpk;F)V | SRG func_78874_a(Lnet/minecraft/entity/Entity;F)V
            if (("(Lpk;F)V".equals(desc) && "a".equals(name))
                    || ("(Lnet/minecraft/entity/Entity;F)V".equals(desc)
                    && ("func_78874_a".equals(name) || "renderParticles".equals(name) || "a".equals(name)))) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitVarInsn(Opcodes.FLOAD, 2);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onBeginRenderParticles",
                                "(Ljava/lang/Object;F)V", false);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        // EntityFX.renderParticle: Notch beb.a(Lbfd;Lpk;FFFFFF)V | SRG func_180434_a(...)V
                        if (opcode == Opcodes.INVOKEVIRTUAL
                                && (("(Lbfd;Lpk;FFFFFF)V".equals(mDesc) && "a".equals(mName))
                                || ("(Lnet/minecraft/client/renderer/WorldRenderer;Lnet/minecraft/entity/Entity;FFFFFF)V".equals(mDesc)
                                && ("func_180434_a".equals(mName) || "renderParticle".equals(mName) || "a".equals(mName))))) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "dispatchParticleRender",
                                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;FFFFFF)V", false);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                    }
                };
            }
            return mv;
        }
    }

    private static final class NetworkManagerVisitor extends ClassVisitor {
        NetworkManagerVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
            if ("channelActive".equals(name) && "(Lio/netty/channel/ChannelHandlerContext;)V".equals(desc)) {
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onChannelActive", "(Ljava/lang/Object;)V", false);
                    }
                };
            }
            return mv;
        }
    }

    private static final class HeadHookVisitor extends MethodVisitor {
        private final String hookMethod;

        HeadHookVisitor(MethodVisitor mv, String hookMethod) {
            super(Opcodes.ASM5, mv);
            this.hookMethod = hookMethod;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, hookMethod, "()V", false);
        }
    }

    private static final class ReturnHookVisitor extends MethodVisitor {
        private final String hookMethod;

        ReturnHookVisitor(MethodVisitor mv, String hookMethod) {
            super(Opcodes.ASM5, mv);
            this.hookMethod = hookMethod;
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, hookMethod, "()V", false);
            }
            super.visitInsn(opcode);
        }
    }

    private static final class DisplayGuiVisitor extends MethodVisitor {
        private final String guiScreenInternalName;

        DisplayGuiVisitor(MethodVisitor mv, String guiScreenInternalName) {
            super(Opcodes.ASM5, mv);
            this.guiScreenInternalName = guiScreenInternalName;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "filterGuiScreen", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
            super.visitTypeInsn(Opcodes.CHECKCAST, guiScreenInternalName);
            super.visitVarInsn(Opcodes.ASTORE, 1);
        }
    }
}
