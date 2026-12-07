package net.exmo.sre.loading;

import com.mojang.blaze3d.systems.RenderSystem;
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
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.AbstractButton;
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
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import net.minecraft.util.FormattedCharSequence;

import static net.exmo.sre.loading.LoadingFx.*;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Environment(EnvType.CLIENT)
public class StarRailExpressTitleScreen extends TitleScreen {
    public static final CubeMap CUBE_MAP = new CubeMap(
            SRE.id("textures/gui/title/background/panorama"));
    protected static final PanoramaRenderer PANORAMA = new PanoramaRenderer(CUBE_MAP);
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final String QQ_GROUP_URL = "https://qm.qq.com/cgi-bin/qm/qr?k=XTS4b57_ZKsagtHaRLFeVovpAu3BxNlK&jump_from=webapi&authKey=C9DjUSbdvKK+Sy0Hf50DRTDczR6pfpFowquQ1Rwk7aJhpGlE7cd+KGkCtnyo3cYy";
    public static final String FEEDBACK_URL = "https://github.com/maxnailao/RicordRailExpress-BasedOnStarRailExpress/issues";

    private static final float INTRO_SECONDS = 0.85F;
    private static final float AMBIENT_VOLUME = 0.20F;
    private static final int DRAWER_HEADER_HEIGHT = 23;
    private static final int CAPSULE_GAP = 5;
    private static final float HOVER_SWEEP_SECONDS = 0.58F;
    private static final int CORE_COUNT = 3;
    private static final int SETTINGS_END = 6;

    private static boolean waitingForContinue = true;
    public static int voiceFadeInDuration = 0;
    public static SimpleSoundInstance ambient_sound = new TitleAmbience();

    public final LogoRenderer logoRenderer;

    private final FrameAnimationRenderer frameAnimRenderer = new FrameAnimationRenderer(20.0F);
    private final FrameClock clock = new FrameClock();
    private final Spring cameraX = new Spring(0.0F, 55.0F, 13.0F);
    private final Spring cameraY = new Spring(0.0F, 55.0F, 13.0F);
    private final Spring drawerOpen = new Spring(1.0F, 120.0F, 21.0F);
    private final Spring drawerScroll = new Spring(0.0F, 155.0F, 25.0F);
    private final List<TicketButton> tickets = new ArrayList<>();

    private RealmsNotificationsScreen realmsNotificationsScreen;
    private DrawerButton drawerButton;
    private List<ChangelogLine> changelog = List.of();
    private boolean changelogExpanded = true;
    private float targetScroll;
    private float thumbGrabOffset = -1.0F;
    private int changelogHeight;
    private boolean triedVideo;
    private boolean ambientStarted;
    private float introElapsed = INTRO_SECONDS;
    private float dt;
    private float panoramaAngle;
    private float cameraPush;

    private String badge;
    private String brand;
    private String subtitle;
    private String version;
    private int menuX;
    private int menuY;
    private int menuWidth;
    private int footerY;
    private int drawerX;
    private int drawerWidth;
    private int drawerY;
    private int drawerBodyHeight;
    private float layoutScale;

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
        {
            if (screen == null && client.level == null) {
                screen = new TitleScreen();
            } else if (screen == null && client.player.isDeadOrDying()) {
                if (client.player.shouldShowDeathScreen()) {
                    screen = new DeathScreen((Component) null, client.level.getLevelData().isHardcore());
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
        if (!triedVideo && !SREClientConfig.instance().disableTitleScreenVideoBackground) {
            frameAnimRenderer.loadFrames();
            triedVideo = true;
        }

        badge = I18n.get("screen.starrailexpress.loading.badge");
        brand = ChatFormatting.stripFormatting(I18n.get("changelog.main_menu.title"));
        subtitle = I18n.get("changelog.main_menu.subtitle");
        version = FabricLoader.getInstance().getModContainer("starrailexpress")
                .map(c -> c.getMetadata().getName() + " " + c.getMetadata().getVersion().getFriendlyString())
                .orElse("RicordRailExpress 1.0.0");
        if (Minecraft.checkModStatus().shouldReportAsModified()) {
            version += I18n.get("menu.modded");
        }

        tickets.clear();
        addTicket("multiplayer", () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning
                ? new JoinMultiplayerScreen(this) : new SafetyScreen(this)));
        addTicket("singleplayer", () -> minecraft.setScreen(new SelectWorldScreen(this)));
        addTicket("role_introduction", () -> minecraft.setScreen(new RoleIntroduceScreen(this)));
        addTicket("options", () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)));
        addTicket("train_options", () -> minecraft.setScreen(new SettingMenuScreen(this)));
        addTicket("mod_config", () -> minecraft.setScreen(ModMenuApi.createModsScreen(this))).active =
                FabricLoader.getInstance().isModLoaded("modmenu");
        addTicket("join_qq", () -> Util.getPlatform().openUri(QQ_GROUP_URL));
        addTicket("feedback", () -> Util.getPlatform().openUri(FEEDBACK_URL));
        addTicket("original", () -> setScreenIgnoreMixins(new TitleScreen(false)));
        addTicket("quit", minecraft::stop);

