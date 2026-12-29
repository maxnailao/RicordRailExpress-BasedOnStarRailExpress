package net.exmo.sre.loading;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;

import com.mojang.logging.LogUtils;
import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import static net.exmo.sre.loading.CinemaVectorAssets.*;
import static net.exmo.sre.loading.TrainLoadingPresentation.tint;

public class StarRailExpressTitleScreen extends TitleScreen {
    public static final String QQ_GROUP_URL = "https://qm.qq.com/cgi-bin/qm/qr?k=XTS4b57_ZKsagtHaRLFeVovpAu3BxNlK&jump_from=webapi&authKey=C9DjUSbdvKK+Sy0Hf50DRTDczR6pfpFowquQ1Rwk7aJhpGlE7cd+KGkCtnyo3cYy";
    public static final String FEEDBACK_URL = "https://github.com/maxnailao/RicordRailExpress-BasedOnStarRailExpress/issues";
    private static final String[] TOOL_KEYS = {"options", "mod_config", "join_qq", "feedback", "original"};
    private static final float AMBIENT_VOLUME = 0.20F;
    private static final float INTRO_SECONDS = 0.93F;
    private static final float COVER_SECONDS = 0.55F;
    private static final float DEFAULT_PAN = 0.40F;
    private static final String[] CAR_KEYS = {"menu.sre.train_options", "changelog.title", "menu.sre.role_introduction",
            "menu.sre.singleplayer", "menu.sre.multiplayer"};
    private static final String[] CAR_TAGS = {"CABOOSE", "GAZETTE", "ROLES", "SINGLEPLAYER", "MULTIPLAYER"};
    private static final Sprite[] TOOL_ICONS = {Sprite.GEAR, Sprite.PUZZLE, Sprite.CHAT, Sprite.BUG, Sprite.HOME};
    private static final Pattern INLINE_MARKDOWN = Pattern.compile("(\\*\\*[^*]+\\*\\*|\\x60[^\\x60]+\\x60)");
    private static boolean waitingForContinue = true;

    public static int voiceFadeInDuration = 0;
    public static SimpleSoundInstance ambient_sound = new TitleAmbience();
    public final LogoRenderer logoRenderer;

    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final LoadingFx.Spring drawer = new LoadingFx.Spring(0, 128, 22);
    private final LoadingFx.Spring scroll = new LoadingFx.Spring(0, 140, 23);
    private final LoadingFx.Spring cameraPan = new LoadingFx.Spring(DEFAULT_PAN, 89, 18);
    private final TrainMenuScene scene = new TrainMenuScene();
    private final TrainMenuScene.Car[] train = new TrainMenuScene.Car[CAR_KEYS.length];
    private final List<TrainButton> entries = new ArrayList<>();
    private final List<BulletinLine> bulletinLines = new ArrayList<>();
    private RealmsNotificationsScreen realmsNotificationsScreen;
    private TrainButton bulletin, close, brake;
    private boolean ambientStarted, bulletinOpen, motion, keyboardTracking;
    private float elapsed = INTRO_SECONDS, dt, scrollTarget, scrollPosition, returnFade = 1;
    private float bulletinTextScale, pan, wheelPan, pointerPan;
    private int previousMouseX = Integer.MIN_VALUE, previousMouseY = Integer.MIN_VALUE;
    private double thumbOffset = -1;
    private int railY, wireY, legendBottom;
    private int drawerWidth, drawerX, bulletinHeight, bulletinHeader, warningHeight;
    private String version;

    public StarRailExpressTitleScreen() { this(false); }
    public StarRailExpressTitleScreen(boolean fading) { this(fading, null); }

    public StarRailExpressTitleScreen(boolean fading, @Nullable LogoRenderer logoRenderer) {
        super(fading, logoRenderer);
        this.logoRenderer = Objects.requireNonNullElseGet(logoRenderer, () -> new LogoRenderer(false));
    }

    private void setScreenIgnoreMixins(TitleScreen screen) { PreWorldUiTheme.openVanillaTitle(minecraft, screen); }

