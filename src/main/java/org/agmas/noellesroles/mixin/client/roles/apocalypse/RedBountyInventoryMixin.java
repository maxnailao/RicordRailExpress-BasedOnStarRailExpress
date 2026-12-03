package org.agmas.noellesroles.mixin.client.roles.apocalypse;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import org.agmas.noellesroles.client.PlayerPaginationHelper;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.game.apocalypse.client.RedBountyTargetButton;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Comparator;
import java.util.List;

@Mixin(LimitedInventoryScreen.class)
public abstract class RedBountyInventoryMixin extends LimitedHandledScreen<InventoryMenu>
        implements PlayerPaginationHelper.ScreenWithChildren {
    @Shadow @Final public LocalPlayer player;

    @Unique
    private RoleScreenHelper<PlayerInfo> apocalypse$bounty;

    @Unique
    private List<PlayerInfo> apocalypse$shownTargets = List.of();

    @Unique
    private int apocalypse$lastTargetRefresh;

    protected RedBountyInventoryMixin(InventoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void apocalypse$initBounty(CallbackInfo ci) {
        if (apocalypse$bounty != null) {
            apocalypse$bounty.getPaginationHelper().clearManagedWidgets(this);
            apocalypse$bounty = null;
        }
        apocalypse$openBounty();
    }

    @Unique
    private void apocalypse$openBounty() {
        if (!apocalypse$canMark()) {
            return;
        }
        apocalypse$shownTargets = apocalypse$targets();
        apocalypse$lastTargetRefresh = player.tickCount;
        apocalypse$bounty = new RoleScreenHelper<>(player, ModRoles.RED_KNIGHT, (x, y, target, index) -> {
            Button button = new RedBountyTargetButton(x, y, target);
            addDrawableChild(button);
            return button;
        }, new PlayerPaginationHelper.PaginationTextProvider() {
            @Override
            public String getPageTranslationKey() {
                return "apocalypse.bounty.page";
            }

            @Override
            public String getPrevTranslationKey() {
                return "hud.pagination.prev";
            }

            @Override
            public String getNextTranslationKey() {
                return "hud.pagination.next";
            }
        }, (graphics, center) -> {
            if (minecraft != null && !apocalypse$shownTargets.isEmpty()) {
                graphics.drawCenteredString(minecraft.font, RedBountyTargetButton.statusText(), center.x,
                        center.y + 58, RedBountyTargetButton.hasFunds() ? SRETheme.RED : SRETheme.BODY);
            }
        }, () -> apocalypse$shownTargets);
        apocalypse$bounty.onInit(this);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void apocalypse$renderBounty(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (apocalypse$bounty == null) {
            apocalypse$openBounty();
        }
        if (apocalypse$bounty == null) {
            return;
        }
        if (!apocalypse$canMark()) {
            apocalypse$bounty.getPaginationHelper().clearManagedWidgets(this);
            apocalypse$bounty = null;
            return;
        }
        if (apocalypse$lastTargetRefresh != player.tickCount) {
            apocalypse$lastTargetRefresh = player.tickCount;
            List<PlayerInfo> targets = apocalypse$targets();
            if (!targets.equals(apocalypse$shownTargets)) {
                apocalypse$shownTargets = targets;
                var pagination = apocalypse$bounty.getPaginationHelper();
                pagination.setPlayerEntries(targets, true);
                pagination.refreshPage(this);
            }
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void apocalypse$drawBountyStatus(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (apocalypse$bounty != null) apocalypse$bounty.onRender(graphics, this);
    }

    @Unique
    private boolean apocalypse$canMark() {
        return SREClient.gameComponent != null && SREClient.gameComponent.isRunning()
                && SREClient.isPlayerAliveAndInSurvival() && SREClient.gameComponent.isRole(player, ModRoles.RED_KNIGHT);
    }

    @Unique
    private List<PlayerInfo> apocalypse$targets() {
        return player.connection.getOnlinePlayers().stream()
                .filter(target -> !target.getProfile().getId().equals(player.getUUID()))
                .filter(target -> target.getGameMode().isSurvival())
                .sorted(Comparator.comparing(target -> target.getProfile().getName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    public void addDrawableChild(Button button) {
        super.addRenderableWidget(button);
    }

    @Override
    public void removeDrawableChild(Button button) {
        super.removeWidget(button);
    }

    @Override
    public void clearChildren() {
        super.clearWidgets();
    }
}
