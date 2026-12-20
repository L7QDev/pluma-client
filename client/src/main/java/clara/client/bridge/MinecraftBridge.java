package clara.client.bridge;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Dual-environment (Notch 1.8.9 + Forge 1.8.9 SRG) runtime bridge using cached MethodHandles.
 * Every Notch and SRG symbol is verified against 1.8.9.jar and deobfuscation_data-1.8.9.lzma.
 */
public final class MinecraftBridge {
    private static final MinecraftBridge INSTANCE = new MinecraftBridge();

    private volatile boolean initialized;
    private boolean obfuscated;
    private boolean forgeLoaded;
    private boolean optiFineLoaded;
    private ClassLoader gameLoader;

    private Class<?> mcClass;
    private Class<?> guiScreenClass;
    private Class<?> guiMainMenuClass;
    private Class<?> guiSelectWorldClass;
    private Class<?> guiMultiplayerClass;
    private Class<?> guiOptionsClass;
    private Class<?> guiLanguageClass;
    private Class<?> languageManagerClass;
    private Class<?> bossInterfaceClass;
    private Class<?> playerEntityClass;

    private volatile Object mcInstance;
    private final int[] scaledMetricsBuf = new int[3];
    private final double[] playerPosBuf = new double[3];
    private final double[] playerPrevPosBuf = new double[3];
    private final float[] playerAnglesBuf = new float[4];

    private MethodHandle mhGetMinecraft;
    private MethodHandle mhGetDebugFps;
    private MethodHandle mhDisplayGuiScreen;
    private MethodHandle mhShutdown;
    private MethodHandle mhGetServerData;
    private MethodHandle mhGetNetHandler;
    private MethodHandle mhGetLanguageManager;
    private MethodHandle mhIsUnicode;

    private Field fMcDataDir;
    private Field fDisplayWidth;
    private Field fDisplayHeight;
    private Field fCurrentScreen;
    private Field fThePlayer;
    private Field fTheWorld;
    private Field fGameSettings;
    private Field fFontRenderer;
    private Field fSession;
    private Field fInGameHasFocus;
    private Field fLeftClickCounter;

    // ScaledResolution (avr)
    private Constructor<?> ctorScaledRes;
    private MethodHandle mhScaledWidth;
    private MethodHandle mhScaledHeight;
    private MethodHandle mhScaleFactor;

    // FontRenderer (avn) & Gui (avp)
    private MethodHandle mhDrawStringShadow;
    private MethodHandle mhDrawStringPlain;
    private MethodHandle mhDrawStringFull;
    private MethodHandle mhGetStringWidth;
    private Field fFontHeight;
    private MethodHandle mhGuiDrawRect;
    private MethodHandle mhGuiDrawTexturedModalRect;
    private Field fGuiIcons;
    private MethodHandle mhBindTexture;

    // GameSettings (avh) & KeyBinding (avb)
    private Field fGuiScale;
    private Field fGamma;
    private Field fThirdPersonView;
    private Field fKeyForward;
    private Field fKeyLeft;
    private Field fKeyBack;
    private Field fKeyRight;
    private Field fKeyJump;
    private Field fKeySneak;
    private Field fKeySprint;
    private MethodHandle mhIsKeyDown;
    private MethodHandle mhGetKeyCode;
    private MethodHandle mhSetKeyBindState;

    // Entity / EntityPlayerSP (pk / bew) & AxisAlignedBB (aug)
    private Field fEntityId;
    private Field fEntityBoundingBox;
    private Field fPosX;
    private Field fPosY;
    private Field fPosZ;
    private Field fYaw;
    private Field fPitch;
    private Field fPrevYaw;
    private Field fPrevPitch;
    private Field fBbMinX;
    private Field fBbMinY;
    private Field fBbMinZ;
    private Field fBbMaxX;
    private Field fBbMaxY;
    private Field fBbMaxZ;
    private MethodHandle mhGetEyeHeight;
    private MethodHandle mhSetSprinting;
    private MethodHandle mhIsSprinting;
    private MethodHandle mhGetUniqueId;

    // Session (avm), ServerData (bde), NetHandlerPlayClient (bcy), NetworkPlayerInfo (bdc)
    private MethodHandle mhGetUsername;
    private Field fServerIp;
    private MethodHandle mhGetPlayerInfo;
    private MethodHandle mhGetResponseTime;

    // Extended Lunar-parity bridge fields & handles (optional-safe resolution)
    private Field fPrevPosX;
    private Field fPrevPosY;
    private Field fPrevPosZ;
    private Field fHurtTime;
    private MethodHandle mhGetHealth;
    private MethodHandle mhGetMaxHealth;
    private MethodHandle mhGetActivePotions;
    private MethodHandle mhGetDistanceToEntity;
    private Field fInventory;
    private MethodHandle mhGetFoodStats;
    private Field fMainInventory;
    private Field fArmorInventory;
    private MethodHandle mhGetCurrentItem;
    private Field fFoodLevel;
    private Field fFoodSaturation;
    private Field fStackSize;
    private MethodHandle mhStackGetItem;
    private MethodHandle mhStackIsDamageable;
    private MethodHandle mhStackGetDamage;
    private MethodHandle mhStackGetMaxDamage;
    private MethodHandle mhStackDisplayName;
    private MethodHandle mhItemGetId;
    private MethodHandle mhGetRenderItem;
    private MethodHandle mhRenderItemGui;
    private MethodHandle mhRenderItemOverlay;
    private MethodHandle mhGetWorldTime;
    private MethodHandle mhGetResourcePackRepo;
    private MethodHandle mhGetRepoEntries;
    private MethodHandle mhEntryPackName;
    private MethodHandle mhSendChatMessage;
    private MethodHandle mhPotionId;
    private MethodHandle mhPotionDuration;
    private MethodHandle mhPotionAmplifier;
    private MethodHandle mhPotionName;
    private MethodHandle mhPotionDurationStr;
    private MethodHandle mhPotionLiquidColor;
    private Field fPotionTypes;
    private MethodHandle mhI18nFormat;
    private Field fFovSetting;
    private Field fLimitFramerate;
    private MethodHandle mhGlColor4f;
    private MethodHandle mhGlEnableBlend;
    private MethodHandle mhGlDisableBlend;
    private MethodHandle mhGlTryBlendFuncSep;
    private MethodHandle mhGetTextureManager;
    private Constructor<?> ctorDynamicTexture;
    private MethodHandle mhGetDynamicTexLoc;
    private MethodHandle mhDeleteTexture;

    // World/Chunk/Block/Particle handles for Entity & Particle Culling
    private Field fLoadedEntityList;
    private MethodHandle mhGetChunkFromCoords;
    private MethodHandle mhChunkIsEmpty;
    private Field fChunkStorageArrays;
    private Field fStorageData;
    private MethodHandle mhBlockById;
    private MethodHandle mhBlockIsOpaque;
    private MethodHandle mhBlockIsFullCube;
    private MethodHandle mhParticleRender;
    private MethodHandle mhIsEntitySneaking;
    private MethodHandle mhAlwaysRenderNameTag;
    private MethodHandle mhRenderDoRender;
    private MethodHandle mhRenderPostRender;
    private MethodHandle mhRenderName;

    // GuiContainer MouseBindFix & mouse-bound vanilla keybind handles
    private Field fKeyInventory;
    private Field fKeyDrop;
    private Field fKeyPickBlock;
    private Field fKeyTogglePerspective;
    private Field fKeySmoothCamera;
    private Field fKeyFullscreen;
    private Field fSmoothCamera;
    private MethodHandle mhKeyIsPressed;
    private Field fEntityRenderer;
    private Field fRenderGlobal;
    private MethodHandle mhGetRenderViewEntity;
    private MethodHandle mhToggleFullscreen;
    private MethodHandle mhLoadEntityShader;
    private MethodHandle mhSetDisplayListEntitiesDirty;
    private Field fPlayerCapabilities;
    private Field fIsCreativeMode;
    private MethodHandle mhCloseScreen;
    private Field fContainerTheSlot;
    private MethodHandle mhGetSlotAtPosition;
    private MethodHandle mhCheckHotbarKeys;
    private MethodHandle mhHandleMouseClick;
    private MethodHandle mhSlotHasStack;
    private Field fSlotNumber;
    private MethodHandle mhIsCtrlKeyDown;

    // Bossbar, Scoreboard, and ResourcePackRepository handles
    private Field fBossHealthScale;
    private Field fBossStatusBarTime;
    private Field fBossName;
    private MethodHandle mhObjGetScoreboard;
    private MethodHandle mhObjGetDisplayName;
    private MethodHandle mhBoardGetSortedScores;
    private MethodHandle mhBoardGetPlayersTeam;
    private MethodHandle mhScoreGetPlayerName;
    private MethodHandle mhScoreGetPoints;
    private MethodHandle mhTeamFormatPlayerName;
    private Method mVanillaRenderScoreboard;
    private Field fRepoDirResourcepacks;

    // Native Chat (avt/awv/ava/eu/avw) & Tab List (awh/bdc) handles
    private Field fIngameGui;
    private MethodHandle mhGetChatGui;
    private Field fChatLines;
    private Field fChatDrawnLines;
    private Field fChatScrollPos;
    private MethodHandle mhChatIsOpen;
    private MethodHandle mhChatGetWidth;
    private MethodHandle mhChatGetScale;
    private MethodHandle mhChatGetLineCount;
    private MethodHandle mhChatLineComponent;
    private MethodHandle mhChatLineUpdateCounter;
    private MethodHandle mhChatLineId;
    private MethodHandle mhCompUnformatted;
    private MethodHandle mhCompFormatted;
    private MethodHandle mhTextFieldKeyTyped;
    private MethodHandle mhSetClipboardString;
    private MethodHandle mhGlTranslatef;
    private Method mVanillaTabDrawPing;
    private MethodHandle mhPlayerInfoProfile;
    private MethodHandle mhGameProfileId;
    private MethodHandle mhGameProfileName;

    public static final class ScoreLine {
        public final String text;
        public final int score;

        public ScoreLine(String text, int score) {
            this.text = text;
            this.score = score;
        }
    }

    public static final class ScoreboardSnapshot {
        public final String title;
        public final List<ScoreLine> lines;

        public ScoreboardSnapshot(String title, List<ScoreLine> lines) {
            this.title = title;
            this.lines = lines;
        }
    }

    public static final class PotionInfo {
        public final int id;
        public final String name;
        public final int amplifier;
        public final int durationTicks;
        public final String durationText;
        public final int color;

        public PotionInfo(int id, String name, int amplifier, int durationTicks, String durationText, int color) {
            this.id = id;
            this.name = name;
            this.amplifier = amplifier;
            this.durationTicks = durationTicks;
            this.durationText = durationText;
            this.color = color;
        }
    }

    private MinecraftBridge() {
    }

    public static MinecraftBridge get() {
        return INSTANCE;
    }

