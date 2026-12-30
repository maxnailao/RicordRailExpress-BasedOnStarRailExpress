package org.agmas.noellesroles.mixin.game;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ServerItemCooldowns;
import org.agmas.noellesroles.game.apocalypse.SeventhSealManager;
import org.agmas.noellesroles.utils.RoleUtils;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

import java.util.OptionalInt;

@Mixin(value = ServerLevel.class, priority = 900)
abstract class SeventhWorldMixin {
    // 只停当前对局世界，服务器网络、语音和 END_SERVER_TICK 仍正常运行。
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void seventh$pause(CallbackInfo ci) {
        if (SeventhSealManager.frozen((ServerLevel)(Object)this)) ci.cancel();
    }
}

@Mixin(ServerPlayer.class)
abstract class SeventhPlayerMixin {
    @Inject(method = "doTick", at = @At("HEAD"), cancellable = true)
    private void seventh$pause(CallbackInfo ci) {
        if (SeventhSealManager.frozen(((ServerPlayer)(Object)this).level())) ci.cancel();
    }
}

@Mixin(value = ServerGamePacketListenerImpl.class, priority = 1100)
abstract class SeventhInputMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void seventh$look(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (!SeventhSealManager.frozen(player.level())) return;
        ci.cancel();
        if (!packet.hasRotation()) return;
        float yaw = packet.getYRot(player.getYRot()), pitch = packet.getXRot(player.getXRot());
        if (Float.isFinite(yaw) && Float.isFinite(pitch)) player.getServer().execute(() -> {
            if (SeventhSealManager.frozen(player.level())) {
                player.setYRot(yaw);
                player.setXRot(Math.clamp(pitch, -90, 90));
            }
        });
    }

    @Inject(method = {"handlePlayerAction", "handleUseItem", "handleUseItemOn", "handleInteract",
            "handleAnimate", "handleContainerClick", "handleMoveVehicle", "handlePlayerInput",
            "handleSetCarriedItem", "handlePlayerCommand"}, at = @At("HEAD"), cancellable = true)
    private void seventh$block(CallbackInfo ci) {
        if (SeventhSealManager.frozen(player.level())) ci.cancel();
    }
}

@Mixin(value = GameUtils.class, remap = false, priority = 1200)
abstract class SeventhResultMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;Z)V",
            at = @At("HEAD"), cancellable = true)
    private static void seventh$protect(Player p, boolean body, Player killer, ResourceLocation reason, boolean force, CallbackInfo ci) {
        if (p != null && SeventhSealManager.frozen(p.level()) && !SeventhSealManager.isAshDeath(reason)) ci.cancel();
    }

    // 个别职业在 AllowPlayerWin 之后还会覆写结果。
    @Inject(method = "isPlayerWinning", at = @At("RETURN"), cancellable = true)
    private static void seventh$win(ServerLevel level, ServerPlayer p, SREGameRoundEndComponent result,
            SREGameWorldComponent game, boolean solo, CallbackInfoReturnable<Boolean> cir) {
        if (result.getWinStatus() == GameUtils.WinStatus.CUSTOM && SeventhSealManager.DAWN_ID.equals(result.CustomWinnerID)
                && game.getRole(p) != null) cir.setReturnValue(true);
    }
}

@Mixin(value = RoleUtils.class, remap = false)
abstract class SeventhCustomMixin {
    @Inject(method = "customWinnerWin(Lnet/minecraft/server/level/ServerLevel;Lio/wifi/starrailexpress/game/GameUtils$WinStatus;Ljava/lang/String;Ljava/util/OptionalInt;)V",
            at = @At("HEAD"), cancellable = true)
    private static void seventh$intercept(ServerLevel level, GameUtils.WinStatus status, String id, OptionalInt color, CallbackInfo ci) {
        if (!SeventhSealManager.DAWN_ID.equals(id) && SeventhSealManager.intercept(level, status)) ci.cancel();
    }
}