        layoutMenu();
        drawerButton = null;
        if (drawerWidth > 0) {
            drawerButton = addWidget(new DrawerButton());
        }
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

    private TicketButton addTicket(String key, Runnable action) {
        TicketButton ticket = addWidget(new TicketButton(Component.translatable("menu.sre." + key),
                action, tickets.size()));
        tickets.add(ticket);
        return ticket;
    }

    private void layoutMenu() {
        menuX = Mth.clamp(width / 24, 6, 36);
        footerY = Math.max(0, height - 27);
        drawerWidth = width >= 480 && height >= 135 ? Mth.clamp(width / 3, 174, 310) : 0;
        drawerX = width - menuX - drawerWidth;
        int rightEdge = drawerWidth > 0 ? drawerX - 20 : width - menuX;
        menuWidth = Math.max(1, Math.min(470, rightEdge - menuX - 12));

        int capsuleWidth = menuWidth;
        int[] columns = new int[tickets.size()];
        int[] rows = new int[tickets.size()];
        int[] sizes = new int[tickets.size()];
        int fullRowWidth = -CAPSULE_GAP;
        for (int i = CORE_COUNT; i < tickets.size(); i++) {
            sizes[i] = Math.min(capsuleWidth, Math.max(34, font.width(tickets.get(i).getMessage()) + 16));
            fullRowWidth += sizes[i] + CAPSULE_GAP;
        }
        int row = 0;
        int offset = 0;
        for (int i = CORE_COUNT; i < tickets.size(); i++) {
            boolean groupBreak = i == SETTINGS_END && fullRowWidth > capsuleWidth;
            if (offset > 0 && (groupBreak || offset + sizes[i] > capsuleWidth)) {
                row++;
                offset = 0;
            }
            columns[i] = offset;
            rows[i] = row;
            offset += sizes[i] + CAPSULE_GAP;
        }

        int idealHeight = 62 + CORE_COUNT * 39 + 15 + (row + 1) * 25;
        layoutScale = Mth.clamp((footerY - 10.0F) / idealHeight, 0.15F, 1.0F);
        menuY = Math.max(3, Math.min((int) (height * 0.12F),
                footerY - Math.round(idealHeight * layoutScale) - 3));
        int coreWidth = Math.min(menuWidth, Mth.clamp(Math.round(menuWidth * 0.80F), 170, 325));
        for (int i = 0; i < CORE_COUNT; i++) {
            tickets.get(i).setBounds(menuX, menuY + scaled(62 + 39 * i), coreWidth, scaled(33));
        }

        int capsuleY = Math.max(menuY + scaled(62 + CORE_COUNT * 39 + 9),
                footerY - scaled(10 + (row + 1) * 25));
        for (int i = CORE_COUNT; i < tickets.size(); i++) {
            tickets.get(i).setBounds(menuX + columns[i], capsuleY + scaled(rows[i] * 25),
                    sizes[i], scaled(20));
        }
        drawerY = menuY + scaled(13);
        drawerBodyHeight = Math.max(0, footerY - drawerY - DRAWER_HEADER_HEIGHT - 8);
    }