    public synchronized void init() {
        if (initialized) {
            return;
        }
        try {
            gameLoader = Thread.currentThread().getContextClassLoader();
            if (gameLoader == null) {
                gameLoader = MinecraftBridge.class.getClassLoader();
            }
            try {
                mcClass = Class.forName("ave", false, gameLoader);
                obfuscated = true;
            } catch (ClassNotFoundException e) {
                mcClass = Class.forName("net.minecraft.client.Minecraft", false, gameLoader);
                obfuscated = false;
            }
            forgeLoaded = classExists("net.minecraftforge.fml.common.Loader");
            optiFineLoaded = classExists("optifine.OptiFineTweaker") || classExists("Config");

            MethodHandles.Lookup lookup = MethodHandles.publicLookup();

            guiScreenClass = loadClass("axu", "net.minecraft.client.gui.GuiScreen");
            guiMainMenuClass = loadClass("aya", "net.minecraft.client.gui.GuiMainMenu");
            guiSelectWorldClass = loadClass("axv", "net.minecraft.client.gui.GuiSelectWorld");
            guiMultiplayerClass = loadClass("azh", "net.minecraft.client.gui.GuiMultiplayer");
            guiOptionsClass = loadClass("axn", "net.minecraft.client.gui.GuiOptions");
            guiLanguageClass = loadClass("axl", "net.minecraft.client.gui.GuiLanguage");
            languageManagerClass = loadClass("bns", "net.minecraft.client.resources.LanguageManager");
            Class<?> scaledResClass = loadClass("avr", "net.minecraft.client.gui.ScaledResolution");
            Class<?> fontClass = loadClass("avn", "net.minecraft.client.gui.FontRenderer");
            Class<?> settingsClass = loadClass("avh", "net.minecraft.client.settings.GameSettings");
            Class<?> keyBindClass = loadClass("avb", "net.minecraft.client.settings.KeyBinding");
            Class<?> entityClass = loadClass("pk", "net.minecraft.entity.Entity");
            Class<?> sessionClass = loadClass("avm", "net.minecraft.util.Session");
            Class<?> serverDataClass = loadClass("bde", "net.minecraft.client.multiplayer.ServerData");
            Class<?> netHandlerClass = loadClass("bcy", "net.minecraft.client.network.NetHandlerPlayClient");
            Class<?> playerInfoClass = loadClass("bdc", "net.minecraft.client.network.NetworkPlayerInfo");

            mhGetMinecraft = unreflectMethod(lookup, mcClass, "A", "func_71410_x", "getMinecraft");
            mhGetDebugFps = unreflectMethod(lookup, mcClass, "ai", "func_175610_ah", "getDebugFPS");
            mhDisplayGuiScreen = unreflectMethodParams(lookup, mcClass, new Class<?>[]{guiScreenClass}, "a", "func_147108_a", "displayGuiScreen");
            mhShutdown = unreflectMethod(lookup, mcClass, "m", "func_71400_g", "shutdown");
            mhGetServerData = unreflectMethod(lookup, mcClass, "D", "func_147104_D", "getCurrentServerData");
            mhGetNetHandler = unreflectMethod(lookup, mcClass, "u", "func_147114_u", "getNetHandler");
            mhGetLanguageManager = unreflectMethod(lookup, mcClass, "S", "func_135016_M", "getLanguageManager");
            mhIsUnicode = unreflectOpt(lookup, mcClass, new Class<?>[0], "d", "func_152349_b", "isUnicode");

            try {
                mcInstance = mhGetMinecraft.invoke();
            } catch (Throwable ignored) {
            }

            fMcDataDir = findField(mcClass, "v", "field_71412_D", "mcDataDir");
            fDisplayWidth = findField(mcClass, "d", "field_71443_c", "displayWidth");
            fDisplayHeight = findField(mcClass, "e", "field_71440_d", "displayHeight");
            fCurrentScreen = findField(mcClass, "m", "field_71462_r", "currentScreen");
            fThePlayer = findField(mcClass, "h", "field_71439_g", "thePlayer");
            fTheWorld = findField(mcClass, "f", "field_71441_e", "theWorld");
            fGameSettings = findField(mcClass, "t", "field_71474_y", "gameSettings");
            fFontRenderer = findField(mcClass, "k", "field_71466_p", "fontRendererObj");
            fSession = findField(mcClass, "ae", "field_71449_j", "session");
            fInGameHasFocus = findField(mcClass, "w", "field_71415_G", "inGameHasFocus");
            fLeftClickCounter = findField(mcClass, "ag", "field_71429_W", "leftClickCounter");

            ctorScaledRes = scaledResClass.getConstructor(mcClass);
            mhScaledWidth = unreflectMethod(lookup, scaledResClass, "a", "func_78326_a", "getScaledWidth");
            mhScaledHeight = unreflectMethod(lookup, scaledResClass, "b", "func_78328_b", "getScaledHeight");
            mhScaleFactor = unreflectMethod(lookup, scaledResClass, "e", "func_78325_e", "getScaleFactor");

            mhDrawStringShadow = unreflectMethodParams(lookup, fontClass,
                    new Class<?>[]{String.class, float.class, float.class, int.class},
                    "a", "func_175063_a", "drawStringWithShadow");
            mhDrawStringPlain = unreflectMethodParams(lookup, fontClass,
                    new Class<?>[]{String.class, int.class, int.class, int.class},
                    "a", "func_78276_b", "drawString");
            mhDrawStringFull = unreflectOpt(lookup, fontClass,
                    new Class<?>[]{String.class, float.class, float.class, int.class, boolean.class},
                    "a", "func_175065_a", "drawString");
            mhGetStringWidth = unreflectMethodParams(lookup, fontClass,
                    new Class<?>[]{String.class}, "a", "func_78256_a", "getStringWidth");
            fFontHeight = findFieldOpt(fontClass, "a", "field_78288_b", "FONT_HEIGHT");

            Class<?> guiClass = loadClass("avp", "net.minecraft.client.gui.Gui");
            mhGuiDrawRect = unreflectOpt(lookup, guiClass,
                    new Class<?>[]{int.class, int.class, int.class, int.class, int.class},
                    "a", "func_73734_a", "drawRect");
            mhGuiDrawTexturedModalRect = unreflectOpt(lookup, guiClass,
                    new Class<?>[]{int.class, int.class, int.class, int.class, int.class, int.class},
                    "b", "func_73729_b", "drawTexturedModalRect");
            fGuiIcons = findFieldOpt(guiClass, "d", "field_110324_m", "icons");

            fGuiScale = findFieldOpt(settingsClass, "aL", "field_74335_Z", "guiScale");
            fGamma = findField(settingsClass, "aJ", "field_74333_Y", "gammaSetting");
            fThirdPersonView = findField(settingsClass, "aB", "field_74320_O", "thirdPersonView");
            fKeyForward = findField(settingsClass, "Y", "field_74351_w", "keyBindForward");
            fKeyLeft = findField(settingsClass, "Z", "field_74370_x", "keyBindLeft");
            fKeyBack = findField(settingsClass, "aa", "field_74368_y", "keyBindBack");
            fKeyRight = findField(settingsClass, "ab", "field_74366_z", "keyBindRight");
            fKeyJump = findField(settingsClass, "ac", "field_74314_A", "keyBindJump");
            fKeySneak = findField(settingsClass, "ad", "field_74311_E", "keyBindSneak");
            fKeySprint = findField(settingsClass, "ae", "field_151444_V", "keyBindSprint");

            mhIsKeyDown = unreflectMethod(lookup, keyBindClass, "d", "func_151470_d", "isKeyDown");
            mhGetKeyCode = unreflectMethod(lookup, keyBindClass, "i", "func_151463_i", "getKeyCode");
            mhSetKeyBindState = unreflectMethodParams(lookup, keyBindClass,
                    new Class<?>[]{int.class, boolean.class}, "a", "func_74510_a", "setKeyBindState");

            fEntityId = findFieldOpt(entityClass, "c", "field_145783_c", "entityId");
            fEntityBoundingBox = findFieldOpt(entityClass, "f", "field_70121_D", "boundingBox");
            fPosX = findField(entityClass, "s", "field_70165_t", "posX");
            fPosY = findField(entityClass, "t", "field_70163_u", "posY");
            fPosZ = findField(entityClass, "u", "field_70161_v", "posZ");
            fYaw = findField(entityClass, "y", "field_70177_z", "rotationYaw");
            fPitch = findField(entityClass, "z", "field_70125_A", "rotationPitch");
            fPrevYaw = findField(entityClass, "A", "field_70126_B", "prevRotationYaw");
            fPrevPitch = findField(entityClass, "B", "field_70127_C", "prevRotationPitch");
            mhGetEyeHeight = unreflectOpt(lookup, entityClass, new Class<?>[0], "aS", "func_70047_e", "getEyeHeight");

            Class<?> aabbClass = loadClass("aug", "net.minecraft.util.AxisAlignedBB");
            fBbMinX = findFieldOpt(aabbClass, "a", "field_72340_a", "minX");
            fBbMinY = findFieldOpt(aabbClass, "b", "field_72338_b", "minY");
            fBbMinZ = findFieldOpt(aabbClass, "c", "field_72339_c", "minZ");
            fBbMaxX = findFieldOpt(aabbClass, "d", "field_72336_d", "maxX");
            fBbMaxY = findFieldOpt(aabbClass, "e", "field_72337_e", "maxY");
            fBbMaxZ = findFieldOpt(aabbClass, "f", "field_72334_f", "maxZ");
            try {
                bossInterfaceClass = loadClass("uc", "net.minecraft.entity.boss.IBossDisplayData");
            } catch (Throwable ignored) {
            }

            mhSetSprinting = unreflectMethodParams(lookup, entityClass,
                    new Class<?>[]{boolean.class}, "d", "func_70031_b", "setSprinting");
            mhIsSprinting = unreflectMethod(lookup, entityClass, "aw", "func_70051_ag", "isSprinting");
            mhGetUniqueId = unreflectMethod(lookup, entityClass, "aK", "func_110124_au", "getUniqueID");

            mhGetUsername = unreflectMethod(lookup, sessionClass, "c", "func_111285_a", "getUsername");
            fServerIp = findField(serverDataClass, "b", "field_78845_b", "serverIP");
            mhGetPlayerInfo = unreflectMethodParams(lookup, netHandlerClass,
                    new Class<?>[]{UUID.class}, "a", "func_175102_a", "getPlayerInfo");
            mhGetResponseTime = unreflectMethod(lookup, playerInfoClass, "c", "func_178853_c", "getResponseTime");

            initExtendedHandles(lookup, entityClass, settingsClass, fontClass);

            initialized = true;
        } catch (Throwable t) {
            throw new RuntimeException("Falha ao inicializar MinecraftBridge 1.8.9", t);
        }
    }

