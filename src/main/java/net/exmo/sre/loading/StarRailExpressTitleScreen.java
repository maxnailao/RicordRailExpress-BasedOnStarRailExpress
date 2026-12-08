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
import org.joml.Quaternionf;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import static net.exmo.sre.loading.CinemaVectorAssets.*;
import static net.exmo.sre.loading.TrainLoadingPresentation.tint;

public class StarRailExpressTitleScreen extends TitleScreen {
    public static final String QQ_GROUP_URL = "https://qm.qq.com/cgi-bin/qm/qr?k=XTS4b57_ZKsagtHaRLFeVovpAu3BxNlK&jump_from=webapi&authKey=C9DjUSbdvKK+Sy0Hf50DRTDczR6pfpFowquQ1Rwk7aJhpGlE7cd+KGkCtnyo3cYy";
    public static final String FEEDBACK_URL = "https://github.com/maxnailao/RicordRailExpress-BasedOnStarRailExpress/issues";
    private static final String[] TOOL_KEYS = {"options", "train_options", "mod_config", "join_qq", "feedback", "original", "quit"};
    private static final float AMBIENT_VOLUME = 0.20F;
    private static final float INTRO_SECONDS = 0.93F;
    private static final float COVER_SECONDS = 0.55F;
    private static final String[] HERO_KEYS = {"multiplayer", "singleplayer", "role_introduction"};
    private static final Sprite[] TOOL_ICONS = {Sprite.GEAR, Sprite.TRAIN, Sprite.PUZZLE, Sprite.CHAT, Sprite.BUG, Sprite.HOME};
    private static final Pattern INLINE_MARKDOWN = Pattern.compile("(\\*\\*[^*]+\\*\\*|\\x60[^\\x60]+\\x60)");
    private static boolean waitingForContinue = true;

    public static int voiceFadeInDuration = 0;
    public static SimpleSoundInstance ambient_sound = new TitleAmbience();
    public final LogoRenderer logoRenderer;

    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final LoadingFx.Spring drawer = new LoadingFx.Spring(0, 128, 22);
    private final LoadingFx.Spring scroll = new LoadingFx.Spring(0, 140, 23);
    private final LoadingFx.Spring parallaxX = new LoadingFx.Spring(0, 75, 18);
    private final LoadingFx.Spring parallaxY = new LoadingFx.Spring(0, 75, 18);
    private final List<DeskButton> entries = new ArrayList<>();
    private final List<BulletinLine> bulletinLines = new ArrayList<>();
    private RealmsNotificationsScreen realmsNotificationsScreen;
    private DeskButton bulletin, close;
    private boolean ambientStarted, bulletinOpen, motion;
    private float elapsed = INTRO_SECONDS, dt, scrollTarget, scrollPosition;
    private float bulletinTextScale;
    private float cameraX, cameraY, hoverStrength, hoverX = 0.5F, hoverY = 0.5F, extraSeconds;
    private double thumbOffset = -1;
    private int sillX, sillWidth, sillY, sillHeight, footerY, brakeDivider;
    private int drawerWidth, drawerX, bulletinHeight, bulletinHeader, warningHeight;
    private String version;

    private final long watchStartedAt = Util.getMillis();
    private final double watchSeconds = LocalTime.now().toNanoOfDay() / 1.0e9;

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
        int margin = Mth.clamp(width / 21, 7, 72);
        footerY = height - Math.max(10, Math.min(42, height / 27));
        sillHeight = Mth.clamp(height / 11, 19, 105);
        sillWidth = Math.min(width - margin * 2, Math.round(height * 2.3F));
        sillX = (width - sillWidth) / 2;
        sillY = footerY - sillHeight - Math.max(3, height / 63);

