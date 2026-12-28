package io.wifi.starrailexpress.client.gui.screen.rateup;

import com.google.gson.Gson;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.data.ClientRoleRateUpCache;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.network.RoleRateUpUpdatePayload;
import io.wifi.starrailexpress.rateup.RoleRateUpManager;
import io.wifi.starrailexpress.rateup.RoleRateUpState;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpStyle.GOLD;
import static io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpStyle.MUTED;

abstract class AbstractRoleRateUpScreen extends Screen {
    private static final Gson GSON = new Gson();
    private static final String KEY = "gui.sre.role_rate_up.";
    private static final int ROW_HEIGHT = 31;
    private static final int[] RATES = {0, 25, 50, 75, 100};
    private static final int MAX_RATE_WIDTH = 29;

    private static final String[] FACTIONS = {"screen.roleintroduce.category.all", KEY + "only_up", "display.type.role.innocent",
            "display.type.role.vigilante", "display.type.role.neutral", "display.type.role.neutral_for_killer",
            "display.type.role.killer"};
    private static final int[] FACTION_TYPES = {-1, -2, 0, 5, 2, 3, 4};

    private record Entry(Object subject, String id, Component name, int color, boolean companion,
                         boolean disabled, boolean mapLimited) {}

    private final Screen parent;
    private final boolean editable;
    private final List<Entry> entries = new ArrayList<>();
    private RoleRateUpState working;
    private int revision;
    private boolean dirty;
    private boolean viewNotified;
    private boolean modifiers;
    private int faction;
    private String query = "";
    private float scroll;
    private int left, top, right, bottom, listTop, listBottom;
    private int rateWidth;

    protected AbstractRoleRateUpScreen(Screen parent, boolean editable) {
        super(Component.translatable(KEY + (editable ? "edit" : "view")));
        this.parent = parent;
        this.editable = editable;
    }

    @Override
    protected void init() {
        if (working == null) {
            working = ClientRoleRateUpCache.snapshot();
            revision = ClientRoleRateUpCache.revision();
        }
        int panelWidth = Math.min(480, width - 16);
        left = (width - panelWidth) / 2;
        right = left + panelWidth;
        top = 8;
        bottom = height - 8;
        listTop = top + 80;
        listBottom = Math.max(listTop, bottom - (editable ? 58 : 31));
        rateWidth = Math.min(MAX_RATE_WIDTH, Math.max(20, panelWidth / 9));
        rebuildEntries();
        buildControls();
        if (!editable && !viewNotified) {
            viewNotified = true;
            org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRateUpViewOpened(
                    working.enabled, working.rateForRole("noellesroles:chara"));
        }
    }

    private void buildControls() {
        int half = (right - left - 22) / 2;
        addButton("gui.sre.role_roster.tab.roles", left + 9, top + 33, half, () -> selectTab(false)).active = modifiers;
        addButton("gui.sre.role_roster.tab.modifiers", right - half - 9, top + 33, half,
                () -> selectTab(true)).active = !modifiers;
        EditBox search = new EditBox(font, left + 9, top + 56, half,
                18, Component.translatable("screen.noellesroles.search.placeholder"));
        search.setHint(Component.translatable("screen.noellesroles.search.placeholder"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            scroll = 0;
            rebuildEntries();
        });
        addRenderableWidget(search);
        {
            addButton(FACTIONS[faction], right - half - 9, top + 55, half, () -> {
                faction = (faction + 1) % (modifiers ? 2 : FACTIONS.length);
                scroll = 0;
                rebuildEntries();
                rebuildControls();
            });
        }
        if (editable) {
            Button enabled = addButton(KEY + (working.enabled ? "enabled" : "disabled"), left + 9, bottom - 54, half, () -> {
                dirty = true;
                working.enabled = !working.enabled;
                org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRateUpToggle(
                        working.enabled, working.rateForRole("noellesroles:chara"));
                rebuildControls();
            });
            enabled.setMessage(enabled.getMessage().copy().withColor(working.enabled ? RoleRateUpStyle.GOLD : 0xC8BDA7));
            addButton(KEY + (working.announceOnStart ? "announce.on" : "announce.off"),
                    right - half - 9, bottom - 54, half, () -> {
                        dirty = true;
                        working.announceOnStart = !working.announceOnStart;
                        rebuildControls();
                    });
            int third = (right - left - 26) / 3;
            addButton(KEY + "clear", left + 13 + third, bottom - 27, third, () -> {
                boolean hadChara = working.rateForRole("noellesroles:chara") > 0;
                dirty = true;
                working.roleRates.clear();
                working.modifierRates.clear();
                org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRateUpClear(hadChara);
                rebuildEntries();
            });
            addButton(KEY + "save", right - third - 9, bottom - 27, third, () -> {
                ClientPlayNetworking.send(new RoleRateUpUpdatePayload(GSON.toJson(working.normalized())));
                io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus.notifyAction(
                        "role_rate_up", "概率 UP 方案已保存",
                        io.wifi.starrailexpress.client.ui.SRETheme.AMBER);
                onClose();
            });
            addButton("gui.cancel", left + 9, bottom - 27, third, this::onClose);
        } else {
            addButton("gui.done", left + 9, bottom - 27, half, this::onClose);
        }
    }