    private int scaled(int px) {
        return Math.max(1, Math.round(px * layoutScale));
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

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        dt = clock.tick();
        if (!waitingForContinue) {
            introElapsed = Math.min(INTRO_SECONDS, introElapsed + dt);
        }
        float transition = introElapsed / INTRO_SECONDS;
        cameraPush = Mth.sin(transition * (float) Math.PI);
        cameraX.step(Mth.clamp(2.0F * mouseX / width - 1.0F, -1.0F, 1.0F), dt);
        cameraY.step(Mth.clamp(2.0F * mouseY / height - 1.0F, -1.0F, 1.0F), dt);
        panoramaAngle = (panoramaAngle + dt * 2.0F * minecraft.options.panoramaSpeed().get().floatValue()) % 360.0F;
        renderPanorama(g, delta);

        MidnightTrainScene scene = MidnightTrainScene.shared();
        if (!(minecraft.getOverlay() instanceof StarRailLoadingOverlay)) {
            scene.update(dt, 0.65F + 0.9F * cameraPush);
        }
        scene.renderTitleAtmosphere(g, width, height, 1.0F, clock.densityScale(),
                cameraX.value(), cameraY.value());

        if (waitingForContinue || transition < 1.0F) {
            renderCover(g, waitingForContinue ? 0.0F : transition);
        }
        if (!waitingForContinue) {
            renderMenu(g, mouseX, mouseY, delta, transition);
        }
        renderFooter(g);
        if (menuReady()) {
            realmsNotificationsScreen.render(g, mouseX, mouseY, delta);
        }
    }

    @Override
    protected void renderPanorama(GuiGraphics g, float delta) {
        float zoom = 1.05F + cameraPush * 0.12F;
        if (!SREClientConfig.instance().disableTitleScreenVideoBackground && frameAnimRenderer.hasFrames()) {
            int drawWidth = Math.round(width * zoom);
            int drawHeight = Math.round(height * zoom);
            int x = Math.round((width - drawWidth) * (0.5F + 0.25F * cameraX.value()));
            int y = Math.round((height - drawHeight) * (0.5F + 0.25F * cameraY.value()));
            frameAnimRenderer.render(g, x, y, drawWidth, drawHeight, 1.0F);
            return;
        }

        // CubeMap sets its own projection. An oversized viewport zooms it while preserving the aspect ratio.
        var target = minecraft.getMainRenderTarget();
        int viewWidth = target.viewWidth;
        int viewHeight = target.viewHeight;
        int drawWidth = Math.round(viewWidth * zoom);
        int drawHeight = Math.round(viewHeight * zoom);
        g.flush();
        RenderSystem.viewport((viewWidth - drawWidth) / 2, (viewHeight - drawHeight) / 2,
                drawWidth, drawHeight);
        try {
            CUBE_MAP.render(minecraft, 10.0F - 2.7F * cameraY.value(),
                    -panoramaAngle + 4.0F * cameraX.value(), 1.0F);
        } finally {
            RenderSystem.viewport(0, 0, viewWidth, viewHeight);
        }
    }

    private void renderCover(GuiGraphics g, float transition) {
        float leave = easeInOutCubic(transition);
        float alpha = 1.0F - remapSmooth(transition, 0.10F, 0.68F);
        float cx = width * 0.5F;
        float y = height * (0.36F - leave * 0.11F);
        float titleScale = fitText(brand, width * 0.84F, Math.min(3.0F, height / 68.0F)) * (1.0F - 0.14F * leave);
        float verticalScale = Mth.clamp(height / 220.0F, 0.45F, 1.0F);
        float badgeScale = fitText(badge, width * 0.72F, 0.93F * verticalScale);
        float halfBadge = font.width(badge) * badgeScale * 0.5F + 11.0F;

        if (alpha > 0.01F) {
            fillRadialGlow(g, cx, y + 3.0F, width * 0.47F, height * 0.25F,
                    withAlpha(INK, 0.70F * alpha), withAlpha(INK, 0.0F), false);
            drawTicketPanel(g, cx - halfBadge, y - 21.0F * verticalScale, halfBadge * 2.0F, 15.0F * verticalScale, 4.0F,
                    withAlpha(PANEL_BG, 0.88F * alpha), withAlpha(PANEL_BG_DEEP, 0.88F * alpha),
                    withAlpha(BRASS_WARM, 0.65F * alpha), 0.18F * alpha);
            drawCenteredScaled(g, font, badge, cx, y - 17.0F * verticalScale, badgeScale, withAlpha(BRASS_BRIGHT, alpha));

            float titleWidth = font.width(brand) * titleScale;
            float titleX = cx - titleWidth * 0.5F;
            drawDiagonalSweep(g, titleX - 6.0F, y - 2.0F, titleWidth + 12.0F,
                    titleScale * font.lineHeight + 5.0F, brandShinePhase(), 30.0F, BRASS_BRIGHT, alpha * 0.14F);
            renderBrand(g, titleX, y, titleScale, alpha);
            drawBrassDivider(g, cx, y + titleScale * font.lineHeight + 9.0F * verticalScale,
                    Math.min(width * 0.32F, 170.0F) * (1.0F - leave * 0.25F), alpha);

            float promptY = Math.min(height * (0.71F - 0.09F * leave), footerY - 38.0F * verticalScale);
            renderTicketPrompt(g, cx, promptY, alpha, verticalScale);
        }

        if (cameraPush > 0.01F) {
            drawDiagonalSweep(g, 0, 0, width, height, transition,
                    width * 0.48F, WINDOW_AMBER, 0.25F * cameraPush);
            fillRadialGlow(g, cx, height * 0.54F, width * 0.66F, height * 0.45F,
                    withAlpha(WINDOW_AMBER, 0.13F * cameraPush), withAlpha(WINDOW_AMBER, 0.0F), true);
        }
    }

