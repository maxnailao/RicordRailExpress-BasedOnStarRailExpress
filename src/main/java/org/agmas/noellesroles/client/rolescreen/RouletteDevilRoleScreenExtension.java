package org.agmas.noellesroles.client.rolescreen;

import java.awt.Point;
import java.util.List;
import java.util.UUID;

import org.agmas.noellesroles.client.RouletteDevilClient;
import org.agmas.noellesroles.packet.RouletteDevilC2SPacket;
import org.agmas.noellesroles.role.ModRoles;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.PlayerPaginationHelper;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.client.gui.components.EditBox;
import io.wifi.starrailexpress.util.SREPlayerUtils;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/** 低理智和成熟种子可挑战；尚在生长的种子也显示，但不能绕过服务端条件。 */
public final class RouletteDevilRoleScreenExtension {
    private static final String KEY = "hud.noellesroles.roulette_devil.";
    private static final PlayerPaginationHelper.PaginationTextProvider TEXT_PROVIDER =
            new PlayerPaginationHelper.PaginationTextProvider() {
                public String getPageTranslationKey() { return "hud.pagination.page"; }
                public String getPrevTranslationKey() { return "hud.pagination.prev"; }
                public String getNextTranslationKey() { return "hud.pagination.next"; }
            };

    private final LimitedInventoryScreen screen;
    private final RoleScreenHelper<PlayerInfo> helper;
    private long lastRefresh = Long.MIN_VALUE;
    private List<PlayerInfo> displayedTargets = List.of();
    private EditBox search;

    public RouletteDevilRoleScreenExtension(LimitedInventoryScreen screen) {
        this.screen = screen;
        helper = new RoleScreenHelper<>(screen.player, ModRoles.ROULETTE_DEVIL,
                (x, y, target, index) -> screen.addRoleWidget(new TargetHead(screen, x, y, target)),
                TEXT_PROVIDER, this::drawHint, () -> displayedTargets);
    }

    public void init() {
        Component prompt = Component.translatable("hud.pagination.search");
        search = new EditBox(Minecraft.getInstance().font, screen.width / 2 - 55,
                (screen.height - 32) / 2 + 57, 110, 16, prompt);
        search.setHint(prompt);
        search.setMaxLength(32);
        displayedTargets = getTargets();
        helper.onInit((PlayerPaginationHelper.ScreenWithChildren) screen);
        screen.addRoleWidget(search);
        search.setResponder(value -> refreshTargets(false));
    }