    @Override
    protected void init() {
        entries.clear();
        resetCamera();
        returnFade = !waitingForContinue && MidnightWindowRenderer.motionEnabled() ? 0 : 1;
        wireY = Math.round(height * 0.90F);
        int toolTop = wireY - Mth.clamp(height / 26, 8, 29);
        int toolBottom = Math.max(wireY + 8, Math.round(height * 0.954F));
        railY = Math.min(Math.round(height * 0.665F), toolTop - 24);
        legendBottom = toolTop - 1;

        Runnable[] actions = {
                () -> minecraft.setScreen(new SettingMenuScreen(this)),
                () -> toggleBulletin(true),
                () -> minecraft.setScreen(new RoleIntroduceScreen(this)),
                () -> minecraft.setScreen(new SelectWorldScreen(this)),
                () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this))
        };
        for (int i = 0; i < CAR_KEYS.length; i++) {
            addEntry(CAR_KEYS[i], Kind.CAR, i, 0, railY - 4, 1, legendBottom - railY + 4, actions[i]);
        }
        bulletin = entries.get(1);
        int toolStart = Math.round(width * 0.20F);
        brake = addEntry("menu.sre.quit", Kind.BRAKE, 0, 0, toolTop, toolStart, toolBottom - toolTop, minecraft::stop);

        boolean hasModMenu = FabricLoader.getInstance().isModLoaded("modmenu");
        Runnable[] tools = {
                () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)),
                () -> minecraft.setScreen(ModMenuApi.createModsScreen(this)),
                () -> Util.getPlatform().openUri(QQ_GROUP_URL),
                () -> Util.getPlatform().openUri(FEEDBACK_URL),
                () -> setScreenIgnoreMixins(new TitleScreen(false))
        };
        int toolSpan = width - toolStart - Math.max(4, width / 24);
        for (int i = 0; i < TOOL_KEYS.length; i++) {
            int x = toolStart + i * toolSpan / TOOL_KEYS.length;
            int right = toolStart + (i + 1) * toolSpan / TOOL_KEYS.length;
            TrainButton plate = addEntry("menu.sre." + TOOL_KEYS[i], Kind.TOOL, i, x, toolTop,
                    right - x, toolBottom - toolTop, tools[i]);
            plate.active = i != 1 || hasModMenu;
        }
        drawerWidth = Math.min(Math.max(150, Math.round(width * 0.46F)), Math.min(width - 7, Mth.clamp(height * 4 / 5, 510, 1450)));
        bulletinHeader = Mth.clamp(height / 7, 31, 112);
        bulletinTextScale = Mth.clamp(height / 620F, 1, 2.7F);
        int closeWidth = Mth.clamp(height / 18, 20, 56);
        close = addWidget(new TrainButton(Kind.CLOSE, 0, width - closeWidth - 8, 7, closeWidth, Mth.clamp(height / 24, 16, 43),
                Component.translatable("gui.back"), () -> toggleBulletin(false)));
        var lines = new ArrayList<>(loadChangelogLines());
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

        parseBulletin(lines);
        version = FabricLoader.getInstance().getModContainer("starrailexpress")
                .map(mod -> mod.getMetadata().getName() + " " + mod.getMetadata().getVersion().getFriendlyString())
                .orElse("Ricord Rail Express");
        if (Minecraft.checkModStatus().shouldReportAsModified()) version += I18n.get("menu.modded");
        if (minecraft.options.realmsNotifications().get()) {
            if (realmsNotificationsScreen == null) realmsNotificationsScreen = new RealmsNotificationsScreen();
            realmsNotificationsScreen.init(minecraft, width, height);
        } else if (realmsNotificationsScreen != null) {
            realmsNotificationsScreen.removed();
            realmsNotificationsScreen = null;
        }
        updateVisibility();
        layoutTrain(MidnightWindowRenderer.motionEnabled(), 0, waitingForContinue ? 0 : 1);
    }

    private TrainButton addEntry(String key, Kind kind, int index, int x, int y, int w, int h, Runnable action) {
        TrainButton entry = addWidget(new TrainButton(kind, index, x, y, w, h, Component.translatable(key), action));
        entries.add(entry);
        return entry;
    }

    private List<String> loadChangelogLines() {
        try (var stream = minecraft.getResourceManager().open(SRE.id("texts/update_logs.md"));
             var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return reader.lines().toList();
        } catch (IOException error) {
            LogUtils.getLogger().warn("Cannot read the train bulletin", error);
            return List.of();
        }
    }

    private void parseBulletin(List<String> lines) {
        bulletinLines.clear();
        int offset = SREClient.hasCustomSkinLoaderAndNeedToWarn ? 4 : 0;
        warningHeight = 0;
        boolean warning = SREClient.hasCustomSkinLoaderAndNeedToWarn;
        for (String input : lines) {
            for (String line : input.split("\\R")) {
                if (line.isBlank()) { offset += 7; continue; }
                int heading = line.startsWith("### ") ? 3 : line.startsWith("## ") ? 2 : line.startsWith("# ") ? 1 : 0;
                String text = heading == 0 ? line : line.substring(heading + 1);
                if (text.startsWith("- ") || text.startsWith("* ")) text = "• " + text.substring(2);
                MutableComponent formatted = Component.empty();
                var tokens = INLINE_MARKDOWN.matcher(text);
                int start = 0;
                while (tokens.find()) {
                    formatted.append(text.substring(start, tokens.start()));
                    String token = tokens.group();
                    int trim = token.startsWith("**") ? 2 : 1;
                    formatted.append(Component.literal(token.substring(trim, token.length() - trim))
                            .withStyle(trim == 2 ? ChatFormatting.BOLD : ChatFormatting.GOLD));
                    start = tokens.end();
                }
                formatted.append(text.substring(start));
                if (heading > 0) { formatted.withStyle(ChatFormatting.BOLD); offset += 5; }
                for (FormattedCharSequence row : font.split(formatted, Math.max(12, (int) ((drawerWidth - 32) / bulletinTextScale)))) {
                    bulletinLines.add(new BulletinLine(row, offset, heading > 0 ? GILT : IVORY, heading > 0));
                    offset += Math.round((heading > 0 ? 14 : 12) * bulletinTextScale);
                }
            }
            if (warning) {
                warningHeight = offset + 3;
                offset += 10;
                warning = false;
            }
        }
        bulletinHeight = offset;
        scrollTarget = Mth.clamp(scrollTarget, 0, maxScroll());
        scroll.snap(scrollTarget);
    }

    @Override
    public void tick() {
        if (realmsNotificationsScreen != null) realmsNotificationsScreen.tick();
        if (waitingForContinue || !soundEnabled()) {
            stopAmbience();
            return;
        }
        SoundManager sounds = minecraft.getSoundManager();
        if (!sounds.isActive(ambient_sound)) {
            if (!ambientStarted && ambient_sound instanceof TitleAmbience ambience) ambience.beginFade();
            sounds.play(ambient_sound);
            ambientStarted = true;
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    @Override
    public Component getNarrationMessage() {
        return Component.translatable(waitingForContinue ? "changelog.continue.title" : "changelog.main_menu.title");
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        dt = clock.tick();
        motion = MidnightWindowRenderer.motionEnabled();
        if (!waitingForContinue) elapsed = motion ? Math.min(INTRO_SECONDS, elapsed + dt) : INTRO_SECONDS;
        float intro = waitingForContinue ? 0 : LoadingFx.smoothstep(elapsed / COVER_SECONDS);
        float time = motion ? clock.elapsed() : 0;
        if (previousMouseX != Integer.MIN_VALUE && (mouseX != previousMouseX || mouseY != previousMouseY)) {
            keyboardTracking = false;
            wheelPan = 0;
            pointerPan = Mth.clamp(mouseX * 2F / Math.max(1, width) - 1, -1, 1);
        }
        previousMouseX = mouseX;
        previousMouseY = mouseY;
        float target = Mth.clamp(pointerPan + wheelPan, -1, 1);
        if (keyboardTracking && getFocused() instanceof TrainButton button && button.kind == Kind.CAR) {
            target = (button.index - 2) / 2F;
        }
        if (!motion || waitingForContinue) cameraPan.snap(DEFAULT_PAN);
        pan = cameraPan.step(bulletinOpen || !motion || waitingForContinue ? DEFAULT_PAN : target, dt);
        layoutTrain(motion, time, intro);

        for (TrainButton entry : entries) entry.updateHover(mouseX, mouseY);
        for (int i = 0; i < train.length; i++) {
            TrainMenuScene.Car car = train[i];
            float lift = entries.get(i).lift;
            float ignition = waitingForContinue ? 0.67F
                    : Mth.lerp(LoadingFx.smoothstep((elapsed - (train.length - 1 - i) * 0.098F) / 0.31F), 0.17F, 1);
            float scaleUp = 1 + lift * 0.028F;
            float nextW = car.width() * scaleUp;
            float nextH = car.height() * scaleUp;
            train[i] = new TrainMenuScene.Car(car.x() - (nextW - car.width()) * 0.5F, nextW, nextH,
                    car.y() - (nextH - car.height()), lift, ignition);
        }
        scene.render(graphics, width, height, railY, motion ? dt : 0, pan * width * 0.10F,
                motion ? clock.densityScale() : 0.26F, train, brake.lift,
                SREClient.hasCustomSkinLoaderAndNeedToWarn, motion);

        if (intro < 1) {
            graphics.fillGradient(0, 0, width, height / 2, tint(INK, (1 - intro) * 0.37F), 0);
            graphics.fillGradient(0, height * 64 / 100, width, height, 0, tint(INK, (1 - intro) * 0.82F));
        }
        renderHeader(graphics, intro, time);
        if (!waitingForContinue) {
            renderControls(graphics, mouseX, mouseY, partialTick);
            float openness = animate(drawer, bulletinOpen ? 1 : 0);
            if (openness > 0.002F) renderDrawer(graphics, openness, mouseX, mouseY, partialTick);
            if (returnFade < 1) {
                returnFade = Math.min(1, returnFade + dt / 0.24F);
                float veil = 1 - LoadingFx.easeOutCubic(returnFade);
                graphics.fill(0, 0, width, height, tint(INK, veil * 0.54F));
            }
        }
        if (intro < 1) TrainLoadingPresentation.letterbox(graphics, intro);
        if (!bulletinOpen) CharaUiMeta.renderTitleScreenWhisper(graphics, width, height, waitingForContinue, intro);
    }

    private void resetCamera() {
        cameraPan.snap(DEFAULT_PAN);
        pan = DEFAULT_PAN;
        pointerPan = DEFAULT_PAN;
        wheelPan = 0;
        keyboardTracking = false;
        previousMouseX = Integer.MIN_VALUE;
        previousMouseY = Integer.MIN_VALUE;
    }

    private void layoutTrain(boolean moving, float time, float intro) {
        float aspect = TrainCarriageArt.WIDTH / (float) TrainCarriageArt.HEIGHT;
        float targetSpan = width * (moving ? Mth.lerp(intro, 0.96F, 1.16F) : 0.94F);
        float maxPitch = targetSpan / train.length;
        float carHeight = Math.min(height * 0.285F, maxPitch / aspect);
        float carWidth = carHeight * aspect;
        float totalSpan = carWidth * train.length;
        float maxPanShift = Math.max(width * 0.03F, (totalSpan - width * 0.92F) * 0.5F);
        float left = (width - totalSpan) * 0.5F - (moving ? pan * maxPanShift : 0);
        for (int i = 0; i < train.length; i++) {
            float x = left + i * carWidth;
            float bob = moving ? Mth.sin(time * 12 + i * 0.72F) * carHeight * 0.008F : 0;
            train[i] = new TrainMenuScene.Car(x, carWidth, carHeight, railY - carHeight + bob, 0, 0);
            TrainButton button = entries.get(i);
            button.setX(Math.round(x));
            button.setWidth(Math.max(1, Math.round(carWidth)));
        }
    }

    private float animate(LoadingFx.Spring spring, float target) {
        if (!motion) spring.snap(target);
        return LoadingFx.clamp01(spring.step(target, dt));
    }

    private void renderHeader(GuiGraphics graphics, float intro, float time) {
        int center = width / 2;
        int headline = Mth.clamp(Math.round(Mth.lerp(intro, height * 0.112F, height * 0.070F)), 12, 104);
        int badge = Mth.clamp(height / 36, 7, 25);
        int top = Math.round(Mth.lerp(intro, height * 0.27F, height * 0.102F));
        String title = "RICORD RAIL EXPRESS";
        TitleTypographyAssets.tracked(graphics, title, center, top, headline, width * 4 / 5, IVORY, true);
        float sweep = (time % 4.4F) / 1.15F;
        if (motion && sweep < 1) {
            TitleTypographyAssets.glint(graphics, title, center, top, headline, width * 4 / 5, sweep, 1);
        }
        TrainLoadingPresentation.divider(graphics, center, top + headline + 6, Math.min(width / 6, 175), 1);
        if (intro >= 1) return;
        float breath = (1 - intro) * (motion ? 0.87F + 0.13F * Mth.sin(time * 2.6F) : 1);
        int prompt = Math.round(height * 0.785F);
        int label = Mth.clamp(height / 27, 8, 34);
        TitleTypographyAssets.draw(graphics, I18n.get("changelog.continue.title"), center, prompt, label,
                width * 4 / 5, tint(IVORY, breath), true, true);
        TitleTypographyAssets.draw(graphics, I18n.get("changelog.continue.subtitle"), center, prompt + label + 4, badge,
                width * 4 / 5, tint(GILT, breath), true, false);
    }

    private void renderControls(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float alpha = motion ? LoadingFx.smoothstep((elapsed - 0.16F) / 0.44F) : 1;
        renderTelegraphWire(graphics, alpha);
        for (TrainButton entry : entries) {
            float delay = entry.kind == Kind.CAR ? (train.length - 1 - entry.index) * 0.085F : 0.23F;
            entry.reveal = motion ? LoadingFx.smoothstep((elapsed - delay) / 0.31F) : 1;
            entry.renderWidget(graphics, mouseX, mouseY, partialTick);
        }

        int size = Mth.clamp(height / 53, 6, 16);
        int tx = Math.max(5, width / 48), ty = Math.round(height * 0.974F) - size / 2;
        int footerColor = tint(0xFF9E805E, alpha * 0.72F);
        TitleTypographyAssets.draw(graphics, version, tx, ty, size, width / 2 - 2 * tx, footerColor, false, false);
        TitleTypographyAssets.right(graphics, I18n.get("changelog.copyright"), width - tx, ty,
                size, width / 2 - 2 * tx, footerColor);
        if (!bulletinOpen && realmsNotificationsScreen != null) {
            realmsNotificationsScreen.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    private void renderTelegraphWire(GuiGraphics graphics, float alpha) {
        var matrix = graphics.pose().last().pose();
        var wire = LoadingFx.beginQuads(graphics);
        int edge = Math.max(2, width / 19);
        int copper = tint(0xFF7A5C2E, alpha * 0.40F);
        LoadingFx.putHGradient(wire, matrix, 0, wireY, edge, wireY + 1, 0, copper);
        LoadingFx.putRect(wire, matrix, edge, wireY, width - edge, wireY + 1, copper);
        LoadingFx.putHGradient(wire, matrix, width - edge, wireY, width, wireY + 1, copper, 0);
        for (TrainButton entry : entries) {
            if (entry.kind == Kind.TOOL && entry.index > 0) {
                LoadingFx.putDiamond(wire, matrix, entry.getX(), wireY + 0.5F, 1.25F, tint(BRASS, alpha * 0.38F));
            }
        }
        LoadingFx.finishBatch(wire, false);
    }

    private static void tracked(GuiGraphics graphics, String key, int x, int y, int size, int width,
                                int color, float alpha, boolean centered) {
        TitleTypographyAssets.tracked(graphics, I18n.get(key), x, y, size, width, tint(color, alpha), centered);
    }

    private void renderDrawer(GuiGraphics graphics, float open, int mouseX, int mouseY, float partialTick) {
        drawerX = width - Math.round(drawerWidth * open);
        int right = drawerX + drawerWidth;
        int header = bulletinHeader;
        graphics.fill(0, 0, width, height, tint(0x09080D, open * 0.67F));
        graphics.fillGradient(drawerX, 0, right, height, 0xFF29201F, INK);
        graphics.fillGradient(drawerX + 2, header, right - 4, height, 0xFF211A1B, 0xFF100D13);
        graphics.fill(drawerX, 0, drawerX + 1, height, BRASS);
        graphics.fill(drawerX + 3, 0, drawerX + 4, height, 0xFF58412E);
        graphics.fill(drawerX + 11, header - 5, right - 9, header - 4, BRASS);
        graphics.fill(drawerX + 11, header - 2, right - 9, header - 1, COPPER);
        graphics.fill(drawerX + 11, header, right - 9, header + 1, WAX);
        tracked(graphics, "cinema.starrailexpress.gazette", drawerX + 13, Math.max(4, header / 8),
                Mth.clamp(header / 7, 6, 17), drawerWidth - 49, GILT, 1, false);
        tracked(graphics, "changelog.title", drawerX + 13, header / 3 + 2,
                Mth.clamp(header / 3, 10, 43), drawerWidth - 48, IVORY, 1, false);
        close.setX(right - close.getWidth() - 8);
        if (bulletinOpen) close.render(graphics, mouseX, mouseY, partialTick);
        if (!motion) scroll.snap(scrollTarget);
        scrollPosition = Mth.clamp(scroll.step(scrollTarget, dt), 0, maxScroll());
        int top = trackTop(), bottom = trackBottom(), viewportRight = Math.min(width, right - 12);
        if (bottom <= top || drawerX + 11 >= viewportRight) return;
        graphics.enableScissor(drawerX + 10, top, viewportRight, bottom);
        try {
            int contentTop = top - (int) scrollPosition;
            if (warningHeight > 0) {
                graphics.fillGradient(drawerX + 10, contentTop, right - 15, contentTop + warningHeight, 0xFF481E28, 0xFF2A1820);
                graphics.fill(drawerX + 10, contentTop, drawerX + 11, contentTop + warningHeight, SIGNAL);
            }
            for (BulletinLine line : bulletinLines) {
                int y = contentTop + line.y;
                if (y >= bottom) break;
                if (y + 12 * bulletinTextScale <= top) continue;
                if (line.heading) graphics.fill(drawerX + 13, y - 2, right - 19, y - 1, 0x8072563E);
                var pose = graphics.pose();
                pose.pushPose();
                pose.translate(drawerX + 14, y, 0);
                pose.scale(bulletinTextScale, bulletinTextScale, 1);
                graphics.drawString(font, line.text, 0, 0, line.color, false);
                pose.popPose();
            }
        } finally {
            graphics.disableScissor();
        }
        if (maxScroll() > 0) {
            int x = right - 9, thumb = thumbTop();
            graphics.fill(x, top, x + 3, bottom, COPPER);
            graphics.fillGradient(x - 1, thumb, x + 4, thumb + thumbHeight(),
                    thumbOffset >= 0 ? IVORY : GILT, 0xFF8C5B33);
            graphics.fill(x, thumb + thumbHeight() / 2, x + 3, thumb + thumbHeight() / 2 + 1, WAX);
        }
    }

    private int trackTop() { return bulletinHeader + 6; }
    private int trackBottom() { return Math.max(trackTop() + 1, height - 9); }
    private int maxScroll() { return Math.max(0, bulletinHeight - (trackBottom() - trackTop())); }
    private int thumbHeight() {
        int span = trackBottom() - trackTop();
        return Math.min(span, Math.max(11, span * span / Math.max(1, bulletinHeight)));
    }
    private int thumbTop() {
        int travel = trackBottom() - trackTop() - thumbHeight();
        return trackTop() + Math.round(travel * scrollPosition / Math.max(1, maxScroll()));
    }

    private void toggleBulletin(boolean open) {
        bulletinOpen = open;
        thumbOffset = -1;
        updateVisibility();
        setFocused(open ? close : bulletin);
        clickSound(1.1F, 0.11F);
    }

    private void updateVisibility() {
        for (TrainButton entry : entries) entry.visible = !waitingForContinue && !bulletinOpen;
        close.visible = bulletinOpen;
    }

    private void continueToMenu() {
        waitingForContinue = false;
        elapsed = MidnightWindowRenderer.motionEnabled() ? 0 : INTRO_SECONDS;
        resetCamera();
        updateVisibility();
        if (soundEnabled()) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.AMBIENT_TRAIN_HORN, 1.0F, 0.22F));
            clickSound(1.16F, 0.16F);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (waitingForContinue) { continueToMenu(); return true; }
        if (bulletinOpen) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_ESCAPE -> toggleBulletin(false);
                case GLFW.GLFW_KEY_HOME -> scrollTarget = 0;
                case GLFW.GLFW_KEY_END -> scrollTarget = maxScroll();
                case GLFW.GLFW_KEY_PAGE_UP -> scrollBy(-trackBottom() + trackTop());
                case GLFW.GLFW_KEY_PAGE_DOWN -> scrollBy(trackBottom() - trackTop());
                case GLFW.GLFW_KEY_UP -> scrollBy(-22);
                case GLFW.GLFW_KEY_DOWN -> scrollBy(22);
                default -> { return super.keyPressed(keyCode, scanCode, modifiers); }
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB || keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT
                || keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) {
            keyboardTracking = true;
        }
        if (getFocused() instanceof TrainButton focused) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_LEFT -> { return focusAlongRow(focused, -1); }
                case GLFW.GLFW_KEY_RIGHT -> { return focusAlongRow(focused, 1); }
                case GLFW.GLFW_KEY_UP -> { return focusOtherRow(focused, true); }
                case GLFW.GLFW_KEY_DOWN -> { return focusOtherRow(focused, false); }
                default -> { }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private boolean focusAlongRow(TrainButton focused, int direction) {
        boolean onRail = focused.kind == Kind.CAR;
        for (int i = entries.indexOf(focused) + direction; i >= 0 && i < entries.size(); i += direction) {
            TrainButton candidate = entries.get(i);
            if ((candidate.kind == Kind.CAR) != onRail) break;
            if (candidate.active && candidate.visible) {
                setFocused(candidate);
                break;
            }
        }
        return true;
    }

    private boolean focusOtherRow(TrainButton focused, boolean rail) {
        if ((focused.kind == Kind.CAR) == rail) return true;
        int x = focused.centerX();
        TrainButton nearest = null;
        int distance = Integer.MAX_VALUE;
        for (TrainButton entry : entries) {
            if ((entry.kind == Kind.CAR) != rail || !entry.active || !entry.visible) continue;
            int dx = Math.abs(entry.centerX() - x);
            if (dx < distance) {
                distance = dx;
                nearest = entry;
            }
        }
        if (nearest != null) setFocused(nearest);
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (waitingForContinue) { continueToMenu(); return true; }
        if (bulletinOpen) {
            if (x < drawerX) { toggleBulletin(false); return true; }
            if (button == 0 && maxScroll() > 0 && x >= drawerX + drawerWidth - 15 && y >= trackTop() && y < trackBottom()) {
                int top = thumbTop();
                thumbOffset = y >= top && y < top + thumbHeight() ? y - top : thumbHeight() / 2.0;
                dragThumb(y);
                return true;
            }
            return close.mouseClicked(x, y, button) || x >= drawerX;
        }
        keyboardTracking = false;
        return super.mouseClicked(x, y, button)
                || (realmsNotificationsScreen != null && realmsNotificationsScreen.mouseClicked(x, y, button));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!bulletinOpen) {
            if (waitingForContinue || !motion) return super.mouseScrolled(x, y, horizontal, vertical);
            keyboardTracking = false;
            wheelPan = Mth.clamp(wheelPan - (float) (horizontal + vertical) * 0.38F, -1.65F, 1.65F);
            return true;
        }
        scrollBy((float) (-vertical * 32));
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dragX, double dragY) {
        if (button == 0 && thumbOffset >= 0) { dragThumb(y); return true; }
        return super.mouseDragged(x, y, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && thumbOffset >= 0) { thumbOffset = -1; return true; }
        return super.mouseReleased(x, y, button);
    }

    private void scrollBy(float amount) { scrollTarget = Mth.clamp(scrollTarget + amount, 0, maxScroll()); }

    private void dragThumb(double y) {
        int travel = Math.max(1, trackBottom() - trackTop() - thumbHeight());
        scrollTarget = Mth.clamp((float) ((y - trackTop() - thumbOffset) / travel), 0, 1) * maxScroll();
        scroll.snap(scrollTarget);
    }

    @Override
    public void added() {
        super.added();
        if (realmsNotificationsScreen != null) realmsNotificationsScreen.added();
    }

    @Override
    public void removed() {
        stopAmbience();
        if (realmsNotificationsScreen != null) realmsNotificationsScreen.removed();
    }

    private static boolean soundEnabled() { return !SREClientConfig.instance().disableTitleScreenSound; }

    private void stopAmbience() {
        if (ambientStarted) {
            minecraft.getSoundManager().stop(ambient_sound);
            ambientStarted = false;
        }
    }

    private record BulletinLine(FormattedCharSequence text, int y, int color, boolean heading) { }

    private enum Kind { CAR, TOOL, BRAKE, CLOSE }

    private final class TrainButton extends AbstractButton {
        private final Kind kind;
        private final int index;
        private final Runnable action;
        private final LoadingFx.Spring hover = new LoadingFx.Spring(0, 172, 20);
        private float reveal = 1, lift, rippleAge = 1;
        private boolean hoveredBefore, highlightedBefore;

        TrainButton(Kind kind, int index, int x, int y, int width, int height, Component label, Runnable action) {
            super(x, y, width, height, label);
            this.kind = kind;
            this.index = index;
            this.action = action;
        }

        @Override
        public void onPress() {
            if (kind == Kind.TOOL || kind == Kind.BRAKE) clickSound(1.04F, 0.12F);
            action.run();
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override
        public void playDownSound(SoundManager manager) { }

        private boolean overCar(double x, double y) {
            if (kind != Kind.CAR || train[index] == null) return false;
            TrainMenuScene.Car car = train[index];
            return x >= car.x() && x < car.x() + car.width() && y >= car.y() + car.height() * 0.16F && y < railY + 4;
        }

        @Override
        protected boolean clicked(double x, double y) {
            return active && visible && (super.clicked(x, y) || overCar(x, y));
        }

        @Override
        public boolean isMouseOver(double x, double y) {
            return active && visible && (super.isMouseOver(x, y) || overCar(x, y));
        }

        private void updateHover(int x, int y) {
            boolean pointer = isMouseOver(x, y);
            if (kind == Kind.CAR && pointer && !hoveredBefore) clickSound(1.27F, 0.10F);
            hoveredBefore = pointer;
            isHovered = pointer;
            boolean highlighted = pointer || visible && active && isFocused();
            if (kind == Kind.CAR && highlighted && !highlightedBefore) rippleAge = 0;
            highlightedBefore = highlighted;
            if (motion) rippleAge = Math.min(1, rippleAge + dt / 0.9F);
            lift = animate(hover, highlighted ? 1 : 0);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (reveal <= 0.005F) return;
            switch (kind) {
                case CAR -> renderRailLegend(graphics);
                case TOOL, BRAKE -> renderWireSignal(graphics);
                case CLOSE -> {
                    updateHover(mouseX, mouseY);
                    int size = Math.max(8, getHeight() * 2 / 3);
                    int center = getX() + getWidth() / 2;
                    if (lift > 0.01F) {
                        LoadingFx.fillRadialGlow(graphics, center, getY() + getHeight() / 2F, getWidth() / 2F,
                                getHeight() / 2F, tint(BRASS, lift * 0.24F), 0, true);
                    }
                    TitleTypographyAssets.draw(graphics, "×", center, getY() + (getHeight() - size) / 2,
                            size, getWidth(), LoadingFx.lerpArgb(lift, IVORY, GILT), true, false);
                }
            }
        }

        private void renderRailLegend(GuiGraphics graphics) {
            int w = getWidth(), center = centerX();
            int size = Mth.clamp(height / 19, 7, 36);
            int minor = Mth.clamp(height / 34, 5, 18);
            int indexY = railY + Mth.clamp(height / 58, 5, 16);
            int titleY = indexY + minor + 1;
            int tagY = titleY + size + 2;
            boolean alert = index == 1 && SREClient.hasCustomSkinLoaderAndNeedToWarn;
            int accent = alert || index == 0 ? EMBER : GILT;

            if (lift > 0.01F) {
                LoadingFx.fillRadialGlow(graphics, center, (indexY + tagY + minor) / 2F, w * 0.61F,
                        (tagY + minor - indexY) * 0.92F, tint(accent, reveal * lift * 0.16F), 0, true);
            }
            LoadingFx.fillRadialGlow(graphics, center, railY + 0.5F, 10 + 10 * lift, 6 + 5 * lift,
                    tint(accent, reveal * (0.19F + lift * 0.26F)), 0, true);
            var matrix = graphics.pose().last().pose();
            var rail = LoadingFx.beginQuads(graphics);
            float end = w * 0.48F * lift;
            int lit = tint(GILT, reveal * lift * 0.96F);
            LoadingFx.putHGradient(rail, matrix, center - end, railY - 0.5F, center, railY + 1, 0, lit);
            LoadingFx.putHGradient(rail, matrix, center, railY - 0.5F, center + end, railY + 1, lit, 0);
            if (motion && rippleAge < 1) {
                float outer = 3.5F + LoadingFx.easeOutCubic(rippleAge) * 19;
                float thick = Mth.lerp(rippleAge, 2, 0.6F);
                LoadingFx.putRing(rail, matrix, center, railY + 0.5F, Math.max(1, outer - thick), outer,
                        tint(accent, (1 - rippleAge) * 0.72F * reveal), 24);
            }
            LoadingFx.putDiamond(rail, matrix, center, railY + 0.5F, 4.4F, tint(0xFF0B0A10, reveal));
            LoadingFx.putDiamond(rail, matrix, center, railY + 0.5F, 3.2F,
                    tint(LoadingFx.lerpArgb(lift, alert ? SIGNAL : 0xFFF0C878, accent), reveal * 0.98F));
            LoadingFx.finishBatch(rail, false);

            TitleTypographyAssets.tracked(graphics, "0" + (index + 1), center, indexY, minor, w - 4,
                    tint(alert ? EMBER : GILT, reveal * 0.88F), true);
            TitleTypographyAssets.draw(graphics, getMessage().getString(), center, titleY, size, w - 4,
                    tint(LoadingFx.lerpArgb(lift, IVORY, GILT), reveal), true, false);
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(center, 0, 0);
            pose.scale(0.91F + lift * 0.16F, 1, 1);
            TitleTypographyAssets.tracked(graphics, CAR_TAGS[index], 0, tagY, minor, w - 8,
                    tint(LoadingFx.lerpArgb(lift, MUTED, accent), reveal * (0.67F + lift * 0.33F)), true);
            pose.popPose();
        }

        private void renderWireSignal(GuiGraphics graphics) {
            boolean isBrake = kind == Kind.BRAKE;
            int w = getWidth(), h = getHeight();
            int center = centerX();
            int accent = isBrake ? EMBER : GILT;
            float signal = reveal * lift;
            if (isBrake || signal > 0.01F) {
                LoadingFx.fillRadialGlow(graphics, center, wireY + 0.5F, Math.min(84, w * 0.63F),
                        h * 0.74F, tint(accent, (isBrake ? reveal * 0.10F : 0) + signal * 0.24F), 0, true);
                var matrix = graphics.pose().last().pose();
                var wire = LoadingFx.beginQuads(graphics);
                float half = w * 0.43F * lift;
                float crest = center + (isBrake && motion ? Mth.sin(clock.elapsed() * 4.8F) * half * 0.5F : 0);
                int lit = tint(accent, signal);
                LoadingFx.putHGradient(wire, matrix, center - half, wireY, crest, wireY + 1, 0, lit);
                LoadingFx.putHGradient(wire, matrix, crest, wireY, center + half, wireY + 1, lit, 0);
                if (isBrake) {
                    LoadingFx.putDiamond(wire, matrix, center, wireY + 0.5F, 4.8F, tint(WAX, reveal));
                    LoadingFx.putDiamond(wire, matrix, center, wireY + 0.5F, 3.1F,
                            tint(LoadingFx.lerpArgb(lift, SIGNAL, 0xFFFF9B84), reveal));
                }
                LoadingFx.finishBatch(wire, false);
            }
            int top = wireY + 3;
            int size = Mth.clamp(height / 25, 6, 25);
            int labelWidth = isBrake ? Math.min(w - 4, Math.max(6, 2 * center - 4)) : w - 5;
            if (isBrake) {
                int micro = Mth.clamp(height / 46, 5, 14);
                TitleTypographyAssets.tracked(graphics, "BRAKE", center, wireY - micro - 5, micro, labelWidth,
                        tint(EMBER, signal * 0.76F), true);
            } else {
                int icon = Mth.clamp(wireY - getY() - 1, 6, 24);
                CinemaVectorAssets.draw(graphics, TOOL_ICONS[index], center - icon / 2, wireY - icon - 1, icon, icon,
                        tint(active ? LoadingFx.lerpArgb(lift, BRASS, GILT) : MUTED, reveal));
            }
            int labelColor = active ? LoadingFx.lerpArgb(lift, IVORY, isBrake ? 0xFFFFC1AA : GILT) : MUTED;
            TitleTypographyAssets.draw(graphics, getMessage().getString(), center, top, size, labelWidth,
                    tint(labelColor, reveal), true, false);
        }

        private int centerX() {
            return kind == Kind.BRAKE ? Math.round(train[0].tailLampX()) : getX() + getWidth() / 2;
        }
    }

    private void clickSound(float pitch, float volume) {
        if (soundEnabled()) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_CLICK, pitch, volume));
    }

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