    private void renderTicketPrompt(GuiGraphics g, float cx, float y, float alpha, float verticalScale) {
        String prompt = I18n.get("changelog.continue.title");
        String detail = I18n.get("changelog.continue.subtitle");
        float pulse = 0.83F + 0.17F * Mth.sin(clock.elapsed() * 2.4F);
        float halfWidth = Math.min(width * 0.37F, Math.max(font.width(prompt), font.width(detail)) * 0.5F + 24);
        float textWidth = halfWidth * 2.0F - 18.0F;
        drawTicketPanel(g, cx - halfWidth, y, halfWidth * 2, 33 * verticalScale, 7,
                withAlpha(PANEL_BG, 0.87F * alpha), withAlpha(PANEL_BG_DEEP, 0.73F * alpha),
                withAlpha(BRASS_DEEP, 0.7F * alpha), 0.15F * alpha);
        drawCenteredScaled(g, font, prompt, cx, y + 6 * verticalScale, fitText(prompt, textWidth, 1.08F * verticalScale),
                withAlpha(BRASS_BRIGHT, alpha * pulse));
        drawCenteredScaled(g, font, detail, cx, y + 20 * verticalScale, fitText(detail, textWidth, 0.82F * verticalScale),
                withAlpha(0xE0CDB2, alpha * 0.92F));
        drawBrassDivider(g, cx, y + 33 * verticalScale, halfWidth * 0.87F, alpha * 0.72F);
        float phase = clock.elapsed() % 3.2F / 3.2F;
        float dot = cx + Mth.lerp(phase, -halfWidth * 0.8F, halfWidth * 0.8F);
        fillRadialGlow(g, dot, y + 33 * verticalScale, 8, 3,
                withAlpha(WINDOW_AMBER, alpha * 0.72F * Mth.sin(phase * (float) Math.PI)),
                withAlpha(WINDOW_AMBER, 0.0F), true);
    }

    private void renderBrand(GuiGraphics g, float x, float y, float scale, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        float textWidth = font.width(brand);
        float shine = Mth.lerp(brandShinePhase(), -13.0F, textWidth + 13.0F);
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        int cursor = 0;
        for (int i = 0; i < brand.length();) {
            int next = brand.offsetByCodePoints(i, 1);
            String glyph = brand.substring(i, next);
            int glyphWidth = font.width(glyph);
            float light = clamp01(1.0F - Math.abs(cursor + glyphWidth * 0.5F - shine) / 13.0F);
            int color = lerpArgb(light, withAlpha(BRASS_BRIGHT, alpha), withAlpha(0xFFF3D4, alpha));
            g.drawString(font, glyph, cursor, 0, color, true);
            cursor += glyphWidth;
            i = next;
        }
        g.pose().popPose();
    }

    private float brandShinePhase() {
        return ((clock.elapsed() + 1.1F) % 6.0F) / 1.35F;
    }

