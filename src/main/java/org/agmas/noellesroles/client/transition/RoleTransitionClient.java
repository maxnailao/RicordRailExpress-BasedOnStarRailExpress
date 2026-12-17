package org.agmas.noellesroles.client.transition;

import org.agmas.noellesroles.client.hud.CorruptCopSpawnHud;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.transition.RoleTransitionPayload;
import org.agmas.noellesroles.game.transition.RoleTransitionRules;
import org.agmas.noellesroles.game.transition.RoleTransitionTheme;
import org.agmas.noellesroles.game.transition.RoleTransitionTier;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

public final class RoleTransitionClient {
    private static final int WELCOME_SUPPRESSION_MS = 2000;
    private static final int SKILL_STAGGER_MS = 55;
    private static final int SKILL_HIGHLIGHT_MS = 450;

    private static ClientLevel level;
    private static GameStatus phase = GameStatus.INACTIVE;
    private static RoleTransitionAnimation animation;
    private static RoleTransitionBanner banner;
    private static boolean renderTicket;
    private static boolean looseEndIdentity;
    private static boolean skillPreview;
    private static ResourceLocation expectedRole;
    private static ResourceLocation welcomeRole;
    private static long welcomeUntil;
    private static RoleTransitionPayload openingDemo;
    private static long demoHandoff;