        int heroTop = Math.round(height * 0.455F);
        int heroBottom = sillY - Math.max(6, height / 41);
        int heroWidth = sillWidth / 3;
        Runnable[] actions = {
                () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this)),
                () -> minecraft.setScreen(new SelectWorldScreen(this)),
                () -> minecraft.setScreen(new RoleIntroduceScreen(this))
        };
        for (int i = 0; i < HERO_KEYS.length; i++) {
            addEntry(HERO_KEYS[i], Kind.HERO, i, sillX + i * heroWidth, heroTop, heroWidth, heroBottom - heroTop, actions[i]);
        }

        boolean hasModMenu = FabricLoader.getInstance().isModLoaded("modmenu");
        Runnable[] tools = {
                () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)),
                () -> minecraft.setScreen(new SettingMenuScreen(this)),
                () -> minecraft.setScreen(ModMenuApi.createModsScreen(this)),
                () -> Util.getPlatform().openUri(QQ_GROUP_URL),
                () -> Util.getPlatform().openUri(FEEDBACK_URL),
                () -> setScreenIgnoreMixins(new TitleScreen(false)),
                minecraft::stop
        };
        int gap = Mth.clamp(sillWidth / 170, 2, 6);
        int toolWidth = (sillWidth - gap * 10) / 7;
        for (int i = 0; i < TOOL_ICONS.length; i++) {
            DeskButton plate = addEntry(TOOL_KEYS[i], Kind.TOOL, i, sillX + gap + i * (toolWidth + gap),
                    sillY + 2, toolWidth, sillHeight - 4, tools[i]);
            plate.active = i != 2 || hasModMenu;
        }
        brakeDivider = sillX + gap * 2 + TOOL_ICONS.length * (toolWidth + gap);
        int brakeX = brakeDivider + gap;
        addEntry("quit", Kind.BRAKE, 0, brakeX, sillY + 2, sillX + sillWidth - brakeX - gap,
                sillHeight - 4, tools[6]);

        int paperWidth = Math.min(width / 5, Mth.clamp(height / 5, 34, 245));
        bulletin = addWidget(new DeskButton(Kind.BULLETIN, 0, width - margin / 2 - paperWidth, Math.max(4, height / 31),
                paperWidth, Math.max(21, paperWidth * 115 / 124), Component.translatable("changelog.title"), () -> toggleBulletin(true)));
        drawerWidth = Math.min(Math.max(150, Math.round(width * 0.46F)), Math.min(width - 7, Mth.clamp(height * 4 / 5, 510, 1450)));
        bulletinHeader = Mth.clamp(height / 7, 31, 112);
        bulletinTextScale = Mth.clamp(height / 620F, 1, 2.7F);
        int closeWidth = Mth.clamp(height / 18, 20, 56);
        close = addWidget(new DeskButton(Kind.CLOSE, 0, width - closeWidth - 8, 7, closeWidth, Mth.clamp(height / 24, 16, 43),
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
    }

    private DeskButton addEntry(String key, Kind kind, int index, int x, int y, int w, int h, Runnable action) {
        DeskButton entry = addWidget(new DeskButton(kind, index, x, y, w, h, Component.translatable("menu.sre." + key), action));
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
        cameraX = parallaxX.step(motion ? Mth.clamp(mouseX * 2F / width - 1, -1, 1) : 0, dt);
        cameraY = parallaxY.step(motion ? Mth.clamp(mouseY * 2F / height - 1, -1, 1) : 0, dt);
        if (!motion) {
            parallaxX.snap(0);
            parallaxY.snap(0);
            cameraX = cameraY = 0;
        }

        DeskButton lit = null;
        if (!waitingForContinue && !bulletinOpen) {
            for (DeskButton entry : entries) {
                if (entry.isMouseOver(mouseX, mouseY)) {
                    lit = entry;
                    break;
                }
                if (entry.active && entry.isFocused()) lit = entry;
            }
            if (bulletin.isMouseOver(mouseX, mouseY) || bulletin.isFocused() && lit == null) lit = bulletin;
        }
        float easing = Math.min(1, dt * 9);
        hoverStrength = Mth.lerp(easing, hoverStrength, lit == null ? 0 : 0.88F);
        if (lit != null) {
            hoverX = Mth.lerp(easing, hoverX, (lit.getX() + lit.getWidth() * 0.5F) / width);
            hoverY = Mth.lerp(easing, hoverY, (lit.getY() + lit.getHeight() * 0.47F) / height);
        }
        float time = clock.elapsed();
        MidnightWindowRenderer.render(graphics, MidnightWindowRenderer.CABIN, time, time * 0.28F, 0.28F,
                cameraX, cameraY, hoverX, hoverY, motion ? hoverStrength : 0);
        int offsetX = Math.round(cameraX * 9), offsetY = Math.round(cameraY * 5);
        if (!CinemaVectorAssets.draw(graphics, Sprite.CABIN, -12 + offsetX, -6 + offsetY, width + 24, height + 12, -1)) {
            graphics.fillGradient(0, height * 5 / 9, width, height, WOOD, INK);
            graphics.renderOutline(6, 5, width - 12, height * 5 / 9 - 5, COPPER);
        }

        float cover = waitingForContinue ? 1 : 1 - LoadingFx.smoothstep(elapsed / COVER_SECONDS);
        if (!waitingForContinue) {
            renderDesk(graphics, mouseX, mouseY, partialTick);
            float openness = animate(drawer, bulletinOpen ? 1 : 0);
            if (openness > 0.002F) renderDrawer(graphics, openness, mouseX, mouseY, partialTick);
        }
        if (cover > 0) renderCover(graphics, cover);
    }

    private float animate(LoadingFx.Spring spring, float target) {
        if (!motion) spring.snap(target);
        return LoadingFx.clamp01(spring.step(target, dt));
    }

    private void renderCover(GuiGraphics graphics, float alpha) {
        int center = width / 2;
        int headline = Mth.clamp(height / 11, 13, 128);
        int badge = Mth.clamp(height / 34, 7, 28);
        int top = Math.round(height * 0.32F) - Math.round((1 - alpha) * height * 0.075F);
        graphics.fillGradient(0, 0, width, height / 2, tint(INK, alpha * 0.38F), tint(INK, alpha * 0.24F));
        graphics.fillGradient(0, height / 2, width, height, tint(INK, alpha * 0.24F), tint(INK, alpha * 0.91F));
        int emblem = Mth.clamp(height / 17, 16, 84), crest = top - emblem - badge - 7;
        CinemaVectorAssets.draw(graphics, Sprite.HALO, center - emblem, crest - emblem / 2, emblem * 2, emblem * 2,
                tint(BRASS, alpha * 0.39F));
        TrainLoadingPresentation.diamond(graphics, center, crest + emblem / 2, emblem, tint(BRASS, alpha * 0.66F));
        TrainLoadingPresentation.diamond(graphics, center, crest + emblem / 2, emblem - 5, tint(INK, alpha));
        CinemaVectorAssets.draw(graphics, Sprite.TRAIN, center - emblem / 4, crest + emblem / 4,
                emblem / 2, emblem / 2, tint(GILT, alpha));
        tracked(graphics, "screen.starrailexpress.loading.badge", center, top - badge - 3, badge, width * 3 / 4,
                GILT, alpha, true);
        tracked(graphics, "changelog.main_menu.title", center, top, headline, width * 4 / 5, IVORY, alpha, true);
        TrainLoadingPresentation.divider(graphics, center, top + headline + 8, Math.min(width / 6, 155), alpha);
        float breath = alpha * (motion ? 0.83F + 0.17F * Mth.sin(clock.elapsed() * 2.6F) : 1);
        int seal = Mth.clamp(height / 8, 15, 102);
        int prompt = Math.round(height * 0.73F) - Math.round((1 - alpha) * height * 0.055F);
        CinemaVectorAssets.draw(graphics, Sprite.HALO, center - seal, prompt - seal * 3 / 2, seal * 2, seal * 2,
                tint(EMBER, breath * 0.48F));
        CinemaVectorAssets.draw(graphics, Sprite.SEAL, center - seal / 2, prompt - seal - 2, seal, seal, tint(-1, breath));
        int label = Mth.clamp(height / 27, 8, 32);
        TitleTypographyAssets.draw(graphics, I18n.get("changelog.continue.title"), center, prompt, label,
                width * 4 / 5, tint(IVORY, alpha), true, true);
        TitleTypographyAssets.draw(graphics, I18n.get("changelog.continue.subtitle"), center, prompt + label + 4, badge,
                width * 4 / 5, tint(GILT, alpha * 0.85F), true, false);
    }

    private void renderDesk(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float alpha = LoadingFx.smoothstep(elapsed / 0.44F);
        int nameX = Mth.clamp(width / 25, 6, 64), nameY = Mth.clamp(height / 17, 6, 45);
        int nameWidth = Math.min(width / 2, Mth.clamp(height * 3 / 5, 93, 350));
        int nameHeight = Mth.clamp(height / 9, 21, 112);
        graphics.fillGradient(nameX, nameY, nameX + nameWidth, nameY + nameHeight, tint(0xFF3B2B26, alpha * 0.94F),
                tint(INK, alpha * 0.95F));
        graphics.renderOutline(nameX, nameY, nameWidth, nameHeight, tint(0xFFAE7B45, alpha));
        int decoration = Math.max(7, nameHeight / 2);
        CinemaVectorAssets.draw(graphics, Sprite.CORNER, nameX + 2, nameY + 2, decoration, decoration, tint(BRASS, alpha));
        int x = nameX + decoration + 4;
        int labelWidth = nameX + nameWidth - x - 6;
        int badge = Math.max(6, nameHeight / 4);
        tracked(graphics, "screen.starrailexpress.loading.badge", x, nameY + 3, badge, labelWidth, GILT, alpha, false);
        TitleTypographyAssets.tracked(graphics, "RICORD RAIL EXPRESS", x, nameY + nameHeight / 2,
                Math.max(7, nameHeight * 4 / 11), labelWidth, tint(IVORY, alpha), false);
        int right = sillX + sillWidth;
        graphics.fillGradient(sillX, sillY - 1, right, sillY + sillHeight, tint(0xFF6A513C, alpha), tint(INK, alpha));
        graphics.renderOutline(sillX, sillY - 1, sillWidth, sillHeight + 1, tint(0xFF8E603D, alpha));
        graphics.fill(brakeDivider, sillY + 3, brakeDivider + 1, sillY + sillHeight - 3, tint(BRASS, alpha * 0.81F));
        for (int i = 0; i < entries.size(); i++) {
            DeskButton entry = entries.get(i);
            float delay = i < HERO_KEYS.length ? 0.09F + i * 0.085F : 0.26F + (i - HERO_KEYS.length) * 0.038F;
            entry.reveal = motion ? LoadingFx.smoothstep((elapsed - delay) / 0.34F) : 1;
            entry.drawEntry(graphics, mouseX, mouseY, partialTick);
        }
        bulletin.reveal = motion ? LoadingFx.smoothstep((elapsed - 0.37F) / 0.39F) : 1;
        bulletin.drawEntry(graphics, mouseX, mouseY, partialTick);

        graphics.fillGradient(0, footerY, width, height, tint(0xFF130F15, alpha), tint(0xFF09090D, alpha));
        graphics.fill(0, footerY, width, footerY + 1, tint(COPPER, alpha));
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
        graphics.disableScissor();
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
        for (DeskButton entry : entries) entry.visible = !waitingForContinue && !bulletinOpen;
        bulletin.visible = !waitingForContinue && !bulletinOpen;
        close.visible = bulletinOpen;
    }

    private void continueToMenu() {
        waitingForContinue = false;
        elapsed = MidnightWindowRenderer.motionEnabled() ? 0 : INTRO_SECONDS;
        for (DeskButton entry : entries) entry.entrance.snap(0);
        bulletin.entrance.snap(0);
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
        return super.mouseClicked(x, y, button)
                || (realmsNotificationsScreen != null && realmsNotificationsScreen.mouseClicked(x, y, button));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!bulletinOpen) return super.mouseScrolled(x, y, horizontal, vertical);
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

    private enum Kind { HERO, TOOL, BRAKE, BULLETIN, CLOSE }

    private final class DeskButton extends AbstractButton {
        private final Kind kind;
        private final int index;
        private final Runnable action;
        private final LoadingFx.Spring hover = new LoadingFx.Spring(0, 172, 20);
        private final LoadingFx.Spring entrance = new LoadingFx.Spring(0, 122, 15);
        private float reveal = 1;
        private boolean hoveredBefore;

        DeskButton(Kind kind, int index, int x, int y, int width, int height, Component label, Runnable action) {
            super(x, y, width, height, label);
            this.kind = kind;
            this.index = index;
            this.action = action;
            if (elapsed >= INTRO_SECONDS) entrance.snap(1);
        }

        @Override
        public void onPress() {
            if (kind != Kind.HERO && kind != Kind.BULLETIN && kind != Kind.CLOSE) clickSound(1.04F, 0.12F);
            action.run();
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override
        public void playDownSound(SoundManager manager) { }

        private void drawEntry(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (visible) render(graphics, mouseX, mouseY, delta);
            else renderWidget(graphics, -1, -1, delta);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean pointer = visible && active && isMouseOver(mouseX, mouseY);
            if (kind == Kind.HERO && pointer && !hoveredBefore) clickSound(1.27F, 0.10F);
            hoveredBefore = pointer;
            boolean focus = visible && active && isFocused();
            float lift = animate(hover, pointer || focus ? 1 : 0);
            float amount = motion ? entrance.step(reveal > 0 ? 1 : 0, dt) : 1;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int drop = Math.round((1 - amount) * Math.max(8, getHeight() / 3));
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(0, drop, 0);
            if (kind == Kind.HERO) {
                if (index == 1 && motion) {
                    extraSeconds += dt * lift * 3.2F;
                    extraSeconds %= 60;
                }
                double watchTime = (Util.getMillis() - watchStartedAt) / 1000.0 + watchSeconds;
                TitleDeskArt.hero(graphics, index, x, y, w, h, lift, reveal, cameraX, cameraY,
                        motion ? clock.elapsed() : 0, watchTime, extraSeconds);
                TitleDeskArt.nameplate(graphics, getMessage().getString(), index, x, y, w, h, reveal, lift, focus);
            } else if (kind == Kind.BULLETIN) {
                renderNewspaper(graphics, x, y, w, h, lift, focus);
            } else {
                renderPlate(graphics, x, y, w, h, lift, focus);
            }
            pose.popPose();
        }

        private void renderNewspaper(GuiGraphics graphics, int x, int y, int w, int h, float lift, boolean focus) {
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + w / 2F + cameraX * 2, y, 0);
            pose.mulPose(new Quaternionf().rotationZ((3 - lift * 7) * Mth.DEG_TO_RAD));
            CinemaVectorAssets.draw(graphics, Sprite.SHADOW, -w / 2, h - h / 4, w, Math.max(8, h / 3), tint(-1, reveal));
            if (!CinemaVectorAssets.draw(graphics, Sprite.PAPER, -w / 2, 0, w, h, tint(-1, reveal))) {
                graphics.fill(-w / 2 + 4, 4, w / 2 - 4, h - 4, tint(IVORY, reveal));
            }
            if (lift > 0) CinemaVectorAssets.draw(graphics, Sprite.HALO, -w / 2, 0, w, h, tint(BRASS, reveal * lift * 0.60F));
            TitleTypographyAssets.tracked(graphics, getMessage().getString(), 0, h * 22 / 100,
                    Math.max(6, h / 8), w * 7 / 10, tint(0xFF592C25, reveal), true);
            if (focus) TrainLoadingPresentation.diamond(graphics, -w / 3, h / 3, 6, tint(WAX, reveal));
            if (SREClient.hasCustomSkinLoaderAndNeedToWarn) {
                int seal = Math.max(11, w / 4), sx = w / 2 - seal - 1, sy = h - seal;
                float pulse = motion ? 0.71F + Mth.sin(clock.elapsed() * 5.2F) * 0.24F : 0.85F;
                CinemaVectorAssets.draw(graphics, Sprite.HALO, sx - 3, sy - 3, seal + 6, seal + 6, tint(EMBER, reveal * pulse));
                CinemaVectorAssets.draw(graphics, Sprite.SEAL, sx, sy, seal, seal, tint(-1, reveal));
                TitleTypographyAssets.draw(graphics, "!", sx + seal / 2, sy + seal / 4, seal / 2,
                        seal / 2, tint(IVORY, reveal), true, true);
            }
            pose.popPose();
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
                graphics.fillGradient(x, y, x + w, y + h, tint(active ? 0xFF49352A : 0xFF272024, reveal),
                        tint(lift > 0.12F ? 0xFF302022 : INK, reveal));
                graphics.renderOutline(x, y, w, h, tint(edge, reveal));
            }
            int icon = Math.max(6, Math.min(28, (h - 2) / 2 + 1));
            if (kind == Kind.TOOL) {
                CinemaVectorAssets.draw(graphics, TOOL_ICONS[index], x + (w - icon) / 2, y + 2, icon, icon,
                        tint(active ? GILT : MUTED, reveal));
            }
            int size = Math.max(6, Math.min(24, (h - 3) / 2));
            int top = kind == Kind.CLOSE ? y + (h - size) / 2 : y + h - size - 2;
            if (brake && h >= 35) {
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