    private void renderMenu(GuiGraphics g, int mouseX, int mouseY, float delta, float transition) {
        float plate = remapSmooth(transition, 0.20F, 0.57F);
        float y = menuY + 10.0F * (1.0F - plate);
        float titleScale = fitText(brand, menuWidth, Math.max(0.75F, 2.1F * layoutScale));

        drawScaled(g, font, badge, menuX, y, fitText(badge, menuWidth, Math.max(0.66F, 0.9F * layoutScale)),
                withAlpha(BRASS_WARM, plate), true);
        renderBrand(g, menuX, y + scaled(14), titleScale, plate);
        drawScaled(g, font, subtitle, menuX, y + scaled(38), fitText(subtitle, menuWidth, layoutScale),
                withAlpha(0xE2CCAC, plate), true);
        float ruleWidth = Math.min(menuWidth, 290);
        float ruleY = y + scaled(53);
        hGradient(g, menuX, ruleY, menuX + ruleWidth, ruleY + 1.0F,
                withAlpha(BRASS_BRIGHT, plate), withAlpha(BRASS_WARM, 0.0F));
        drawDiagonalSweep(g, menuX, ruleY - 1.0F, ruleWidth, 3.0F,
                clock.elapsed() % 5.0F / 1.35F, 22, BRASS_BRIGHT, plate * 0.46F);

        for (TicketButton ticket : tickets) {
            ticket.animate(mouseX, mouseY, transition);
            ticket.render(g, mouseX, mouseY, delta);
        }

        if (drawerButton != null) {
            renderDrawer(g, mouseX, mouseY, delta, remapSmooth(transition, 0.46F, 0.91F));
        }
    }

    private void renderFooter(GuiGraphics g) {
        String copyright = I18n.get("changelog.copyright");
        int y = height - 22;
        float available = width - menuX * 2.0F;
        drawScaled(g, font, version, menuX, y, fitText(version, available, 0.87F),
                0xFFCFBEA5, true);
        drawScaled(g, font, copyright, menuX, y + 11, fitText(copyright, available, 0.81F),
                0xFFC0AB90, true);
    }

    private float fitText(String text, float available, float maxScale) {
        return Math.min(maxScale, Math.max(1.0F, available) / Math.max(1, font.width(text)));
    }