    private List<PlayerInfo> getTargets() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.getConnection() == null
                || SREClient.gameComponent == null) return List.of();
        String query = search.getValue().strip().toLowerCase(Locale.ROOT);
        return client.getConnection().getOnlinePlayers().stream().filter(info -> {
            UUID id = info.getProfile().getId();
            return !id.equals(client.player.getUUID())
                    && SREPlayerUtils.isPlayerAlive(client.level, id)
                    && (RouletteDevilClient.isLowSan(id) || RouletteDevilClient.isSeeded(id)
                            || RouletteDevilClient.isMature(id))
                    && info.getProfile().getName().toLowerCase(Locale.ROOT).contains(query);
        }).sorted(Comparator.comparing(info -> info.getProfile().getName(), String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public void tick() {
        long now = screen.player.level().getGameTime();
        if (now != lastRefresh) {
            lastRefresh = now;
            refreshTargets(true);
        }
    }

    private void refreshTargets(boolean keepPage) {
        List<PlayerInfo> targets = getTargets();
        if (targets.equals(displayedTargets)) return;
        displayedTargets = targets;
        var pagination = helper.getPaginationHelper();
        pagination.setPlayerEntries(targets, keepPage);
        pagination.refreshPage(screen);
    }

    public void render(GuiGraphics graphics) {
        helper.onRender(graphics, (PlayerPaginationHelper.ScreenWithChildren) screen);
    }

    private void drawHint(GuiGraphics graphics, Point center) {
        var client = Minecraft.getInstance();
        var font = client.font;
        var state = RouletteDevilClient.state();
        int line = font.lineHeight + 2;
        // 头像行在 center.y + 80、高 16；胜利目标放在列表下方，避免与 center.y + 8~24 的快捷栏重叠。
        int goalY = center.y + 100;
        graphics.drawCenteredString(font, Component.translatable(KEY + "progress", state.wins(), state.required(),
                state.lives()), center.x, goalY, 0xFFD1B1ED);
        graphics.drawCenteredString(font, Component.translatable(KEY + "seeds", state.seeded().size(),
                state.mature().size()), center.x, goalY + line, 0xFFB2A5BD);
        Component selection = Component.translatable(KEY + (state.duelOpponent() != null ? "dueling" : "select"));
        graphics.drawCenteredString(font, selection, center.x, goalY + line * 2, 0xFFDDCCEE);
    }

    private static Component seedStatus(UUID target) {
        String stage = RouletteDevilClient.isMature(target) ? "mature"
                : RouletteDevilClient.isSeeded(target) ? "growing" : "none";
        return Component.translatable(KEY + "seed." + stage);
    }

    private static final class TargetHead extends Button {
        private final PlayerInfo target;

        private TargetHead(LimitedInventoryScreen screen, int x, int y, PlayerInfo target) {
            super(x, y, 16, 16, Component.literal(target.getProfile().getName()), button -> {
                UUID id = target.getProfile().getId();
                if (RouletteDevilClient.canChallenge(id)) {
                    // 只有挑战请求；绝不在本地种植、扣命、传送或开局。
                    ClientPlayNetworking.send(new RouletteDevilC2SPacket(1, id));
                    screen.onClose();
                }
            }, DEFAULT_NARRATION);
            this.target = target;
            active = RouletteDevilClient.canChallenge(target.getProfile().getId());
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            UUID id = target.getProfile().getId();
            active = RouletteDevilClient.canChallenge(id);
            super.renderWidget(graphics, mouseX, mouseY, delta);
            int color = RouletteDevilClient.isMature(id) ? 0xFFB477EE
                    : RouletteDevilClient.isLowSan(id) ? 0xFF3388FF : 0xFF766680;
            graphics.fill(getX() - 2, getY() - 2, getX() + 18, getY() + 18, 0xE0100A18);
            graphics.renderOutline(getX() - 2, getY() - 2, 20, 20, isHoveredOrFocused() ? 0xFFEEE0FF : color);
            PlayerFaceRenderer.draw(graphics, target.getSkin().texture(), getX(), getY(), 16);
            // 小点表示种子阶段；未种植不显示，成熟为亮紫，生长为灰紫。
            if (RouletteDevilClient.isSeeded(id) || RouletteDevilClient.isMature(id)) {
                graphics.fill(getX() + 12, getY() + 12, getX() + 17, getY() + 17,
                        RouletteDevilClient.isMature(id) ? 0xFFCC88FF : 0xFF766680);
            }
            if (!active) graphics.fill(getX(), getY(), getX() + 16, getY() + 16, 0x88000000);
            if (isHoveredOrFocused()) {
                var lines = new java.util.ArrayList<Component>();
                lines.add(getMessage());
                lines.add(seedStatus(id));
                lines.add(Component.translatable(KEY + (RouletteDevilClient.isLowSan(id) ? "low_san" : "not_low_san")));
                int cooldown = RouletteDevilClient.cooldownSeconds(id);
                if (cooldown > 0) lines.add(Component.translatable(KEY + "cooldown", cooldown));
                lines.add(Component.translatable(KEY + (active ? "challenge" : "unavailable")));
                graphics.renderComponentTooltip(Minecraft.getInstance().font, lines, mouseX, mouseY);
            }
        }

        @Override
        public void renderString(GuiGraphics graphics, Font font, int color) {
            // 头像替代文字；玩家名仍用于悬浮提示、搜索和无障碍旁白。
        }
    }
}
