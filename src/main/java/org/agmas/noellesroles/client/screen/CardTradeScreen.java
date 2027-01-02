package org.agmas.noellesroles.client.screen;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.backpack.BackpackState;
import io.wifi.starrailexpress.backpack.TradeCard;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.network.CardTradePayload.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static org.agmas.noellesroles.client.screen.VintageTrainTicketTheme.*;
import static org.agmas.noellesroles.client.screen.VintageTrainTicketTheme.ButtonStyle.*;

/** 车票式换卡窗口。确认页绑定具体申请，不随列表增删改变交易对象。 */
public final class CardTradeScreen extends Screen {
    private enum Tab { INBOX, OUTBOX, NEW }

    private final Screen parent;
    private Snapshot snapshot = new Snapshot(List.of(), Result.NONE, "");
    private long receivedAt;
    private BackpackState inventory;
    private Tab tab = Tab.INBOX;
    private int page, pages, left, top, inner, bottom;
    private List<Offer> visible = List.of();
    private Offer detail;
    private GameProfile partner;
    private TradeCard give, take;

    public CardTradeScreen(Screen parent) {
        super(label("title"));
        this.parent = parent;
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("sre.trade." + key, args);
    }

    private static Component card(TradeCard value) {
        return label("card." + value.name().toLowerCase(Locale.ROOT));
    }

    @Override
    protected void init() {
        inner = Math.min(width - 44, 404);
        left = (width - inner) / 2;
        top = Math.max(8, (height - 268) / 2) + 62;
        bottom = height - (top - 62) - 34;
        refreshInventory();
        ClientPlayNetworking.send(Request.query());
    }

    public void refreshInventory() {
        if (minecraft.player == null) return;
        inventory = ClientPlayerDataCache.backpack(minecraft.player.getUUID());
        if (give != null && give.count(inventory) == 0) give = null;
        layout();
    }

    public void update(Snapshot snapshot) {
        this.snapshot = snapshot;
        receivedAt = Util.getMillis();
        if (detail != null) {
            detail = snapshot.offers().stream().filter(o -> o.id().equals(detail.id())).findFirst().orElse(null);
        }
        layout();
    }

    private TicketButton button(int x, int y, int w, Component text, ButtonStyle style, Runnable action) {
        return addRenderableWidget(new TicketButton(x, y, w, 18, text, b -> {
            // 换页后旧按钮可能仍被键盘聚焦，不能重复执行上一页的操作。
            if (children().contains(b)) action.run();
        }, style));
    }

    private void switchTab(Tab next) {
        tab = next;
        page = 0;
        detail = null;
        partner = null;
        give = take = null;
        layout();
    }

    private void layout() {
        clearWidgets();
        setFocused(null);
        visible = List.of();
        button(left + inner - 56, top - 47, 56, label("back"), BRASS, this::onClose);
        int incoming = snapshot.incomingCount();
        int step = (inner + 4) / 3;
        for (Tab item : Tab.values()) {
            Component text = switch (item) {
                case INBOX -> label("inbox", incoming);
                case OUTBOX -> label("outbox", snapshot.offers().size() - incoming);
                case NEW -> label("new");
            };
            button(left + item.ordinal() * step, top - 24, step - 4, text,
                    item == tab ? PRIMARY : BRASS, () -> switchTab(item));
        }

        if (detail != null) layoutDetail();
        else if (partner != null) layoutDraft();
        else if (tab == Tab.NEW) layoutPlayers();
        else layoutOffers();
    }