    private void parseChangelog(List<String> rawLines) {
        List<ChangelogLine> wrapped = new ArrayList<>();
        int textWidth = Math.max(130, drawerWidth - 28);
        int y = 0;
        for (String line : rawLines) {
            if (line.isEmpty()) {
                y += 8;
                continue;
            }
            int heading = line.startsWith("###") ? 3 : line.startsWith("##") ? 2 : line.startsWith("#") ? 1 : 0;
            int lineHeight = switch (heading) {
                case 1 -> 16;
                case 2 -> 13;
                case 3 -> 14;
                default -> 12;
            };
            int color = switch (heading) {
                case 1 -> 0xFFFFF4DC;
                case 2 -> 0xFFF5E8C8;
                case 3 -> 0xFFE8D8B0;
                default -> 0xFFD5C7B6;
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
        targetScroll = Mth.clamp(targetScroll, 0, maxDrawerScroll(drawerBodyHeight));
        drawerScroll.snap(Mth.clamp(drawerScroll.value(), 0, maxDrawerScroll(drawerBodyHeight)));
        thumbGrabOffset = -1.0F;
    }

    private void renderDrawer(GuiGraphics g, int mouseX, int mouseY, float delta, float alpha) {
        drawerButton.setAlpha(alpha);
        drawerButton.render(g, mouseX, mouseY, delta);
        int bodyHeight = Math.round(drawerBodyHeight * clamp01(drawerOpen.step(changelogExpanded ? 1.0F : 0.0F, dt)));
        int bodyTop = drawerBodyTop();
        drawerScroll.step(targetScroll, dt);
        if (alpha <= 0.01F || bodyHeight < 3) {
            return;
        }

        drawTicketPanel(g, drawerX, bodyTop, drawerWidth, bodyHeight, 6.0F,
                withAlpha(SRETheme.SURFACE_TOP, 0.94F * alpha), withAlpha(PANEL_BG_DEEP, 0.91F * alpha),
                withAlpha(BRASS_DEEP, 0.71F * alpha), 0.10F * alpha);
        if (bodyHeight < 18) {
            return;
        }

        int top = bodyTop + 5;
        int bottom = bodyTop + bodyHeight - 5;
        int x = drawerX + 12;
        float scroll = Mth.clamp(drawerScroll.value(), 0, maxDrawerScroll(drawerBodyHeight));
        g.enableScissor(drawerX + 3, top, drawerX + drawerWidth - 9, bottom);
        try {
            int baseline = top + 3 - Math.round(scroll);
            for (ChangelogLine line : changelog) {
                int y = baseline + line.y();
                if (y >= bottom) {
                    break;
                }
                if (y + font.lineHeight > top) {
                    g.drawString(font, line.text(), x, y, multiplyAlpha(line.color(), alpha), false);
                }
            }
            int shadeHeight = Math.min(15, (bottom - top) / 2);
            vGradient(g, drawerX + 3, top, drawerX + drawerWidth - 9, top + shadeHeight,
                    withAlpha(PANEL_BG, alpha * 0.95F * clamp01(scroll / 10.0F)), withAlpha(PANEL_BG, 0));
            vGradient(g, drawerX + 3, bottom - shadeHeight, drawerX + drawerWidth - 9, bottom,
                    withAlpha(PANEL_BG_DEEP, 0),
                    withAlpha(PANEL_BG_DEEP, alpha * 0.95F * clamp01((maxDrawerScroll(bodyHeight) - scroll) / 12.0F)));
        } finally {
            g.disableScissor();
        }

        Scrollbar bar = scrollbar(bodyHeight);
        if (bar != null) {
            int barX = drawerX + drawerWidth - 8;
            g.fill(barX, bar.top(), barX + 3, bar.top() + bar.height(), withAlpha(BRASS_DEEP, 0.27F * alpha));
            int y = Math.round(bar.thumbY());
            int color = thumbGrabOffset >= 0 || contains(mouseX, mouseY, barX - 3, bar.top(), 7, bar.height())
                    ? BRASS_BRIGHT : BRASS_WARM;
            g.fill(barX, y, barX + 3, y + bar.thumbHeight(), withAlpha(color, 0.85F * alpha));
        }
    }

    private int drawerBodyTop() {
        return drawerY + DRAWER_HEADER_HEIGHT + 3;
    }

    private int maxDrawerScroll(int bodyHeight) {
        return Math.max(0, changelogHeight - Math.max(0, bodyHeight - 16));
    }

    private int visibleDrawerHeight() {
        return Math.round(drawerBodyHeight * clamp01(drawerOpen.value()));
    }

    private @Nullable Scrollbar scrollbar(int bodyHeight) {
        int track = bodyHeight - 16;
        int maxScroll = maxDrawerScroll(drawerBodyHeight);
        if (track < 20 || maxScroll == 0) {
            return null;
        }
        int thumbHeight = Mth.clamp(Math.round(track * (float) track / changelogHeight), 12, track - 1);
        int top = drawerBodyTop() + 8;
        float fraction = clamp01(drawerScroll.value() / maxScroll);
        return new Scrollbar(top, track, thumbHeight, top + fraction * (track - thumbHeight));
    }

    private void scrollTo(float scroll) {
        targetScroll = Mth.clamp(scroll, 0, maxDrawerScroll(drawerBodyHeight));
    }

    private void dragScrollbar(Scrollbar bar, double mouseY) {
        float fraction = ((float) mouseY - bar.top() - thumbGrabOffset) / (bar.height() - bar.thumbHeight());
        scrollTo(clamp01(fraction) * maxDrawerScroll(drawerBodyHeight));
    }

    private boolean menuReady() {
        return !waitingForContinue && introElapsed >= INTRO_SECONDS;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (waitingForContinue) {
            startTransition();
            return true;
        }
        if (!menuReady() || keyCode == GLFW.GLFW_KEY_ESCAPE) {
            return true;
        }
        if (drawerButton != null && drawerButton.isFocused() && changelogExpanded) {
            if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
                float page = Math.max(1, drawerBodyHeight - 28);
                scrollTo(targetScroll + (keyCode == GLFW.GLFW_KEY_PAGE_UP ? -page : page));
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (waitingForContinue) {
            startTransition();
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
        if (button == 0 && drawerButton != null && changelogExpanded) {
            Scrollbar bar = scrollbar(visibleDrawerHeight());
            if (bar != null && contains(mouseX, mouseY, drawerX + drawerWidth - 12, bar.top(), 12, bar.height())) {
                float offset = (float) mouseY - bar.thumbY();
                thumbGrabOffset = offset >= 0 && offset < bar.thumbHeight() ? offset : bar.thumbHeight() * 0.5F;
                dragScrollbar(bar, mouseY);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button)
                || realmsNotificationsScreen.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (menuReady() && drawerButton != null && changelogExpanded
                && contains(mouseX, mouseY, drawerX, drawerBodyTop(), drawerWidth, visibleDrawerHeight())) {
            scrollTo(targetScroll - (float) vertical * 26.0F);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && thumbGrabOffset >= 0) {
            Scrollbar bar = scrollbar(visibleDrawerHeight());
            if (bar != null) {
                dragScrollbar(bar, mouseY);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && thumbGrabOffset >= 0) {
            thumbGrabOffset = -1.0F;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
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
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.AMBIENT_TRAIN_HORN, 1.0F, 0.20F));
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

    private static boolean contains(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private record ChangelogLine(FormattedCharSequence text, int y, int color) {
    }

    private record Scrollbar(int top, int height, int thumbHeight, float thumbY) {
    }

    private final class DrawerButton extends AbstractButton {
        DrawerButton() {
            super(drawerX, drawerY, drawerWidth, DRAWER_HEADER_HEIGHT, Component.translatable("changelog.title"));
        }

        @Override
        public void onPress() {
            changelogExpanded = !changelogExpanded;
            thumbGrabOffset = -1.0F;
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

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            if (alpha <= 0.01F) {
                return;
            }
            boolean highlighted = menuReady() && isHoveredOrFocused();
            int y = getY() + Math.round(8.0F * (1.0F - alpha));
            drawTicketPanel(g, getX(), y, width, height, 6.0F,
                    withAlpha(highlighted ? 0x46311D : 0x322517, 0.96F * alpha),
                    withAlpha(PANEL_BG_DEEP, 0.96F * alpha),
                    withAlpha(highlighted ? BRASS_BRIGHT : BRASS_WARM, 0.83F * alpha), 0.46F * alpha);
            String label = getMessage().getString();
            drawScaled(g, font, label, getX() + 12, y + 7, fitText(label, width - 42.0F, 1.0F),
                    withAlpha(0xFFF0D3, alpha), true);
            g.drawString(font, changelogExpanded ? "−" : "+", getRight() - 16, y + 7,
                    withAlpha(BRASS_BRIGHT, alpha), false);
        }
    }

    private final class TicketButton extends AbstractButton {
        private final Runnable action;
        private final int index;
        private final Spring hover = new Spring(0.0F, 226.0F, 22.0F);
        private int baseX;
        private int baseY;
        private boolean wasHovered;
        private float sweep = 1.0F;

        TicketButton(Component label, Runnable action, int index) {
            super(0, 0, 0, 0, label);
            this.action = action;
            this.index = index;
        }

        void setBounds(int x, int y, int w, int h) {
            baseX = x;
            baseY = y;
            setRectangle(w, h, x, y);
        }

        private boolean overTicket(double mouseX, double mouseY) {
            return contains(mouseX, mouseY, baseX, baseY, width + Math.max(0, getX() - baseX), height);
        }

        void animate(int mouseX, int mouseY, float transition) {
            boolean core = index < CORE_COUNT;
            float start = core ? 0.29F + index * 0.08F : (index < SETTINGS_END ? 0.52F : 0.62F);
            float phase = clamp01((transition - start) / 0.32F);
            setAlpha(smoothstep(phase));
            boolean pointer = active && menuReady() && overTicket(mouseX, mouseY);
            boolean highlighted = pointer || isFocused();
            if (core && pointer && !wasHovered && sweep >= 1.0F) {
                sweep = 0.0F;
                if (ambientEnabled()) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_CLICK, 1.45F, 0.10F));
                }
            }
            wasHovered = pointer;
            sweep = Math.min(1.0F, sweep + dt / HOVER_SWEEP_SECONDS);
            float amount = hover.step(highlighted ? 1.0F : 0.0F, dt);
            int enterY = Math.round((1.0F - easeOutBack(phase)) * 15.0F);
            setX(baseX + Math.round(core ? amount * 9 : 0));
            setY(baseY + enterY - Math.round(core ? 0 : amount * 2));
        }

        @Override
        protected boolean clicked(double mouseX, double mouseY) {
            return active && visible && (super.clicked(mouseX, mouseY) || overTicket(mouseX, mouseY));
        }

        @Override
        public void onPress() {
            action.run();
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

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            if (alpha <= 0.01F) {
                return;
            }
            boolean primary = index == 0;
            boolean core = index < CORE_COUNT;
            int x = getX();
            int y = getY();
            float amount = clamp01(hover.value());
            int accent = index == tickets.size() - 1 ? SRETheme.RED : BRASS_BRIGHT;
            float pulse = primary ? 0.08F * (1.0F + Mth.sin(clock.elapsed() * 2.5F)) : 0.0F;

            if (core && amount > 0.01F) {
                fillRadialGlow(g, x + width * 0.40F, y + height * 0.46F, width * 0.58F, height * 1.02F,
                        withAlpha(accent, alpha * amount * 0.16F), withAlpha(accent, 0.0F), true);
            }

            int top = primary ? 0x312619 : SRETheme.SURFACE_TOP;
            int border = withAlpha(BRASS_WARM, active ? 0.39F + pulse : 0.20F);
            drawTicketPanel(g, x, y, width, height, core ? 7.0F : 4.0F,
                    lerpArgb(amount, withAlpha(top, alpha * (active ? 0.94F : 0.64F)), withAlpha(0x48331E, alpha)),
                    lerpArgb(amount, withAlpha(INK, alpha * (active ? 0.94F : 0.64F)), withAlpha(0x241C17, alpha)),
                    multiplyAlpha(lerpArgb(amount, border, withAlpha(accent, 0.94F)), alpha),
                    alpha * (pulse + amount * 0.22F));

            if (core) {
                float barSize = (height - 8.0F) * Math.max(0.0F, amount);
                float mid = y + height * 0.5F;
                if (barSize > 0.1F) {
                    vGradient(g, x + 4, mid - barSize * 0.5F, x + 6, mid + barSize * 0.5F,
                            withAlpha(BRASS_BRIGHT, alpha * amount), withAlpha(BRASS_WARM, alpha * amount));
                }
                if (width > 15 && height > 9) {
                    drawDiagonalSweep(g, x + 7, y + 3, width - 14, height - 6,
                            sweep, 42, BRASS_BRIGHT, alpha * amount * 0.29F);
                }
            } else if (amount > 0.01F && width > 12) {
                hGradient(g, x + 5, y + height - 2, x + width - 5, y + height - 1,
                        withAlpha(accent, alpha * amount * 0.94F), withAlpha(accent, 0.0F));
            }

            String label = getMessage().getString();
            int color = active ? lerpArgb(amount, 0xFFEBDCC1, 0xFFFFF4DA) : 0xFF998E80;
            float inset = core ? Math.min(15.0F, width * 0.10F) : 5.0F;
            float available = width - inset * 2.0F - (primary ? 17 : 0);
            float labelScale = fitText(label, available, Math.min(core ? 1.12F : 0.93F,
                    Math.max(0.35F, (height - 4.0F) / font.lineHeight)));
            float textY = y + (height - font.lineHeight * labelScale) * 0.5F + 0.5F;
            if (core) {
                drawScaled(g, font, label, x + inset, textY, labelScale, multiplyAlpha(color, alpha), true);
            } else {
                drawCenteredScaled(g, font, label, x + width * 0.5F, textY, labelScale, multiplyAlpha(color, alpha));
            }
            if (primary && width > 35) {
                drawScaled(g, font, "▶", x + width - 19.0F, textY, labelScale,
                        withAlpha(BRASS_BRIGHT, alpha * (0.85F + pulse)), true);
            }
        }
    }

    private static final class TitleAmbience extends SimpleSoundInstance implements TickableSoundInstance {
        private int fadeTicks;

        TitleAmbience() {
            super(TMMSounds.AMBIENT_TRAIN_OUTSIDE.getLocation(), SoundSource.MASTER, AMBIENT_VOLUME, 0.20F,
                    RandomSource.create(), true, 0, Attenuation.NONE, 0, 0, 0, true);
        }

        void beginFade() {
            fadeTicks = 0;
            volume = 0.001F;
        }

        @Override
        public void tick() {
            if (fadeTicks < 24) {
                volume = AMBIENT_VOLUME * smoothstep(++fadeTicks / 24.0F);
            }
        }

        @Override
        public boolean isStopped() {
            return false;
        }
    }
}
