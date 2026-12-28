package io.wifi.starrailexpress.client.gui.screen.gamemode.custom_role;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.gamemode.CustomRoleGameModeTeamsPlayerComponent;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.content.vote.client.VoteFlowFrame;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.widget.SelectedRoleIntroTextWidget;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.GamblerSelectRoleC2SPacket;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * <b>自选职业模式剧场选角屏（月夜列车 · Art-Deco 曜石黄铜 V2）</b>。
 *
 * <p>
 * 完整保留原拼音/模糊搜索、翻页、键盘方向键导航、{@code SAFE_TIME} 有效期检查与发包协议，
 * 将旧版紫蓝方块首字母卡片全面升级为 2× 燕尾丝绒专属旗帜卡、复古怀表倒计时与午夜车站剧场底幕。
 * </p>
 */
public class CustomRoleSelectScreen extends Screen {
    private static final int MARGIN_BOTTOM_Y = 30;

    private final CustomRoleGameModeTeamsPlayerComponent component;
    private final List<SRERole> availableRoles = new ArrayList<>();
    private final List<RoleCardWidget> roleCardWidgets = new ArrayList<>();

    private SRERole selectedRole;
    private EditBox searchWidget;
    private String searchContent;
    private int cardsPerRow = 5;
    private int rowsPerPage = 1;
    private int cardsPerPage = 5;
    private int totalPages;
    private int cardWidth = 104;
    private int cardHeight = 132;
    private int cardSpacingX = 14;
    private int cardSpacingY = 14;
    private int currentRolePage;
    private int maxSafeSecondsSeen = 30;

    private Button prevPageButton;
    private Button nextPageButton;
    private SelectedRoleIntroTextWidget selectedRoleIntroWidget;

