package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class FoolTarotVoteScreen extends Screen {
    private final List<org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CandidateEntry> candidates;
    private final int durationSeconds;
    private long openTime;
    private EditBox searchWidget;
    private final List<VoteCandidateButton> candidateButtons = new ArrayList<>();
    private Button prevPageButton;
    private Button nextPageButton;
    private int currentPage = 0;
    private int totalPages = 0;
    private static final int ENTRIES_PER_PAGE = 12;

    public FoolTarotVoteScreen(List<org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CandidateEntry> candidates,
            int durationSeconds) {
        super(Component.translatable("screen.noellesroles.fool.vote.title"));
        this.candidates = List.copyOf(candidates);
        this.durationSeconds = durationSeconds;
    }

    @Override
    protected void init() {
        super.init();
        this.openTime = Util.getMillis();
        this.currentPage = 0;
        initCandidateSelection();
    }

    private void initCandidateSelection() {
        refreshCandidateSelection(null);
    }

    private void onCandidateSearch(String text) {
        this.currentPage = 0;
        refreshCandidateSelection(text);
    }

    private void refreshCandidateSelection(String searchText) {
        for (VoteCandidateButton widget : candidateButtons) {
            this.removeWidget(widget);
        }
        candidateButtons.clear();

        if (prevPageButton != null) this.removeWidget(prevPageButton);
        if (nextPageButton != null) this.removeWidget(nextPageButton);

        List<org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CandidateEntry> filtered = new ArrayList<>();
        String loweredSearch = searchText != null ? searchText.toLowerCase() : null;
        for (org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CandidateEntry candidate : this.candidates) {
            String candidateName = resolvePlayerName(candidate.candidateId()).getString();
            if (loweredSearch == null || loweredSearch.isEmpty()
                    || candidateName.toLowerCase().contains(loweredSearch)
                    || candidate.candidateId().toString().contains(loweredSearch)) {
                filtered.add(candidate);
            }
        }

        int totalCandidates = filtered.size();
        this.totalPages = Math.max(1, (int) Math.ceil(totalCandidates / (double) ENTRIES_PER_PAGE));
        this.currentPage = Math.max(0, Math.min(this.currentPage, this.totalPages - 1));

        int startIndex = this.currentPage * ENTRIES_PER_PAGE;
        int endIndex = Math.min(startIndex + ENTRIES_PER_PAGE, totalCandidates);
        int countOnPage = Math.max(0, endIndex - startIndex);

        int columns = Math.min(4, Math.max(1, countOnPage == 0 ? 4 : countOnPage));
        int rows = Math.max(1, (int) Math.ceil(countOnPage / 4.0));
        int buttonWidth = 150;
        int buttonHeight = 32;
        int spacingX = 10;
        int spacingY = 8;
        int totalWidth = columns * (buttonWidth + spacingX) - spacingX;
        int totalHeight = rows * (buttonHeight + spacingY) - spacingY;
        int startX = (this.width - totalWidth) / 2;
        int startY = this.height / 2 - totalHeight / 2 + 18;

        if (searchWidget == null) {
            searchWidget = new EditBox(this.font, startX, startY - 38, Math.max(totalWidth, 240), 20,
                    Component.empty());
            searchWidget.setHint(Component.translatable("screen.noellesroles.search.placeholder"));
            searchWidget.setResponder(this::onCandidateSearch);
            this.addRenderableWidget(searchWidget);
        }

        for (int index = startIndex; index < endIndex; index++) {
            org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CandidateEntry candidate = filtered.get(index);
            int localIndex = index - startIndex;
            int column = localIndex % 4;
            int row = localIndex / 4;
            int x = startX + column * (buttonWidth + spacingX);
            int y = startY + row * (buttonHeight + spacingY);
            VoteCandidateButton widget = new VoteCandidateButton(this, x, y, buttonWidth, buttonHeight, candidate);
            candidateButtons.add(widget);
            this.addRenderableWidget(widget);
        }

        int buttonY = startY + totalHeight + 20;
        prevPageButton = Button.builder(
                Component.translatable("screen.noellesroles.conspirator.prev_page"),
                button -> {
                    if (this.currentPage > 0) {
                        this.currentPage--;
                        refreshCandidateSelection(this.searchWidget != null ? this.searchWidget.getValue() : null);
                    }
                }).bounds(this.width / 2 - 90, buttonY, 70, 20).build();
        prevPageButton.active = this.currentPage > 0;
        this.addRenderableWidget(prevPageButton);

        nextPageButton = Button.builder(
                Component.translatable("screen.noellesroles.conspirator.next_page"),
                button -> {
                    if (this.currentPage < this.totalPages - 1) {
                        this.currentPage++;
                        refreshCandidateSelection(this.searchWidget != null ? this.searchWidget.getValue() : null);
                    }
                }).bounds(this.width / 2 + 20, buttonY, 70, 20).build();
        nextPageButton.active = this.currentPage < this.totalPages - 1;
        this.addRenderableWidget(nextPageButton);
    }

    private void submitVote(UUID candidateUuid) {
        ClientPlayNetworking.send(new FoolTarotVoteC2SPacket(candidateUuid));
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    private Component resolvePlayerName(UUID playerUuid) {
        Minecraft client = Minecraft.getInstance();
        if (client.getConnection() != null) {
            PlayerInfo playerInfo = client.getConnection().getPlayerInfo(playerUuid);
            if (playerInfo != null) {
                return Component.literal(playerInfo.getProfile().getName());
            }
        }
        String fallback = playerUuid.toString();
        return Component.literal(fallback.substring(0, Math.min(8, fallback.length())));
    }

    private ResourceLocation resolveSkin(UUID playerUuid) {
        Minecraft client = Minecraft.getInstance();
        if (client.getConnection() != null) {
            PlayerInfo playerInfo = client.getConnection().getPlayerInfo(playerUuid);
            if (playerInfo != null) {
                return playerInfo.getSkin().texture();
            }
        }
        return DefaultPlayerSkin.get(playerUuid).texture();
    }

    @Override
    public void onClose() {
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        UiSurface.midnightBackdrop(guiGraphics, this.width, this.height, SRETheme.GOLD);
        int panelW = Math.min(this.width - 28, 668);
        int panelH = Math.min(this.height - 28, 290);
        int panelX = (this.width - panelW) / 2;
        int panelY = Math.max(12, Math.min(16, (this.height - panelH) / 2));
        UiSurface.obsidianPanel(guiGraphics, panelX, panelY, panelW, panelH, SRETheme.GOLD, 0.96F);

        int centerX = this.width / 2;
        int elapsedSeconds = (int) ((Util.getMillis() - this.openTime) / 1000L);
        int remainSeconds = Math.max(0, this.durationSeconds - elapsedSeconds);
        guiGraphics.drawCenteredString(this.font, this.title, centerX, 26, SRETheme.TITLE);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("screen.noellesroles.fool.vote.subtitle"),
                centerX, 41, SRETheme.BODY);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("screen.noellesroles.fool.vote.remaining", remainSeconds),
                centerX, 55, remainSeconds <= 5 ? SRETheme.EMBER : SRETheme.GILT);
        if (this.durationSeconds > 0) {
            float progress = Math.max(0.0F, Math.min(1.0F, (float) remainSeconds / this.durationSeconds));
            int railW = Math.min(220, panelW - 80);
            UiSurface.progressRail(guiGraphics, centerX - railW / 2, 67, railW, 4, progress,
                    remainSeconds <= 5 ? SRETheme.SIGNAL : SRETheme.GOLD);
        }
        if (this.totalPages > 1) {
            guiGraphics.drawCenteredString(this.font,
                    Component.translatable("screen.noellesroles.conspirator.page_info", this.currentPage + 1, this.totalPages),
                    centerX, 74, SRETheme.MUTED);
        }
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private static class VoteCandidateButton extends Button {
        private final FoolTarotVoteScreen parent;
        private final org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CandidateEntry candidate;

        protected VoteCandidateButton(FoolTarotVoteScreen parent, int x, int y, int width, int height,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CandidateEntry candidate) {
            super(x, y, width, height, Component.empty(),
                    button -> parent.submitVote(candidate.candidateId()), DEFAULT_NARRATION);
            this.parent = parent;
            this.candidate = candidate;
        }

        @Override
        protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
            Font renderer = Minecraft.getInstance().font;
            UiSurface.controlCard(context, this.getX(), this.getY(), this.width, this.height,
                    this.isHovered() ? 0.9F : 0.0F, this.candidate.voteCount() > 0, this.active, SRETheme.GOLD, 1.0F);

            UiSurface.drawPlayerAvatar(context, this.candidate.candidateId(), this.getX() + 4, this.getY() + 4, 24, 1.0F, false);

            Component name = parent.resolvePlayerName(this.candidate.candidateId());
            String nameText = renderer.plainSubstrByWidth(name.getString(), this.width - 66);
            context.drawString(renderer, nameText, this.getX() + 34, this.getY() + 12,
                    this.isHovered() ? SRETheme.TITLE : SRETheme.IVORY, true);

            Component votesText = Component.translatable("screen.noellesroles.fool.vote.entry_votes",
                    this.candidate.voteCount());
            int votesWidth = renderer.width(votesText);
            context.drawString(renderer, votesText,
                    this.getX() + this.width - votesWidth - 7,
                    this.getY() + 12,
                    SRETheme.GILT, false);
        }

        @Override
        public void renderString(GuiGraphics context, Font textRenderer, int color) {
        }
    }
}