    private int paginate(int count, int perPage) {
        pages = Math.max(1, (count + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        if (pages > 1) {
            button(width / 2 - 67, bottom - 19, 34, Component.literal("<"), BRASS,
                    () -> { page--; layout(); }).active = page > 0;
            button(width / 2 + 33, bottom - 19, 34, Component.literal(">"), BRASS,
                    () -> { page++; layout(); }).active = page + 1 < pages;
        }
        return page * perPage;
    }

    private void layoutPlayers() {
        List<GameProfile> players = minecraft.getConnection().getListedOnlinePlayers().stream()
                .map(PlayerInfo::getProfile).filter(p -> !p.getId().equals(minecraft.player.getUUID()))
                .sorted(Comparator.comparing(GameProfile::getName, String.CASE_INSENSITIVE_ORDER)).toList();
        int cols = inner >= 366 ? 3 : 2;
        int step = (inner + 4) / cols;
        int size = Math.max(1, (bottom - top - 37) / 22) * cols;
        int start = paginate(players.size(), size);
        for (int i = 0; i < size && i + start < players.size(); i++) {
            GameProfile player = players.get(i + start);
            button(left + (i % cols) * step, top + 16 + (i / cols) * 22, step - 4,
                    Component.literal(player.getName()), BRASS, () -> {
                        partner = player;
                        layout();
                    });
        }
        if (players.isEmpty()) {
            button(width / 2 - 54, top + 39, 108, label("refresh"), BRASS, this::layout);
        }
    }

    private void layoutOffers() {
        List<Offer> rows = snapshot.offers().stream()
                .filter(o -> o.incoming() == (tab == Tab.INBOX)).toList();
        int size = Math.max(1, (bottom - top - 21) / 33);
        int start = paginate(rows.size(), size);
        visible = rows.subList(start, Math.min(start + size, rows.size()));
        for (int i = 0; i < visible.size(); i++) {
            Offer offer = visible.get(i);
            button(left + inner - 57, top + 6 + i * 33, 54, label("view"), BRASS, () -> {
                detail = offer;
                layout();
            });
        }
        if (rows.isEmpty()) {
            button(width / 2 - 46, (top + bottom) / 2 + 3, 92, label("new"), PRIMARY,
                    () -> switchTab(Tab.NEW));
        }
    }

    private int draftStep() {
        return (inner - 24) / TradeCard.values().length;
    }

    private void layoutDraft() {
        button(left + inner - 58, top, 58, label("change"), BRASS, () -> {
            partner = null;
            layout();
        });
        int step = draftStep();
        for (TradeCard type : TradeCard.values()) {
            int x = left + 26 + type.ordinal() * step;
            button(x, top + 23, step - 2, card(type), give == type ? PRIMARY : BRASS, () -> {
                give = type;
                if (give == take) take = null;
                layout();
            }).active = type.count(inventory) > 0;
            button(x, top + 58, step - 2, card(type), take == type ? PRIMARY : BRASS, () -> {
                take = type;
                layout();
            }).active = give != type;
        }
        button(left + inner - 76, bottom - 21, 76, label("send"), PRIMARY, () -> {
            ClientPlayNetworking.send(new Request(Action.SEND, partner.getId(), give, take));
            switchTab(Tab.OUTBOX);
        }).active = give != null && take != null && give != take;
    }

    private void layoutDetail() {
        Offer offer = detail;
        int y = bottom - 22;
        button(left, y, 60, label("return"), BRASS, () -> { detail = null; layout(); });
        if (offer.incoming()) {
            button(left + inner - 152, y, 64, label("decline"), DANGER, () -> reply(offer, Action.DECLINE));
            button(left + inner - 84, y, 84, label("accept"), PRIMARY, () -> reply(offer, Action.ACCEPT))
                    .active = offer.give().count(inventory) > 0;
        } else {
            button(left + inner - 84, y, 84, label("cancel"), DANGER, () -> reply(offer, Action.CANCEL));
        }
    }

    private void reply(Offer offer, Action action) {
        ClientPlayNetworking.send(new Request(action, offer.id(), null, null));
        detail = null;
        layout();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float time = timeSeconds();
        drawBackdrop(g, width, height, time);
        drawTicketPanel(g, font, left - 14, top - 62, inner + 28, bottom - top + 96, time, false);
        g.drawString(font, title, left, top - 42, INK_DARK, false);
        drawPerforatedDividerHorizontal(g, left, bottom + 1, inner);
        Result result = tab == Tab.NEW || detail != null ? Result.NONE : snapshot.result();
        Component footer = result == Result.NONE ? label("rules")
                : label("result." + result.name().toLowerCase(Locale.ROOT));
        String message = result == Result.NONE || snapshot.peer().isEmpty() ? footer.getString()
                : snapshot.peer() + " · " + footer.getString();
        int color = switch (result) {
            case NONE -> INK_BODY;
            case DONE, SENT -> STAMP_GREEN;
            default -> STAMP_CRIMSON;
        };
        g.drawString(font, clampText(font, message, inner), left, bottom + 9, color, false);

        if (detail != null) {
            renderDetail(g);
        } else if (partner != null) {
            renderDraft(g);
        } else {
            if (tab == Tab.NEW) {
                g.drawString(font, label("choose"), left, top + 2, INK_BODY, false);
            } else {
                renderOffers(g);
            }
            if (pages > 1) centered(g, Component.literal((page + 1) + " / " + pages), width / 2, bottom - 14, INK_BODY);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void centered(GuiGraphics g, Component text, int x, int y, int color) {
        g.drawString(font, text, x - font.width(text) / 2, y, color, false);
    }

    private String remaining(Offer offer) {
        long seconds = Math.max(0, offer.seconds() - (Util.getMillis() - receivedAt) / 1000);
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private void renderOffers(GuiGraphics g) {
        if (visible.isEmpty()) {
            centered(g, label(tab == Tab.INBOX ? "empty_in" : "empty_out"),
                    width / 2, (top + bottom) / 2 - 16, INK_MUTED);
        }
        for (int i = 0; i < visible.size(); i++) {
            Offer offer = visible.get(i);
            int y = top + i * 33;
            g.fill(left, y, left + inner, y + 30, PAPER_INNER);
            g.fill(left, y, left + 2, y + 30, offer.incoming() ? STAMP_GREEN : BRASS_MAIN);
            g.drawString(font, clampText(font, offer.peer(), inner - 110), left + 7, y + 4, INK_DARK, false);
            g.drawString(font, remaining(offer), left + inner - 94, y + 4, BRASS_DARK, false);
            g.drawString(font, label("summary", card(offer.give()), card(offer.take())),
                    left + 7, y + 17, INK_BODY, false);
        }
    }

    private void renderDraft(GuiGraphics g) {
        g.drawString(font, label("partner", partner.getName()), left, top + 5, INK_DARK, false);
        g.drawString(font, label("give"), left, top + 28, STAMP_CRIMSON, false);
        g.drawString(font, label("take"), left, top + 63, STAMP_GREEN, false);
        int step = draftStep();
        for (TradeCard type : TradeCard.values()) {
            centered(g, Component.literal("×" + type.count(inventory)),
                    left + 25 + step * type.ordinal() + step / 2, top + 44, INK_MUTED);
        }
        Component summary = give != null && take != null ? label("summary", card(give), card(take)) : label("pick");
        g.drawString(font, summary, left, bottom - 16, INK_BODY, false);
    }

    private void renderDetail(GuiGraphics g) {
        g.drawString(font, label("partner", detail.peer()), left, top + 3, INK_DARK, false);
        g.drawString(font, remaining(detail), left + inner - 32, top + 3, BRASS_DARK, false);
        int size = Math.clamp(bottom - top - 74, 16, 48);
        drawPerforatedDividerVertical(g, width / 2, top + 19, size + 28);
        renderCard(g, detail.give(), left + inner / 4, size, true);
        renderCard(g, detail.take(), left + inner * 3 / 4, size, false);
    }

    private void renderCard(GuiGraphics g, TradeCard type, int x, int size, boolean paying) {
        drawCardTexture(g, getFactionCardTexture(type.faction.questKey), x - size / 2, top + 18, size);
        centered(g, label(paying ? "cost" : "gain", card(type)), x, top + 21 + size,
                paying ? STAMP_CRIMSON : STAMP_GREEN);
        centered(g, label("owned", type.count(inventory)), x, top + 34 + size, INK_BODY);
    }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