    public CustomRoleSelectScreen(Player player) {
        super(Component.translatable("gui.sre.gamemode.custom.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        this.component = CustomRoleGameModeTeamsPlayerComponent.KEY.get(player);
        for (ResourceLocation roleId : component.getAvailableRoles()) {
            SRERole role = TMMRoles.ROLES.get(roleId);
            if (role != null) {
                availableRoles.add(role);
            }
        }
    }

    private void onRoleSearch(String text) {
        searchContent = (text == null || text.isEmpty()) ? null : text;
        currentRolePage = 0;
        totalPages = 0;
        refreshRoleSelection();
    }

    private void initRoleSelection() {
        if (availableRoles.isEmpty()) {
            onClose();
            return;
        }
        if (selectedRoleIntroWidget != null) {
            this.removeWidget(selectedRoleIntroWidget);
            selectedRoleIntroWidget = null;
        }

        List<SRERole> filteredRoles = new ArrayList<>();
        for (SRERole role : availableRoles) {
            String roleName = RoleUtils.getRoleName(role).getString();
            if (searchContent == null
                    || roleName.toLowerCase().contains(searchContent.toLowerCase())
                    || role.identifier().toString().contains(searchContent.toLowerCase())
                    || PinYinUtils.contains(searchContent, roleName)) {
                filteredRoles.add(role);
            }
        }

        boolean isSmallUI = this.height <= 360 || this.width <= 540;
        cardsPerRow = 5;
        rowsPerPage = 1;
        cardsPerPage = cardsPerRow * rowsPerPage;
        int availW = Math.max(200, this.width - 24);
        cardSpacingX = isSmallUI ? 6 : 14;
        cardSpacingY = 14;
        int maxCardW = (availW - (cardsPerRow - 1) * cardSpacingX) / cardsPerRow;
        cardWidth = Mth.clamp(maxCardW, 48, isSmallUI ? 76 : 108);
        cardHeight = isSmallUI ? Mth.clamp(this.height - 140, 74, 96) : 134;

        totalPages = (int) Math.ceil(filteredRoles.size() / (double) cardsPerPage);
        currentRolePage = totalPages > 0 ? Mth.clamp(currentRolePage, 0, totalPages - 1) : 0;

        int startIndex = currentRolePage * cardsPerPage;
        int endIndex = Math.min(startIndex + cardsPerPage, filteredRoles.size());

        int countOnPage = Math.max(1, endIndex - startIndex);
        int totalCardsWidth = countOnPage * cardWidth + (countOnPage - 1) * cardSpacingX;
        int totalCardsHeight = rowsPerPage * cardHeight;
        int startX = (width - totalCardsWidth) / 2;
        int startY = (height - totalCardsHeight) / 2 + (isSmallUI ? 4 : 8);

        for (RoleCardWidget widget : roleCardWidgets) {
            this.removeWidget(widget);
        }
        roleCardWidgets.clear();

        for (int i = startIndex; i < endIndex; i++) {
            SRERole role = filteredRoles.get(i);
            int indexOnPage = i - startIndex;
            int col = indexOnPage % cardsPerRow;
            int row = indexOnPage / cardsPerRow;
            int x = startX + col * (cardWidth + cardSpacingX);
            int y = startY + row * (cardHeight + cardSpacingY);
            float fanPos = indexOnPage - (countOnPage - 1) * 0.5F;
            RoleCardWidget card = new RoleCardWidget(x, y, cardWidth, cardHeight, role, fanPos, indexOnPage);
            roleCardWidgets.add(card);
            addRenderableWidget(card);
        }

        int buttonWidth = 86;
        int buttonHeight = 22;
        int buttonY = startY + totalCardsHeight + (isSmallUI ? 10 : 18);

        if (prevPageButton != null) {
            this.removeWidget(prevPageButton);
        }
        if (nextPageButton != null) {
            this.removeWidget(nextPageButton);
        }

        prevPageButton = Button.builder(
                        Component.translatable("screen.noellesroles.gambler.prev_page"),
                        button -> {
                            if (currentRolePage > 0) {
                                currentRolePage--;
                                refreshRoleSelection();
                            }
                        })
                .bounds(width / 2 - buttonWidth - 28, buttonY, buttonWidth, buttonHeight)
                .build();
        prevPageButton.active = currentRolePage > 0;
        addRenderableWidget(prevPageButton);

        nextPageButton = Button.builder(
                        Component.translatable("screen.noellesroles.gambler.next_page"),
                        button -> {
                            if (currentRolePage < totalPages - 1) {
                                currentRolePage++;
                                refreshRoleSelection();
                            }
                        })
                .bounds(width / 2 + 28, buttonY, buttonWidth, buttonHeight)
                .build();
        nextPageButton.active = currentRolePage < totalPages - 1;
        addRenderableWidget(nextPageButton);

        selectedRoleIntroWidget = createRoleIntroWidget(isSmallUI);
        addRenderableWidget(selectedRoleIntroWidget);

        int searchWidth = Mth.clamp(width - 120, 180, 360);
        int searchX = (width - searchWidth) / 2;
        int searchY = startY - (isSmallUI ? 32 : 40);
        if (searchWidget == null) {
            searchWidget = new EditBox(font, searchX, searchY, searchWidth, 20, Component.nullToEmpty(""));
            searchWidget.setHint(Component.translatable("screen.noellesroles.search.placeholder")
                    .withStyle(ChatFormatting.GRAY));
            searchWidget.setEditable(true);
            searchWidget.setResponder(this::onRoleSearch);
            addRenderableWidget(searchWidget);
        } else {
            searchWidget.setPosition(searchX, searchY);
            searchWidget.setWidth(searchWidth);
            this.removeWidget(searchWidget);
            this.addRenderableWidget(searchWidget);
        }

        if (filteredRoles.isEmpty() && searchContent != null && !searchContent.isEmpty()) {
            searchWidget.setTextColor(SRETheme.RED);
        } else {
            searchWidget.setTextColor(SRETheme.IVORY);
        }
    }

    private void refreshRoleSelection() {
        roleCardWidgets.forEach(this::removeWidget);
        if (prevPageButton != null) removeWidget(prevPageButton);
        if (nextPageButton != null) removeWidget(nextPageButton);
        roleCardWidgets.clear();
        initRoleSelection();
    }

    public void onRoleSelected(SRERole role) {
        if (minecraft == null || minecraft.player == null || role == null) {
            return;
        }
        this.selectedRole = role;
        CharaUiMeta.onCustomRolePick(role);
        ClientPlayNetworking.send(new GamblerSelectRoleC2SPacket(this.selectedRole.identifier()));
        onClose();
    }

    @Override
    protected void init() {
        super.init();
        initRoleSelection();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private SelectedRoleIntroTextWidget createRoleIntroWidget(boolean isSmallUI) {
        var widget = new SelectedRoleIntroTextWidget(Component.nullToEmpty(""), font);
        if (selectedRole != null) {
            MutableComponent selectedText = Component.translatable("gui.noellesroles.gambler.selected",
                            RoleUtils.getRoleName(selectedRole).withColor(selectedRole.getColor()))
                    .withStyle(ChatFormatting.GREEN);
            MutableComponent introTip = Component.translatable("gui.noellesroles.gambler.selected.intro")
                    .withStyle(ChatFormatting.GRAY);
            int widgetWidth;
            if (!isSmallUI) {
                selectedText = selectedText.append("\n");
                widgetWidth = Math.max(font.width(selectedText), font.width(introTip));
            } else {
                selectedText = selectedText.append(" ");
                widgetWidth = font.width(selectedText) + font.width(introTip) + 8;
            }
            selectedText = selectedText.append(introTip);

            MutableComponent roleDescription = Component
                    .translatable("screen.noellesroles.gambler.selected_desc",
                            RoleUtils.getRoleName(selectedRole).withColor(selectedRole.getColor()),
                            RoleUtils.getRoleDescription(selectedRole).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.GOLD);
            widget.setTooltip(Tooltip.create(roleDescription));
            widget.setMessage(selectedText);
            widget.setCentered(true);
            widget.setHeight(font.lineHeight * 2);
            widget.setWidth(Math.max(200, widgetWidth));
            widget.setX(width / 2 - widget.getWidth() / 2);
            widget.setY(height - font.lineHeight - MARGIN_BOTTOM_Y - widget.getHeight() - 6);
        }
        return widget;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        drawBackdrop(guiGraphics, mouseX, mouseY, partialTick);

        if (minecraft == null || minecraft.player == null || !minecraft.player.hasEffect(ModEffects.SAFE_TIME)) {
            onClose();
            return;
        }
        int safeSeconds = Math.max(0, minecraft.player.getEffect(ModEffects.SAFE_TIME).getDuration() / 20);
        if (safeSeconds > maxSafeSecondsSeen) {
            maxSafeSecondsSeen = safeSeconds;
        }

        // 顶部高清剧场大字 + 黄铜分割线 + 右上角复古走针怀表
        CinemaUiBridge.drawHeadline(guiGraphics, this.title.getString(), width / 2, 11, 17, width - 120, SRETheme.GILT, false);
        CinemaUiBridge.drawDivider(guiGraphics, width / 2, 39, Math.min(320, width - 140), 0.85F);

        Component subtitle = Component.translatable("gui.sre.gamemode.custom.subtitle", safeSeconds);
        guiGraphics.drawCenteredString(font, subtitle, width / 2, 46, SRETheme.BODY);

        UiSurface.drawPocketWatch(guiGraphics, font, width - 34.0F, 34.0F, 42,
                safeSeconds, Math.max(maxSafeSecondsSeen, Math.max(15, safeSeconds)), 1.0F);

        super.render(guiGraphics, mouseX, mouseY, partialTick);

        if (totalPages > 0 && prevPageButton != null) {
            Component pageInfo = Component.translatable("screen.noellesroles.gambler.page_info",
                    currentRolePage + 1, totalPages);
            guiGraphics.drawCenteredString(font, pageInfo, width / 2, prevPageButton.getY() + 7, SRETheme.GILT);
        }

        Component hint = Component.translatable("screen.noellesroles.gambler.hint");
        guiGraphics.drawCenteredString(font, hint, width / 2, height - 18, SRETheme.MUTED);
    }

    private void drawBackdrop(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        VoteFlowFrame.renderBackground(guiGraphics, width, height);
    }

    /** Art-Deco 曜石黄铜命运塔罗角色选卡（微弧扇形斜置 + 风动 2× 丝绒专属旗帜 + 悬停阵营光晕）。 */
    private class RoleCardWidget extends AbstractWidget {
        private final SRERole role;
        private final float fanPos;
        private final int slotIndex;
        private float hoverAnimation;

        public RoleCardWidget(int x, int y, int width, int height, SRERole role, float fanPos, int slotIndex) {
            super(x, y, width, height, RoleUtils.getRoleName(role));
            this.role = role;
            this.fanPos = fanPos;
            this.slotIndex = slotIndex;
            Component tooltip = Component
                    .translatable("screen.noellesroles.gambler.click_to_select",
                            RoleUtils.getRoleName(role).withColor(role.getColor()),
                            RoleUtils.getRoleDescription(role).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.GOLD);
            this.setTooltip(Tooltip.create(tooltip));
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hovered = isMouseOver(mouseX, mouseY);
            hoverAnimation = Mth.lerp(0.22F, hoverAnimation, hovered ? 1.0F : 0.0F);
            float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;

            int archDrop = Math.round(fanPos * fanPos * 3.2F * (1.0F - hoverAnimation));
            int lift = Math.round(hoverAnimation * 9.0F);
            int rx = getX();
            int ry = getY() + archDrop - lift;
            int rw = getWidth();
            int rh = getHeight();
            boolean isSelected = role.equals(selectedRole);
            int roleCol = role.getColor() != 0 ? (0xFF000000 | role.getColor()) : SRETheme.GOLD;
            float deg = fanPos * 2.4F * (1.0F - hoverAnimation * 0.92F);

            var pose = g.pose();
            pose.pushPose();
            float cx = rx + rw * 0.5F;
            float cy = ry + rh * 0.5F;
            pose.translate(cx, cy, 0.0F);
            if (Math.abs(deg) > 0.02F && CinemaUiBridge.motionEnabled()) {
                pose.mulPose(new org.joml.Quaternionf().rotationZ(deg * Mth.DEG_TO_RAD));
            }
            pose.translate(-cx, -cy, 0.0F);

            if (hoverAnimation > 0.08F || isSelected) {
                CinemaUiBridge.fillRadialGlow(g, cx, cy, rw * 0.78F, rh * 0.68F,
                        SRETheme.withAlpha(roleCol, (isSelected ? 0.34F : 0.28F * hoverAnimation)),
                        roleCol & 0x00FFFFFF, true);
            }

            UiSurface.controlCard(g, rx, ry, rw, rh, hoverAnimation, isSelected, true, roleCol, 0.95F);

            // 顶部极细塔罗角色强调光沿
            g.fillGradient(rx + 3, ry + 2, rx + rw - 3, ry + 4,
                    SRETheme.withAlpha(roleCol, 0.90F), SRETheme.withAlpha(SRETheme.GILT, 0.65F));

            // 风动 2× 清晰像素专属旗帜悬挂于燕尾丝绒黄铜挂旗
            int flagScale = rh >= 110 ? 2 : 1;
            RoleFlagRenderer.drawWavingVelvetPennantFlag(g, RoleFlagRenderer.resolveRoleSprite(role),
                    rx + rw * 0.5F, ry + 9.0F, flagScale, roleCol, 1.0F, false, 0.0F,
                    t, 0.42F + hoverAnimation * 0.40F, slotIndex * 1.25F);

            // 下部职业名称
            String name = MapUiGraphics.clip(font, getMessage().getString(), rw - 10);
            int nameY = ry + rh - (rh >= 110 ? 28 : 20);
            g.drawCenteredString(font, name, rx + rw / 2, nameY, hovered || isSelected ? SRETheme.GILT : SRETheme.IVORY);

            if (isSelected) {
                UiSurface.drawWaxSeal(g, font, rx + rw - 14.0F, ry + 14.0F, 26.0F, "选",
                        UiSurface.SealStyle.GOLD, 1.0F, 1.0F);
            }
            CharaUiMeta.role(g, role, hovered || isSelected, rx, ry, rw, rh);
            pose.popPose();
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            CustomRoleSelectScreen.this.onRoleSelected(role);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            narrationElementOutput.add(NarratedElementType.TITLE, getMessage());
            if (role.equals(selectedRole)) {
                narrationElementOutput.add(NarratedElementType.HINT,
                        Component.translatable("screen.noellesroles.gambler.narration.selected"));
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (this.active && this.visible && this.isValidClickButton(button) && this.clicked(mouseX, mouseY)) {
                this.playDownSound(Minecraft.getInstance().getSoundManager());
                this.onClick(mouseX, mouseY);
                return true;
            }
            return false;
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 265) {
            navigateCards(-cardsPerRow);
            return true;
        } else if (keyCode == 264) {
            navigateCards(cardsPerRow);
            return true;
        } else if (keyCode == 263) {
            navigateCards(-1);
            return true;
        } else if (keyCode == 262) {
            navigateCards(1);
            return true;
        } else if (keyCode == 257 || keyCode == 335) {
            if (selectedRole != null && roleCardWidgets.stream().anyMatch(card -> card.role.equals(selectedRole))) {
                onRoleSelected(selectedRole);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void navigateCards(int delta) {
        if (roleCardWidgets.isEmpty()) {
            return;
        }
        int currentIndex = -1;
        for (int i = 0; i < roleCardWidgets.size(); i++) {
            if (roleCardWidgets.get(i).role.equals(selectedRole)) {
                currentIndex = i;
                break;
            }
        }
        int newIndex = currentIndex + delta;
        if (newIndex < 0) {
            if (prevPageButton != null && prevPageButton.isActive()) {
                prevPageButton.onClick(0, 0);
                newIndex = roleCardWidgets.size() - 1;
            } else {
                newIndex = 0;
            }
        }
        if (newIndex >= roleCardWidgets.size()) {
            if (nextPageButton != null && nextPageButton.isActive()) {
                newIndex = 0;
                nextPageButton.onClick(0, 0);
            } else {
                newIndex = roleCardWidgets.size() - 1;
            }
        }
        if (newIndex >= 0 && newIndex < roleCardWidgets.size()) {
            selectedRole = roleCardWidgets.get(newIndex).role;
        }
    }

    public void updateRoleSelection() {
        availableRoles.clear();
        for (ResourceLocation roleId : component.getAvailableRoles()) {
            SRERole role = TMMRoles.ROLES.get(roleId);
            if (role != null) {
                availableRoles.add(role);
            }
        }
        refreshRoleSelection();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // The backdrop is drawn before the custom content.
    }
}