    private Button addButton(String key, int x, int y, int width, Runnable action) {
        return addRenderableWidget(Button.builder(Component.translatable(key), button -> action.run())
                .bounds(x, y, width, 20).build());
    }

    private void rebuildControls() {
        clearWidgets();
        buildControls();
    }

    private void selectTab(boolean modifiers) {
        this.modifiers = modifiers;
        faction = 0;
        scroll = 0;
        rebuildEntries();
        rebuildControls();
    }

    private void rebuildEntries() {
        entries.clear();
        if (!editable && !working.enabled) return;
        if (modifiers) {
            for (SREModifier modifier : HMLModifiers.MODIFIERS) {
                String id = modifier.identifier().toString();
                if (!modifier.isOtherModeRole() && (faction != 1 || working.rateForModifier(id) > 0) && (editable || working.rateForModifier(id) > 0)) {
                    entries.add(new Entry(modifier, id, RoleUtils.getModifierName(modifier), modifier.color(),
                            false, SREDisableManager.isModifierDisabled(modifier), false));
                }
            }
        } else {
            for (SRERole role : Noellesroles.getAllRolesSorted()) {
                String id = role.identifier().toString();
                boolean companion = RoleRateUpManager.isPureCompanionRole(role);
                if (!companion && !RoleRateUpManager.isConfigurableRole(role)) {
                    continue;
                }
                int type = PlayerRoleWeightManager.getRoleType(role);
                if (!role.isOtherModeRole() && (faction == 0 || faction == 1 && working.rateForRole(id) > 0 || type == FACTION_TYPES[faction] || faction == 2 && type == 1)
                        && (editable || !companion && working.rateForRole(id) > 0)) {
                    entries.add(new Entry(role, id, RoleUtils.getRoleName(role), role.color(), companion,
                            SREDisableManager.isRoleDisabled(role), role.getSpecialMapRole() != SRERole.SpecialMapRoleMap.ALL));
                }
            }
        }
        String text = query.strip().toLowerCase(Locale.ROOT);
        if (!text.isEmpty()) {
            entries.removeIf(entry -> !entry.id().contains(text)
                    && !entry.name().getString().toLowerCase(Locale.ROOT).contains(text)
                    && !PinYinUtils.contains(text, entry.name().getString()));
        }
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    @Override
    public void tick() {
        if (!dirty && revision != ClientRoleRateUpCache.revision()) {
            working = ClientRoleRateUpCache.snapshot();
            revision = ClientRoleRateUpCache.revision();
            rebuildEntries();
            if (editable) rebuildControls();
        }
    }

    private int maxScroll() {
        return Math.max(0, entries.size() * ROW_HEIGHT - (listBottom - listTop));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (x < left || x >= right || y < listTop || y >= listBottom) {
            return super.mouseScrolled(x, y, horizontal, vertical);
        }
        scroll = Mth.clamp(scroll - (float) vertical * ROW_HEIGHT, 0, maxScroll());
        return true;
    }

    private int rateStart() {
        return right - 20 - rateWidth * RATES.length;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && x >= left + 9 && x < right - 9 && y >= listTop && y < listBottom) {
            int offset = (int) (y - listTop) + (int) scroll;
            int index = offset / ROW_HEIGHT;
            if (index < entries.size() && offset % ROW_HEIGHT < ROW_HEIGHT - 3) {
                Entry entry = entries.get(index);
                if (editable) {
                    if (!entry.companion() && x >= rateStart() && x < rateStart() + rateWidth * RATES.length) {
                        dirty = true;
                        int rate = RATES[(int) (x - rateStart()) / rateWidth];
                        var rates = modifiers ? working.modifierRates : working.roleRates;
                        int oldRate = rates.getOrDefault(entry.id(), 0);
                        if (rate == 0) {
                            rates.remove(entry.id());
                        } else {
                            rates.put(entry.id(), rate);
                        }
                        if (!modifiers) {
                            org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRateUpChange(
                                    entry.id(), oldRate, rate);
                        }
                        if (faction == 1) rebuildEntries();
                        return true;
                    }
                } else if (entry.subject() instanceof SRERole role) {
                    minecraft.setScreen(new RoleIntroduceScreen(this, role));
                    return true;
                } else if (entry.subject() instanceof SREModifier modifier) {
                    minecraft.setScreen(new RoleIntroduceScreen(this, modifier));
                    return true;
                }
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float delta) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        RoleRateUpStyle.drawPanel(g, width, height, left, top, right, bottom);
        g.drawString(font, title, left + 9, top + 9, GOLD, false);
        Component status = Component.translatable(KEY + (working.enabled ? "enabled" : "disabled"));
        g.drawString(font, status, right - 9 - font.width(status), top + 9, GOLD, false);
        String hint = Component.translatable(KEY + "counts", working.roleRates.size(), working.modifierRates.size()).getString();
        g.drawString(font, font.plainSubstrByWidth(hint, right - left - 18), left + 9, top + 23, 0xFFE0CFAD, false);
        if (entries.isEmpty()) {
            g.drawCenteredString(font, Component.translatable(KEY + (!working.enabled && !editable ? "disabled" : "empty")), width / 2, listTop + 6, 0xFFC8BDA7);
        }
        if (listTop < listBottom) {
            g.enableScissor(left + 9, listTop, right - 9, listBottom);
            try {
                int offset = (int) scroll;
                for (int index = offset / ROW_HEIGHT; index < entries.size(); index++) {
                    int y = listTop + index * ROW_HEIGHT - offset;
                    if (y >= listBottom) {
                        break;
                    }
                    renderEntry(g, entries.get(index), y, mouseX, mouseY);
                }
            } finally {
                g.disableScissor();
            }
            if (maxScroll() > 0) {
                int viewport = listBottom - listTop;
                int thumbHeight = Math.min(viewport, Math.max(12, viewport * viewport / (entries.size() * ROW_HEIGHT)));
                int thumbY = listTop + (int) (scroll / maxScroll() * (viewport - thumbHeight));
                UiSurface.scrollbar(g, right - 6, listTop, viewport, thumbY, thumbHeight, false);
            }
        }
        super.render(g, mouseX, mouseY, delta);
    }

    private void renderEntry(GuiGraphics g, Entry entry, int y, int mouseX, int mouseY) {
        boolean hovered = mouseX >= left + 9 && mouseX < right - 9 && mouseY >= Math.max(y, listTop)
                && mouseY < Math.min(y + ROW_HEIGHT - 3, listBottom);
        int rate = modifiers ? working.rateForModifier(entry.id()) : working.rateForRole(entry.id());
        boolean muted = entry.companion() || entry.disabled();
        int accent = muted ? SRETheme.MUTED : (entry.color() | 0xFF000000);
        UiSurface.controlCard(g, left + 9, y, right - left - 18, ROW_HEIGHT - 3,
                hovered ? 0.85F : 0.0F, rate > 0 && !muted, !muted, accent, 1.0F);
        g.fill(left + 10, y + 1, left + 13, y + ROW_HEIGHT - 4, accent);
        RoleRateUpStyle.drawIcon(g, entry.subject(), left + 16, y + 5);
        String label = rate + "%";
        boolean preset = rate % 25 == 0;
        int textRight = editable ? rateStart() - 5 : right - 17;
        if (!editable || !preset && !entry.companion()) {
            int labelX = textRight - font.width(label);
            g.drawString(font, label, labelX, y + 7, GOLD, false);
            textRight = labelX - 5;
        }
        int textX = left + 36;
        int nameWidth = Math.max(0, textRight - textX);
        String name = font.plainSubstrByWidth(entry.name().getString(), nameWidth);
        var details = Component.empty();
        if (entry.companion()) {
            details.append(Component.translatable(KEY + "companion"));
        }
        if (entry.disabled()) {
            if (!details.getString().isEmpty()) details.append(" · ");
            details.append(Component.translatable("screen.roleintroduce.disabled"));
        }
        if (entry.mapLimited()) {
            if (!details.getString().isEmpty()) details.append(" · ");
            details.append(Component.translatable(KEY + "map_limited"));
        }
        String detailText = details.getString();
        g.drawString(font, name, textX, y + (detailText.isEmpty() ? 10 : 4), muted ? MUTED : SRETheme.IVORY, false);
        if (!detailText.isEmpty()) {
            int detailWidth = entry.companion() ? right - 16 - textX : nameWidth;
            g.drawString(font, font.plainSubstrByWidth(detailText, Math.max(0, detailWidth)),
                    textX, y + 16, MUTED, false);
        }
        if (editable && !entry.companion()) {
            for (int index = 0; index < RATES.length; index++) {
                int x = rateStart() + index * rateWidth;
                boolean selected = rate == RATES[index];
                UiSurface.controlCard(g, x, y + 5, rateWidth - 2, 17,
                        0.0F, selected, true, SRETheme.GOLD, 1.0F);
                boolean tampered = org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.isRateUpTampered(entry.id());
                String pct = org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.tamperRateUpPct(entry.id(), RATES[index] + "%");
                g.drawCenteredString(font, pct, x + (rateWidth - 2) / 2, y + 10,
                        tampered ? 0xFFFF2A42 : selected ? SRETheme.TITLE : SRETheme.MUTED);
            }
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
