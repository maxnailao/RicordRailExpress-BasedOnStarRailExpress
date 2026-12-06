package org.agmas.noellesroles.client.transition;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.transition.RoleTransitionPayload;
import org.agmas.noellesroles.game.transition.RoleTransitionTheme;
import org.agmas.noellesroles.game.transition.RoleTransitionTier;
import org.jetbrains.annotations.Nullable;

public final class RoleTransitionClient {
    private static final int WELCOME_SUPPRESSION_MS = 2000;
    private static final int SKILL_STAGGER_MS = 55;
    private static final int SKILL_HIGHLIGHT_MS = 450;

    private static ClientLevel level;
    private static boolean wasRunning;
    private static RoleTransitionAnimation animation;
    private static ResourceLocation welcomeRole;
    private static long welcomeUntil;

    private RoleTransitionClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RoleTransitionPayload.ID,
                (payload, context) -> accept(context.client(), payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clear();
            level = null;
            wasRunning = false;
        });
        ClientTickEvents.END_CLIENT_TICK.register(RoleTransitionClient::update);
        HudRenderCallback.EVENT.register((graphics, delta) -> {
            Minecraft client = Minecraft.getInstance();
            update(client);
            var current = current();
            if (current == null || client.player == null || client.options.hideGui) {
                return;
            }

            int x = 5;
            int y = 6;
            if (wasRunning) {
                var config = SREClientConfig.instance();
                x += config.moodLeftOffset;
                y += config.moodTopOffset + Math.round(3F * HudMoodRenderer.moodOffset);
            }
            if (!current.quick()) {
                HudMoodRenderer.renderTransitionTasks(client.player, client.font, graphics);
            }
            current.render(graphics, client.font, x, y);
        });
    }

    private static void accept(Minecraft client, RoleTransitionPayload payload) {
        syncContext(client);
        if (client.player == null || level == null) {
            return;
        }
        SRERole oldRole = TMMRoles.getRole(payload.oldRoleId());
        SRERole displayRole = TMMRoles.getRole(payload.oldDisplayRoleId());
        SRERole newRole = TMMRoles.getRole(payload.newRoleId());
        RoleTransitionTheme theme = RoleTransitionTheme.byId(payload.themeId());
        if (newRole == null || theme == null || RoleTransitionTier.byId(payload.tierId()) == null) {
            return;
        }

        long now = Util.getMillis();
        // 替换实例会同时撤销上一段尚未触发的音轨，保留包里的预览时长。
        animation = new RoleTransitionAnimation(payload, displayRole != null ? displayRole : oldRole,
                newRole, RoleTransitionPalette.of(theme, payload.accentColorOverride()), now);
        if (wasRunning) {
            welcomeRole = payload.newRoleId();
            welcomeUntil = now + WELCOME_SUPPRESSION_MS;
        }
        OptimizedTextRenderer.INSTANCE.markTickDirty();
        animation.updateSound(client);
    }

    private static void update(Minecraft client) {
        syncContext(client);
        var current = current();
        if (current != null) {
            current.updateSound(client);
        }
    }

    private static void syncContext(Minecraft client) {
        boolean running = client.level != null && SREGameWorldComponent.KEY.get(client.level).isRunning();
        if (level != client.level || (wasRunning && !running)) {
            clear();
        }
        level = client.level;
        wasRunning = running;
    }

    private static void clear() {
        if (animation != null) {
            animation = null;
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        }
        welcomeRole = null;
        welcomeUntil = 0;
    }

    @Nullable
    private static RoleTransitionAnimation current() {
        if (animation != null && animation.elapsed() >= animation.duration()) {
            animation = null;
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        }
        return level == Minecraft.getInstance().level ? animation : null;
    }

    public static boolean isControllingMoodFlag() {
        return current() != null;
    }

    public static boolean isAnimatingMoodTasks() {
        var current = current();
        return current != null && !current.quick();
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
        return wasRunning && role.equals(welcomeRole) && Util.getMillis() < welcomeUntil
                && !OpeningPresentationCoordinator.shouldWaitForWelcome()
                && !OpeningPresentationCoordinator.shouldSuppressGameplayHud();
    }
}
