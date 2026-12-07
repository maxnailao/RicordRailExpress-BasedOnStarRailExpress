package net.exmo.sre.loading;

import com.mojang.logging.LogUtils;
import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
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

import static io.wifi.starrailexpress.client.ui.SRETheme.PAPER;
import static net.exmo.sre.loading.TrainLoadingPresentation.tint;

public class StarRailExpressTitleScreen extends TitleScreen {
    public static final String QQ_GROUP_URL = "https://qm.qq.com/cgi-bin/qm/qr?k=XTS4b57_ZKsagtHaRLFeVovpAu3BxNlK&jump_from=webapi&authKey=C9DjUSbdvKK+Sy0Hf50DRTDczR6pfpFowquQ1Rwk7aJhpGlE7cd+KGkCtnyo3cYy";
    public static final String FEEDBACK_URL = "https://github.com/maxnailao/RicordRailExpress-BasedOnStarRailExpress/issues";
    private static final String[] TOOL_KEYS = {"options", "train_options", "mod_config", "join_qq", "feedback", "original", "quit"};
    private static final float AMBIENT_VOLUME = 0.20F;
    private static final float INTRO_SECONDS = 0.86F;
    private static final Pattern INLINE_MARKDOWN = Pattern.compile("(\\*\\*[^*]+\\*\\*|\\x60[^\\x60]+\\x60)");
    private static boolean waitingForContinue = true;

