package net.exmo.sre.loading;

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
    private static final String[] CAR_KEYS = {"menu.sre.multiplayer", "menu.sre.singleplayer", "menu.sre.role_introduction",
            "changelog.title", "menu.sre.train_options"};
    private static final String[] CAR_TAGS = {"MULTIPLAYER", "SINGLEPLAYER", "ROLES", "GAZETTE", "CABOOSE"};
    private static final Sprite[] TOOL_ICONS = {Sprite.GEAR, Sprite.PUZZLE, Sprite.CHAT, Sprite.BUG, Sprite.HOME};
    private static final Pattern INLINE_MARKDOWN = Pattern.compile("(\\*\\*[^*]+\\*\\*|\\x60[^\\x60]+\\x60)");
    private static boolean waitingForContinue = true;

    public static int voiceFadeInDuration = 0;
    public static SimpleSoundInstance ambient_sound = new TitleAmbience();
    public final LogoRenderer logoRenderer;

    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final LoadingFx.Spring drawer = new LoadingFx.Spring(0, 128, 22);
    private final LoadingFx.Spring scroll = new LoadingFx.Spring(0, 140, 23);
    private final LoadingFx.Spring cameraPan = new LoadingFx.Spring(0, 89, 18);
    private final TrainMenuScene scene = new TrainMenuScene();
    private final TrainMenuScene.Car[] train = new TrainMenuScene.Car[CAR_KEYS.length];
    private final List<TrainButton> entries = new ArrayList<>();
    private final List<BulletinLine> bulletinLines = new ArrayList<>();
    private RealmsNotificationsScreen realmsNotificationsScreen;
    private TrainButton bulletin, close, brake;
    private boolean ambientStarted, bulletinOpen, motion, keyboardTracking;
    private float elapsed = INTRO_SECONDS, dt, scrollTarget, scrollPosition;
    private float bulletinTextScale, pan, wheelPan, pointerPan;
    private int previousMouseX = Integer.MIN_VALUE, previousMouseY = Integer.MIN_VALUE;
    private double thumbOffset = -1;
    private int railY, plateY, plateHeight, switchY, switchHeight, footerY, brakeDivider;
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
        footerY = height - Mth.clamp(height / 26, 11, 37);
        switchHeight = Mth.clamp(height / 10, 23, 80);
        switchY = footerY - switchHeight;
        railY = Math.min(Math.round(height * 0.709F), switchY - 28);
        plateY = railY + Mth.clamp(height / 57, 3, 10);
        plateHeight = Math.min(switchY - plateY - 2, Mth.clamp(height / 11, 18, 61));

        Runnable[] actions = {
                () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this)),
                () -> minecraft.setScreen(new SelectWorldScreen(this)),
                () -> minecraft.setScreen(new RoleIntroduceScreen(this)),
                () -> toggleBulletin(true),
                () -> minecraft.setScreen(new SettingMenuScreen(this))
        };
        for (int i = 0; i < CAR_KEYS.length; i++) {
            addEntry(CAR_KEYS[i], Kind.CAR, i, 0, plateY, 1, plateHeight, actions[i]);
        }
        bulletin = entries.get(3);

        boolean hasModMenu = FabricLoader.getInstance().isModLoaded("modmenu");
        Runnable[] tools = {
                () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)),
                () -> minecraft.setScreen(ModMenuApi.createModsScreen(this)),
                () -> Util.getPlatform().openUri(QQ_GROUP_URL),
                () -> Util.getPlatform().openUri(FEEDBACK_URL),
                () -> setScreenIgnoreMixins(new TitleScreen(false))
        };
        int margin = Mth.clamp(width / 45, 3, 30);
        int gap = Mth.clamp(width / 160, 2, 10);
        brakeDivider = width - margin - Math.max(width / 6, 45) - gap;
        int toolWidth = (brakeDivider - margin - gap * TOOL_KEYS.length) / TOOL_KEYS.length;
        for (int i = 0; i < TOOL_KEYS.length; i++) {
            TrainButton plate = addEntry("menu.sre." + TOOL_KEYS[i], Kind.TOOL, i, margin + i * (toolWidth + gap),
                    switchY + 3, toolWidth, switchHeight - 6, tools[i]);
            plate.active = i != 1 || hasModMenu;
        }
        int brakeX = brakeDivider + gap;
        brake = addEntry("menu.sre.quit", Kind.BRAKE, 0, brakeX, switchY + 3, width - margin - brakeX,
                switchHeight - 6, minecraft::stop);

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
        if (mouseX != previousMouseX || mouseY != previousMouseY) {
            keyboardTracking = false;
            wheelPan = 0;
            pointerPan = Mth.clamp(mouseX * 2F / Math.max(1, width) - 1, -1, 1);
            previousMouseX = mouseX;
            previousMouseY = mouseY;
        }
        float target = Mth.clamp(pointerPan * 0.62F + wheelPan, -1, 1);
        if (keyboardTracking && getFocused() instanceof TrainButton button && button.kind == Kind.CAR) {
            target = (button.index - 2) / 2F;
        }
        if (!motion || waitingForContinue) cameraPan.snap(0);
        pan = cameraPan.step(bulletinOpen || !motion ? 0 : target * intro, dt);
        layoutTrain(motion, time, intro);

        for (TrainButton entry : entries) entry.updateHover(mouseX, mouseY);
        for (int i = 0; i < train.length; i++) {
            TrainMenuScene.Car car = train[i];
            float lift = entries.get(i).lift;
            float ignition = waitingForContinue ? 0.67F
                    : Mth.lerp(LoadingFx.smoothstep((elapsed - i * 0.098F) / 0.31F), 0.17F, 1);
            train[i] = new TrainMenuScene.Car(car.x(), car.width(), car.height() * (1 + lift * 0.03F),
                    car.y() - car.height() * lift * 0.03F, lift, ignition);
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
        }
        if (intro < 1) TrainLoadingPresentation.letterbox(graphics, intro);
    }

    private void layoutTrain(boolean moving, float time, float intro) {
        float span = width * (moving ? Mth.lerp(intro, 0.94F, 1.10F) : 0.968F);
        float pitch = span / train.length;
        float left = (width - span) / 2 - (moving ? pan * width * 0.095F : 0);
        float carHeight = Math.min(height * 0.355F, pitch * 0.67F);
        int plateWidth = Math.max(14, Math.round(width * 0.143F));
        for (int i = 0; i < train.length; i++) {
            float x = left + i * pitch;
            float bob = moving ? Mth.sin(time * 12 + i * 0.72F) * carHeight * 0.008F : 0;
            train[i] = new TrainMenuScene.Car(x, pitch - 1, carHeight, railY - carHeight + bob, 0, 0);
            TrainButton button = entries.get(i);
            int lane = Math.round((i + 0.5F) * width / train.length);
            int center = Math.round(Mth.lerp(0.31F, lane, x + pitch / 2));
            button.setX(center - plateWidth / 2);
            button.setWidth(plateWidth);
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
        int top = Math.round(Mth.lerp(intro, height * 0.27F, height * 0.108F));
        tracked(graphics, "screen.starrailexpress.loading.badge", center, top - badge - 5,
                badge, width * 4 / 5, GILT, 1, true);
        TitleTypographyAssets.tracked(graphics, "RICORD RAIL EXPRESS", center, top,
                headline, width * 4 / 5, IVORY, true);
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
        graphics.fillGradient(0, switchY, width, footerY, tint(0xFF1C2633, alpha), tint(INK, alpha));
        graphics.fill(0, switchY, width, switchY + 1, tint(COPPER, alpha));
        graphics.fill(brakeDivider, switchY + 4, brakeDivider + 1, footerY - 4, tint(BRASS, alpha * 0.8F));
        for (TrainButton entry : entries) {
            float delay = entry.kind == Kind.CAR ? entry.index * 0.085F : 0.23F;
            entry.reveal = motion ? LoadingFx.smoothstep((elapsed - delay) / 0.31F) : 1;
            entry.renderWidget(graphics, mouseX, mouseY, partialTick);
        }

        graphics.fill(0, footerY, width, height, tint(0xFF070A0F, alpha));
        graphics.fill(0, footerY, width, footerY + 1, tint(0xFF42342E, alpha));
        int size = Mth.clamp((height - footerY) * 3 / 5, 6, 23);
        int tx = Math.max(5, width / 48), ty = footerY + (height - footerY - size) / 2;
        TitleTypographyAssets.draw(graphics, version, tx, ty, size, width / 2 - 2 * tx, tint(MUTED, alpha), false, false);
        TitleTypographyAssets.right(graphics, I18n.get("changelog.copyright"), width - tx, ty,
                size, width / 2 - 2 * tx, tint(MUTED, alpha));
        if (!bulletinOpen && realmsNotificationsScreen != null) {
            realmsNotificationsScreen.render(graphics, mouseX, mouseY, partialTick);
        }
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
        if (getFocused() instanceof TrainButton button && button.kind == Kind.CAR) {
            int offset = keyCode == GLFW.GLFW_KEY_LEFT ? -1 : keyCode == GLFW.GLFW_KEY_RIGHT ? 1 : 0;
            if (offset != 0) {
                int index = Mth.clamp(button.index + offset, 0, train.length - 1);
                setFocused(entries.get(index));
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
        private float reveal = 1, lift;
        private boolean hoveredBefore;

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
            return x >= car.x() && x < car.x() + car.width() && y >= car.y() + car.height() * 0.16F && y < railY;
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
            lift = animate(hover, pointer || visible && active && isFocused() ? 1 : 0);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean focus = visible && active && isFocused();
            if (kind == Kind.CLOSE) updateHover(mouseX, mouseY);
            if (kind == Kind.CAR) renderNameplate(graphics, focus);
            else renderPlate(graphics, getX(), getY(), getWidth(), getHeight(), lift, focus);
        }

        private void renderNameplate(GuiGraphics graphics, boolean focus) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight(), center = x + w / 2;
            boolean alert = index == 3 && SREClient.hasCustomSkinLoaderAndNeedToWarn;
            int color = alert || index == 4 && lift > 0.2F ? SIGNAL : GILT;
            graphics.fillGradient(x, y, x + w, y + h, tint(0xFF202630, reveal * 0.96F), tint(INK, reveal * 0.96F));
            graphics.fill(x, y, x + w, y + 1, tint(focus ? GILT : COPPER, reveal));
            graphics.fill(x, y + h - 1, x + w, y + h, tint(COPPER, reveal * 0.64F));
            int underline = Math.round((w - 4) * lift);
            if (underline > 0) graphics.fill(center - underline / 2, y + h - 1,
                    center + (underline + 1) / 2, y + h, tint(color, reveal));
            int size = Mth.clamp((int) (h * 0.46F), 7, 26);
            int indexSize = Mth.clamp(size * 2 / 3, 6, 15);
            int inset = Mth.clamp(w / 7, 5, 24);
            TitleTypographyAssets.tracked(graphics, "0" + (index + 1), x + inset, y + 2, indexSize,
                    inset * 2 - 3, tint(color, reveal), true);
            TitleTypographyAssets.draw(graphics, getMessage().getString(), center + inset / 2, y + 2,
                    size, w - inset * 2 - 2, tint(lift > 0.30F ? GILT : IVORY, reveal), true, false);
            TitleTypographyAssets.tracked(graphics, CAR_TAGS[index], center, y + h - indexSize - 2,
                    indexSize, Math.round((w - 4) * (0.69F + lift * 0.31F)), tint(color, reveal * (0.39F + lift * 0.61F)), true);
        }

        private void renderPlate(GuiGraphics graphics, int x, int y, int w, int h, float lift, boolean focus) {
            boolean brake = kind == Kind.BRAKE;
            int edge = lift > 0.1F || focus ? brake ? SIGNAL : BRASS : COPPER;
            int labelColor = !active ? MUTED : lift > 0.1F ? GILT : IVORY;
            if (brake) {
                int press = Math.round(lift * 2);
                CinemaVectorAssets.draw(graphics, Sprite.BRAKE, x + press, y + press, w - press * 2, h - Math.max(3, h / 7) - press, tint(-1, reveal));
                if (lift > 0) CinemaVectorAssets.draw(graphics, Sprite.HALO, x + w / 5, y, w * 3 / 5, h, tint(EMBER, reveal * lift * 0.52F));
                graphics.renderOutline(x, y, w, h, tint(edge, reveal));
            } else {
                graphics.fillGradient(x, y, x + w, y + h, tint(active ? 0xFF293340 : 0xFF1E222B, reveal),
                        tint(lift > 0.12F ? 0xFF302022 : INK, reveal));
                graphics.renderOutline(x, y, w, h, tint(edge, reveal));
            }
            int icon = Math.max(5, Math.min(28, (h - 4) / 2));
            if (kind == Kind.TOOL) {
                CinemaVectorAssets.draw(graphics, TOOL_ICONS[index], x + (w - icon) / 2, y + 2, icon, icon,
                        tint(active ? GILT : MUTED, reveal));
            }
            int size = Math.max(6, Math.min(24, (h - 5) / 2));
            int top = kind == Kind.CLOSE ? y + (h - size) / 2 : y + h - size - 2;
            if (brake && h >= 21) {
                TitleTypographyAssets.tracked(graphics, "EMERGENCY BRAKE", x + w / 2, top - 7, 6, w - 5,
                        tint(GILT, reveal), true);
            }
            TitleTypographyAssets.draw(graphics, kind == Kind.CLOSE ? "×" : getMessage().getString(),
                    x + w / 2, top, size, w - 5, tint(labelColor, reveal), true, false);
            if (focus) TrainLoadingPresentation.diamond(graphics, x + 3, y + 3, 5, tint(EMBER, reveal));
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
