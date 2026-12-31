package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleInventoryScreenExtension;
import io.wifi.starrailexpress.network.original.StoreBuyPayload;
import io.wifi.starrailexpress.shop.client.ShopPriceClientCache;
import io.wifi.starrailexpress.util.ShopEntry;
import java.util.ArrayList;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.apocalypse.TrumpetOmenManager;
import org.agmas.noellesroles.game.apocalypse.client.DualityHud;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;

public final class CharaInventoryExtension implements RoleInventoryScreenExtension {
    public static boolean mouseClicked(LimitedInventoryScreen screen, double x, double y, int button) {
        for (var child : screen.children())
            if (child instanceof Panel panel && panel.mouseClicked(x, y, button)) return true;
        return false;
    }

    public static void renderTooltip(LimitedInventoryScreen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        if (!screen.getMenu().getCarried().isEmpty()) return;
        var mc = Minecraft.getInstance();
        for (var child : screen.children()) {
            if (!(child instanceof Panel panel)) continue;
            if (panel.hoveredBlade != 0) {
                graphics.renderTooltip(mc.font, CharaHud.eraseStats(panel.hoveredBlade == 1).copy()
                        .withColor(0xFFE39B), mouseX, mouseY);
                return;
            }
            if (panel.hoveredEntry == null) continue;
            if (panel.hoveredSoldOut) {
                var tip = CharaFont.style(Component.translatable("hud.noellesroles.chara.shop_no_chocolate")).withColor(0xFFFF384D);
                graphics.renderTooltip(mc.font, tip, mouseX, mouseY);
            } else {
                var stack = panel.hoveredEntry.stack();
                graphics.renderTooltip(mc.font, net.minecraft.client.gui.screens.Screen.getTooltipFromItem(mc, stack),
                        stack.getTooltipImage(), mouseX, mouseY);
            }
            return;
        }
    }

    private static String souls(int value) {
        return Integer.toString(value);
    }
    private static boolean opened;
    static void resetNotebook() { opened = false; }

    @Override public void onInventoryScreenInitTail(LimitedInventoryScreen screen) {
        var panel = new Panel(screen);
        screen.addRoleWidget(panel);
        if (!opened && !CharaHud.isHuman() && !CharaHud.state().getCompound("notes").isEmpty()
                && CharaClientConfig.full() && !CharaMetaMemory.inCalm()) {
            opened = true;
            panel.rewriteStart = net.minecraft.Util.getMillis();
            if (CharaDialogueOverlay.hasLine("memory.notebook")) CharaDialogueOverlay.react("memory.notebook");
        } else CharaDialogueOverlay.notebook();
    }

    private static String label(String key, Object... args) {
        return Component.translatable("hud.noellesroles.chara." + key, args).getString();
    }

    private static final class Panel extends AbstractWidget {
        private long rewriteStart = -1;
        private static final int ROWS = 4;
        // 各行从左向右为观察、宽恕、守护、挡死和救赎，低分辨率也使用整像素。
        private static final int[][] SYMBOLS = {
                {0, 14, 17, 21, 17, 14, 0}, {17, 27, 21, 17, 17, 17, 0},
                {31, 17, 17, 17, 17, 10, 4}, {10, 31, 27, 23, 10, 4, 0}, {4, 4, 14, 31, 14, 4, 4}
        };