    public static int voiceFadeInDuration = 0;
    public static SimpleSoundInstance ambient_sound = new TitleAmbience();
    public final LogoRenderer logoRenderer;

    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final LoadingFx.Spring drawer = new LoadingFx.Spring(0, 128, 22);
    private final LoadingFx.Spring scroll = new LoadingFx.Spring(0, 140, 23);
    private final List<IndexButton> entries = new ArrayList<>();
    private final List<BulletinLine> bulletinLines = new ArrayList<>();
    private RealmsNotificationsScreen realmsNotificationsScreen;
    private IndexButton bulletin, close;
    private boolean ambientStarted, bulletinOpen;
    private float elapsed = INTRO_SECONDS, dt, scrollTarget, scrollPosition;
    private double thumbOffset = -1;
    private int panelLeft, panelWidth, drawerWidth, drawerX, bulletinHeight;
    private int titleY, titleSize, badgeSize, dividerY, toolsDividerY;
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
        panelLeft = Mth.clamp(width / 30, 5, 28);
        panelWidth = Math.max(24, Math.round(width * 0.33F) - panelLeft - 5);
        float scale = Math.min(1.25F, Math.max(0.10F, (height - 14) / 254F));
        int start = Math.max(3, (height - Math.round(254 * scale)) / 2);
        titleY = start;
        titleSize = Math.max(8, Math.round(25 * scale));
        badgeSize = Math.max(5, Math.round(10 * scale));
        dividerY = start + Math.round(47 * scale);
        toolsDividerY = start + Math.round(147 * scale);
        addEntry("multiplayer", panelLeft, start + Math.round(56 * scale), panelWidth, Math.max(5, Math.round(26 * scale)), true,
                () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this)));
        addEntry("singleplayer", panelLeft, start + Math.round(85 * scale), panelWidth, Math.max(5, Math.round(26 * scale)), true,
                () -> minecraft.setScreen(new SelectWorldScreen(this)));
        addEntry("role_introduction", panelLeft, start + Math.round(114 * scale), panelWidth, Math.max(5, Math.round(26 * scale)), true,
                () -> minecraft.setScreen(new RoleIntroduceScreen(this)));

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
        int gap = Math.max(3, (int) (scale * 6));
        int toolWidth = (panelWidth - gap) / 2;
        for (int index = 0; index < TOOL_KEYS.length; index++) {
            IndexButton entry = addEntry(TOOL_KEYS[index], panelLeft + index % 2 * (toolWidth + gap),
                    start + Math.round((155 + index / 2 * 22) * scale), toolWidth, Math.max(5, Math.round(19 * scale)), false, tools[index]);
            entry.active = index != 2 || hasModMenu;
            entry.warning = index == 6;
        }
        int bulletinWidth = Math.min(Math.max(52, font.width(I18n.get("changelog.title")) + 35), Math.max(38, width / 3));
        bulletin = addWidget(new IndexButton(width - bulletinWidth - 7, 7, bulletinWidth, 19,
                Component.translatable("changelog.title"), false, () -> toggleBulletin(true)));
        bulletin.icon = true;
        drawerWidth = Math.min(Math.max(150, (int) (width * 0.47)), Math.max(52, width - 12));
        close = addWidget(new IndexButton(width, 12, 20, 17, Component.translatable("gui.back"), false, () -> toggleBulletin(false)));
        close.cross = true;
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
        if (realmsNotificationsScreen == null) realmsNotificationsScreen = new RealmsNotificationsScreen();
        realmsNotificationsScreen.init(minecraft, width, height);
        updateVisibility();
    }

    private IndexButton addEntry(String key, int x, int y, int w, int h, boolean primary, Runnable action) {
        IndexButton entry = addWidget(new IndexButton(x, y, w, h, Component.translatable("menu.sre." + key), primary, action));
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
        int offset = 0;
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
                for (FormattedCharSequence row : font.split(formatted, Math.max(12, drawerWidth - 32))) {
                    bulletinLines.add(new BulletinLine(row, offset, heading > 0 ? SRETheme.BRASS_BRIGHT : PAPER));
                    offset += heading > 0 ? 14 : 12;
                }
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
        if (!waitingForContinue) elapsed = Math.min(INTRO_SECONDS, elapsed + dt);
        float mouseHorizontal = Mth.clamp(mouseX * 2F / Math.max(1, width) - 1, -1, 1);
        float mouseVertical = Mth.clamp(mouseY * 2F / Math.max(1, height) - 1, -1, 1);
        TrainVoxelScene.shared().renderInterior(graphics,
                waitingForContinue ? TrainVoxelScene.Pose.COVER : TrainVoxelScene.Pose.MENU, mouseHorizontal, mouseVertical);
        float cover = waitingForContinue ? 1 : 1 - LoadingFx.smoothstep(elapsed / 0.30F);
        if (cover > 0) renderCover(graphics, cover);
        if (waitingForContinue) return;
        updateVisibility();
        renderIndex(graphics, mouseX, mouseY, partialTick);
        float openAmount = Mth.clamp(drawer.step(bulletinOpen ? 1 : 0, dt), 0, 1);
        if (openAmount > 0.002F) renderDrawer(graphics, openAmount, mouseX, mouseY, partialTick);
    }

    private void renderCover(GuiGraphics graphics, float alpha) {
        int center = width / 2;
        int headline = Mth.clamp(height / 10, 15, 51);
        int top = height / 2 - headline;
        graphics.fillGradient(0, 0, width, height * 2 / 3, tint(0x08090C, alpha * 0.49F), 0);
        graphics.fillGradient(0, height / 2, width, height, 0, tint(0x08090C, alpha * 0.85F));
        draw(graphics, "changelog.main_menu.title", center, top, headline, width * 9 / 10, PAPER, alpha, true, true);
        draw(graphics, "screen.starrailexpress.loading.badge", center, top + headline + 4, Math.min(badgeSize + 2, 13),
                width * 3 / 4, SRETheme.BRASS_BRIGHT, alpha, true, false);
        int line = top + headline + badgeSize + 11;
        graphics.fill(center - width / 10, line, center + width / 10, line + 1, tint(SRETheme.BRASS, alpha));
        float breath = alpha * (0.80F + 0.20F * Mth.sin(clock.elapsed() * 2.5F));
        int prompt = Math.min(height - 25, Math.max(line + 4, (int) (height * 0.80F)));
        draw(graphics, "changelog.continue.title", center, prompt, 13, width * 4 / 5, PAPER, breath, true, false);
        draw(graphics, "changelog.continue.subtitle", center, prompt + 15, 9, width * 4 / 5, PAPER, breath * 0.77F, true, false);
    }

    private void renderIndex(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float alpha = LoadingFx.smoothstep(elapsed / 0.45F);
        int shadeWidth = Math.max(1, Math.round(width * 0.40F));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(shadeWidth, 0, 0);
        pose.mulPose(new org.joml.Quaternionf().rotationZ((float) (Math.PI / 2)));
        graphics.fillGradient(0, 0, height, shadeWidth, 0, tint(0x08090C, alpha * 0.97F));
        pose.popPose();
        draw(graphics, "changelog.main_menu.title", panelLeft, titleY, titleSize, panelWidth, PAPER, alpha, false, true);
        draw(graphics, "screen.starrailexpress.loading.badge", panelLeft, titleY + titleSize + 2, badgeSize,
                panelWidth, SRETheme.BRASS_BRIGHT, alpha, false, false);
        graphics.fill(panelLeft, dividerY, panelLeft + panelWidth, dividerY + 1, tint(SRETheme.BRASS, alpha));
        graphics.fill(panelLeft, toolsDividerY, panelLeft + panelWidth, toolsDividerY + 1, tint(SRETheme.BORDER, alpha));
        for (int index = 0; index < entries.size(); index++) {
            IndexButton entry = entries.get(index);
            entry.reveal = LoadingFx.smoothstep((elapsed - index * 0.045F) / 0.34F);
            entry.paint(graphics, mouseX, mouseY, !bulletinOpen && entry.reveal > 0.12F);
        }
        if (!bulletinOpen) {
            bulletin.paint(graphics, mouseX, mouseY, true);
            if (realmsNotificationsScreen != null) realmsNotificationsScreen.render(graphics, mouseX, mouseY, partialTick);
        }
        graphics.fillGradient(0, height - 13, width, height, 0, tint(0x08090C, alpha * 0.89F));
        int half = (width - panelLeft * 2) / 2;
        TitleTypographyAssets.draw(graphics, version, panelLeft, height - 10, 8, half, tint(PAPER, alpha * 0.83F), false, false);
        draw(graphics, "changelog.copyright", width - panelLeft - half / 2, height - 10, 8, half,
                PAPER, alpha * 0.72F, true, false);
    }

    private static void draw(GuiGraphics graphics, String key, int x, int y, int size, int max,
                             int color, float alpha, boolean centered, boolean headline) {
        TitleTypographyAssets.draw(graphics, I18n.get(key), x, y, size, max, tint(color, alpha), centered, headline);
    }

    private void renderDrawer(GuiGraphics graphics, float open, int mouseX, int mouseY, float partialTick) {
        drawerX = width - Math.round(drawerWidth * open);
        graphics.fill(0, 0, width, height, tint(0x08090C, open * 0.56F));
        graphics.fill(drawerX, 0, width, height, SRETheme.SURFACE_TOP);
        graphics.fill(drawerX, 0, drawerX + 1, height, SRETheme.BRASS);
        graphics.fill(drawerX + 10, 33, width - 8, 34, SRETheme.BORDER);
        draw(graphics, "changelog.title", drawerX + 13, 12, 15, drawerWidth - 45, PAPER, 1, false, true);
        close.setX(drawerX + drawerWidth - 29);
        if (bulletinOpen) close.render(graphics, mouseX, mouseY, partialTick);
        scrollPosition = Mth.clamp(scroll.step(scrollTarget, dt), 0, maxScroll());
        int top = trackTop(), bottom = trackBottom();
        if (bottom <= top || drawerX + 11 >= width - 13) return;
        graphics.enableScissor(drawerX + 11, top, width - 13, bottom);
        for (BulletinLine line : bulletinLines) {
            int y = top + line.y - (int) scrollPosition;
            if (y >= bottom) break;
            if (y + 12 > top) graphics.drawString(font, line.text, drawerX + 12, y, line.color, false);
        }
        graphics.disableScissor();
        if (maxScroll() > 0) {
            int x = drawerX + drawerWidth - 10;
            int thumb = thumbTop();
            graphics.fill(x, top, x + 3, bottom, SRETheme.BORDER);
            graphics.fill(x, thumb, x + 3, thumb + thumbHeight(), thumbOffset >= 0 ? SRETheme.BRASS_BRIGHT : SRETheme.BRASS);
        }
    }

    private int trackTop() { return 41; }
    private int trackBottom() { return Math.max(trackTop() + 1, height - 12); }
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
        if (soundEnabled()) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_CLICK, 1.1F, 0.11F));
    }

    private void updateVisibility() {
        for (IndexButton entry : entries) entry.visible = !waitingForContinue && !bulletinOpen;
        bulletin.visible = !waitingForContinue && !bulletinOpen;
        close.visible = bulletinOpen;
    }

    private void continueToMenu() {
        waitingForContinue = false;
        elapsed = 0;
        updateVisibility();
        if (soundEnabled()) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.AMBIENT_TRAIN_HORN, 1.0F, 0.22F));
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

    private record BulletinLine(FormattedCharSequence text, int y, int color) { }

    private final class IndexButton extends AbstractButton {
        private final boolean primary;
        private final Runnable action;
        private final LoadingFx.Spring hover = new LoadingFx.Spring(0, 175, 21);
        private float reveal = 1;
        private boolean hoveredBefore, warning, icon, cross;

        IndexButton(int x, int y, int width, int height, Component label, boolean primary, Runnable action) {
            super(x, y, width, height, label);
            this.primary = primary;
            this.action = action;
        }

        @Override
        public void onPress() { action.run(); }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override
        public void playDownSound(SoundManager manager) { }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) { paint(graphics, mouseX, mouseY, true); }

        private void paint(GuiGraphics graphics, int mouseX, int mouseY, boolean interactive) {
            boolean pointer = interactive && active && isMouseOver(mouseX, mouseY);
            if (primary && pointer && !hoveredBefore && soundEnabled()) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_CLICK, 1.27F, 0.10F));
            }
            hoveredBefore = pointer;
            boolean highlight = pointer || interactive && active && isFocused();
            float lift = LoadingFx.clamp01(hover.step(highlight ? 1 : 0, dt));
            int x = getX() - Math.round((1 - reveal) * 11), y = getY(), w = getWidth(), h = getHeight();
            int edge = highlight ? warning ? SRETheme.RED : SRETheme.BRASS : SRETheme.BORDER;
            int color = !active ? SRETheme.MUTED : highlight ? warning ? SRETheme.RED : SRETheme.BRASS_BRIGHT : PAPER;
            if (primary) {
                graphics.fill(x, y, x + w, y + h, tint(SRETheme.CARD_BG_HOVER, reveal * lift * 0.62F));
                int extension = Math.round((h - 3) * lift / 2);
                if (extension > 0) graphics.fill(x, y + h / 2 - extension, x + 2, y + h / 2 + extension, tint(SRETheme.BRASS, reveal));
            } else {
                graphics.fill(x, y, x + w, y + h, tint(!active ? SRETheme.SURFACE_TOP : highlight ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG, reveal * 0.94F));
                graphics.renderOutline(x, y, w, h, tint(icon ? SRETheme.BRASS : edge, reveal));
            }
            if (cross) {
                graphics.drawCenteredString(font, "×", x + w / 2, y + (h - 8) / 2, color);
                return;
            }
            boolean alert = icon && SREClient.hasCustomSkinLoaderAndNeedToWarn;
            if (icon) TitleTypographyAssets.bulletinIcon(graphics, x + 5, y + (h - 9) / 2, SRETheme.BRASS_BRIGHT);
            if (alert) {
                int dot = tint(SRETheme.RED, 0.68F + 0.32F * Mth.sin(clock.elapsed() * 5.2F));
                graphics.fill(x + w - 7, y + 4, x + w - 3, y + 8, dot);
            }
            int textSize = Math.max(5, Math.min(primary ? 17 : 10, h - 3));
            int offset = primary ? 6 + Math.round(4 * lift) : icon ? 18 : 3;
            boolean centered = !primary && !icon;
            TitleTypographyAssets.draw(graphics, getMessage().getString(), centered ? x + w / 2 : x + offset,
                    y + (h - textSize) / 2, textSize, w - offset - (alert ? 9 : 3), tint(color, reveal), centered, primary);
        }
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
