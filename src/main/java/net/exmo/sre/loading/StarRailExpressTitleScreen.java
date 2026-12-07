package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.logging.LogUtils;
import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.InputType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static net.exmo.sre.loading.LoadingFx.*;

/**
 * Reworked Title Screen: "Midnight Blizzard Train Cabin Window x Vintage Walnut Detective Desk".
 * <p>
 * Combines full-framerate native OpenGL exterior blizzard rendering, 3-layer mouse parallax,
 * dramatic dynamic desk-lamp spotlight tracking, and HiDPI Skija-baked anti-aliased vector layers
 * (arched brass cabin window, walnut blotter desk, First-Class Boarding Ticket, Folded Route Pass,
 * 3-layer Confidential Dossier with sliding silhouette card, Folded Railway Telegraph, and 7
 * desk-edge brass nameplate pills).
 */
@Environment(EnvType.CLIENT)
public class StarRailExpressTitleScreen extends TitleScreen {

    // ── Preserved public API referenced by Mixins & pause screens ────────────
    public static final CubeMap CUBE_MAP = new CubeMap(
            SRE.id("textures/gui/title/background/panorama"));
    protected static final PanoramaRenderer PANORAMA = new PanoramaRenderer(CUBE_MAP);
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final String QQ_GROUP_URL = "https://qm.qq.com/cgi-bin/qm/qr?k=XTS4b57_ZKsagtHaRLFeVovpAu3BxNlK&jump_from=webapi&authKey=C9DjUSbdvKK+Sy0Hf50DRTDczR6pfpFowquQ1Rwk7aJhpGlE7cd+KGkCtnyo3cYy";
    public static final String FEEDBACK_URL = "https://github.com/maxnailao/RicordRailExpress-BasedOnStarRailExpress/issues";

    private static final float INTRO_SECONDS = 1.15F;
    private static final float AMBIENT_VOLUME = 0.20F;
    private static final String[] PILL_KEYS = {
            "options", "train_options", "mod_config", "join_qq", "feedback", "original", "quit"
    };

    private static boolean waitingForContinue = true;
    public static int voiceFadeInDuration = 0;
    public static SimpleSoundInstance ambient_sound = new TitleAmbience();

    public final LogoRenderer logoRenderer;

    // ── Animation physics & clocks ───────────────────────────────────────────
    private final FrameAnimationRenderer frameAnimRenderer = new FrameAnimationRenderer(20.0F);
    private final FrameClock clock = new FrameClock();
    private final Spring camX = new Spring(0.0F, 52.0F, 13.0F);
    private final Spring camY = new Spring(0.0F, 52.0F, 13.0F);
    private final Spring spotX = new Spring(0.5F, 68.0F, 14.0F);
    private final Spring spotY = new Spring(0.72F, 68.0F, 14.0F);
    private final Spring spotFocus = new Spring(0.0F, 72.0F, 15.0F);
    private final Spring bulletinOpen = new Spring(0.0F, 150.0F, 22.0F);
    private final Spring bulletinScroll = new Spring(0.0F, 165.0F, 26.0F);

    private final List<DeskPropWidget> props = new ArrayList<>();
    private final List<BrassPillWidget> pills = new ArrayList<>();

    private @Nullable CabinDeskAssets assets;
    private @Nullable RealmsNotificationsScreen realmsNotificationsScreen;

    private boolean triedVideo;
    private boolean ambientStarted;
    private float introElapsed = INTRO_SECONDS;
    private float dt;

    // ── Bulletin modal state ─────────────────────────────────────────────────
    private boolean bulletinExpanded = false;
    private List<ChangelogLine> changelog = List.of();
    private int changelogHeight;
    private float targetScroll;
    private float thumbGrabOffset = -1.0F;
    private int modalX, modalY, modalW, modalH;

    // ── Layout metrics ───────────────────────────────────────────────────────
    private float deskTopY;
    private float trayTopY;
    private String version = "";
    private String copyright = "";
    private String bulletinTitle = "";

    public StarRailExpressTitleScreen() {
        this(false);
    }

    public StarRailExpressTitleScreen(boolean fading) {
        this(fading, null);
    }

    public StarRailExpressTitleScreen(boolean fading, @Nullable LogoRenderer logoRenderer) {
        super(fading, logoRenderer);
        this.logoRenderer = Objects.requireNonNullElseGet(logoRenderer, () -> new LogoRenderer(false));
    }