    private void initExtendedHandles(MethodHandles.Lookup lookup, Class<?> entityClass,
                                     Class<?> settingsClass, Class<?> fontClass) {
        try {
            Class<?> livingClass = loadClass("pr", "net.minecraft.entity.EntityLivingBase");
            Class<?> playerClass = loadClass("wn", "net.minecraft.entity.player.EntityPlayer");
            playerEntityClass = playerClass;
            Class<?> playerSpClass = loadClass("bew", "net.minecraft.client.entity.EntityPlayerSP");
            Class<?> invClass = loadClass("wm", "net.minecraft.entity.player.InventoryPlayer");
            Class<?> foodClass = loadClass("xg", "net.minecraft.util.FoodStats");
            Class<?> stackClass = loadClass("zx", "net.minecraft.item.ItemStack");
            Class<?> itemClass = loadClass("zw", "net.minecraft.item.Item");
            Class<?> renderItemClass = loadClass("bjh", "net.minecraft.client.renderer.entity.RenderItem");
            Class<?> worldClass = loadClass("adm", "net.minecraft.world.World");
            Class<?> packRepoClass = loadClass("bnm", "net.minecraft.client.resources.ResourcePackRepository");
            Class<?> packEntryClass = loadClass("bnm$a", "net.minecraft.client.resources.ResourcePackRepository$Entry");
            Class<?> potionEffClass = loadClass("pf", "net.minecraft.potion.PotionEffect");
            Class<?> potionClass = loadClass("pe", "net.minecraft.potion.Potion");
            Class<?> i18nClass = loadClass("bnq", "net.minecraft.client.resources.I18n");
            Class<?> glStateClass = loadClass("bfl", "net.minecraft.client.renderer.GlStateManager");

            fPrevPosX = findFieldOpt(entityClass, "p", "field_70169_q", "prevPosX");
            fPrevPosY = findFieldOpt(entityClass, "q", "field_70167_r", "prevPosY");
            fPrevPosZ = findFieldOpt(entityClass, "r", "field_70166_s", "prevPosZ");
            mhGetDistanceToEntity = unreflectOpt(lookup, entityClass, new Class<?>[]{entityClass}, "g", "func_70032_d", "getDistanceToEntity");

            fHurtTime = findFieldOpt(livingClass, "au", "field_70737_aN", "hurtTime");
            mhGetHealth = unreflectOpt(lookup, livingClass, new Class<?>[0], "bn", "func_110143_aJ", "getHealth");
            mhGetMaxHealth = unreflectOpt(lookup, livingClass, new Class<?>[0], "bu", "func_110138_aP", "getMaxHealth");
            mhGetActivePotions = unreflectOpt(lookup, livingClass, new Class<?>[0], "bl", "func_70651_bq", "getActivePotionEffects");

            fInventory = findFieldOpt(playerClass, "bi", "field_71071_by", "inventory");
            mhGetFoodStats = unreflectOpt(lookup, playerClass, new Class<?>[0], "cl", "func_71024_bL", "getFoodStats");
            mhSendChatMessage = unreflectOpt(lookup, playerSpClass, new Class<?>[]{String.class}, "e", "func_71165_d", "sendChatMessage");

            fMainInventory = findFieldOpt(invClass, "a", "field_70462_a", "mainInventory");
            fArmorInventory = findFieldOpt(invClass, "b", "field_70460_b", "armorInventory");
            mhGetCurrentItem = unreflectOpt(lookup, invClass, new Class<?>[0], "h", "func_70448_g", "getCurrentItem");

            fFoodLevel = findFieldOpt(foodClass, "a", "field_75127_a", "foodLevel");
            fFoodSaturation = findFieldOpt(foodClass, "b", "field_75125_b", "foodSaturationLevel");

            fStackSize = findFieldOpt(stackClass, "b", "field_77994_a", "stackSize");
            mhStackGetItem = unreflectOpt(lookup, stackClass, new Class<?>[0], "b", "func_77973_b", "getItem");
            mhStackIsDamageable = unreflectOpt(lookup, stackClass, new Class<?>[0], "e", "func_77984_f", "isItemStackDamageable");
            mhStackGetDamage = unreflectOpt(lookup, stackClass, new Class<?>[0], "i", "func_77960_j", "getItemDamage");
            mhStackGetMaxDamage = unreflectOpt(lookup, stackClass, new Class<?>[0], "j", "func_77958_k", "getMaxDamage");
            mhStackDisplayName = unreflectOpt(lookup, stackClass, new Class<?>[0], "q", "func_82833_r", "getDisplayName");
            mhItemGetId = unreflectOpt(lookup, itemClass, new Class<?>[]{itemClass}, "b", "func_150891_b", "getIdFromItem");

            mhGetRenderItem = unreflectOpt(lookup, mcClass, new Class<?>[0], "ag", "func_175599_af", "getRenderItem");
            mhRenderItemGui = unreflectOpt(lookup, renderItemClass, new Class<?>[]{stackClass, int.class, int.class}, "b", "func_180450_b", "renderItemAndEffectIntoGUI");
            mhRenderItemOverlay = unreflectOpt(lookup, renderItemClass, new Class<?>[]{fontClass, stackClass, int.class, int.class}, "a", "func_175030_a", "renderItemOverlays");

            mhGetWorldTime = unreflectOpt(lookup, worldClass, new Class<?>[0], "L", "func_72820_D", "getWorldTime");
            mhGetResourcePackRepo = unreflectOpt(lookup, mcClass, new Class<?>[0], "R", "func_110438_M", "getResourcePackRepository");
            mhGetRepoEntries = unreflectOpt(lookup, packRepoClass, new Class<?>[0], "c", "func_110613_c", "getRepositoryEntries");
            mhEntryPackName = unreflectOpt(lookup, packEntryClass, new Class<?>[0], "d", "func_110515_d", "getResourcePackName");

            mhPotionId = unreflectOpt(lookup, potionEffClass, new Class<?>[0], "a", "func_76456_a", "getPotionID");
            mhPotionDuration = unreflectOpt(lookup, potionEffClass, new Class<?>[0], "b", "func_76459_b", "getDuration");
            mhPotionAmplifier = unreflectOpt(lookup, potionEffClass, new Class<?>[0], "c", "func_76458_c", "getAmplifier");
            mhPotionName = unreflectOpt(lookup, potionEffClass, new Class<?>[0], "g", "func_76453_d", "getEffectName");
            fPotionTypes = findFieldOpt(potionClass, "a", "field_76425_a", "potionTypes");
            mhPotionDurationStr = unreflectOpt(lookup, potionClass, new Class<?>[]{potionEffClass}, "a", "func_76389_a", "getDurationString");
            mhPotionLiquidColor = unreflectOpt(lookup, potionClass, new Class<?>[0], "k", "func_76401_j", "getLiquidColor");
            mhI18nFormat = unreflectOpt(lookup, i18nClass, new Class<?>[]{String.class, Object[].class}, "a", "func_135052_a", "format");

            fFovSetting = findFieldOpt(settingsClass, "aI", "field_74334_X", "fovSetting");
            fLimitFramerate = findFieldOpt(settingsClass, "g", "field_74350_i", "limitFramerate");
            mhGlColor4f = unreflectOpt(lookup, glStateClass, new Class<?>[]{float.class, float.class, float.class, float.class},
                    "c", "func_179131_c", "color");
            mhGlEnableBlend = unreflectOpt(lookup, glStateClass, new Class<?>[0],
                    "l", "func_179147_l", "enableBlend");
            mhGlDisableBlend = unreflectOpt(lookup, glStateClass, new Class<?>[0],
                    "k", "func_179084_k", "disableBlend");
            mhGlTryBlendFuncSep = unreflectOpt(lookup, glStateClass, new Class<?>[]{int.class, int.class, int.class, int.class},
                    "a", "func_179120_a", "tryBlendFuncSeparate");

            Class<?> texMgrClass = loadClass("bmj", "net.minecraft.client.renderer.texture.TextureManager");
            Class<?> dynTexClass = loadClass("blz", "net.minecraft.client.renderer.texture.DynamicTexture");
            Class<?> resLocClass = loadClass("jy", "net.minecraft.util.ResourceLocation");
            mhGetTextureManager = unreflectOpt(lookup, mcClass, new Class<?>[0], "P", "func_110434_K", "getTextureManager");
            mhBindTexture = unreflectOpt(lookup, texMgrClass, new Class<?>[]{resLocClass}, "a", "func_110577_a", "bindTexture");
            ctorDynamicTexture = dynTexClass.getConstructor(BufferedImage.class);
            mhGetDynamicTexLoc = unreflectOpt(lookup, texMgrClass, new Class<?>[]{String.class, dynTexClass},
                    "a", "func_110578_a", "getDynamicTextureLocation");
            mhDeleteTexture = unreflectOpt(lookup, texMgrClass, new Class<?>[]{resLocClass},
                    "c", "func_147645_c", "deleteTexture");

            // Fast World / Chunk / ExtendedBlockStorage / Block / EntityFX handles for culling
            Class<?> chunkClass = loadClass("amy", "net.minecraft.world.chunk.Chunk");
            Class<?> storageClass = loadClass("amz", "net.minecraft.world.chunk.storage.ExtendedBlockStorage");
            Class<?> blockClass = loadClass("afh", "net.minecraft.block.Block");
            Class<?> entityFxClass = loadClass("beb", "net.minecraft.client.particle.EntityFX");
            Class<?> worldRendererClass = loadClass("bfd", "net.minecraft.client.renderer.WorldRenderer");
            fLoadedEntityList = findFieldOpt(worldClass, "f", "field_72996_f", "loadedEntityList");
            mhGetChunkFromCoords = unreflectOpt(lookup, worldClass, new Class<?>[]{int.class, int.class},
                    "a", "func_72964_e", "getChunkFromChunkCoords");
            mhChunkIsEmpty = unreflectOpt(lookup, chunkClass, new Class<?>[0],
                    "f", "func_76621_g", "isEmpty");
            fChunkStorageArrays = findFieldOpt(chunkClass, "d", "field_76652_q", "storageArrays");
            fStorageData = findFieldOpt(storageClass, "d", "field_177488_d", "data");
            mhBlockById = unreflectOpt(lookup, blockClass, new Class<?>[]{int.class},
                    "c", "func_149729_e", "getBlockById");
            mhBlockIsOpaque = unreflectOpt(lookup, blockClass, new Class<?>[0],
                    "c", "func_149662_c", "isOpaqueCube");
            mhBlockIsFullCube = unreflectOpt(lookup, blockClass, new Class<?>[0],
                    "d", "func_149686_d", "isFullCube");
            mhParticleRender = unreflectOpt(lookup, entityFxClass,
                    new Class<?>[]{worldRendererClass, entityClass, float.class, float.class, float.class, float.class, float.class, float.class},
                    "a", "func_180434_a", "renderParticle");

            // Entity nametag & Render dispatch handles (preserves through-wall player nametags while culling 3D bodies)
            Class<?> renderClass = loadClass("biv", "net.minecraft.client.renderer.entity.Render");
            mhIsEntitySneaking = unreflectOpt(lookup, entityClass, new Class<?>[0], "av", "func_70093_af", "isSneaking");
            mhAlwaysRenderNameTag = unreflectOpt(lookup, entityClass, new Class<?>[0], "aN", "func_174833_aM", "getAlwaysRenderNameTagForRender");
            mhRenderDoRender = unreflectOpt(lookup, renderClass,
                    new Class<?>[]{entityClass, double.class, double.class, double.class, float.class, float.class},
                    "a", "func_76986_a", "doRender");
            mhRenderPostRender = unreflectOpt(lookup, renderClass,
                    new Class<?>[]{entityClass, double.class, double.class, double.class, float.class, float.class},
                    "b", "func_76979_b", "doRenderShadowAndFire");
            mhRenderName = unreflectOpt(lookup, renderClass,
                    new Class<?>[]{entityClass, double.class, double.class, double.class},
                    "a", "func_177067_a", "renderName");

            // GuiContainer MouseBindFix & vanilla mouse-bound action handles
            Class<?> keyBindCls = loadClass("avb", "net.minecraft.client.settings.KeyBinding");
            Class<?> entityRendererCls = loadClass("bfk", "net.minecraft.client.renderer.EntityRenderer");
            Class<?> renderGlobalCls = loadClass("bfr", "net.minecraft.client.renderer.RenderGlobal");
            Class<?> capCls = loadClass("wl", "net.minecraft.entity.player.PlayerCapabilities");
            Class<?> containerCls = loadClass("ayl", "net.minecraft.client.gui.inventory.GuiContainer");
            Class<?> slotCls = loadClass("yg", "net.minecraft.inventory.Slot");
            fKeyInventory = findFieldOpt(settingsClass, "af", "field_151445_Q", "keyBindInventory");
            fKeyDrop = findFieldOpt(settingsClass, "ah", "field_74316_C", "keyBindDrop");
            fKeyPickBlock = findFieldOpt(settingsClass, "aj", "field_74322_I", "keyBindPickBlock");
            fKeyTogglePerspective = findFieldOpt(settingsClass, "ao", "field_151457_aa", "keyBindTogglePerspective");
            fKeySmoothCamera = findFieldOpt(settingsClass, "ap", "field_151458_ab", "keyBindSmoothCamera");
            fKeyFullscreen = findFieldOpt(settingsClass, "aq", "field_152395_am", "keyBindFullscreen");
            fSmoothCamera = findFieldOpt(settingsClass, "aG", "field_74326_T", "smoothCamera");
            mhKeyIsPressed = unreflectOpt(lookup, keyBindCls, new Class<?>[0], "f", "func_151468_f", "isPressed");
            fEntityRenderer = findFieldOpt(mcClass, "o", "field_71460_t", "entityRenderer");
            fRenderGlobal = findFieldOpt(mcClass, "g", "field_71438_f", "renderGlobal");
            mhGetRenderViewEntity = unreflectOpt(lookup, mcClass, new Class<?>[0], "ac", "func_175606_aa", "getRenderViewEntity");
            mhToggleFullscreen = unreflectOpt(lookup, mcClass, new Class<?>[0], "q", "func_71352_k", "toggleFullscreen");
            mhLoadEntityShader = unreflectOpt(lookup, entityRendererCls, new Class<?>[]{entityClass}, "a", "func_175066_a", "loadEntityShader");
            mhSetDisplayListEntitiesDirty = unreflectOpt(lookup, renderGlobalCls, new Class<?>[0], "m", "func_174979_m", "setDisplayListEntitiesDirty");
            fPlayerCapabilities = findFieldOpt(playerClass, "bA", "field_71075_bZ", "capabilities");
            fIsCreativeMode = findFieldOpt(capCls, "d", "field_75098_d", "isCreativeMode");
            mhCloseScreen = unreflectOpt(lookup, playerSpClass, new Class<?>[0], "n", "func_71053_j", "closeScreen");
            fContainerTheSlot = findFieldOpt(containerCls, "u", "field_147006_u", "theSlot");
            mhGetSlotAtPosition = unreflectOpt(lookup, containerCls, new Class<?>[]{int.class, int.class}, "c", "func_146975_c", "getSlotAtPosition");
            mhCheckHotbarKeys = unreflectOpt(lookup, containerCls, new Class<?>[]{int.class}, "b", "func_146983_a", "checkHotbarKeys");
            mhHandleMouseClick = unreflectOpt(lookup, containerCls, new Class<?>[]{slotCls, int.class, int.class, int.class}, "a", "func_146984_a", "handleMouseClick");
            mhSlotHasStack = unreflectOpt(lookup, slotCls, new Class<?>[0], "e", "func_75216_d", "getHasStack");
            fSlotNumber = findFieldOpt(slotCls, "e", "field_75222_d", "slotNumber");
            mhIsCtrlKeyDown = unreflectOpt(lookup, guiScreenClass, new Class<?>[0], "q", "func_146271_m", "isCtrlKeyDown");

            // BossStatus (bfc)
            Class<?> bossClass = loadClass("bfc", "net.minecraft.entity.boss.BossStatus");
            fBossHealthScale = findFieldOpt(bossClass, "a", "field_82828_a", "healthScale");
            fBossStatusBarTime = findFieldOpt(bossClass, "b", "field_82826_b", "statusBarTime");
            fBossName = findFieldOpt(bossClass, "c", "field_82827_c", "bossName");

            // Scoreboard (auk, auo, aum, aul, auq) + GuiIngame.renderScoreboard (avo.a)
            Class<?> scoreObjClass = loadClass("auk", "net.minecraft.scoreboard.ScoreObjective");
            Class<?> scoreboardClass = loadClass("auo", "net.minecraft.scoreboard.Scoreboard");
            Class<?> scoreClass = loadClass("aum", "net.minecraft.scoreboard.Score");
            Class<?> scoreTeamClass = loadClass("aul", "net.minecraft.scoreboard.ScorePlayerTeam");
            Class<?> teamBaseClass = loadClass("auq", "net.minecraft.scoreboard.Team");
            Class<?> guiIngameClass = loadClass("avo", "net.minecraft.client.gui.GuiIngame");
            Class<?> scaledResClass = loadClass("avr", "net.minecraft.client.gui.ScaledResolution");

            mhObjGetScoreboard = unreflectOpt(lookup, scoreObjClass, new Class<?>[0], "a", "func_96682_a", "getScoreboard");
            mhObjGetDisplayName = unreflectOpt(lookup, scoreObjClass, new Class<?>[0], "d", "func_96678_d", "getDisplayName");
            mhBoardGetSortedScores = unreflectOpt(lookup, scoreboardClass, new Class<?>[]{scoreObjClass}, "i", "func_96534_i", "getSortedScores");
            mhBoardGetPlayersTeam = unreflectOpt(lookup, scoreboardClass, new Class<?>[]{String.class}, "h", "func_96509_i", "getPlayersTeam");
            mhScoreGetPlayerName = unreflectOpt(lookup, scoreClass, new Class<?>[0], "e", "func_96653_e", "getPlayerName");
            mhScoreGetPoints = unreflectOpt(lookup, scoreClass, new Class<?>[0], "c", "func_96652_c", "getScorePoints");
            mhTeamFormatPlayerName = unreflectOpt(lookup, scoreTeamClass, new Class<?>[]{teamBaseClass, String.class},
                    "a", "func_96667_a", "formatPlayerName");
            mVanillaRenderScoreboard = findMethodOpt(guiIngameClass, new Class<?>[]{scoreObjClass, scaledResClass},
                    "a", "func_180475_a", "renderScoreboard");

            // ResourcePackRepository.dirResourcepacks (bnm.e / field_110618_d)
            fRepoDirResourcepacks = findFieldOpt(packRepoClass, "e", "field_110618_d", "dirResourcepacks");

            // Native Chat (avt/ava/eu/avw/axu) & Tab List (awh/bdc) handles
            Class<?> chatGuiCls = loadClass("avt", "net.minecraft.client.gui.GuiNewChat");
            Class<?> chatLineCls = loadClass("ava", "net.minecraft.client.gui.ChatLine");
            Class<?> chatCompCls = loadClass("eu", "net.minecraft.util.IChatComponent");
            Class<?> textFieldCls = loadClass("avw", "net.minecraft.client.gui.GuiTextField");
            Class<?> tabOverlayCls = loadClass("awh", "net.minecraft.client.gui.GuiPlayerTabOverlay");
            Class<?> playerInfoCls = loadClass("bdc", "net.minecraft.client.network.NetworkPlayerInfo");
            Class<?> gameProfileCls = Class.forName("com.mojang.authlib.GameProfile", false, gameLoader);

            fIngameGui = findFieldOpt(mcClass, "q", "field_71456_v", "ingameGUI");
            mhGetChatGui = unreflectOpt(lookup, guiIngameClass, new Class<?>[0], "d", "func_146158_b", "getChatGUI");
            fChatLines = findFieldOpt(chatGuiCls, "h", "field_146252_h", "chatLines");
            fChatDrawnLines = findFieldOpt(chatGuiCls, "i", "field_146253_i", "drawnChatLines");
            fChatScrollPos = findFieldOpt(chatGuiCls, "j", "field_146250_j", "scrollPos");
            mhChatIsOpen = unreflectOpt(lookup, chatGuiCls, new Class<?>[0], "e", "func_146241_e", "getChatOpen");
            mhChatGetWidth = unreflectOpt(lookup, chatGuiCls, new Class<?>[0], "f", "func_146228_f", "getChatWidth");
            mhChatGetScale = unreflectOpt(lookup, chatGuiCls, new Class<?>[0], "h", "func_146244_h", "getChatScale");
            mhChatGetLineCount = unreflectOpt(lookup, chatGuiCls, new Class<?>[0], "i", "func_146232_i", "getLineCount");
            mhChatLineComponent = unreflectOpt(lookup, chatLineCls, new Class<?>[0], "a", "func_151461_a", "getChatComponent");
            mhChatLineUpdateCounter = unreflectOpt(lookup, chatLineCls, new Class<?>[0], "b", "func_74540_b", "getUpdatedCounter");
            mhChatLineId = unreflectOpt(lookup, chatLineCls, new Class<?>[0], "c", "func_74539_c", "getChatLineID");
            mhCompUnformatted = unreflectOpt(lookup, chatCompCls, new Class<?>[0], "c", "func_150260_c", "getUnformattedText");
            mhCompFormatted = unreflectOpt(lookup, chatCompCls, new Class<?>[0], "d", "func_150254_d", "getFormattedText");
            mhTextFieldKeyTyped = unreflectOpt(lookup, textFieldCls, new Class<?>[]{char.class, int.class}, "a", "func_146201_a", "textboxKeyTyped");
            mhSetClipboardString = unreflectOpt(lookup, guiScreenClass, new Class<?>[]{String.class}, "e", "func_146275_d", "setClipboardString");
            mhGlTranslatef = unreflectOpt(lookup, glStateClass, new Class<?>[]{float.class, float.class, float.class}, "b", "func_179109_b", "translate");
            mVanillaTabDrawPing = findMethodOpt(tabOverlayCls, new Class<?>[]{int.class, int.class, int.class, playerInfoCls}, "a", "func_175245_a", "drawPing");
            mhPlayerInfoProfile = unreflectOpt(lookup, playerInfoCls, new Class<?>[0], "a", "func_178845_a", "getGameProfile");
            mhGameProfileId = unreflectOpt(lookup, gameProfileCls, new Class<?>[0], "getId", "getId", "getId");
            mhGameProfileName = unreflectOpt(lookup, gameProfileCls, new Class<?>[0], "getName", "getName", "getName");
        } catch (Throwable t) {
            System.err.println("[ClaraBridge] Extended handle warning: " + t);
        }
    }