@Mixin(value = GameMode.class, remap = false)
abstract class SeventhExecutionMixin {
    @Redirect(method = "killPlayer", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/api/SRERole;allowDeath(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;Z)Z"))
    private boolean seventh$SRERoleallowDeath(SRERole hook, Player p, Player killer, ResourceLocation reason, boolean body) {
        return SeventhSealManager.isAshDeath(reason) || CharaMeta.isGenocideOverwrite(killer, p, reason)
                || hook.allowDeath(p, killer, reason, body);
    }

    @Redirect(method = "killPlayer", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/api/SRERole;afterShieldAllowDeath(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;Z)Z"))
    private boolean seventh$SRERoleafterShieldAllowDeath(SRERole hook, Player p, Player killer, ResourceLocation reason, boolean body) {
        return SeventhSealManager.isAshDeath(reason) || CharaMeta.isGenocideOverwrite(killer, p, reason)
                || hook.afterShieldAllowDeath(p, killer, reason, body);
    }

    @Redirect(method = "killPlayer", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/event/AllowPlayerDeath;allowDeath(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;)Z"))
    private boolean seventh$AllowPlayerDeathallowDeath(AllowPlayerDeath hook, Player p, ResourceLocation reason,
            Player victim, boolean body, Player killer, ResourceLocation cause, boolean force) {
        return SeventhSealManager.isAshDeath(reason) || CharaMeta.isGenocideOverwrite(killer, p, reason)
                || hook.allowDeath(p, reason);
    }

    @Redirect(method = "killPlayer", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/event/AllowPlayerDeathWithKiller;allowDeath(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;)Z"))
    private boolean seventh$AllowPlayerDeathWithKillerallowDeath(AllowPlayerDeathWithKiller hook, Player p, Player killer, ResourceLocation reason) {
        if (CharaMeta.isGenocideOverwrite(killer, p, reason))
            return !CharaMeta.dodge(p, killer, !CharaRole.isRiposteImpact(killer, p))
                    && CharaRole.critBreak(p, killer, reason);
        return SeventhSealManager.isAshDeath(reason) || hook.allowDeath(p, killer, reason);
    }

    @Redirect(method = "killPlayer", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/event/AfterShieldAllowPlayerDeath;allowDeath(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;)Z"))
    private boolean seventh$AfterShieldAllowPlayerDeathallowDeath(AfterShieldAllowPlayerDeath hook, Player p, ResourceLocation reason,
            Player victim, boolean body, Player killer, ResourceLocation cause, boolean force) {
        return SeventhSealManager.isAshDeath(reason) || CharaMeta.isGenocideOverwrite(killer, p, reason)
                || hook.allowDeath(p, reason);
    }

    @Redirect(method = "killPlayer", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/event/AfterShieldAllowPlayerDeathWithKiller;allowDeath(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;)Z"))
    private boolean seventh$AfterShieldAllowPlayerDeathWithKillerallowDeath(AfterShieldAllowPlayerDeathWithKiller hook, Player p, Player killer, ResourceLocation reason) {
        if (CharaMeta.isGenocideOverwrite(killer, p, reason)) {
            CharaCrossRole.captureGenocideOverwriteTag((ServerPlayer) p, (ServerPlayer) killer, reason);
            return true;
        }
        return SeventhSealManager.isAshDeath(reason) || hook.allowDeath(p, killer, reason)
                && !CharaCrossRole.captureJudgment(p, killer);
    }

}

@Mixin(ServerItemCooldowns.class)
abstract class SeventhCooldownMixin extends ItemCooldowns {
    @Shadow @Final private ServerPlayer player;

    @Override
    public void tick() {
        super.tick();
        if (SeventhSealManager.cooldownStep(player.level()) == 2) super.tick();
    }
}

@Mixin(value = io.wifi.starrailexpress.game.modes.SREMurderGameMode.class, remap = false)
abstract class SeventhOutcomeMixin {
    // 部分中立职业会在原始判定为 NONE 时返回独立胜利。
    @Inject(method = "allowGameEnd", at = @At("RETURN"), cancellable = true)
    private void seventh$outcome(ServerLevel level, GameUtils.WinStatus proposed, boolean loose,
            SREGameWorldComponent game, CallbackInfoReturnable<GameUtils.WinStatus> cir) {
        if (SeventhSealManager.intercept(level, cir.getReturnValue())) cir.setReturnValue(GameUtils.WinStatus.NONE);
    }
}