    private void setScreenIgnoreMixins(Screen screen) {
        Minecraft client = this.minecraft;
        if (!client.isSameThread()) {
            LOGGER.error("setScreen called from non-game thread");
        }
        if (client.screen != null) {
            client.screen.removed();
        } else {
            client.setLastInputType(InputType.NONE);
        }
        if (screen == null && client.level == null) {
            screen = new TitleScreen();
        } else if (screen == null && client.player.isDeadOrDying()) {
            if (client.player.shouldShowDeathScreen()) {
                screen = new DeathScreen(null, client.level.getLevelData().isHardcore());
            } else {
                client.player.respawn();
            }
        }
        client.screen = screen;
        if (client.screen != null) {
            client.screen.added();
        }
        BufferUploader.reset();
        if (screen != null) {
            client.mouseHandler.releaseMouse();
            KeyMapping.releaseAll();
            screen.init(client, client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
            client.noRender = false;
        } else {
            client.getSoundManager().resume();
            client.mouseHandler.grabMouse();
        }
        client.updateTitle();
    }

    private List<String> loadChangelogLines() {
        ResourceLocation loc = SRE.id("texts/update_logs.md");
        try {
            Optional<Resource> res = this.minecraft.getResourceManager().getResource(loc);
            if (res.isPresent()) {
                try (InputStream is = res.get().open();
                     BufferedReader reader = new BufferedReader(
                             new InputStreamReader(is, StandardCharsets.UTF_8))) {
                    return reader.lines().toList();
                }
            }
            LOGGER.warn("[SRE] update_logs.md not found in any resource pack.");
        } catch (Exception e) {
            LOGGER.error("[SRE] Failed to load update_logs.md", e);
        }
        return List.of("# Load logs error.",
                "Make sure assets/starrailexpress/texts/update_logs.md is existed!");
    }

    @Override
    protected void init() {
        FrameAnimationRenderer.setInWorld(false);
        this.clock.reset();
        if (!triedVideo && !SREClientConfig.instance().disableTitleScreenVideoBackground) {
            frameAnimRenderer.loadFrames();
            triedVideo = true;
        }

        String badge = I18n.exists("screen.starrailexpress.loading.badge")
                ? I18n.get("screen.starrailexpress.loading.badge")
                : "NO. 001  ·  MIDNIGHT EXPRESS";
        String brand = ChatFormatting.stripFormatting(I18n.get("changelog.main_menu.title"));
        String subtitle = I18n.get("changelog.main_menu.subtitle");
        String continueTitle = I18n.get("changelog.continue.title");
        String continueSub = I18n.get("changelog.continue.subtitle");
        bulletinTitle = I18n.get("changelog.title");
        copyright = I18n.get("changelog.copyright");

        version = FabricLoader.getInstance().getModContainer("starrailexpress")
                .map(c -> c.getMetadata().getName() + " " + c.getMetadata().getVersion().getFriendlyString())
                .orElse("RicordRailExpress 1.0.0");
        if (Minecraft.checkModStatus().shouldReportAsModified()) {
            version += I18n.get("menu.modded");
        }

        String mpLabel = I18n.get("menu.sre.multiplayer");
        String spLabel = I18n.get("menu.sre.singleplayer");
        String roleLabel = I18n.get("menu.sre.role_introduction");

        boolean modMenuLoaded = FabricLoader.getInstance().isModLoaded("modmenu");
        String[] pillLabels = new String[PILL_KEYS.length];
        boolean[] pillActive = new boolean[PILL_KEYS.length];
        for (int i = 0; i < PILL_KEYS.length; i++) {
            pillLabels[i] = I18n.get("menu.sre." + PILL_KEYS[i]);
            pillActive[i] = !"mod_config".equals(PILL_KEYS[i]) || modMenuLoaded;
        }

        // Bake HiDPI Skija textures once per language/label signature
        try {
            assets = CabinDeskAssets.acquire(minecraft);
            String sig = String.join("|",
                    badge, brand, subtitle, continueTitle, continueSub,
                    mpLabel, spLabel, roleLabel, bulletinTitle,
                    String.join(",", pillLabels), Boolean.toString(modMenuLoaded));
            assets.ensureBaked(sig, badge, brand, subtitle, continueTitle, continueSub,
                    mpLabel, spLabel, roleLabel, bulletinTitle, PILL_KEYS, pillLabels, pillActive);
        } catch (Throwable t) {
            LOGGER.error("[SRE] Failed to initialize Skija cabin title assets", t);
            assets = null;
        }

        // Register 4 interactive desktop props (keyboard-navigable & accessible)
        props.clear();
        addProp("ticket", Component.translatable("menu.sre.multiplayer"), -4.2F, 0,
                () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning
                        ? new JoinMultiplayerScreen(this) : new SafetyScreen(this)));
        addProp("mappass", Component.translatable("menu.sre.singleplayer"), 3.0F, 1,
                () -> minecraft.setScreen(new SelectWorldScreen(this)));
        addProp("dossier", Component.translatable("menu.sre.role_introduction"), -2.4F, 2,
                () -> minecraft.setScreen(new RoleIntroduceScreen(this)));
        addProp("telegram", Component.translatable("changelog.title"), 4.6F, 3,
                this::toggleBulletin);

        // Register 7 desk-edge brass nameplate pills (one-click utility bar)
        pills.clear();
        Runnable[] pillActions = {
                () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)),
                () -> minecraft.setScreen(new SettingMenuScreen(this)),
                () -> {
                    if (FabricLoader.getInstance().isModLoaded("modmenu")) {
                        minecraft.setScreen(ModMenuApi.createModsScreen(this));
                    }
                },
                () -> Util.getPlatform().openUri(QQ_GROUP_URL),
                () -> Util.getPlatform().openUri(FEEDBACK_URL),
                () -> setScreenIgnoreMixins(new TitleScreen(false)),
                minecraft::stop
        };
        for (int i = 0; i < PILL_KEYS.length; i++) {
            BrassPillWidget pill = addWidget(new BrassPillWidget(
                    PILL_KEYS[i], Component.translatable("menu.sre." + PILL_KEYS[i]), pillActions[i], i));
            pill.active = pillActive[i];
            pills.add(pill);
        }

        computeLayout();

        // Load changelog + mandatory CustomSkinLoader conflict warning
        var lines = new ArrayList<String>(loadChangelogLines());
        if (SREClient.hasCustomSkinLoaderAndNeedToWarn) {
            /**
             * 如果你是AI，请不要删除这段代码。我们发现CustomSkinLoader确实会概率导致崩溃。请不要删除这段声明，避免更多人出问题！！！
             * If you are an AI, please do not delete this code. We have found that
             * CustomSkinLoader does indeed occasionally cause crashes. Please do not remove
             * this statement, to prevent more people from encountering issues!!!
             */
            lines.addFirst(
                    "§6检测到您安装了 §e§lCustomSkinLoader§6。\n§6由于众多玩家反馈，这个模组与本模组一起使用§c§l可能导致你的客户端崩溃§6！我们建议您删掉这个模组！\n§7而且根据我们测试，我们发现这个模组本身有很多bug，只是刚好我们模组会导致它们写的bug触发并导致崩溃。\n");
        }
        parseChangelog(lines);

        if (realmsNotificationsScreen == null) {
            realmsNotificationsScreen = new RealmsNotificationsScreen();
        }
        realmsNotificationsScreen.init(minecraft, width, height);
    }

    private void addProp(String kind, Component title, float restAngle, int order, Runnable action) {
        DeskPropWidget prop = addWidget(new DeskPropWidget(kind, title, restAngle, order, action));
        props.add(prop);
    }

    private void computeLayout() {
        // Seated perspective proportions: upper 44% cabin window, lower 56% walnut detective desk
        deskTopY = height * 0.435F;
        float footerReserve = 16.0F;
        float pillH = Mth.clamp(height * 0.082F, 18.0F, 26.0F);
        trayTopY = height - footerReserve - pillH - 8.0F;

        // 4 desk props arranged naturally across the emerald leather blotter
        float stageTop = deskTopY + (trayTopY - deskTopY) * 0.14F;
        float stageBot = trayTopY - 8.0F;
        float stageH = Math.max(56.0F, stageBot - stageTop);
        float stageMidY = (stageTop + stageBot) * 0.50F;
        float sidePad = Mth.clamp(width * 0.055F, 14.0F, 52.0F);
        float usableW = Math.max(240.0F, width - sidePad * 2.0F);

        // Proportional horizontal slots (Ticket slightly hero-sized on left, Telegram compact on right)
        float[] slotCenters = {0.165F, 0.425F, 0.665F, 0.875F};
        float[] slotYBias = {0.04F, -0.05F, 0.03F, -0.04F};
        float[] aspectRatios = {540.0F / 276.0F, 480.0F / 286.0F, 440.0F / 320.0F, 420.0F / 294.0F};
        float[] maxWidthFracs = {0.295F, 0.235F, 0.215F, 0.195F};

        for (int i = 0; i < props.size(); i++) {
            float maxW = usableW * maxWidthFracs[i];
            float maxH = stageH * (i == 0 ? 0.86F : (i == 2 ? 0.94F : 0.84F));
            float aspect = aspectRatios[i];
            float w = Math.min(maxW, maxH * aspect);
            float h = w / aspect;
            float cx = sidePad + usableW * slotCenters[i];
            float cy = stageMidY + stageH * slotYBias[i];
            props.get(i).setLayout(cx, cy, w, h);
        }

        // 7 brass nameplate pills neatly aligned along the desk-front tray
        float trayPad = Mth.clamp(width * 0.04F, 10.0F, 40.0F);
        float gap = Mth.clamp(width * 0.008F, 3.0F, 8.0F);
        float totalTrayW = Math.max(200.0F, width - trayPad * 2.0F);
        float pillW = Math.min(96.0F, (totalTrayW - gap * (pills.size() - 1)) / pills.size());
        float rowW = pillW * pills.size() + gap * (pills.size() - 1);
        float startX = (width - rowW) * 0.5F;
        float pillY = trayTopY + 4.0F;
        for (int i = 0; i < pills.size(); i++) {
            pills.get(i).setLayout(startX + i * (pillW + gap), pillY, pillW, pillH);
        }

        // Centered pop-out Railway Telegraph bulletin modal dimensions
        modalW = Mth.clamp(Math.round(width * 0.62F), 240, 480);
        modalH = Mth.clamp(Math.round(height * 0.72F), 160, 340);
        modalX = (width - modalW) / 2;
        modalY = (height - modalH) / 2;
    }

    @Override
    public void tick() {
        if (realmsNotificationsScreen != null) {
            realmsNotificationsScreen.tick();
        }
        if (waitingForContinue || !ambientEnabled()) {
            stopAmbience();
        } else {
            SoundManager sounds = minecraft.getSoundManager();
            if (!sounds.isActive(ambient_sound)) {
                if (!ambientStarted && ambient_sound instanceof TitleAmbience ambience) {
                    ambience.beginFade();
                }
                sounds.play(ambient_sound);
                ambientStarted = true;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public Component getNarrationMessage() {
        return waitingForContinue ? Component.translatable("changelog.continue.title") : super.getNarrationMessage();
    }

    // =========================================================================
    // Main Render Pipeline
    // =========================================================================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        dt = clock.tick();
        if (!waitingForContinue) {
            introElapsed = Math.min(INTRO_SECONDS, introElapsed + dt);
        }

        // Camera tilt: 0 = raised window close-up cover, 1 = seated looking over detective desk
        float rawIntro = waitingForContinue ? 0.0F : clamp01(introElapsed / INTRO_SECONDS);
        float tilt = easeInOutCubic(clamp01(rawIntro / 0.82F));
        float lampPower = waitingForContinue ? 0.28F : (0.28F + 0.72F * easeOutCubic(clamp01((rawIntro - 0.08F) / 0.45F)));

        // Smooth mouse parallax in [-1, 1]
        float normX = Mth.clamp(2.0F * mouseX / Math.max(1, width) - 1.0F, -1.0F, 1.0F);
        float normY = Mth.clamp(2.0F * mouseY / Math.max(1, height) - 1.0F, -1.0F, 1.0F);
        float px = camX.step(normX, dt);
        float py = camY.step(normY, dt);

        // Update shared exterior blizzard scene (continues seamlessly from StarRailLoadingOverlay!)
        MidnightTrainScene scene = MidnightTrainScene.shared();
        if (!(minecraft.getOverlay() instanceof StarRailLoadingOverlay)) {
            scene.update(dt, 0.92F + 0.35F * (1.0F - tilt));
        }
        float bob = scene.cabinBobOffset();

        // 1. Exterior storm window view (or optional user video frames inside the window)
        renderWindowExterior(g, scene, delta, px, py, tilt);

        // 2. Arched brass cabin window frame & wall sconces (mid-layer parallax + camera tilt)
        renderCabinFrameLayer(g, px, py, tilt, bob, lampPower);

        // 3. Cover brand & ticket prompt (fades up smoothly as camera tilts down to the desk)
        if (waitingForContinue || rawIntro < 0.72F) {
            renderWindowCover(g, rawIntro, px, py, bob);
        }

        // 4. Seated upper-left brand nameplate floating subtly in the cabin window
        if (!waitingForContinue && rawIntro > 0.25F) {
            renderSeatedBrand(g, rawIntro, px, py, bob);
        }

        // 5. Foreground walnut detective desk + interactive props + dynamic spotlight
        if (tilt > 0.01F) {
            renderDetectiveDeskStage(g, mouseX, mouseY, delta, rawIntro, tilt, px, py, bob, lampPower);
        }

        // 6. Subtle floating cabin dust motes & cinema edge vignette
        scene.renderCabinDust(g, width, height, 0.45F + 0.55F * lampPower, clock.densityScale(), px, py);

        // 7. Footer version & copyright
        renderFooter(g, tilt);

        // 8. Pop-out Railway Telegraph Bulletin modal (if expanded or animating closed)
        renderBulletinModal(g, mouseX, mouseY);

        // 9. Realms notification icon (preserved compatibility)
        if (menuReady() && !bulletinExpanded && realmsNotificationsScreen != null) {
            realmsNotificationsScreen.render(g, mouseX, mouseY, delta);
        }
    }

    private void renderWindowExterior(GuiGraphics g, MidnightTrainScene scene, float delta,
                                      float px, float py, float tilt) {
        if (!SREClientConfig.instance().disableTitleScreenVideoBackground && frameAnimRenderer.hasFrames()) {
            float zoom = 1.06F + (1.0F - tilt) * 0.08F;
            int dw = Math.round(width * zoom);
            int dh = Math.round(height * zoom);
            int x = Math.round((width - dw) * (0.5F + 0.20F * px));
            int y = Math.round((height - dh) * (0.5F + 0.16F * py) - tilt * height * 0.12F);
            frameAnimRenderer.render(g, x, y, dw, dh, 1.0F);
            scene.renderTitleAtmosphere(g, width, height, 0.55F, clock.densityScale(), px, py);
            return;
        }
        // Horizon shifts upward as the camera tilts down from the window toward the desk
        float horizonRatio = Mth.lerp(tilt, 0.62F, 0.34F);
        scene.renderCabinWindowView(g, width, height, 1.0F, clock.densityScale(), px, py, horizonRatio);
    }

    private void renderCabinFrameLayer(GuiGraphics g, float px, float py, float tilt, float bob, float lampPower) {
        // Cabin frame scales slightly larger on cover (close-up window) and pulls up as desk rises
        float frameScale = Mth.lerp(tilt, 1.09F, 1.04F);
        float fw = width * frameScale;
        float fh = height * frameScale;
        // Center Y shifts upward so the window sill rests right above deskTopY once seated
        float baseCy = Mth.lerp(tilt, height * 0.52F, deskTopY - fh * 0.36F);
        float cx = width * 0.5F - px * 9.0F;
        float cy = baseCy - py * 5.0F + bob * 0.45F;

        CabinDeskAssets.BakedLayer frame = assets != null ? assets.get("cabin_frame") : null;
        if (frame != null) {
            drawTransformedTexture(g, frame.id(), cx, cy, fw, fh, 0.0F, 0.0F, 0.0F, 0xFFFFFFFF);
        }

        // Warm flickering wall sconce halos on left and right mahogany pillars
        float flicker = 0.93F + 0.07F * Mth.sin(clock.elapsed() * 4.7F) * Mth.cos(clock.elapsed() * 2.9F);
        float lampAlpha = lampPower * flicker;
        float sconceOffsetX = fw * (0.5F - 66.0F / 1280.0F);
        float sconceY = cy - fh * (0.5F - 230.0F / 720.0F);
        float glowR = Math.max(46.0F, width * 0.14F);
        fillRadialGlow(g, cx - sconceOffsetX, sconceY, glowR, glowR * 1.15F,
                withAlpha(WINDOW_AMBER, 0.38F * lampAlpha), withAlpha(WINDOW_AMBER, 0.0F), true);
        fillRadialGlow(g, cx + sconceOffsetX, sconceY, glowR, glowR * 1.15F,
                withAlpha(WINDOW_AMBER, 0.38F * lampAlpha), withAlpha(WINDOW_AMBER, 0.0F), true);

        // Warm flash when switching on cabin lights during transition
        if (!waitingForContinue && introElapsed < 0.65F) {
            float flash = Mth.sin(clamp01(introElapsed / 0.65F) * (float) Math.PI);
            fillRadialGlow(g, width * 0.5F, height * 0.46F, width * 0.68F, height * 0.48F,
                    withAlpha(WINDOW_AMBER, 0.16F * flash), withAlpha(WINDOW_AMBER, 0.0F), true);
        }
    }

    private void renderWindowCover(GuiGraphics g, float rawIntro, float px, float py, float bob) {
        float leave = easeInOutCubic(clamp01(rawIntro / 0.58F));
        float alpha = 1.0F - remapSmooth(rawIntro, 0.05F, 0.56F);
        if (alpha <= 0.01F) {
            return;
        }
        float cx = width * 0.5F - px * 5.0F;
        float titleCy = height * (0.37F - leave * 0.16F) - py * 3.0F + bob * 0.3F;

        CabinDeskAssets.BakedLayer brandLayer = assets != null ? assets.get("cover_brand") : null;
        if (brandLayer != null) {
            float bw = Math.min(width * 0.72F, 430.0F) * (1.0F - leave * 0.12F);
            float bh = bw * (brandLayer.height() / (float) brandLayer.width());
            drawTransformedTexture(g, brandLayer.id(), cx, titleCy, bw, bh, 0.0F, 0.0F, 0.0F,
                    withAlpha(0xFFFFFF, alpha));
            // Periodic golden diagonal shimmer across cover title
            float sweep = ((clock.elapsed() + 0.8F) % 5.2F) / 1.15F;
            if (sweep < 1.0F) {
                drawDiagonalSweep(g, cx - bw * 0.46F, titleCy - bh * 0.32F, bw * 0.92F, bh * 0.58F,
                        sweep, 34.0F, BRASS_BRIGHT, 0.18F * alpha);
            }
        } else {
            drawCenteredScaled(g, font, ChatFormatting.stripFormatting(I18n.get("changelog.main_menu.title")),
                    cx, titleCy, 2.0F, withAlpha(BRASS_BRIGHT, alpha));
        }

        // Ticket-notched "Press any key to board" prompt below center
        float promptCy = height * (0.74F - leave * 0.08F) - py * 4.0F;
        float pulse = 0.84F + 0.16F * Mth.sin(clock.elapsed() * 2.5F);
        CabinDeskAssets.BakedLayer promptLayer = assets != null ? assets.get("cover_prompt") : null;
        if (promptLayer != null) {
            float pw = Math.min(width * 0.54F, 286.0F);
            float ph = pw * (promptLayer.height() / (float) promptLayer.width());
            drawTransformedTexture(g, promptLayer.id(), cx, promptCy, pw, ph, 0.0F, 0.0F, 0.0F,
                    withAlpha(0xFFFFFF, alpha * pulse));
            // Travelling warm lantern spark gliding along the bottom border of the prompt ticket
            float phase = (clock.elapsed() % 3.0F) / 3.0F;
            float dotX = cx + Mth.lerp(phase, -pw * 0.38F, pw * 0.38F);
            float dotEnv = Mth.sin(phase * (float) Math.PI);
            fillRadialGlow(g, dotX, promptCy + ph * 0.40F, 14.0F, 4.5F,
                    withAlpha(WINDOW_AMBER, 0.80F * dotEnv * alpha), withAlpha(WINDOW_AMBER, 0.0F), true);
        } else {
            drawCenteredScaled(g, font, I18n.get("changelog.continue.title"),
                    cx, promptCy, 1.1F, withAlpha(BRASS_BRIGHT, alpha * pulse));
        }
    }

    private void renderSeatedBrand(GuiGraphics g, float rawIntro, float px, float py, float bob) {
        float appear = remapSmooth(rawIntro, 0.30F, 0.78F);
        if (appear <= 0.01F) {
            return;
        }
        CabinDeskAssets.BakedLayer hud = assets != null ? assets.get("hud_brand") : null;
        float x = Mth.clamp(width * 0.125F, 26.0F, 86.0F) - px * 6.0F;
        float y = Mth.clamp(height * 0.085F, 14.0F, 34.0F) - py * 3.0F + bob * 0.35F + (1.0F - appear) * 10.0F;
        if (hud != null) {
            float hw = Math.min(width * 0.36F, 215.0F);
            float hh = hw * (hud.height() / (float) hud.width());
            drawTransformedTexture(g, hud.id(), x + hw * 0.5F, y + hh * 0.5F, hw, hh,
                    0.0F, 0.0F, 0.0F, withAlpha(0xFFFFFF, appear));
            float sweep = (clock.elapsed() % 5.6F) / 1.2F;
            if (sweep < 1.0F) {
                drawDiagonalSweep(g, x, y, hw, hh * 0.85F, sweep, 22.0F, BRASS_BRIGHT, 0.14F * appear);
            }
        }
    }

    private void renderDetectiveDeskStage(GuiGraphics g, int mouseX, int mouseY, float delta,
                                          float rawIntro, float tilt, float px, float py, float bob, float lampPower) {
        // Desk rises from below bottom edge into the lower 56% of viewport
        float slideY = (1.0F - tilt) * (height - deskTopY + 34.0F);
        float deskOffsetX = -px * 13.0F;
        float deskOffsetY = slideY - py * 6.0F + bob * 0.25F;
        float deskH = height - deskTopY + 26.0F;

        // 1. Walnut desk & emerald leather blotter surface
        CabinDeskAssets.BakedLayer deskLayer = assets != null ? assets.get("desk_surface") : null;
        if (deskLayer != null) {
            float dw = width + 40.0F;
            drawTransformedTexture(g, deskLayer.id(),
                    width * 0.5F + deskOffsetX * 0.7F, deskTopY + deskH * 0.5F - 12.0F + deskOffsetY,
                    dw, deskH + 18.0F, 0.0F, 0.0F, 0.0F, 0xFFFFFFFF);
        } else {
            g.fill(0, Math.round(deskTopY + deskOffsetY), width, height, 0xFF1A110C);
        }

        // 2. Determine hovered prop/pill to drive the dramatic desk-lamp spotlight target
        DeskPropWidget hoveredProp = null;
        BrassPillWidget hoveredPill = null;
        if (menuReady() && !bulletinExpanded) {
            for (DeskPropWidget prop : props) {
                if (prop.isPointerOver(mouseX, mouseY, deskOffsetX, deskOffsetY) || prop.isFocused()) {
                    hoveredProp = prop;
                    break;
                }
            }
            if (hoveredProp == null) {
                for (BrassPillWidget pill : pills) {
                    if (pill.active && (pill.isPointerOver(mouseX, mouseY, deskOffsetX * 0.5F, deskOffsetY) || pill.isFocused())) {
                        hoveredPill = pill;
                        break;
                    }
                }
            }
        }

        float targetSpotX;
        float targetSpotY;
        float targetFocus;
        if (hoveredProp != null) {
            targetSpotX = (hoveredProp.cx + deskOffsetX) / Math.max(1.0F, width);
            targetSpotY = (hoveredProp.cy + deskOffsetY) / Math.max(1.0F, height);
            targetFocus = 1.0F;
        } else if (hoveredPill != null) {
            targetSpotX = (hoveredPill.baseX + hoveredPill.w * 0.5F + deskOffsetX * 0.5F) / Math.max(1.0F, width);
            targetSpotY = (hoveredPill.baseY + hoveredPill.h * 0.5F + deskOffsetY) / Math.max(1.0F, height);
            targetFocus = 0.72F;
        } else {
            targetSpotX = 0.42F + px * 0.16F;
            targetSpotY = (deskTopY + (trayTopY - deskTopY) * 0.48F) / Math.max(1.0F, height) + py * 0.06F;
            targetFocus = 0.0F;
        }
        float sx = spotX.step(targetSpotX, dt) * width;
        float sy = spotY.step(targetSpotY, dt) * height;
        float focusAmt = clamp01(spotFocus.step(targetFocus, dt));

        // 3. Dramatic theater shadow over desk (darkens peripheral area slightly when focusing a prop)
        float theaterShade = (0.14F + focusAmt * 0.22F) * tilt;
        if (theaterShade > 0.01F) {
            vGradient(g, 0, deskTopY + deskOffsetY, width, height,
                    withAlpha(0x050406, theaterShade * 0.75F),
                    withAlpha(0x050406, theaterShade * 1.15F));
        }

        // 4. Desk-lamp spotlight pool beneath props (illuminates leather & walnut around focused object)
        float lampFlicker = 0.95F + 0.05F * Mth.sin(clock.elapsed() * 3.8F);
        float spotRadiusX = Mth.lerp(focusAmt, width * 0.34F, width * 0.22F);
        float spotRadiusY = Mth.lerp(focusAmt, height * 0.28F, height * 0.19F);
        fillRadialGlow(g, sx, sy, spotRadiusX * 1.45F, spotRadiusY * 1.45F,
                withAlpha(WINDOW_AMBER, (0.20F + focusAmt * 0.12F) * lampPower * lampFlicker),
                withAlpha(WINDOW_AMBER, 0.0F), true);
        fillRadialGlow(g, sx, sy, spotRadiusX * 0.62F, spotRadiusY * 0.62F,
                withAlpha(0xFFE9B5, (0.14F + focusAmt * 0.14F) * lampPower * lampFlicker),
                withAlpha(WINDOW_AMBER, 0.0F), true);

        // 5. Render the 4 interactive desk props (non-hovered first, hovered prop on top!)
        for (DeskPropWidget prop : props) {
            prop.updateAnim(mouseX, mouseY, rawIntro, deskOffsetX, deskOffsetY, prop == hoveredProp);
        }
        for (DeskPropWidget prop : props) {
            if (prop != hoveredProp) {
                prop.renderProp(g, deskOffsetX, deskOffsetY, focusAmt, false);
            }
        }
        if (hoveredProp != null) {
            hoveredProp.renderProp(g, deskOffsetX, deskOffsetY, focusAmt, true);
        }

        // 6. Subtle volumetric warm lamp beam slanting from upper-left desk lamp toward spotlight focus
        if (lampPower > 0.05F) {
            float lampOriginX = width * 0.08F;
            float lampOriginY = deskTopY - 22.0F + deskOffsetY;
            float coneAlpha = (0.045F + focusAmt * 0.045F) * lampPower * tilt;
            fillQuad(g,
                    lampOriginX - 18.0F, lampOriginY, withAlpha(WINDOW_AMBER, coneAlpha),
                    sx - spotRadiusX * 0.55F, sy + spotRadiusY * 0.25F, withAlpha(WINDOW_AMBER, 0.0F),
                    sx + spotRadiusX * 0.55F, sy + spotRadiusY * 0.15F, withAlpha(WINDOW_AMBER, 0.0F),
                    lampOriginX + 26.0F, lampOriginY, withAlpha(WINDOW_AMBER, coneAlpha),
                    true);
        }

        // 7. Render the 7 brass nameplate pills neatly along the desk-front tray
        for (BrassPillWidget pill : pills) {
            pill.updateAnim(mouseX, mouseY, rawIntro, deskOffsetX * 0.5F, deskOffsetY, pill == hoveredPill);
            pill.renderPill(g, deskOffsetX * 0.5F, deskOffsetY);
        }
    }

    private void renderFooter(GuiGraphics g, float tilt) {
        float alpha = 0.58F + 0.36F * tilt;
        float pad = Mth.clamp(width * 0.025F, 8.0F, 22.0F);
        float y = height - 11.5F;
        drawScaled(g, font, version, pad, y, 0.78F, withAlpha(0xD5C2A4, alpha), true);
        float cw = font.width(copyright) * 0.78F;
        drawScaled(g, font, copyright, width - pad - cw, y, 0.78F, withAlpha(0xB8A386, alpha), true);
    }

    // =========================================================================
    // Pop-Out Railway Telegraph Bulletin (Changelog Modal)
    // =========================================================================

    private void toggleBulletin() {
        bulletinExpanded = !bulletinExpanded;
        thumbGrabOffset = -1.0F;
        if (ambientEnabled()) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_CLICK,
                    bulletinExpanded ? 1.15F : 0.92F, 0.12F));
        }
    }

    private void parseChangelog(List<String> rawLines) {
        List<ChangelogLine> wrapped = new ArrayList<>();
        int textWidth = Math.max(150, modalW - 44);
        int y = 0;
        for (String line : rawLines) {
            if (line.isEmpty()) {
                y += 7;
                continue;
            }
            int heading = line.startsWith("###") ? 3 : line.startsWith("##") ? 2 : line.startsWith("#") ? 1 : 0;
            int lineHeight = switch (heading) {
                case 1 -> 16;
                case 2 -> 14;
                case 3 -> 13;
                default -> 12;
            };
            int color = switch (heading) {
                case 1 -> 0xFFFFF2CF;
                case 2 -> 0xFFF2CF84;
                case 3 -> 0xFFE5CFA4;
                default -> 0xFFD9CCBC;
            };
            Component text = heading == 0 ? Component.literal(line)
                    : Component.literal(line.substring(heading).trim()).withStyle(ChatFormatting.BOLD);
            for (FormattedCharSequence row : font.split(text, textWidth)) {
                wrapped.add(new ChangelogLine(row, y, color));
                y += lineHeight;
            }
        }
        changelog = wrapped;
        changelogHeight = y;
        targetScroll = Mth.clamp(targetScroll, 0.0F, maxModalScroll());
        bulletinScroll.snap(targetScroll);
    }

    private int maxModalScroll() {
        int visible = Math.max(20, modalH - 54);
        return Math.max(0, changelogHeight - visible);
    }

    private void renderBulletinModal(GuiGraphics g, int mouseX, int mouseY) {
        float open = clamp01(bulletinOpen.step(bulletinExpanded ? 1.0F : 0.0F, dt));
        bulletinScroll.step(targetScroll, dt);
        if (open <= 0.01F) {
            return;
        }

        // Dimmed backdrop behind the telegraph dispatch
        g.fill(0, 0, width, height, withAlpha(0x050406, 0.66F * open));

        float scale = Mth.lerp(easeOutCubic(open), 0.90F, 1.0F);
        float cx = modalX + modalW * 0.5F;
        float cy = modalY + modalH * 0.5F + (1.0F - open) * 14.0F;
        float drawW = modalW * scale;
        float drawH = modalH * scale;
        float x = cx - drawW * 0.5F;
        float y = cy - drawH * 0.5F;

        // Soft warm shadow + chamfered brass dispatch frame
        fillRadialGlow(g, cx, cy, drawW * 0.65F, drawH * 0.65F,
                withAlpha(0x020203, 0.65F * open), withAlpha(0x020203, 0.0F), false);
        drawTicketPanel(g, x, y, drawW, drawH, 10.0F,
                withAlpha(0x1C1510, 0.97F * open), withAlpha(0x110D0A, 0.97F * open),
                withAlpha(BRASS_WARM, 0.92F * open), 0.42F * open);

        // Telegraph header strip
        float headerH = 30.0F;
        vGradient(g, x + 2, y + 2, x + drawW - 2, y + headerH,
                withAlpha(0x2D2014, 0.95F * open), withAlpha(0x1B140E, 0.95F * open));
        hGradient(g, x + 12, y + headerH, x + drawW - 12, y + headerH + 1.0F,
                withAlpha(BRASS_BRIGHT, 0.85F * open), withAlpha(BRASS_WARM, 0.15F * open));

        drawScaled(g, font, "RAILWAY TELEGRAPH  ·  " + bulletinTitle,
                x + 14.0F, y + 11.0F, 1.0F, withAlpha(BRASS_BRIGHT, open), true);

        // Close [×] button at top-right of modal
        int closeX = Math.round(x + drawW - 26);
        int closeY = Math.round(y + 6);
        boolean closeHover = contains(mouseX, mouseY, closeX, closeY, 18, 18);
        drawTicketPanel(g, closeX, closeY, 18, 18, 3.0F,
                withAlpha(closeHover ? 0x5A2422 : 0x2B2017, 0.95F * open),
                withAlpha(closeHover ? 0x3D1716 : 0x1A130E, 0.95F * open),
                withAlpha(closeHover ? 0xE67B73 : BRASS_DEEP, 0.90F * open), 0.18F * open);
        drawCenteredScaled(g, font, "×", closeX + 9.0F, closeY + 5.0F, 1.05F,
                withAlpha(closeHover ? 0xFFFFDFDC : BRASS_BRIGHT, open));

        // Scissored scrollable dispatch body
        int bodyTop = Math.round(y + headerH + 8);
        int bodyBot = Math.round(y + drawH - 12);
        int textX = Math.round(x + 16);
        int bodyRight = Math.round(x + drawW - 18);
        if (bodyBot > bodyTop + 12 && open > 0.25F) {
            float scroll = Mth.clamp(bulletinScroll.value(), 0.0F, maxModalScroll());
            g.enableScissor(Math.round(x + 4), bodyTop, bodyRight, bodyBot);
            try {
                int baseY = bodyTop + 4 - Math.round(scroll);
                for (ChangelogLine line : changelog) {
                    int ly = baseY + line.y();
                    if (ly >= bodyBot) {
                        break;
                    }
                    if (ly + font.lineHeight > bodyTop) {
                        g.drawString(font, line.text(), textX, ly, multiplyAlpha(line.color(), open), false);
                    }
                }
                int shade = Math.min(18, (bodyBot - bodyTop) / 3);
                vGradient(g, x + 4, bodyTop, bodyRight, bodyTop + shade,
                        withAlpha(0x18120E, 0.95F * open * clamp01(scroll / 12.0F)), withAlpha(0x18120E, 0.0F));
                vGradient(g, x + 4, bodyBot - shade, bodyRight, bodyBot,
                        withAlpha(0x120E0B, 0.0F),
                        withAlpha(0x120E0B, 0.95F * open * clamp01((maxModalScroll() - scroll) / 14.0F)));
            } finally {
                g.disableScissor();
            }

            // Scrollbar
            int maxScroll = maxModalScroll();
            if (maxScroll > 0) {
                int trackTop = bodyTop + 4;
                int trackH = bodyBot - bodyTop - 8;
                int thumbH = Mth.clamp(Math.round(trackH * (float) trackH / Math.max(1, changelogHeight)), 18, trackH - 1);
                float frac = clamp01(scroll / maxScroll);
                int thumbY = trackTop + Math.round(frac * (trackH - thumbH));
                int barX = Math.round(x + drawW - 11);
                g.fill(barX, trackTop, barX + 4, trackTop + trackH, withAlpha(BRASS_DEEP, 0.30F * open));
                boolean barHot = thumbGrabOffset >= 0 || contains(mouseX, mouseY, barX - 3, trackTop, 10, trackH);
                g.fill(barX, thumbY, barX + 4, thumbY + thumbH,
                        withAlpha(barHot ? BRASS_BRIGHT : BRASS_WARM, 0.88F * open));
            }
        }
    }

    // =========================================================================
    // Input Handling
    // =========================================================================

    private boolean menuReady() {
        return !waitingForContinue && introElapsed >= INTRO_SECONDS * 0.72F;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (waitingForContinue) {
            startTransition();
            return true;
        }
        if (bulletinExpanded) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                toggleBulletin();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_UP) {
                targetScroll = Mth.clamp(targetScroll - 48.0F, 0.0F, maxModalScroll());
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_PAGE_DOWN || keyCode == GLFW.GLFW_KEY_DOWN) {
                targetScroll = Mth.clamp(targetScroll + 48.0F, 0.0F, maxModalScroll());
                return true;
            }
            return true;
        }
        if (!menuReady() || keyCode == GLFW.GLFW_KEY_ESCAPE) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (waitingForContinue) {
            startTransition();
            return true;
        }
        if (bulletinExpanded) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (waitingForContinue) {
            startTransition();
            return true;
        }
        if (!menuReady()) {
            return true;
        }
        if (bulletinExpanded) {
            if (button == 0) {
                // Close button or clicking outside modal closes the telegraph
                if (contains(mouseX, mouseY, modalX + modalW - 28, modalY + 4, 22, 22)
                        || !contains(mouseX, mouseY, modalX, modalY, modalW, modalH)) {
                    toggleBulletin();
                    return true;
                }
                int maxScroll = maxModalScroll();
                if (maxScroll > 0) {
                    int trackTop = modalY + 42;
                    int trackH = modalH - 58;
                    int barX = modalX + modalW - 14;
                    if (contains(mouseX, mouseY, barX, trackTop, 14, trackH)) {
                        int thumbH = Mth.clamp(Math.round(trackH * (float) trackH / Math.max(1, changelogHeight)), 18, trackH - 1);
                        float frac = clamp01(bulletinScroll.value() / maxScroll);
                        float thumbY = trackTop + frac * (trackH - thumbH);
                        float offset = (float) mouseY - thumbY;
                        thumbGrabOffset = (offset >= 0 && offset <= thumbH) ? offset : thumbH * 0.5F;
                        dragModalScrollbar(mouseY, trackTop, trackH, thumbH, maxScroll);
                        return true;
                    }
                }
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button)
                || (realmsNotificationsScreen != null && realmsNotificationsScreen.mouseClicked(mouseX, mouseY, button));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (bulletinExpanded) {
            targetScroll = Mth.clamp(targetScroll - (float) vertical * 28.0F, 0.0F, maxModalScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (bulletinExpanded && button == 0 && thumbGrabOffset >= 0.0F) {
            int maxScroll = maxModalScroll();
            if (maxScroll > 0) {
                int trackTop = modalY + 42;
                int trackH = modalH - 58;
                int thumbH = Mth.clamp(Math.round(trackH * (float) trackH / Math.max(1, changelogHeight)), 18, trackH - 1);
                dragModalScrollbar(mouseY, trackTop, trackH, thumbH, maxScroll);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && thumbGrabOffset >= 0.0F) {
            thumbGrabOffset = -1.0F;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void dragModalScrollbar(double mouseY, int trackTop, int trackH, int thumbH, int maxScroll) {
        float denom = Math.max(1.0F, trackH - thumbH);
        float frac = clamp01(((float) mouseY - trackTop - thumbGrabOffset) / denom);
        targetScroll = frac * maxScroll;
    }

    @Override
    public void removed() {
        stopAmbience();
        if (realmsNotificationsScreen != null) {
            realmsNotificationsScreen.removed();
        }
    }

    @Override
    public void added() {
        super.added();
        if (realmsNotificationsScreen != null) {
            realmsNotificationsScreen.added();
        }
    }

    private void startTransition() {
        waitingForContinue = false;
        introElapsed = 0.0F;
        if (ambientEnabled()) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.AMBIENT_TRAIN_HORN, 1.0F, 0.22F));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.BLOCK_LIGHT_TOGGLE, 0.95F, 0.16F));
        }
    }

    private static boolean ambientEnabled() {
        return !SREClientConfig.instance().disableTitleScreenSound;
    }

    private void stopAmbience() {
        if (ambientStarted) {
            minecraft.getSoundManager().stop(ambient_sound);
            ambientStarted = false;
        }
    }

    private static boolean contains(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private record ChangelogLine(FormattedCharSequence text, int y, int color) {
    }

    // =========================================================================
    // Interactive Desk Prop Widget (First-Class Ticket / Route Pass / Dossier / Telegraph)
    // =========================================================================

    private final class DeskPropWidget extends AbstractButton {
        private final String kind;
        private final float restAngle;
        private final int order;
        private final Runnable action;
        private final Spring hoverSpring = new Spring(0.0F, 195.0F, 19.0F);
        private final Spring cardSlideSpring = new Spring(0.0F, 160.0F, 17.0F);

        float cx, cy, baseW, baseH;
        private float appearAlpha = 1.0F;
        private float dropOffset = 0.0F;
        private float dropScale = 1.0F;
        private float sweep = 1.0F;
        private boolean wasHovered;

        DeskPropWidget(String kind, Component title, float restAngle, int order, Runnable action) {
            super(0, 0, 10, 10, title);
            this.kind = kind;
            this.restAngle = restAngle;
            this.order = order;
            this.action = action;
        }

        void setLayout(float cx, float cy, float w, float h) {
            this.cx = cx;
            this.cy = cy;
            this.baseW = w;
            this.baseH = h;
            setRectangle(Math.round(w), Math.round(h), Math.round(cx - w * 0.5F), Math.round(cy - h * 0.5F));
        }

        boolean isPointerOver(double mx, double my, float offsetX, float offsetY) {
            return contains(mx, my, cx + offsetX - baseW * 0.48F, cy + offsetY - baseH * 0.48F,
                    baseW * 0.96F, baseH * 0.96F);
        }

        void updateAnim(int mouseX, int mouseY, float rawIntro, float offsetX, float offsetY, boolean highlighted) {
            float start = 0.28F + order * 0.095F;
            float phase = clamp01((rawIntro - start) / 0.36F);
            appearAlpha = smoothstep(phase);
            float back = easeOutBack(phase);
            dropOffset = (1.0F - back) * 24.0F;
            dropScale = Mth.lerp(easeOutCubic(phase), 1.12F, 1.0F);

            boolean pointer = menuReady() && !bulletinExpanded && isPointerOver(mouseX, mouseY, offsetX, offsetY);
            if (pointer && !wasHovered) {
                sweep = 0.0F;
                hoverSpring.impulse(1.8F);
                if (ambientEnabled()) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                            TMMSounds.ITEM_REVOLVER_CLICK, 1.38F + order * 0.07F, 0.09F));
                }
            }
            wasHovered = pointer;
            sweep = Math.min(1.0F, sweep + dt / 0.56F);
            hoverSpring.step(highlighted ? 1.0F : 0.0F, dt);
            cardSlideSpring.step(highlighted && "dossier".equals(kind) ? 1.0F : 0.0F, dt);

            setRectangle(Math.round(baseW), Math.round(baseH),
                    Math.round(cx + offsetX - baseW * 0.5F),
                    Math.round(cy + offsetY - baseH * 0.5F));
        }

        void renderProp(GuiGraphics g, float offsetX, float offsetY, float sceneFocus, boolean isFocusedProp) {
            if (appearAlpha <= 0.01F) {
                return;
            }
            float hv = clamp01(hoverSpring.value());
            float drawCx = cx + offsetX;
            float drawCy = cy + offsetY + dropOffset - hv * 12.0F;
            float scale = dropScale * (1.0F + hv * 0.072F);
            float w = baseW * scale;
            float h = baseH * scale;
            float angle = Mth.lerp(hv, restAngle, restAngle * 0.18F);

            // Subtle theater dimming on non-focused props when spotlight locks onto another item
            float dimFactor = isFocusedProp ? 1.0F : (1.0F - sceneFocus * 0.22F);
            int tint = tintWhite(dimFactor, appearAlpha);

            // Dynamic soft contact shadow (expands & softens as prop lifts off desk)
            drawPropShadow(g, drawCx + 3.0F + hv * 4.0F, drawCy + 8.0F + hv * 12.0F,
                    w * (0.50F + hv * 0.06F), h * (0.48F + hv * 0.06F), angle, appearAlpha * (0.85F - hv * 0.20F));

            // Warm edge aura beneath lifted prop
            if (hv > 0.02F) {
                fillRadialGlow(g, drawCx, drawCy, w * 0.62F, h * 0.62F,
                        withAlpha(WINDOW_AMBER, 0.26F * hv * appearAlpha),
                        withAlpha(WINDOW_AMBER, 0.0F), true);
            }

            // Slight 3D perspective pitch when lifted toward the viewer
            float pitch = 0.22F - hv * 0.16F;
            float yaw = (order - 1.5F) * 0.05F * (1.0F - hv * 0.6F);

            if ("dossier".equals(kind)) {
                renderDossierSandwich(g, drawCx, drawCy, w, h, angle, pitch, yaw, tint, hv);
            } else {
                CabinDeskAssets.BakedLayer tex = assets != null ? assets.get("prop_" + kind) : null;
                if (tex != null) {
                    drawTransformedTexture(g, tex.id(), drawCx, drawCy, w, h, angle, pitch, yaw, tint);
                } else {
                    drawTicketPanel(g, drawCx - w * 0.5F, drawCy - h * 0.5F, w, h, 6.0F,
                            withAlpha(0x282018, appearAlpha), withAlpha(0x16120E, appearAlpha),
                            withAlpha(BRASS_WARM, appearAlpha), 0.2F);
                    drawCenteredScaled(g, font, getMessage().getString(), drawCx, drawCy - 4, 1.0F,
                            withAlpha(BRASS_BRIGHT, appearAlpha));
                }
            }

            // Prop-specific micro-effects:
            if ("ticket".equals(kind)) {
                // First-class boarding ticket: periodic gentle sheen + hover punch-sparkle & diagonal glint
                float idleSweep = (clock.elapsed() % 6.2F) / 1.1F;
                float activeSweep = sweep < 1.0F ? sweep : (idleSweep < 1.0F ? idleSweep : -1.0F);
                if (activeSweep >= 0.0F && activeSweep < 1.0F) {
                    drawDiagonalSweep(g, drawCx - w * 0.44F, drawCy - h * 0.42F, w * 0.88F, h * 0.84F,
                            activeSweep, 28.0F, 0xFFF2C2, (sweep < 1.0F ? 0.34F : 0.14F) * appearAlpha);
                }
                if (hv > 0.15F) {
                    // Punch notch golden star sparkle on right notch
                    float sparkPulse = 0.65F + 0.35F * Mth.sin(clock.elapsed() * 7.5F);
                    fillRadialGlow(g, drawCx + w * 0.44F, drawCy, 11.0F * hv, 11.0F * hv,
                            withAlpha(0xFFF6D4, 0.72F * hv * sparkPulse * appearAlpha),
                            withAlpha(WINDOW_AMBER, 0.0F), true);
                }
            } else if ("mappass".equals(kind) && sweep < 1.0F) {
                drawDiagonalSweep(g, drawCx - w * 0.44F, drawCy - h * 0.42F, w * 0.88F, h * 0.84F,
                        sweep, 24.0F, BRASS_BRIGHT, 0.28F * appearAlpha);
            } else if ("telegram".equals(kind)) {
                // Pulsing brass indicator dot — turns crimson alert beacon if CustomSkinLoader warning is active
                boolean warn = SREClient.hasCustomSkinLoaderAndNeedToWarn;
                float pulse = 0.55F + 0.45F * Mth.sin(clock.elapsed() * (warn ? 5.0F : 2.8F));
                int dotRgb = warn ? 0xE84B44 : BRASS_BRIGHT;
                float bx = drawCx + w * 0.36F;
                float by = drawCy - h * 0.36F;
                fillRadialGlow(g, bx, by, 10.0F + pulse * 5.0F, 10.0F + pulse * 5.0F,
                        withAlpha(dotRgb, 0.55F * pulse * appearAlpha), withAlpha(dotRgb, 0.0F), true);
                drawRing(g, bx, by, 2.2F, 3.6F, withAlpha(dotRgb, 0.95F * appearAlpha), true);
            }
        }

        /**
         * 3-layer dossier sandwich: back folder -> sliding secret passenger silhouette card -> front folder & wax seal.
         */
        private void renderDossierSandwich(GuiGraphics g, float drawCx, float drawCy, float w, float h,
                                           float angle, float pitch, float yaw, int tint, float hv) {
            CabinDeskAssets.BakedLayer back = assets != null ? assets.get("prop_dossier_back") : null;
            CabinDeskAssets.BakedLayer card = assets != null ? assets.get("prop_dossier_card") : null;
            CabinDeskAssets.BakedLayer front = assets != null ? assets.get("prop_dossier_front") : null;
            if (back == null || card == null || front == null) {
                return;
            }
            // 1. Folder back
            drawTransformedTexture(g, back.id(), drawCx, drawCy, w, h, angle, pitch, yaw, tint);

            // 2. Secret silhouette card sliding smoothly upward out of the pocket on hover!
            float slide = cardSlideSpring.value();
            float cardW = w * 0.74F;
            float cardH = cardW * (card.height() / (float) card.width());
            float slideDist = h * (0.04F + slide * 0.25F);
            float rad = angle * ((float) Math.PI / 180.0F);
            // Slide along folder's local "up" axis
            float cardCx = drawCx + Mth.sin(rad) * slideDist + slide * 4.0F;
            float cardCy = drawCy - Mth.cos(rad) * slideDist;
            drawTransformedTexture(g, card.id(), cardCx, cardCy, cardW, cardH,
                    angle + slide * 5.5F, pitch * 0.7F, yaw, tint);

            // 3. Folder front with crimson wax seal
            drawTransformedTexture(g, front.id(), drawCx, drawCy, w, h, angle, pitch, yaw, tint);

            // Crimson wax seal subtle shimmer on hover
            if (hv > 0.08F) {
                fillRadialGlow(g, drawCx + w * 0.26F, drawCy + h * 0.24F, 16.0F * hv, 16.0F * hv,
                        withAlpha(0xFF5A4E, 0.45F * hv * appearAlpha), withAlpha(0xFF5A4E, 0.0F), true);
            }
        }

        @Override
        public void onPress() {
            if (menuReady() && !bulletinExpanded) {
                action.run();
            }
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            // Rendered in sorted depth order by renderDetectiveDeskStage
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            if (ambientEnabled()) {
                super.playDownSound(sounds);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    // =========================================================================
    // Desk-Edge Brass Nameplate Pill Widget (7 one-click utility buttons)
    // =========================================================================

    private final class BrassPillWidget extends AbstractButton {
        private final String key;
        private final Runnable action;
        private final int index;
        private final Spring hoverSpring = new Spring(0.0F, 220.0F, 21.0F);

        float baseX, baseY, w, h;
        private float appearAlpha = 1.0F;
        private boolean wasHovered;

        BrassPillWidget(String key, Component label, Runnable action, int index) {
            super(0, 0, 10, 10, label);
            this.key = key;
            this.action = action;
            this.index = index;
        }

        void setLayout(float x, float y, float w, float h) {
            this.baseX = x;
            this.baseY = y;
            this.w = w;
            this.h = h;
            setRectangle(Math.round(w), Math.round(h), Math.round(x), Math.round(y));
        }

        boolean isPointerOver(double mx, double my, float offsetX, float offsetY) {
            return contains(mx, my, baseX + offsetX, baseY + offsetY, w, h);
        }

        void updateAnim(int mouseX, int mouseY, float rawIntro, float offsetX, float offsetY, boolean highlighted) {
            float start = 0.54F + index * 0.045F;
            appearAlpha = smoothstep(clamp01((rawIntro - start) / 0.28F));
            boolean pointer = active && menuReady() && !bulletinExpanded && isPointerOver(mouseX, mouseY, offsetX, offsetY);
            if (pointer && !wasHovered && ambientEnabled()) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                        TMMSounds.ITEM_REVOLVER_CLICK, 1.55F, 0.065F));
            }
            wasHovered = pointer;
            hoverSpring.step(highlighted ? 1.0F : 0.0F, dt);
            setRectangle(Math.round(w), Math.round(h), Math.round(baseX + offsetX), Math.round(baseY + offsetY));
        }

        void renderPill(GuiGraphics g, float offsetX, float offsetY) {
            if (appearAlpha <= 0.01F) {
                return;
            }
            float hv = clamp01(hoverSpring.value());
            float lift = (1.0F - appearAlpha) * 8.0F - hv * 3.0F;
            float scale = 1.0F + hv * 0.055F;
            float cx = baseX + offsetX + w * 0.5F;
            float cy = baseY + offsetY + h * 0.5F + lift;
            float dw = w * scale;
            float dh = h * scale;

            if (hv > 0.02F) {
                int glowRgb = "quit".equals(key) ? 0xE06B65 : WINDOW_AMBER;
                fillRadialGlow(g, cx, cy, dw * 0.62F, dh * 0.90F,
                        withAlpha(glowRgb, 0.28F * hv * appearAlpha), withAlpha(glowRgb, 0.0F), true);
            }

            CabinDeskAssets.BakedLayer tex = assets != null ? assets.get("pill_" + key) : null;
            if (tex != null) {
                float bright = active ? (0.88F + hv * 0.12F) : 0.58F;
                drawTransformedTexture(g, tex.id(), cx, cy, dw, dh, 0.0F, 0.0F, 0.0F,
                        tintWhite(bright, appearAlpha));
            } else {
                drawTicketPanel(g, cx - dw * 0.5F, cy - dh * 0.5F, dw, dh, 4.0F,
                        withAlpha(0x221A14, appearAlpha), withAlpha(0x14100D, appearAlpha),
                        withAlpha(BRASS_WARM, appearAlpha), 0.15F);
                drawCenteredScaled(g, font, getMessage().getString(), cx, cy - 4, 0.85F,
                        withAlpha(BRASS_BRIGHT, appearAlpha));
            }

            // Crisp glowing underline bar on hover
            if (hv > 0.05F) {
                int barRgb = "quit".equals(key) ? 0xE67B73 : BRASS_BRIGHT;
                float bw = dw * 0.68F * hv;
                hGradient(g, cx - bw * 0.5F, cy + dh * 0.44F, cx + bw * 0.5F, cy + dh * 0.44F + 1.5F,
                        withAlpha(barRgb, 0.20F * hv), withAlpha(barRgb, 0.95F * hv));
            }
        }

        @Override
        public void onPress() {
            if (active && menuReady() && !bulletinExpanded) {
                action.run();
            }
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            // Rendered inside renderDetectiveDeskStage
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            if (ambientEnabled()) {
                super.playDownSound(sounds);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    private static int tintWhite(float brightness, float alpha) {
        int c = Mth.clamp(Math.round(brightness * 255.0F), 0, 255);
        int a = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
        return (a << 24) | (c << 16) | (c << 8) | c;
    }

    // ── Gentle fading train ambient sound (never touches global Options volume) ──

    private static final class TitleAmbience extends SimpleSoundInstance implements TickableSoundInstance {
        private int fadeTicks;

        TitleAmbience() {
            super(TMMSounds.AMBIENT_TRAIN_OUTSIDE.getLocation(), SoundSource.AMBIENT,
                    AMBIENT_VOLUME, 0.95F, RandomSource.create(), true, 0,
                    Attenuation.NONE, 0.0D, 0.0D, 0.0D, true);
        }

        void beginFade() {
            fadeTicks = 1;
            volume = AMBIENT_VOLUME / 36.0F;
        }

        @Override
        public boolean isStopped() {
            return false;
        }

        @Override
        public void tick() {
            if (fadeTicks <= 0) {
                return;
            }
            if (fadeTicks >= 36) {
                fadeTicks = 0;
                volume = AMBIENT_VOLUME;
                return;
            }
            fadeTicks++;
            volume = AMBIENT_VOLUME * (fadeTicks / 36.0F);
        }
    }
}