    public boolean isInitialized() {
        return initialized;
    }

    public boolean isObfuscated() {
        return obfuscated;
    }

    public boolean isForgeLoaded() {
        return forgeLoaded;
    }

    public boolean isOptiFineLoaded() {
        return optiFineLoaded;
    }

    public String getLoaderDisplayBadge() {
        if (forgeLoaded && optiFineLoaded) {
            return "FORGE 2318 + OPTIFINE M5";
        }
        if (forgeLoaded) {
            return "FORGE 11.15.1.2318";
        }
        if (optiFineLoaded) {
            return "OPTIFINE HD U M5";
        }
        return "STANDALONE 1.8.9";
    }

    public Object mc() {
        Object cached = mcInstance;
        if (cached != null) {
            return cached;
        }
        if (!initialized) {
            init();
        }
        try {
            cached = mhGetMinecraft.invoke();
            mcInstance = cached;
            return cached;
        } catch (Throwable t) {
            return null;
        }
    }

    public File getGameDir() {
        try {
            Object m = mc();
            return m != null ? (File) fMcDataDir.get(m) : new File(".");
        } catch (Throwable t) {
            return new File(".");
        }
    }

    public int getFps() {
        try {
            return (int) mhGetDebugFps.invoke();
        } catch (Throwable t) {
            return 0;
        }
    }

    public int getDisplayWidth() {
        try {
            return fDisplayWidth.getInt(mc());
        } catch (Throwable t) {
            return 1280;
        }
    }

    public int getDisplayHeight() {
        try {
            return fDisplayHeight.getInt(mc());
        } catch (Throwable t) {
            return 720;
        }
    }

    public int[] getScaledMetrics() {
        try {
            Object m = mc();
            if (m != null && fGuiScale != null && mhIsUnicode != null) {
                int dw = fDisplayWidth.getInt(m);
                int dh = fDisplayHeight.getInt(m);
                Object settings = fGameSettings.get(m);
                int guiScale = settings != null ? fGuiScale.getInt(settings) : 0;
                if (guiScale == 0) {
                    guiScale = 1000;
                }
                int sf = 1;
                while (sf < guiScale && dw / (sf + 1) >= 320 && dh / (sf + 1) >= 240) {
                    sf++;
                }
                boolean unicode = (boolean) mhIsUnicode.invoke(m);
                if (unicode && (sf & 1) != 0 && sf != 1) {
                    sf--;
                }
                int sw = (int) Math.ceil(dw / (double) sf);
                int sh = (int) Math.ceil(dh / (double) sf);
                scaledMetricsBuf[0] = sw;
                scaledMetricsBuf[1] = sh;
                scaledMetricsBuf[2] = Math.max(1, sf);
                return scaledMetricsBuf;
            }
            Object sr = ctorScaledRes.newInstance(m);
            scaledMetricsBuf[0] = (int) mhScaledWidth.invoke(sr);
            scaledMetricsBuf[1] = (int) mhScaledHeight.invoke(sr);
            scaledMetricsBuf[2] = Math.max(1, (int) mhScaleFactor.invoke(sr));
            return scaledMetricsBuf;
        } catch (Throwable t) {
            scaledMetricsBuf[0] = 640;
            scaledMetricsBuf[1] = 360;
            scaledMetricsBuf[2] = 2;
            return scaledMetricsBuf;
        }
    }

    public int getScaleFactor() {
        return getScaledMetrics()[2];
    }

    public Object getCurrentScreen() {
        try {
            return fCurrentScreen.get(mc());
        } catch (Throwable t) {
            return null;
        }
    }

    public boolean isVanillaMainMenu(Object screen) {
        return screen != null && guiMainMenuClass != null && guiMainMenuClass.getName().equals(screen.getClass().getName());
    }

    public Object wrapClaraScreen(ClaraScreen screen) {
        if (!initialized) {
            init();
        }
        return GuiScreenHostFactory.wrap(screen, gameLoader, obfuscated);
    }