    private RoleTransitionClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RoleTransitionPayload.ID,
                (payload, context) -> accept(context.client(), payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clear();
            level = null;
            phase = GameStatus.INACTIVE;
        });
        ClientTickEvents.END_CLIENT_TICK.register(RoleTransitionClient::update);
        OnGameFinishedClient.EVENT.register(RoleTransitionClient::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> {
            if (animation == null && banner == null) {
                return;
            }
            Minecraft client = Minecraft.getInstance();
            if (client.level != level || client.player == null || client.options.hideGui) {
                return;
            }
            var ticket = current();
            if (ticket != null && renderTicket && !OpeningPresentationCoordinator.shouldSuppressGameplayHud()) {
                int x = 5;
                int y = 6;
                if (phase == GameStatus.ACTIVE) {
                    var config = SREClientConfig.instance();
                    x += config.moodLeftOffset;
                    y += config.moodTopOffset + Math.round(3F * HudMoodRenderer.moodOffset);
                    if (!ticket.quick()) {
                        HudMoodRenderer.renderTransitionTasks(client.player, client.font, graphics);
                    }
                }
                ticket.render(graphics, client.font, x, y);
            }
            if (!(client.screen instanceof ChatScreen)) {
                renderBanner(graphics);
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof ChatScreen) {
                ScreenEvents.afterRender(screen).register((renderedScreen, graphics, mouseX, mouseY, tickDelta) -> {
                    if (renderedScreen instanceof ChatScreen && client.screen == renderedScreen) {
                        renderBanner(graphics);
                    }
                });
            }
        });
    }

    private static void renderBanner(GuiGraphics graphics) {
        if (banner == null) {
            return;
        }
        var client = Minecraft.getInstance();
        if (client.level != level || client.player == null || client.options.hideGui || openingSuppressesBanner()) {
            return;
        }
        graphics.flush();
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 4000.0F);
        try {
            banner.render(graphics, client.font, Util.getMillis(), LooseEndCinematicClient.bannerBottom());
        } finally {
            graphics.flush();
            graphics.pose().popPose();
        }
    }

    private static void accept(Minecraft client, RoleTransitionPayload payload) {
        syncContext(client);
        if (client.player == null || level == null) {
            return;
        }
        SRERole role = TMMRoles.getRole(payload.newRoleId());
        RoleTransitionTheme theme = RoleTransitionTheme.byId(payload.themeId());
        if (role == null || theme == null || RoleTransitionTier.byId(payload.tierId()) == null) {
            return;
        }
        boolean corruptCop = ModRoles.CORRUPT_COP_ID.equals(payload.newRoleId())
                && (!payload.preview() || payload.muteSound() && theme == RoleTransitionTheme.CORRUPTION);
        long now = Util.getMillis();
        var palette = RoleTransitionPalette.of(theme, role, payload.accentColorOverride());
        if (payload.openingTicket()) {
            clear();
            banner = new RoleTransitionBanner(role, client.font, palette, now, true);
            openingDemo = payload;
            demoHandoff = now + 1130;
            return;
        }

        clear();
        SRERole old = TMMRoles.getRole(payload.oldDisplayRoleId());
        boolean center = payload.showCenterBanner() && !payload.quick() && !openingSuppressesBanner();
        if (center) {
            banner = new RoleTransitionBanner(role, client.font, palette, now, false);
        }
        if (!payload.preview()) {
            expectedRole = payload.newRoleId();
            boolean dedicatedScene = payload.muteSound()
                    || theme == RoleTransitionTheme.AWAKENING && ModRoles.PRIEST_ID.equals(payload.newRoleId());
            if (phase == GameStatus.ACTIVE && (center || dedicatedScene)) {
                welcomeRole = payload.newRoleId();
                welcomeUntil = now + WELCOME_SUPPRESSION_MS;
                clearLegacyWelcome();
            }
        }
        if (corruptCop) {
            CorruptCopSpawnHud.beginBurn(now);
            now += CorruptCopSpawnHud.BURN_MS;
        }
        startTicket(client, payload, old != null ? old : TMMRoles.getRole(payload.oldRoleId()), role, theme, palette, now);
    }

    private static void startTicket(Minecraft client, RoleTransitionPayload payload, SRERole old, SRERole role,
            RoleTransitionTheme theme, RoleTransitionPalette palette, long now) {
        animation = new RoleTransitionAnimation(payload, old, role, theme, palette, client.font, now, true);
        renderTicket = true;
        skillPreview = payload.preview();
        OptimizedTextRenderer.INSTANCE.markTickDirty();
        animation.updateSound(client);
    }

    public static void triggerOpeningTicket(LocalPlayer player) {
        Minecraft client = Minecraft.getInstance();
        syncContext(client);
        if (level == null || phase != GameStatus.ACTIVE) {
            return;
        }
        SRERole actualRole = SREGameWorldComponent.KEY.get(level).getRole(player);
        if (actualRole == null) {
            return;
        }
        var displayId = RoleTransitionRules.captureOldDisplayRole(player, actualRole);
        if (ModRoles.BANYANZHE_ID.equals(displayId)) {
            displayId = TMMRoles.CIVILIAN.identifier();
        }
        SRERole displayRole = TMMRoles.getRole(displayId);
        if (displayRole == null) {
            return;
        }
        clear();
        expectedRole = actualRole.identifier();
        startOpeningTicket(client, RoleTransitionRules.openingTicket(displayId), displayRole, Util.getMillis());
    }

    private static void startOpeningTicket(Minecraft client, RoleTransitionPayload payload, SRERole role, long now) {
        var palette = RoleTransitionPalette.of(RoleTransitionTheme.FACTION, role, 0);
        startTicket(client, payload, role, role, RoleTransitionTheme.FACTION, palette, now);
        skillPreview = expectedRole == null || !expectedRole.equals(role.identifier());
    }

    static void looseEndIdentity(Minecraft client, SRERole role, long now, boolean preview) {
        syncContext(client);
        clear();
        var id = role.identifier();
        var theme = RoleTransitionTheme.CORRUPTION;
        var palette = RoleTransitionPalette.of(theme, role, 0);
        var payload = new RoleTransitionPayload(id, id, id, theme.id(), RoleTransitionTier.NORMAL.id(),
                true, 0, true, false, false, preview);
        animation = new RoleTransitionAnimation(payload, role, role, theme, palette, client.font, now + 1000, false);
        banner = new RoleTransitionBanner(role, client.font, palette, now + 850, false);
        looseEndIdentity = true;
        skillPreview = preview;
        if (!preview) {
            expectedRole = id;
            clearLegacyWelcome();
        }
        OptimizedTextRenderer.INSTANCE.markTickDirty();
    }

    static void clearLooseEndIdentity() {
        if (looseEndIdentity) {
            clear();
        }
    }

    public static void clearExternal() {
        clear();
    }

    static boolean hasLooseEndIdentity() {
        return looseEndIdentity;
    }

    private static void update(Minecraft client) {
        syncContext(client);
        if (animation == null && banner == null && openingDemo == null && welcomeRole == null) {
            return;
        }
        if (expectedRole != null && client.player != null && level != null) {
            var actual = SREGameWorldComponent.KEY.get(level).getRole(client.player);
            if (actual == null || !actual.identifier().equals(expectedRole)) {
                clear();
                return;
            }
        }
        long now = Util.getMillis();
        if (banner != null && banner.finished(now)) {
            banner = null;
            looseEndIdentity = false;
        }
        if (openingDemo != null && now >= demoHandoff) {
            var payload = openingDemo;
            openingDemo = null;
            var role = TMMRoles.getRole(payload.newRoleId());
            if (role != null) {
                startOpeningTicket(client, payload, role, now);
            }
        }
        var current = current();
        if (current != null) {
            current.updateSound(client);
        }
        if (now >= welcomeUntil) {
            welcomeRole = null;
        }
    }

    private static void syncContext(Minecraft client) {
        GameStatus status = client.level == null ? GameStatus.INACTIVE
                : SREGameWorldComponent.KEY.get(client.level).getGameStatus();
        if (level != client.level || status != phase && (status == GameStatus.STARTING
                || status == GameStatus.ACTIVE || phase == GameStatus.ACTIVE)) {
            clear();
        }
        level = client.level;
        phase = status;
    }

    private static void clearLegacyWelcome() {
        if (RoundTextRenderer.isWelcomeActive() && !RoundTextRenderer.isOpeningWelcomeActive()) {
            RoundTextRenderer.clearWelcome();
        }
    }

    private static boolean openingSuppressesBanner() {
        return OpeningPresentationCoordinator.shouldWaitForWelcome()
                || OpeningPresentationCoordinator.shouldSuppressGameplayHud()
                || RoundTextRenderer.isOpeningWelcomeActive();
    }

    private static void clear() {
        if (animation != null) {
            animation = null;
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        }
        banner = null;
        renderTicket = false;
        looseEndIdentity = false;
        skillPreview = false;
        expectedRole = null;
        welcomeRole = null;
        welcomeUntil = 0;
        openingDemo = null;
    }

    @Nullable
    private static RoleTransitionAnimation current() {
        if (animation == null) {
            return null;
        }
        if (animation.elapsed() >= animation.duration()) {
            animation = null;
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        }
        return level == Minecraft.getInstance().level && animation != null && animation.elapsed() >= 0 ? animation : null;
    }

    public static boolean isControllingMoodFlag() {
        return renderTicket && current() != null || LooseEndCinematicClient.isHoldingMoodDock();
    }

    public static boolean isAnimatingMoodTasks() {
        var current = current();
        return renderTicket && current != null && !current.quick();
    }

    public static float getMoodTaskAlphaMultiplier() {
        var current = current();
        return current == null ? 1F : current.moodTaskAlpha();
    }

    @Nullable
    public static SRERole getSkillRole() {
        var current = current();
        return current == null ? null : current.newRole();
    }

    public static boolean isSkillPreview() {
        return skillPreview;
    }

    public static float getSkillCardOffsetX(int cardIndex) {
        return 18F * (1F - RoleTransitionAnimation.easeOut(skillProgress(cardIndex)));
    }

    public static float getSkillCardAlphaMultiplier(int cardIndex) {
        return RoleTransitionAnimation.smooth(skillProgress(cardIndex));
    }

    public static float getSkillCardAccentAlpha(int cardIndex) {
        var current = current();
        if (current == null) {
            return 0F;
        }
        int start = skillStart(current, cardIndex);
        long age = current.elapsed() - start;
        int duration = Math.min(SKILL_HIGHLIGHT_MS, current.skillEnd() - start);
        return RoleTransitionAnimation.smooth(age / 95F)
                * (1F - RoleTransitionAnimation.smooth(age / (float) duration));
    }

    public static int getSkillCardAccentColor() {
        var current = current();
        return current == null ? 0 : current.palette().accent();
    }

    private static float skillProgress(int index) {
        var current = current();
        if (current == null) {
            return 1F;
        }
        int start = skillStart(current, index);
        return (current.elapsed() - start) / (float) Math.min(300, current.skillEnd() - start);
    }

    private static int skillStart(RoleTransitionAnimation current, int index) {
        return Math.min(current.skillStart() + index * SKILL_STAGGER_MS, current.skillEnd() - 120);
    }

    public static boolean shouldSuppressWelcome(ResourceLocation role) {
        syncContext(Minecraft.getInstance());
        return phase == GameStatus.ACTIVE && role.equals(welcomeRole) && Util.getMillis() < welcomeUntil;
    }
}