        private static void emblem(GuiGraphics g, int x, int y, int bonds) {
            int rank = bonds == 0 ? 0 : Integer.SIZE - Integer.numberOfLeadingZeros(bonds);
            int[] glyph = SYMBOLS[rank];
            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < 5; col++)
                    if ((glyph[row] & (16 >> col)) != 0)
                        g.fill(x + col, y + row, x + col + 1, y + row + 1, rank == 0 ? 0xFFB4A9A9 : 0xFFFFD55E);
                if (rank != 0) g.fill(x + 5 - row, y + row, x + 6 - row, y + row + 1, 0xFFEF1835);
            }
        }
        private static final int SHOP_Y = 96;
        private record Card(ShopEntry entry, int originalIndex, int x, int y) {
            boolean contains(double mx, double my) {
                return mx >= x && mx < x + 141 && my >= y && my < y + 24;
            }

            boolean soldOut() {
                return entry.stack().is(ModItems.CHOCOLATE) && remainingStock() == 0;
            }
        }

        private final LimitedInventoryScreen screen;
        private final ArrayList<Card> cards = new ArrayList<>();
        private int shopHeight, totalHeight;
        private ShopEntry hoveredEntry;
        private boolean hoveredSoldOut;
        private int hoveredIndex = -1;
        private int hoveredBlade;
        private float scale;
        private int page;

        private static int maxStock() {
            int max = CharaHud.state().getInt("chocolatesMax");
            return max > 0 ? max : CharaRole.CHOCOLATE_MAX_PURCHASES;
        }

        private static int remainingStock() {
            return Math.max(0, maxStock() - CharaHud.state().getInt("chocolatesBought"));
        }

        private void refreshCards() {
            cards.clear();
            if (!CharaHud.useUtShop()) return;
            var player = Minecraft.getInstance().player;
            var entries = screen.getShopEntries();
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.get(i);
                if (!entry.canDisplay(player)) continue;
                int slot = cards.size();
                cards.add(new Card(entry, i, 8 + slot % 2 * 147, 112 + slot / 2 * 28));
            }
        }

        private void layout() {
            refreshCards();
            int rows = (cards.size() + 1) / 2;
            shopHeight = rows == 0 ? 0 : 16 + rows * 24 + (rows - 1) * 4 + 6;
            totalHeight = rows == 0 ? 92 : SHOP_Y + shopHeight;
            int bottom = Math.max(8, Math.min(screen.rolePanelBottom(), screen.height - 66));
            scale = Math.max(.001F, Math.min(1F, Math.min((screen.width - 16) / 304F,
                    (bottom - 7F) / totalHeight)));
            setWidth(Math.round(304 * scale));
            setHeight(Math.round(totalHeight * scale));
            setPosition((screen.width - getWidth()) / 2, bottom - getHeight());
        }

        Panel(LimitedInventoryScreen screen) {
            super(0, 0, 304, 92, CharaFont.text("ACT"));
            this.screen = screen;
            layout();
        }

        @Override public void playDownSound(SoundManager manager) {}
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (CharaHud.state().isEmpty()) return false;
            double x = (mouseX - getX()) / scale, y = (mouseY - getY()) / scale;
            if (!(x >= 0 && x < 304 && y >= 0 && y < totalHeight)) return false;
            if (button != 0 || !screen.getMenu().getCarried().isEmpty()) return true;
            if (y >= SHOP_Y && CharaHud.useUtShop()) {
                for (var card : cards) {
                    if (!card.contains(x, y)) continue;
                    CharaClientArchive.sound(CharaSounds.UI_SELECT);
                    if (card.soldOut()) CharaDialogueOverlay.react("shop_no_chocolate");
                    else ClientPlayNetworking.send(new StoreBuyPayload(card.originalIndex()));
                    return true;
                }
                return true;
            }
            onClick(mouseX, mouseY);
            return true;
        }

        @Override public void onClick(double mouseX, double mouseY) {
            int column = (int) ((mouseX - getX()) / scale), row = (int) ((mouseY - getY()) / scale);
            var state = CharaHud.state();
            if (column >= 113 && row >= 7 && row < 65) {
                var records = state.getCompound(CharaHud.isHuman() ? "notes" : "huntNotes");
                int pages = Math.max(1, (records.size() + ROWS - 1) / ROWS);
                page = (page + 1) % pages;
                CharaClientArchive.sound(CharaSounds.UI_SELECT);
            } else if (column >= 7 && column < 110 && row >= 7 && row < 64) {
                int index = (row - 7) / 19;
                if (row >= 7 + index * 19 + 17) return;
                if (CharaHud.isHuman() ? index > 0 && state.getInt("stage") < 2
                        : state.getInt("lv") < CharaPackets.GenocideChoice.values()[index].requiredLevel()) return;
                if (!CharaHud.isHuman() && index == CharaPackets.GenocideChoice.ERASE.ordinal()) {
                    int blade = bladeAt(column, row);
                    if (blade != 0) {
                        CharaHud.selectErase(blade == 1);
                        return;
                    }
                    if (column >= 76) return;
                    if (CharaHud.genocideMode() == CharaPackets.GenocideChoice.ERASE) {
                        CharaHud.selectErase(!CharaHud.eraseSingle());
                        return;
                    }
                }
                ClientPlayNetworking.send(new CharaPackets.Action(CharaPackets.Choice.values()[index]));
                CharaClientArchive.sound(CharaSounds.UI_SELECT);
            }
        }

        private static int bladeAt(int x, int y) {
            if (y < 47 || y >= 60) return 0;
            if (x >= 77 && x < 92) return 1;
            return x >= 93 && x < 108 ? 2 : 0;
        }

        private void bladeCell(GuiGraphics g, boolean single) {
            int x = single ? 77 : 93;
            boolean active = single == CharaHud.eraseSingle();
            boolean hover = hoveredBlade == (single ? 1 : 2);
            int border = hover ? 0xFFFFF1BD : active ? 0xFFFFBB50 : 0xFF742030;
            g.fill(x, 47, x + 15, 60, active ? 0xFF73061E : 0xFF000000);
            g.renderOutline(x, 47, 15, 13, border);
            if (active) {
                g.fill(x + 2, 48, x + 13, 49, 0xFFE0223E);
                g.fill(x + 4, 59, x + 11, 60, 0xFFFFF2BD);
            }
            CharaHud.bladeIcon(g, x + 3, 49, single, active ? 0xFFFFBA46 : hover ? 0xFFDC796F : 0xFF794450,
                    active || hover ? 0xFFFFF8DB : 0xFFAA797F);
        }

        private void line(GuiGraphics graphics, String value, int left, int top, int color, int width) {
            CharaFont.fit(graphics, value, left, top, width, color, false);
        }

        private void reading(GuiGraphics graphics, String clue, int top) {
            String text = switch (clue) {
                case "uneasy", "clear" -> label(clue);
                default -> "—";
            };
            line(graphics, text, 199, top, clue.equals("uneasy") ? 0xFFFFBC45 : -1, 81);
        }

        private void renderShop(GuiGraphics graphics, double mouseX, double mouseY) {
            var player = Minecraft.getInstance().player;
            int balance = SREPlayerShopComponent.KEY.get(player).balance;
            boolean sealed = CharaHud.state().getBoolean("metaLocked") || CharaEffects.shopSealed()
                    || player.hasEffect(ModEffects.SAFE_TIME) || player.hasEffect(ModEffects.SHOP_BANNED);
            CharaSprite.box(graphics, 0, SHOP_Y, 304, shopHeight);
            line(graphics, label("shop"), 9, 100, 0xFFFFFFFF, 80);
            if (sealed) line(graphics, label("shop_sealed"), 92, 100, 0xFFFF4D5E, 105);
            CharaFont.fit(graphics, label("shop_gold", balance), 200, 100, 96, 0xFFFFE44D, true);
            for (var card : cards) {
                renderCard(graphics, player, card, balance, sealed, card.contains(mouseX, mouseY));
            }
        }

        private void renderCard(GuiGraphics graphics, Player player, Card card, int balance, boolean sealed, boolean hover) {
            var entry = card.entry();
            var stack = entry.stack();
            int cx = card.x(), cy = card.y();
            int basePrice = ShopPriceClientCache.overrideBasePrice(card.originalIndex(), stack, entry.price());
            int ordinary = DynamicShopComponent.KEY.get(player).effectivePrice(DynamicShopComponent.itemId(stack), basePrice);
            int price = TrumpetOmenManager.price(ordinary, DualityHud.bitterness());
            boolean soldOut = card.soldOut();
            boolean canAfford = balance >= price;
            boolean buyable = !soldOut && !sealed && canAfford && !player.getCooldowns().isOnCooldown(stack.getItem());
            int border = soldOut ? (hover ? 0xFFFF384D : 0xFF7A222D)
                    : hover ? (buyable ? 0xFFFFFF00 : 0xFFFF7A45) : (buyable ? 0xFFD8D2C5 : 0xFF6B4248);
            graphics.fill(cx, cy, cx + 141, cy + 24, border);
            graphics.fill(cx + 1, cy + 1, cx + 140, cy + 23,
                    soldOut ? 0xFF160608 : hover && buyable ? 0xFF141208 : 0xFF000000);
            if (hover) {
                if (hoveredIndex != card.originalIndex()) CharaClientArchive.sound(CharaSounds.UI_HOVER);
                hoveredIndex = card.originalIndex();
                hoveredEntry = entry;
                hoveredSoldOut = soldOut;
                CharaSprite.HEART.draw(graphics, 0, cx + 6, cy + 12, .45F);
            }
            graphics.renderItem(stack, cx + 12, cy + 4);
            if (soldOut) drawSoldOut(graphics, cx + 12, cy + 4);
            if (sealed) CharaEffects.renderSealedSlots(graphics, stack, cx + 12, cy + 4, true);

            line(graphics, stack.getHoverName().getString(), cx + 31, cy + 4,
                    soldOut ? 0xFFAA5560 : hover && buyable ? 0xFFFFFF00 : 0xFFFFFFFF, 60);
            boolean changed = price != basePrice && !soldOut;
            boolean chocolate = stack.is(ModItems.CHOCOLATE);
            if (chocolate) {
                line(graphics, label("shop_stock", remainingStock(), maxStock()), cx + 31, cy + 14,
                        soldOut ? 0xFFFF384D : 0xFFC7C2BA, changed ? 31 : 60);
            }
            if (changed) {
                line(graphics, label("shop_gold", basePrice), cx + (chocolate ? 64 : 31), cy + 14,
                        price < basePrice ? 0xFF7CFF7C : 0xFFFF7A45, chocolate ? 27 : 60);
            }
            String priceText = soldOut ? label("shop_sold_out") : label("shop_gold", price);
            int color = soldOut ? 0xFFFF384D : price < basePrice ? 0xFF7CFF7C : canAfford ? 0xFFFFE44D : 0xFFFF5555;
            CharaFont.fit(graphics, priceText, cx + 92, cy + 8, 44, color, true);
        }

        private static void drawSoldOut(GuiGraphics graphics, int x, int y) {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 250);
            graphics.fill(0, 0, 16, 16, 0xAA0A0406);
            for (int i = 1; i < 15; i++) {
                graphics.fill(i, i, i + 1, i + 1, 0xFFFF384D);
                graphics.fill(15 - i, i, 16 - i, i + 1, 0xFFFF384D);
            }
            graphics.pose().popPose();
        }

        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            hoveredBlade = 0;
            hoveredEntry = null;
            hoveredSoldOut = false;
            var state = CharaHud.state();
            if (state.isEmpty()) return;
            layout();
            graphics.pose().pushPose();
            graphics.pose().translate(getX(), getY(), 0);
            graphics.pose().scale(scale, scale, 1);
            CharaSprite.box(graphics, 0, 0, 304, 92);
            String star = CharaHud.starLabel();
            if (CharaHud.isHuman()) {
                for (int index = 0; index < 3; index++) {
                    var choice = CharaPackets.Choice.values()[index];
                    boolean locked = index > 0 && state.getInt("stage") < 2;
                    int top = 7 + index * 19;
                    boolean hover = mouseX >= getX() + 7 * scale && mouseX < getX() + 110 * scale
                            && mouseY >= getY() + top * scale && mouseY < getY() + (top + 17) * scale;
                    int color = locked ? 0xFF888888 : choice.name().equals(state.getString("mode")) || hover ? 0xFFFFFF00 : 0xFFFF9426;
                    graphics.fill(7, top, 110, top + 17, color);
                    graphics.fill(8, top + 1, 109, top + 16, 0xFF000000);
                    line(graphics, label(choice.name()) + (locked ? "  II" : ""), 11, top + 4, color, 96);
                }
                var records = state.getCompound("notes");
                var names = new ArrayList<>(records.getAllKeys());
                names.sort(String.CASE_INSENSITIVE_ORDER);
                int pages = Math.max(1, (names.size() + ROWS - 1) / ROWS);
                page %= pages;
                line(graphics, label("notes") + "  " + (page + 1) + "/" + pages + (pages > 1 ? "  »" : ""), 117, 7, 0xFFFFCC55, 123);
                for (int index = page * ROWS; index < Math.min(names.size(), (page + 1) * ROWS); index++) {
                    String name = names.get(index), clue = records.getString(name);
                    int top = 20 + index % ROWS * 11;
                    line(graphics, name, 117, top, -1, 79);
                    reading(graphics, clue, top);
                    if (state.getCompound("forgiven").getBoolean(name)) CharaSprite.HEART.draw(graphics, 0, 286, top + 4, .5F);
                }
                int spared = state.getInt("spared"), required = state.getInt("required");
                if (state.getInt("stage") >= 3)
                    line(graphics, label("growth_ready", spared, required), 8, 66, 0xFFFFDA6A, 288);
                else if (state.getInt("hope") >= 100 && state.getInt("deeds") > 0)
                    line(graphics, label("growth_wait"), 8, 66, 0xFFFFDA6A, 288);
                else
                    line(graphics, label("growth", state.getInt("hope"), spared, required), 8, 66, -1, 288);
                String status = state.getBoolean("star") ? "star_auto" : state.getBoolean("peaceSaved") ? "spent" : "star_unused";
                line(graphics, star + "  " + label(status), 8, 78, 0xFFFFDD78, 134);
                CharaFont.fit(graphics, label("frisk_no_food"), 146, 78, 150, 0xFFA8A29A, true);
            } else {
                int level = state.getInt("lv");
                for (var choice : CharaPackets.GenocideChoice.values()) {
                    int top = 7 + choice.ordinal() * 19;
                    boolean locked = level < choice.requiredLevel();
                    boolean hover = mouseX >= getX() + 7 * scale && mouseX < getX() + 110 * scale
                            && mouseY >= getY() + top * scale && mouseY < getY() + (top + 17) * scale;
                    boolean selected = choice == CharaHud.genocideMode();
                    int color = locked ? 0xFF777777 : hover ? 0xFFFFCCAA : selected ? 0xFFFF5364 : 0xFFD4223A;
                    graphics.fill(7, top, 110, top + 17, color);
                    graphics.fill(8, top + 1, 109, top + 16, !locked && (selected || hover) ? 0xFF42000B : 0xFF090005);
                    int cd = (state.getInt(CharaHud.cooldownKey(choice)) + 19) / 20;
                    if (!locked && choice == CharaPackets.GenocideChoice.ERASE) {
                        line(graphics, label("gmode_short.ERASE"), 11, top + 4, color, cd > 0 ? 39 : 62);
                        if (cd > 0) CharaFont.fit(graphics, cd + "s", 51, top + 4, 22, 0xFFFFB2AB, true);
                        hoveredBlade = bladeAt((int) ((mouseX - getX()) / scale), (int) ((mouseY - getY()) / scale));
                        graphics.fill(92, 47, 93, 60, 0xFF540918);
                        bladeCell(graphics, true);
                        bladeCell(graphics, false);
                        continue;
                    }
                    line(graphics, label("gmode." + choice), 11, top + 4, color, 64);
                    String status = locked ? "LV " + choice.requiredLevel() : cd > 0 ? cd + "s" : "";
                    if (!status.isEmpty()) CharaFont.fit(graphics, status, 76, top + 4, 30, color, true);
                }
                var records = state.getCompound("huntNotes");
                var names = new ArrayList<>(records.getAllKeys());
                names.sort(String.CASE_INSENSITIVE_ORDER);
                int pages = Math.max(1, (names.size() + ROWS - 1) / ROWS);
                page %= pages;
                long age = rewriteStart < 0 ? 800 : net.minecraft.Util.getMillis() - rewriteStart;
                String title = label("hunt_roster") + " " + (page + 1) + "/" + pages + (pages > 1 ? " »" : "");
                if (age < 800) {
                    float t = Math.clamp((age - 310) / 490F, 0, 1);
                    CharaFont.overwrite(graphics, label("notes"), title, t, age, 155, 7, 1F,
                            age < 310 ? 0xFFFFCC55 : 0xFFFF3343, false, 76);
                    if (age > 100 && age < 540)
                        graphics.fill(117 + Math.max(0, (int)(age - 330) * 76 / 210), 11,
                                117 + Math.min(76, (int)(age - 100) * 76 / 210), 12, 0xFFFF1534);
                } else line(graphics, title, 117, 7, 0xFFFF4455, 76);
                if (state.getBoolean("refugeeHijack")) {
                    CharaFont.fit(graphics, label("hijack_vessel_tag"), 195, 7, 101, 0xFFFF3343, true);
                } else {
                    long refugeeAge = net.minecraft.Util.getMillis() % 8000;
                    var player = Minecraft.getInstance().player;
                    if (player != null && CharaClientConfig.full() && !CharaMetaMemory.inCalm() && refugeeAge < 900
                            && org.agmas.harpymodloader.component.WorldModifierComponent.KEY.get(player.level())
                            .isModifier(player.getUUID(), pro.fazeclan.river.stupid_express.constants.SEModifiers.REFUGEE)) {
                        CharaFont.overwrite(graphics, label("refugee_hidden_from"), label("refugee_hidden_to"), refugeeAge / 900F,
                                refugeeAge, 247, 7, 1F, refugeeAge < 450 ? 0xFF55FF55 : 0xFFED2539, false, 97);
                    } else CharaFont.fit(graphics, label("souls", level, souls(state.getInt("souls")), souls(state.getInt("threshold"))),
                            199, 7, 97, 0xFFFF475C, true);
                }
                String rival = label("rival", state.getString("rival").isEmpty() ? "—" : state.getString("rival"));
                String bells = label(state.getBoolean("bellArmed") ? "card.gact_bells_armed" : "card.gact_bells", state.getInt("bellsLeft"));
                if (names.isEmpty()) {
                    line(graphics, label("milestones"), 117, 22, -1, 179);
                    line(graphics, rival, 117, 36, 0xFFFF9090, 179);
                    line(graphics, bells, 117, 50, 0xFFFFBC45, 179);
                }
                for (int i = page * ROWS; i < Math.min(names.size(), (page + 1) * ROWS); i++) {
                    String name = names.get(i);
                    int top = 20 + i % ROWS * 11;
                    boolean dead = state.getCompound("deadNotes").getBoolean(name);
                    int bonds = state.getCompound("bonds").getInt(name);
                    line(graphics, name, 117, top, dead ? 0xFF877C80 : -1, 62);
                    if (dead) graphics.fill(117, top + 4, 179, top + 5, 0xFFAC3942);
                    if (bonds != 0 || state.getCompound("notes").contains(name)) {
                        if (age < 310 + i % ROWS * 100) CharaSprite.HEART.draw(graphics, 0, 185, top + 4, .5F);
                        else emblem(graphics, 182, top + 1, bonds);
                    }
                    var fields = records.getString(name).split("\\|");
                    if (fields.length != 4) {
                        reading(graphics, fields[0], top);
                        continue;
                    }
                    boolean judge = fields[2].equals("1");
                    String threat = label("hunt_tag." + (judge ? "judge" : fields[0]));
                    if (!fields[1].equals("0")) threat += " · " + label("hunt_tag.shield", fields[1]);
                    if (fields[3].equals("1")) threat += " · " + label("hunt_tag.miss");
                    CharaFont.fit(graphics, threat, 191, top, 105, judge || fields[0].equals("gun") ? 0xFFFF475C : 0xFFFFBC45, true);
                }
                String summary = level >= 19 || names.isEmpty()
                        ? label("trial", state.getInt("judges")) + " · " + label("alive", state.getInt("survivors"))
                        : rival + " · " + bells;
                line(graphics, summary, 8, 66, 0xFFFF9090, 288);
                int loadSec = (state.getInt("load") + 19) / 20;
                String loadText = state.getBoolean("refugeeHijack") ? label("card.no_save")
                        : loadSec > 0 ? label("load", loadSec) : label("load_ready");
                line(graphics, star + "  " + loadText, 8, 78, 0xFFFFDD78, 134);
                int left = state.getInt("healsLeft"), seconds = (state.getInt("healCd") + 19) / 20;
                String food = left == 0 ? label("food_limit") : seconds > 0
                        ? label("food_cooldown", left, seconds) : label("food_ready", left);
                CharaFont.fit(graphics, food, 146, 78, 150, left == 0 ? 0xFFBB8888 : 0xFFFFBC45, true);
            }
            if (!cards.isEmpty()) renderShop(graphics, (mouseX - getX()) / scale, (mouseY - getY()) / scale);
            if (hoveredEntry == null) hoveredIndex = -1;
            graphics.pose().popPose();
        }
    }
}