    public void openClaraScreen(ClaraScreen screen) {
        try {
            Object host = screen != null ? wrapClaraScreen(screen) : null;
            mhDisplayGuiScreen.invoke(mc(), host);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public void closeScreen() {
        try {
            mhDisplayGuiScreen.invoke(mc(), (Object) null);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public void openSingleplayer(ClaraScreen parent) {
        try {
            Object host = parent != null ? wrapClaraScreen(parent) : null;
            Object target = guiSelectWorldClass.getConstructor(guiScreenClass).newInstance(host);
            mhDisplayGuiScreen.invoke(mc(), target);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public void openMultiplayer(ClaraScreen parent) {
        try {
            Object host = parent != null ? wrapClaraScreen(parent) : null;
            Object target = guiMultiplayerClass.getConstructor(guiScreenClass).newInstance(host);
            mhDisplayGuiScreen.invoke(mc(), target);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public void openOptions(ClaraScreen parent) {
        try {
            Object m = mc();
            Object host = parent != null ? wrapClaraScreen(parent) : null;
            Object settings = fGameSettings.get(m);
            Object target = guiOptionsClass.getConstructor(guiScreenClass, settings.getClass()).newInstance(host, settings);
            mhDisplayGuiScreen.invoke(m, target);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public void openLanguage(ClaraScreen parent) {
        try {
            Object m = mc();
            Object host = parent != null ? wrapClaraScreen(parent) : null;
            Object settings = fGameSettings.get(m);
            Object langMgr = mhGetLanguageManager.invoke(m);
            Object target = guiLanguageClass
                    .getConstructor(guiScreenClass, settings.getClass(), languageManagerClass)
                    .newInstance(host, settings, langMgr);
            mhDisplayGuiScreen.invoke(m, target);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public void openForgeModList(ClaraScreen parent) {
        if (!forgeLoaded) {
            return;
        }
        try {
            Class<?> modListClass = Class.forName("net.minecraftforge.fml.client.GuiModList", false, gameLoader);
            Object host = parent != null ? wrapClaraScreen(parent) : null;
            Object target = modListClass.getConstructor(guiScreenClass).newInstance(host);
            mhDisplayGuiScreen.invoke(mc(), target);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public void shutdownGame() {
        try {
            mhShutdown.invoke(mc());
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public boolean hasWorld() {
        try {
            return fTheWorld.get(mc()) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public Object getPlayer() {
        try {
            return fThePlayer.get(mc());
        } catch (Throwable t) {
            return null;
        }
    }

    public boolean hasPlayer() {
        return getPlayer() != null;
    }

    public boolean inGameHasFocus() {
        try {
            return fInGameHasFocus.getBoolean(mc());
        } catch (Throwable t) {
            return false;
        }
    }

    public void resetLeftClickCounter() {
        try {
            Object m = mc();
            if (m != null) {
                fLeftClickCounter.setInt(m, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    public int drawString(String text, float x, float y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        try {
            Object font = fFontRenderer.get(mc());
            if (font == null) {
                return 0;
            }
            if (shadow) {
                return (int) mhDrawStringShadow.invoke(font, text, x, y, color);
            }
            return (int) mhDrawStringPlain.invoke(font, text, (int) x, (int) y, color);
        } catch (Throwable t) {
            return 0;
        }
    }

    public int getStringWidth(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        try {
            Object font = fFontRenderer.get(mc());
            return font != null ? (int) mhGetStringWidth.invoke(font, text) : 0;
        } catch (Throwable t) {
            return text.length() * 6;
        }
    }

    public int getFontHeight() {
        try {
            Object font = fFontRenderer.get(mc());
            return (font != null && fFontHeight != null) ? fFontHeight.getInt(font) : 9;
        } catch (Throwable t) {
            return 9;
        }
    }

    public String getUsername() {
        try {
            Object session = fSession.get(mc());
            return session != null ? (String) mhGetUsername.invoke(session) : "Jogador";
        } catch (Throwable t) {
            return "Jogador";
        }
    }

    public double[] getPlayerPos() {
        try {
            Object p = getPlayer();
            if (p == null) {
                playerPosBuf[0] = 0.0;
                playerPosBuf[1] = 0.0;
                playerPosBuf[2] = 0.0;
                return playerPosBuf;
            }
            playerPosBuf[0] = fPosX.getDouble(p);
            playerPosBuf[1] = fPosY.getDouble(p);
            playerPosBuf[2] = fPosZ.getDouble(p);
            return playerPosBuf;
        } catch (Throwable t) {
            playerPosBuf[0] = 0.0;
            playerPosBuf[1] = 0.0;
            playerPosBuf[2] = 0.0;
            return playerPosBuf;
        }
    }

    public double getPlayerX() {
        try {
            Object p = getPlayer();
            return p != null ? fPosX.getDouble(p) : 0.0;
        } catch (Throwable t) {
            return 0.0;
        }
    }

    public double getPlayerY() {
        try {
            Object p = getPlayer();
            return p != null ? fPosY.getDouble(p) : 0.0;
        } catch (Throwable t) {
            return 0.0;
        }
    }

    public double getPlayerZ() {
        try {
            Object p = getPlayer();
            return p != null ? fPosZ.getDouble(p) : 0.0;
        } catch (Throwable t) {
            return 0.0;
        }
    }

    public float getPlayerYaw() {
        try {
            Object p = getPlayer();
            return p != null ? fYaw.getFloat(p) : 0.0f;
        } catch (Throwable t) {
            return 0.0f;
        }
    }

    public float getPlayerPitch() {
        try {
            Object p = getPlayer();
            return p != null ? fPitch.getFloat(p) : 0.0f;
        } catch (Throwable t) {
            return 0.0f;
        }
    }

    public float getPlayerEyeHeight() {
        return getEntityEyeHeight(getPlayer());
    }

    public float getEntityEyeHeight(Object entity) {
        try {
            return (entity != null && mhGetEyeHeight != null) ? (float) mhGetEyeHeight.invoke(entity) : 1.62f;
        } catch (Throwable t) {
            return 1.62f;
        }
    }

    public float[] getPlayerAngles() {
        try {
            Object p = getPlayer();
            if (p == null) {
                playerAnglesBuf[0] = 0f;
                playerAnglesBuf[1] = 0f;
                playerAnglesBuf[2] = 0f;
                playerAnglesBuf[3] = 0f;
                return playerAnglesBuf;
            }
            playerAnglesBuf[0] = fYaw.getFloat(p);
            playerAnglesBuf[1] = fPitch.getFloat(p);
            playerAnglesBuf[2] = fPrevYaw.getFloat(p);
            playerAnglesBuf[3] = fPrevPitch.getFloat(p);
            return playerAnglesBuf;
        } catch (Throwable t) {
            playerAnglesBuf[0] = 0f;
            playerAnglesBuf[1] = 0f;
            playerAnglesBuf[2] = 0f;
            playerAnglesBuf[3] = 0f;
            return playerAnglesBuf;
        }
    }

    public void setPlayerAnglesRaw(float yaw, float pitch, float prevYaw, float prevPitch) {
        try {
            Object p = getPlayer();
            if (p != null) {
                fYaw.setFloat(p, yaw);
                fPitch.setFloat(p, pitch);
                fPrevYaw.setFloat(p, prevYaw);
                fPrevPitch.setFloat(p, prevPitch);
            }
        } catch (Throwable ignored) {
        }
    }

    public boolean isPlayerSprinting() {
        try {
            Object p = getPlayer();
            return p != null && (boolean) mhIsSprinting.invoke(p);
        } catch (Throwable t) {
            return false;
        }
    }

    public void setSprintKeyHeld(boolean state) {
        try {
            Object settings = fGameSettings.get(mc());
            Object sprintBind = fKeySprint.get(settings);
            int keyCode = (int) mhGetKeyCode.invoke(sprintBind);
            mhSetKeyBindState.invoke(keyCode, state);
        } catch (Throwable ignored) {
        }
    }

    public boolean isForwardDown() {
        return isBindDown(fKeyForward);
    }

    public boolean isLeftDown() {
        return isBindDown(fKeyLeft);
    }

    public boolean isBackDown() {
        return isBindDown(fKeyBack);
    }

    public boolean isRightDown() {
        return isBindDown(fKeyRight);
    }

    public boolean isJumpDown() {
        return isBindDown(fKeyJump);
    }

    public boolean isSneakDown() {
        return isBindDown(fKeySneak);
    }

    public boolean isSprintBindDown() {
        return isBindDown(fKeySprint);
    }

    private boolean isBindDown(Field keyField) {
        try {
            Object settings = fGameSettings.get(mc());
            Object bind = keyField.get(settings);
            return bind != null && (boolean) mhIsKeyDown.invoke(bind);
        } catch (Throwable t) {
            return false;
        }
    }

    public float getGamma() {
        try {
            return fGamma.getFloat(fGameSettings.get(mc()));
        } catch (Throwable t) {
            return 1.0f;
        }
    }

    public void setGamma(float value) {
        try {
            fGamma.setFloat(fGameSettings.get(mc()), value);
        } catch (Throwable ignored) {
        }
    }

    public int getThirdPersonView() {
        try {
            return fThirdPersonView.getInt(fGameSettings.get(mc()));
        } catch (Throwable t) {
            return 0;
        }
    }

    public void setThirdPersonView(int mode) {
        try {
            fThirdPersonView.setInt(fGameSettings.get(mc()), mode);
        } catch (Throwable ignored) {
        }
    }

    public String getServerAddress() {
        try {
            Object m = mc();
            Object data = mhGetServerData.invoke(m);
            if (data != null) {
                String ip = (String) fServerIp.get(data);
                if (ip != null && !ip.isEmpty()) {
                    return ip;
                }
            }
            return hasWorld() ? "Singleplayer" : "Menu";
        } catch (Throwable t) {
            return "Singleplayer";
        }
    }

    public int getPing() {
        try {
            Object m = mc();
            Object p = fThePlayer.get(m);
            Object net = mhGetNetHandler.invoke(m);
            if (p == null || net == null) {
                return 0;
            }
            UUID uuid = (UUID) mhGetUniqueId.invoke(p);
            Object info = mhGetPlayerInfo.invoke(net, uuid);
            return info != null ? Math.max(0, (int) mhGetResponseTime.invoke(info)) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public void setSneakKeyHeld(boolean state) {
        try {
            Object settings = fGameSettings.get(mc());
            Object sneakBind = fKeySneak.get(settings);
            int keyCode = (int) mhGetKeyCode.invoke(sneakBind);
            mhSetKeyBindState.invoke(keyCode, state);
        } catch (Throwable ignored) {
        }
    }

    public double[] getPlayerPrevPos() {
        try {
            Object p = getPlayer();
            if (p == null || fPrevPosX == null) {
                return getPlayerPos();
            }
            playerPrevPosBuf[0] = fPrevPosX.getDouble(p);
            playerPrevPosBuf[1] = fPrevPosY.getDouble(p);
            playerPrevPosBuf[2] = fPrevPosZ.getDouble(p);
            return playerPrevPosBuf;
        } catch (Throwable t) {
            return getPlayerPos();
        }
    }

    public float getPlayerHealth() {
        try {
            Object p = getPlayer();
            return (p != null && mhGetHealth != null) ? (float) mhGetHealth.invoke(p) : 20.0f;
        } catch (Throwable t) {
            return 20.0f;
        }
    }

    public float getPlayerMaxHealth() {
        try {
            Object p = getPlayer();
            return (p != null && mhGetMaxHealth != null) ? (float) mhGetMaxHealth.invoke(p) : 20.0f;
        } catch (Throwable t) {
            return 20.0f;
        }
    }

    public int getPlayerHurtTime() {
        try {
            Object p = getPlayer();
            return (p != null && fHurtTime != null) ? fHurtTime.getInt(p) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public int getFoodLevel() {
        try {
            Object p = getPlayer();
            if (p == null || mhGetFoodStats == null || fFoodLevel == null) {
                return 20;
            }
            Object fs = mhGetFoodStats.invoke(p);
            return fs != null ? fFoodLevel.getInt(fs) : 20;
        } catch (Throwable t) {
            return 20;
        }
    }

    public float getFoodSaturation() {
        try {
            Object p = getPlayer();
            if (p == null || mhGetFoodStats == null || fFoodSaturation == null) {
                return 5.0f;
            }
            Object fs = mhGetFoodStats.invoke(p);
            return fs != null ? fFoodSaturation.getFloat(fs) : 5.0f;
        } catch (Throwable t) {
            return 5.0f;
        }
    }

    public Object[] getArmorInventory() {
        try {
            Object p = getPlayer();
            if (p == null || fInventory == null || fArmorInventory == null) {
                return null;
            }
            Object inv = fInventory.get(p);
            return inv != null ? (Object[]) fArmorInventory.get(inv) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public Object[] getMainInventory() {
        try {
            Object p = getPlayer();
            if (p == null || fInventory == null || fMainInventory == null) {
                return null;
            }
            Object inv = fInventory.get(p);
            return inv != null ? (Object[]) fMainInventory.get(inv) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public Object getHeldItem() {
        try {
            Object p = getPlayer();
            if (p == null || fInventory == null || mhGetCurrentItem == null) {
                return null;
            }
            Object inv = fInventory.get(p);
            return inv != null ? mhGetCurrentItem.invoke(inv) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public int getStackSize(Object stack) {
        try {
            return (stack != null && fStackSize != null) ? fStackSize.getInt(stack) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public boolean isStackDamageable(Object stack) {
        try {
            return stack != null && mhStackIsDamageable != null && (boolean) mhStackIsDamageable.invoke(stack);
        } catch (Throwable t) {
            return false;
        }
    }

    public int getStackDamage(Object stack) {
        try {
            return (stack != null && mhStackGetDamage != null) ? (int) mhStackGetDamage.invoke(stack) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public int getStackMaxDamage(Object stack) {
        try {
            return (stack != null && mhStackGetMaxDamage != null) ? (int) mhStackGetMaxDamage.invoke(stack) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public int getStackItemId(Object stack) {
        try {
            if (stack == null || mhStackGetItem == null || mhItemGetId == null) {
                return -1;
            }
            Object item = mhStackGetItem.invoke(stack);
            return item != null ? (int) mhItemGetId.invoke(item) : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public String getStackDisplayName(Object stack) {
        try {
            return (stack != null && mhStackDisplayName != null) ? (String) mhStackDisplayName.invoke(stack) : "";
        } catch (Throwable t) {
            return "";
        }
    }

    public void renderItemStackGui(Object stack, int x, int y, boolean withOverlay) {
        if (stack == null || mhGetRenderItem == null || mhRenderItemGui == null) {
            return;
        }
        try {
            Object m = mc();
            Object ri = mhGetRenderItem.invoke(m);
            if (ri == null) {
                return;
            }
            mhRenderItemGui.invoke(ri, stack, x, y);
            if (withOverlay && mhRenderItemOverlay != null) {
                Object font = fFontRenderer.get(m);
                if (font != null) {
                    mhRenderItemOverlay.invoke(ri, font, stack, x, y);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public List<PotionInfo> getActivePotions() {
        List<PotionInfo> out = new ArrayList<PotionInfo>();
        fillActivePotions(out);
        return out;
    }

    public void fillActivePotions(List<PotionInfo> out) {
        out.clear();
        try {
            Object p = getPlayer();
            if (p == null || mhGetActivePotions == null || mhPotionId == null) {
                return;
            }
            Collection<?> coll = (Collection<?>) mhGetActivePotions.invoke(p);
            if (coll == null || coll.isEmpty()) {
                return;
            }
            Object[] types = fPotionTypes != null ? (Object[]) fPotionTypes.get(null) : null;
            for (Object eff : coll) {
                if (eff == null) {
                    continue;
                }
                int id = (int) mhPotionId.invoke(eff);
                int dur = (int) mhPotionDuration.invoke(eff);
                int amp = (int) mhPotionAmplifier.invoke(eff);
                String key = (String) mhPotionName.invoke(eff);
                String translated = key;
                if (mhI18nFormat != null && key != null) {
                    try {
                        translated = (String) mhI18nFormat.invoke(key, EMPTY_OBJ_ARRAY);
                    } catch (Throwable ignored) {
                    }
                }
                String durText = mhPotionDurationStr != null
                        ? (String) mhPotionDurationStr.invoke(eff)
                        : String.format("%d:%02d", (dur / 20) / 60, (dur / 20) % 60);
                int color = 0xFF8FFFB7;
                if (types != null && id >= 0 && id < types.length && types[id] != null && mhPotionLiquidColor != null) {
                    color = 0xFF000000 | (((int) mhPotionLiquidColor.invoke(types[id])) & 0x00FFFFFF);
                }
                out.add(new PotionInfo(id, translated != null ? translated : "Potion", amp, dur, durText, color));
            }
        } catch (Throwable ignored) {
        }
    }

    private static final Object[] EMPTY_OBJ_ARRAY = new Object[0];

    public long getWorldTime() {
        try {
            Object w = fTheWorld.get(mc());
            return (w != null && mhGetWorldTime != null) ? (long) mhGetWorldTime.invoke(w) : 0L;
        } catch (Throwable t) {
            return 0L;
        }
    }

    public String getActiveResourcePackName() {
        try {
            if (mhGetResourcePackRepo == null || mhGetRepoEntries == null || mhEntryPackName == null) {
                return "Default";
            }
            Object repo = mhGetResourcePackRepo.invoke(mc());
            if (repo == null) {
                return "Default";
            }
            List<?> entries = (List<?>) mhGetRepoEntries.invoke(repo);
            if (entries == null || entries.isEmpty()) {
                return "Default";
            }
            Object top = entries.get(entries.size() - 1);
            String name = (String) mhEntryPackName.invoke(top);
            return (name != null && !name.isEmpty()) ? name : "Default";
        } catch (Throwable t) {
            return "Default";
        }
    }

    public void sendChatMessage(String msg) {
        if (msg == null || msg.trim().isEmpty() || mhSendChatMessage == null) {
            return;
        }
        try {
            Object p = getPlayer();
            if (p != null) {
                mhSendChatMessage.invoke(p, msg);
            }
        } catch (Throwable ignored) {
        }
    }

    public float getDistanceBetweenEntities(Object e1, Object e2) {
        try {
            if (e1 == null || e2 == null) {
                return 0.0f;
            }
            if (mhGetDistanceToEntity != null) {
                return (float) mhGetDistanceToEntity.invoke(e1, e2);
            }
            double dx = fPosX.getDouble(e1) - fPosX.getDouble(e2);
            double dy = fPosY.getDouble(e1) - fPosY.getDouble(e2);
            double dz = fPosZ.getDouble(e1) - fPosZ.getDouble(e2);
            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        } catch (Throwable t) {
            return 0.0f;
        }
    }

    public float getFovSetting() {
        try {
            return fFovSetting != null ? fFovSetting.getFloat(fGameSettings.get(mc())) : 70.0f;
        } catch (Throwable t) {
            return 70.0f;
        }
    }

    public int getLimitFramerate() {
        try {
            return fLimitFramerate != null ? fLimitFramerate.getInt(fGameSettings.get(mc())) : 260;
        } catch (Throwable t) {
            return 260;
        }
    }

    public void setLimitFramerate(int limit) {
        try {
            if (fLimitFramerate != null) {
                fLimitFramerate.setInt(fGameSettings.get(mc()), limit);
            }
        } catch (Throwable ignored) {
        }
    }

    public void setGlStateColor(float r, float g, float b, float a) {
        try {
            if (mhGlColor4f != null) {
                mhGlColor4f.invoke(r, g, b, a);
                return;
            }
        } catch (Throwable ignored) {
        }
        org.lwjgl.opengl.GL11.glColor4f(r, g, b, a);
    }

    public void glStateEnableBlend() {
        try {
            if (mhGlEnableBlend != null) {
                mhGlEnableBlend.invoke();
                return;
            }
        } catch (Throwable ignored) {
        }
        org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_BLEND);
    }

    public void glStateDisableBlend() {
        try {
            if (mhGlDisableBlend != null) {
                mhGlDisableBlend.invoke();
                return;
            }
        } catch (Throwable ignored) {
        }
        org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_BLEND);
    }

    public void glStateTryBlendFuncSeparate(int srcFactor, int dstFactor, int srcFactorAlpha, int dstFactorAlpha) {
        try {
            if (mhGlTryBlendFuncSep != null) {
                mhGlTryBlendFuncSep.invoke(srcFactor, dstFactor, srcFactorAlpha, dstFactorAlpha);
                return;
            }
        } catch (Throwable ignored) {
        }
        org.lwjgl.opengl.GL11.glBlendFunc(srcFactor, dstFactor);
    }

    public void drawVanillaRect(int left, int top, int right, int bottom, int color) {
        try {
            if (mhGuiDrawRect != null) {
                mhGuiDrawRect.invoke(left, top, right, bottom, color);
            }
        } catch (Throwable ignored) {
        }
    }

    public void drawVanillaTexturedModalRect(Object gui, int x, int y, int u, int v, int w, int h) {
        try {
            if (gui != null && mhGuiDrawTexturedModalRect != null) {
                mhGuiDrawTexturedModalRect.invoke(gui, x, y, u, v, w, h);
            }
        } catch (Throwable ignored) {
        }
    }

    public int drawVanillaStringPlain(Object font, String text, int x, int y, int color) {
        try {
            if (font != null && text != null) {
                return (int) mhDrawStringPlain.invoke(font, text, x, y, color);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public int drawVanillaStringShadow(Object font, String text, float x, float y, int color) {
        try {
            if (font != null && text != null) {
                return (int) mhDrawStringShadow.invoke(font, text, x, y, color);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public int drawVanillaString(Object font, String text, float x, float y, int color, boolean shadow) {
        try {
            if (font == null || text == null) {
                return 0;
            }
            if (mhDrawStringFull != null) {
                return (int) mhDrawStringFull.invoke(font, text, x, y, color, shadow);
            }
            return shadow
                    ? (int) mhDrawStringShadow.invoke(font, text, x, y, color)
                    : (int) mhDrawStringPlain.invoke(font, text, (int) x, (int) y, color);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public int getVanillaStringWidth(Object font, String text) {
        try {
            if (font != null && text != null) {
                return (int) mhGetStringWidth.invoke(font, text);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public boolean bindGuiIcons() {
        try {
            if (mhGetTextureManager != null && mhBindTexture != null && fGuiIcons != null) {
                Object tm = mhGetTextureManager.invoke(mc());
                Object loc = fGuiIcons.get(null);
                if (tm != null && loc != null) {
                    mhBindTexture.invoke(tm, loc);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Measures exact vanilla GuiIngame.renderScoreboard bounds without allocating ScoreLine/Snapshot objects.
     * out6 = [lineCount, fullMaxW, noNumMaxW, scaledW, scaledH, fontHeight]
     */
    public boolean measureNativeScoreboard(Object scoreObjective, Object scaledRes, int[] out6) {
        if (scoreObjective == null || scaledRes == null || out6 == null || out6.length < 6
                || mhObjGetScoreboard == null || mhObjGetDisplayName == null
                || mhBoardGetSortedScores == null || mhScoreGetPlayerName == null || mhScoreGetPoints == null) {
            return false;
        }
        try {
            Object font = fFontRenderer.get(mc());
            if (font == null) {
                return false;
            }
            Object board = mhObjGetScoreboard.invoke(scoreObjective);
            if (board == null) {
                return false;
            }
            Collection<?> rawScores = (Collection<?>) mhBoardGetSortedScores.invoke(board, scoreObjective);
            if (rawScores == null || rawScores.isEmpty()) {
                out6[0] = 0;
                return false;
            }
            int validTotal = 0;
            for (Object scoreObj : rawScores) {
                if (scoreObj == null) continue;
                String pName = (String) mhScoreGetPlayerName.invoke(scoreObj);
                if (pName != null && !pName.startsWith("#")) {
                    validTotal++;
                }
            }
            if (validTotal == 0) {
                out6[0] = 0;
                return false;
            }
            // Match vanilla 1.8.9 GuiIngame skip logic verbatim (skips rawScores.size() - 15 when validTotal > 15)
            int skipCount = validTotal > 15 ? Math.max(0, rawScores.size() - 15) : 0;
            String title = (String) mhObjGetDisplayName.invoke(scoreObjective);
            int titleW = title != null ? (int) mhGetStringWidth.invoke(font, title) : 0;
            int fullMaxW = titleW;
            int noNumMaxW = titleW;
            int colonW = (int) mhGetStringWidth.invoke(font, ": ");
            int lineCount = 0;
            int seenValid = 0;
            for (Object scoreObj : rawScores) {
                if (scoreObj == null) continue;
                String pName = (String) mhScoreGetPlayerName.invoke(scoreObj);
                if (pName == null || pName.startsWith("#")) {
                    continue;
                }
                seenValid++;
                if (seenValid <= skipCount) {
                    continue;
                }
                lineCount++;
                String formatted = pName;
                if (mhBoardGetPlayersTeam != null && mhTeamFormatPlayerName != null) {
                    Object team = mhBoardGetPlayersTeam.invoke(board, pName);
                    formatted = (String) mhTeamFormatPlayerName.invoke(team, pName);
                }
                int textW = formatted != null ? (int) mhGetStringWidth.invoke(font, formatted) : 0;
                if (textW > noNumMaxW) {
                    noNumMaxW = textW;
                }
                int pts = (int) mhScoreGetPoints.invoke(scoreObj);
                int ptsW = (int) mhGetStringWidth.invoke(font, Integer.toString(pts));
                int fullW = textW + colonW + ptsW;
                if (fullW > fullMaxW) {
                    fullMaxW = fullW;
                }
            }
            if (lineCount == 0) {
                out6[0] = 0;
                return false;
            }
            out6[0] = lineCount;
            out6[1] = fullMaxW;
            out6[2] = noNumMaxW;
            out6[3] = (int) mhScaledWidth.invoke(scaledRes);
            out6[4] = (int) mhScaledHeight.invoke(scaledRes);
            out6[5] = fFontHeight != null ? fFontHeight.getInt(font) : 9;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public Object getWorld() {
        try {
            return fTheWorld.get(mc());
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public List<Object> getLoadedEntities() {
        try {
            Object w = fTheWorld.get(mc());
            if (w == null || fLoadedEntityList == null) {
                return null;
            }
            return (List<Object>) fLoadedEntityList.get(w);
        } catch (Throwable t) {
            return null;
        }
    }

    public int getEntityId(Object entity) {
        try {
            return (entity != null && fEntityId != null) ? fEntityId.getInt(entity) : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public double getEntityPosX(Object entity) {
        try {
            return entity != null ? fPosX.getDouble(entity) : 0.0;
        } catch (Throwable t) {
            return 0.0;
        }
    }

    public double getEntityPosY(Object entity) {
        try {
            return entity != null ? fPosY.getDouble(entity) : 0.0;
        } catch (Throwable t) {
            return 0.0;
        }
    }

    public double getEntityPosZ(Object entity) {
        try {
            return entity != null ? fPosZ.getDouble(entity) : 0.0;
        } catch (Throwable t) {
            return 0.0;
        }
    }

    public boolean getEntityBoundingBox(Object entity, double[] out6) {
        if (entity == null || fEntityBoundingBox == null || fBbMinX == null) {
            return false;
        }
        try {
            Object bb = fEntityBoundingBox.get(entity);
            if (bb == null) {
                return false;
            }
            out6[0] = fBbMinX.getDouble(bb);
            out6[1] = fBbMinY.getDouble(bb);
            out6[2] = fBbMinZ.getDouble(bb);
            out6[3] = fBbMaxX.getDouble(bb);
            out6[4] = fBbMaxY.getDouble(bb);
            out6[5] = fBbMaxZ.getDouble(bb);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean isBossEntity(Object entity) {
        return entity != null && bossInterfaceClass != null && bossInterfaceClass.isInstance(entity);
    }

    /**
     * Returns true when an entity renders a translucent through-wall nametag in vanilla 1.8.9
     * (standing EntityPlayer or entity with alwaysRenderNameTagForRender).
     */
    public boolean isThroughWallNametagEntity(Object entity) {
        if (entity == null) {
            return false;
        }
        try {
            if (playerEntityClass != null && playerEntityClass.isInstance(entity)) {
                return mhIsEntitySneaking == null || !((boolean) mhIsEntitySneaking.invoke(entity));
            }
            return mhAlwaysRenderNameTag != null && (boolean) mhAlwaysRenderNameTag.invoke(entity);
        } catch (Throwable t) {
            return playerEntityClass != null && playerEntityClass.isInstance(entity);
        }
    }

    public void invokeEntityDoRender(Object renderer, Object entity, double x, double y, double z,
                                     float entityYaw, float partialTicks) {
        try {
            if (renderer != null && mhRenderDoRender != null) {
                mhRenderDoRender.invoke(renderer, entity, x, y, z, entityYaw, partialTicks);
            }
        } catch (Throwable ignored) {
        }
    }

    public void invokeEntityPostRender(Object renderer, Object entity, double x, double y, double z,
                                       float entityYaw, float partialTicks) {
        try {
            if (renderer != null && mhRenderPostRender != null) {
                mhRenderPostRender.invoke(renderer, entity, x, y, z, entityYaw, partialTicks);
            }
        } catch (Throwable ignored) {
        }
    }

    public void invokeEntityRenderName(Object renderer, Object entity, double x, double y, double z) {
        try {
            if (renderer != null && mhRenderName != null) {
                mhRenderName.invoke(renderer, entity, x, y, z);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Vanilla 1.8.9 GuiContainer.mouseClicked ignores mouse buttons >= 2 (Mouse 3 / 4 / 5) except
     * creative middle-click pick-block. This enables hotbar swap, drop, and inventory close on side buttons.
     */
    public void handleContainerMouseBind(Object guiContainer, int mouseX, int mouseY, int mouseButton) {
        if (guiContainer == null || mouseButton < 2 || !initialized || getCurrentScreen() != guiContainer) {
            return;
        }
        try {
            Object m = mc();
            if (m == null) {
                return;
            }
            Object settings = fGameSettings.get(m);
            Object player = fThePlayer.get(m);
            if (settings == null || player == null) {
                return;
            }
            int keyCode = mouseButton - 100;

            // Avoid double-firing creative middle-click clone already handled by vanilla GuiContainer
            if (fKeyPickBlock != null && fPlayerCapabilities != null && fIsCreativeMode != null) {
                Object pickBind = fKeyPickBlock.get(settings);
                if (pickBind != null && (int) mhGetKeyCode.invoke(pickBind) == keyCode) {
                    Object caps = fPlayerCapabilities.get(player);
                    if (caps != null && fIsCreativeMode.getBoolean(caps)) {
                        return;
                    }
                }
            }

            // Close container if Inventory keybind is bound to this mouse button
            if (fKeyInventory != null && mhCloseScreen != null) {
                Object invBind = fKeyInventory.get(settings);
                if (invBind != null && (int) mhGetKeyCode.invoke(invBind) == keyCode) {
                    mhCloseScreen.invoke(player);
                    return;
                }
            }

            // Ensure hovered slot is resolved cleanly even if mouse moved between drawScreen and click
            Object slot = fContainerTheSlot != null ? fContainerTheSlot.get(guiContainer) : null;
            if (slot == null && mhGetSlotAtPosition != null) {
                slot = mhGetSlotAtPosition.invoke(guiContainer, mouseX, mouseY);
                if (slot != null && fContainerTheSlot != null) {
                    fContainerTheSlot.set(guiContainer, slot);
                }
            }

            // Hotbar 1..9 quick swap on mouse buttons 3/4/5+
            if (mhCheckHotbarKeys != null && (boolean) mhCheckHotbarKeys.invoke(guiContainer, keyCode)) {
                return;
            }

            // Drop hovered stack if Drop keybind is bound to this mouse button
            if (slot != null && fKeyDrop != null && mhSlotHasStack != null && fSlotNumber != null && mhHandleMouseClick != null) {
                Object dropBind = fKeyDrop.get(settings);
                if (dropBind != null && (int) mhGetKeyCode.invoke(dropBind) == keyCode && (boolean) mhSlotHasStack.invoke(slot)) {
                    int slotNum = fSlotNumber.getInt(slot);
                    boolean ctrl = mhIsCtrlKeyDown != null && (boolean) mhIsCtrlKeyDown.invoke();
                    mhHandleMouseClick.invoke(guiContainer, slot, slotNum, ctrl ? 1 : 0, 4);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Vanilla 1.8.9 Minecraft.runTick() only checks keyBindTogglePerspective, keyBindSmoothCamera, and
     * keyBindFullscreen inside the Keyboard.next() loop, so binding them to Mouse 3/4/5 fails until a
     * keyboard key is pressed. Poll any negative-keycode (mouse) presses cleanly on tick end.
     */
    public void pollMouseOnlyVanillaKeybinds() {
        if (!initialized || mhKeyIsPressed == null || !inGameHasFocus() || getCurrentScreen() != null) {
            return;
        }
        try {
            Object m = mc();
            if (m == null) {
                return;
            }
            Object settings = fGameSettings.get(m);
            if (settings == null) {
                return;
            }
            if (fKeyTogglePerspective != null) {
                Object bind = fKeyTogglePerspective.get(settings);
                if (bind != null && (int) mhGetKeyCode.invoke(bind) < 0 && (boolean) mhKeyIsPressed.invoke(bind)) {
                    int next = (fThirdPersonView.getInt(settings) + 1) % 3;
                    fThirdPersonView.setInt(settings, next);
                    Object er = fEntityRenderer != null ? fEntityRenderer.get(m) : null;
                    if (er != null && mhLoadEntityShader != null) {
                        Object viewEnt = (next == 0 && mhGetRenderViewEntity != null) ? mhGetRenderViewEntity.invoke(m) : null;
                        if (next == 0 || next == 1) {
                            mhLoadEntityShader.invoke(er, next == 0 ? viewEnt : null);
                        }
                    }
                    Object rg = fRenderGlobal != null ? fRenderGlobal.get(m) : null;
                    if (rg != null && mhSetDisplayListEntitiesDirty != null) {
                        mhSetDisplayListEntitiesDirty.invoke(rg);
                    }
                }
            }
            if (fKeySmoothCamera != null && fSmoothCamera != null) {
                Object bind = fKeySmoothCamera.get(settings);
                if (bind != null && (int) mhGetKeyCode.invoke(bind) < 0 && (boolean) mhKeyIsPressed.invoke(bind)) {
                    fSmoothCamera.setBoolean(settings, !fSmoothCamera.getBoolean(settings));
                }
            }
            if (fKeyFullscreen != null && mhToggleFullscreen != null) {
                Object bind = fKeyFullscreen.get(settings);
                if (bind != null && (int) mhGetKeyCode.invoke(bind) < 0 && (boolean) mhKeyIsPressed.invoke(bind)) {
                    mhToggleFullscreen.invoke(m);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Copies char[] section data pointers for a chunk (must be called on the Minecraft client thread).
     * Returns false if chunk is unloaded or empty.
     */
    public boolean fillChunkSectionData(Object world, int cx, int cz, char[][] out16) {
        if (world == null || mhGetChunkFromCoords == null || fChunkStorageArrays == null || fStorageData == null) {
            return false;
        }
        try {
            Object chunk = mhGetChunkFromCoords.invoke(world, cx, cz);
            if (chunk == null) {
                return false;
            }
            if (mhChunkIsEmpty != null && (boolean) mhChunkIsEmpty.invoke(chunk)) {
                return false;
            }
            Object[] storages = (Object[]) fChunkStorageArrays.get(chunk);
            if (storages == null) {
                return false;
            }
            int len = Math.min(16, storages.length);
            for (int i = 0; i < len; i++) {
                Object sec = storages[i];
                out16[i] = sec != null ? (char[]) fStorageData.get(sec) : null;
            }
            for (int i = len; i < 16; i++) {
                out16[i] = null;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public void buildOpaqueBlockTable(boolean[] out4096) {
        if (mhBlockById == null || mhBlockIsOpaque == null || mhBlockIsFullCube == null) {
            return;
        }
        for (int id = 0; id < out4096.length; id++) {
            try {
                Object blk = mhBlockById.invoke(id);
                if (blk != null) {
                    boolean opaque = (boolean) mhBlockIsOpaque.invoke(blk);
                    boolean full = opaque && (boolean) mhBlockIsFullCube.invoke(blk);
                    out4096[id] = full;
                } else {
                    out4096[id] = false;
                }
            } catch (Throwable ignored) {
                out4096[id] = false;
            }
        }
        out4096[0] = false; // Air is never opaque
    }

    public void invokeParticleRender(Object fx, Object worldRenderer, Object entity,
                                     float partialTicks, float rx, float rxz, float rz, float ryz, float rxy) {
        try {
            if (fx != null && mhParticleRender != null) {
                mhParticleRender.invoke(fx, worldRenderer, entity, partialTicks, rx, rxz, rz, ryz, rxy);
            }
        } catch (Throwable ignored) {
        }
    }

    public Object registerDynamicTexture(String name, BufferedImage img, Object previousLoc) {
        if (img == null || mhGetTextureManager == null || ctorDynamicTexture == null || mhGetDynamicTexLoc == null) {
            return previousLoc;
        }
        try {
            Object tm = mhGetTextureManager.invoke(mc());
            if (tm == null) {
                return previousLoc;
            }
            if (previousLoc != null && mhDeleteTexture != null) {
                try {
                    mhDeleteTexture.invoke(tm, previousLoc);
                } catch (Throwable ignored) {
                }
            }
            Object dyn = ctorDynamicTexture.newInstance(img);
            return mhGetDynamicTexLoc.invoke(tm, name, dyn);
        } catch (Throwable t) {
            System.err.println("[ClaraBridge] registerDynamicTexture failed for " + name + ": " + t);
            return previousLoc;
        }
    }

    public String getBossName() {
        try {
            return fBossName != null ? (String) fBossName.get(null) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public float getBossHealthScale() {
        try {
            return fBossHealthScale != null ? fBossHealthScale.getFloat(null) : 0.0f;
        } catch (Throwable t) {
            return 0.0f;
        }
    }

    public int getBossStatusBarTime() {
        try {
            return fBossStatusBarTime != null ? fBossStatusBarTime.getInt(null) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public void setBossStatusBarTime(int value) {
        try {
            if (fBossStatusBarTime != null) {
                fBossStatusBarTime.setInt(null, value);
            }
        } catch (Throwable ignored) {
        }
    }

    public ScoreboardSnapshot extractScoreboardSnapshot(Object scoreObjective) {
        if (scoreObjective == null || mhObjGetScoreboard == null || mhObjGetDisplayName == null
                || mhBoardGetSortedScores == null || mhScoreGetPlayerName == null || mhScoreGetPoints == null) {
            return null;
        }
        try {
            String title = (String) mhObjGetDisplayName.invoke(scoreObjective);
            Object board = mhObjGetScoreboard.invoke(scoreObjective);
            if (board == null) {
                return null;
            }
            Collection<?> rawScores = (Collection<?>) mhBoardGetSortedScores.invoke(board, scoreObjective);
            List<Object> filtered = new ArrayList<Object>();
            if (rawScores != null) {
                for (Object scoreObj : rawScores) {
                    if (scoreObj == null) continue;
                    String pName = (String) mhScoreGetPlayerName.invoke(scoreObj);
                    if (pName != null && !pName.startsWith("#")) {
                        filtered.add(scoreObj);
                    }
                }
            }
            int start = Math.max(0, filtered.size() - 15);
            List<ScoreLine> lines = new ArrayList<ScoreLine>(filtered.size() - start);
            // Vanilla renders scores bottom-up, so reverse to display top-to-bottom identically
            for (int i = filtered.size() - 1; i >= start; i--) {
                Object scoreObj = filtered.get(i);
                String pName = (String) mhScoreGetPlayerName.invoke(scoreObj);
                int pts = (int) mhScoreGetPoints.invoke(scoreObj);
                String formatted = pName;
                if (mhBoardGetPlayersTeam != null && mhTeamFormatPlayerName != null) {
                    Object team = mhBoardGetPlayersTeam.invoke(board, pName);
                    formatted = (String) mhTeamFormatPlayerName.invoke(team, pName);
                }
                lines.add(new ScoreLine(formatted != null ? formatted : "", pts));
            }
            return new ScoreboardSnapshot(title != null ? title : "", lines);
        } catch (Throwable t) {
            return null;
        }
    }

    public void invokeVanillaScoreboard(Object guiIngame, Object scoreObjective, Object scaledRes) {
        if (guiIngame == null || scoreObjective == null || scaledRes == null || mVanillaRenderScoreboard == null) {
            return;
        }
        try {
            mVanillaRenderScoreboard.invoke(guiIngame, scoreObjective, scaledRes);
        } catch (Throwable ignored) {
        }
    }

    // -------------------------------------------------------------------------
    // Native Chat (GuiNewChat / GuiChat) & Tab List (GuiPlayerTabOverlay) API
    // -------------------------------------------------------------------------

    public Object getPersistentChatGui() {
        try {
            Object m = mc();
            Object ig = (m != null && fIngameGui != null) ? fIngameGui.get(m) : null;
            return (ig != null && mhGetChatGui != null) ? mhGetChatGui.invoke(ig) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public boolean isChatOpen(Object chatGui) {
        try {
            return chatGui != null && mhChatIsOpen != null && (boolean) mhChatIsOpen.invoke(chatGui);
        } catch (Throwable t) {
            return false;
        }
    }

    public int getChatWidth(Object chatGui) {
        try {
            return (chatGui != null && mhChatGetWidth != null) ? (int) mhChatGetWidth.invoke(chatGui) : 320;
        } catch (Throwable t) {
            return 320;
        }
    }

    public float getChatScale(Object chatGui) {
        try {
            return (chatGui != null && mhChatGetScale != null) ? (float) mhChatGetScale.invoke(chatGui) : 1.0f;
        } catch (Throwable t) {
            return 1.0f;
        }
    }

    public int getChatLineCount(Object chatGui) {
        try {
            return (chatGui != null && mhChatGetLineCount != null) ? (int) mhChatGetLineCount.invoke(chatGui) : 20;
        } catch (Throwable t) {
            return 20;
        }
    }

    public int getChatScrollPos(Object chatGui) {
        try {
            return (chatGui != null && fChatScrollPos != null) ? fChatScrollPos.getInt(chatGui) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    @SuppressWarnings("unchecked")
    public List<Object> getChatDrawnLines(Object chatGui) {
        try {
            return (chatGui != null && fChatDrawnLines != null) ? (List<Object>) fChatDrawnLines.get(chatGui) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public List<Object> getChatLines(Object chatGui) {
        try {
            return (chatGui != null && fChatLines != null) ? (List<Object>) fChatLines.get(chatGui) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public int getChatLineUpdateCounter(Object chatLine) {
        try {
            return (chatLine != null && mhChatLineUpdateCounter != null) ? (int) mhChatLineUpdateCounter.invoke(chatLine) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public int getChatLineId(Object chatLine) {
        try {
            return (chatLine != null && mhChatLineId != null) ? (int) mhChatLineId.invoke(chatLine) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public String getChatLineText(Object chatLine, boolean formatted) {
        try {
            if (chatLine == null || mhChatLineComponent == null) {
                return "";
            }
            Object comp = mhChatLineComponent.invoke(chatLine);
            if (comp == null) {
                return "";
            }
            MethodHandle mh = formatted ? mhCompFormatted : mhCompUnformatted;
            return mh != null ? (String) mh.invoke(comp) : "";
        } catch (Throwable t) {
            return "";
        }
    }

    public boolean invokeTextFieldKeyTyped(Object textField, char typedChar, int keyCode) {
        try {
            return textField != null && mhTextFieldKeyTyped != null && (boolean) mhTextFieldKeyTyped.invoke(textField, typedChar, keyCode);
        } catch (Throwable t) {
            return false;
        }
    }

    public void setClipboardString(String text) {
        if (text == null) {
            return;
        }
        try {
            if (mhSetClipboardString != null) {
                mhSetClipboardString.invoke(text);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(text), null);
        } catch (Throwable ignored) {
        }
    }

    public void glTranslatefVanilla(float x, float y, float z) {
        try {
            if (mhGlTranslatef != null) {
                mhGlTranslatef.invoke(x, y, z);
                return;
            }
        } catch (Throwable ignored) {
        }
        org.lwjgl.opengl.GL11.glTranslatef(x, y, z);
    }

    public int getPlayerInfoPing(Object playerInfo) {
        try {
            return (playerInfo != null && mhGetResponseTime != null) ? (int) mhGetResponseTime.invoke(playerInfo) : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public void invokeVanillaTabDrawPing(Object tabOverlay, int colWidth, int rowX, int rowY, Object playerInfo) {
        try {
            if (tabOverlay != null && playerInfo != null && mVanillaTabDrawPing != null) {
                mVanillaTabDrawPing.invoke(tabOverlay, colWidth, rowX, rowY, playerInfo);
            }
        } catch (Throwable ignored) {
        }
    }

    public boolean isLocalPlayerInfo(Object playerInfo) {
        if (playerInfo == null || mhPlayerInfoProfile == null) {
            return false;
        }
        try {
            Object prof = mhPlayerInfoProfile.invoke(playerInfo);
            if (prof == null) {
                return false;
            }
            Object p = getPlayer();
            if (p != null && mhGetUniqueId != null && mhGameProfileId != null) {
                UUID localId = (UUID) mhGetUniqueId.invoke(p);
                UUID infoId = (UUID) mhGameProfileId.invoke(prof);
                if (localId != null && localId.equals(infoId)) {
                    return true;
                }
            }
            if (mhGameProfileName != null) {
                String infoName = (String) mhGameProfileName.invoke(prof);
                String localName = getUsername();
                if (infoName != null && infoName.equalsIgnoreCase(localName)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public File getResourcePackDir(Object repoObj) {
        if (repoObj == null) {
            return null;
        }
        try {
            if (fRepoDirResourcepacks != null) {
                return (File) fRepoDirResourcepacks.get(repoObj);
            }
            // Fallback before full bridge init (ResourcePackRepository runs during early Minecraft.startGame!)
            for (String fn : new String[]{"e", "field_110618_d", "dirResourcepacks"}) {
                try {
                    Field f = repoObj.getClass().getDeclaredField(fn);
                    f.setAccessible(true);
                    Object v = f.get(repoObj);
                    if (v instanceof File) {
                        fRepoDirResourcepacks = f;
                        return (File) v;
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private Method findMethodOpt(Class<?> owner, Class<?>[] params, String notch, String srg, String mcp) {
        for (String name : new String[]{notch, srg, mcp}) {
            Class<?> cur = owner;
            while (cur != null) {
                try {
                    Method m = cur.getDeclaredMethod(name, params);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException ignored) {
                    cur = cur.getSuperclass();
                }
            }
        }
        return null;
    }

    private Field findFieldOpt(Class<?> owner, String notch, String srg, String mcp) {
        try {
            return findField(owner, notch, srg, mcp);
        } catch (Throwable t) {
            return null;
        }
    }

    private MethodHandle unreflectOpt(MethodHandles.Lookup lookup, Class<?> owner, Class<?>[] params,
                                      String notch, String srg, String mcp) {
        try {
            return unreflectMethodParams(lookup, owner, params, notch, srg, mcp);
        } catch (Throwable t) {
            return null;
        }
    }

    private boolean classExists(String name) {
        try {
            Class.forName(name, false, gameLoader);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private Class<?> loadClass(String notch, String mcp) throws ClassNotFoundException {
        return Class.forName(obfuscated ? notch : mcp, false, gameLoader);
    }

    private Field findField(Class<?> owner, String notch, String srg, String mcp) throws NoSuchFieldException {
        String[] names = obfuscated ? new String[]{notch, srg, mcp} : new String[]{srg, mcp, notch};
        Class<?> current = owner;
        while (current != null && current != Object.class) {
            for (String candidate : names) {
                try {
                    Field f = current.getDeclaredField(candidate);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException ignored) {
                }
            }
            current = current.getSuperclass();
        }
        throw new NoSuchFieldException(owner.getName() + ": " + notch + " / " + srg);
    }

    private MethodHandle unreflectMethod(MethodHandles.Lookup lookup, Class<?> owner,
                                         String notch, String srg, String mcp) throws Exception {
        return unreflectMethodParams(lookup, owner, new Class<?>[0], notch, srg, mcp);
    }

    private MethodHandle unreflectMethodParams(MethodHandles.Lookup lookup, Class<?> owner, Class<?>[] params,
                                               String notch, String srg, String mcp) throws Exception {
        String[] names = obfuscated ? new String[]{notch, srg, mcp} : new String[]{srg, mcp, notch};
        Class<?> current = owner;
        while (current != null && current != Object.class) {
            for (String candidate : names) {
                try {
                    Method m = current.getDeclaredMethod(candidate, params);
                    m.setAccessible(true);
                    return MethodHandles.lookup().unreflect(m);
                } catch (NoSuchMethodException ignored) {
                }
            }
            current = current.getSuperclass();
        }
        throw new NoSuchMethodException(owner.getName() + ": " + notch + " / " + srg);
    }
}
