package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleInventoryScreenExtension;
import java.util.ArrayList;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

public final class CharaInventoryExtension implements RoleInventoryScreenExtension {
    public static boolean mouseClicked(LimitedInventoryScreen screen, double x, double y, int button) {
        for (var child : screen.children())
            if (child instanceof Panel panel && panel.mouseClicked(x, y, button)) return true;
        return false;
    }

    private static String souls(int value) {
        return value % 20 == 0 ? Integer.toString(value / 20) : String.format(Locale.ROOT, "%.1f", value / 20F);
    }
    @Override public void onInventoryScreenInitTail(LimitedInventoryScreen screen) {
        screen.addRoleWidget(new Panel(screen));
        CharaDialogueOverlay.notebook();
    }

    private static String label(String key, Object... args) {
        return Component.translatable("hud.noellesroles.chara." + key, args).getString();
    }

    private static final class Panel extends AbstractWidget {
        private static final int ROWS = 4;
        private final LimitedInventoryScreen screen;
        private float scale;
        private int page;

        private void layout() {
            int bottom = Math.max(8, Math.min(screen.rolePanelBottom(), screen.height - 66));
            scale = Math.max(.001F, Math.min(1F, Math.min((screen.width - 16) / 304F,
                    (bottom - 7F) / 92)));
            setWidth(Math.round(304 * scale));
            setHeight(Math.round(92 * scale));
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
            if (!(x >= 0 && x < 304 && y >= 0 && y < 92)) return false;
            if (button != 0 || !screen.getMenu().getCarried().isEmpty()) return true;
            onClick(mouseX, mouseY);
            return true;
        }

        @Override public void onClick(double mouseX, double mouseY) {
            if (!CharaHud.isHuman()) return;
            int column = (int) ((mouseX - getX()) / scale), row = (int) ((mouseY - getY()) / scale);
            var state = CharaHud.state();
            if (column >= 113 && row >= 7 && row < 65) {
                int pages = Math.max(1, (state.getCompound("notes").size() + ROWS - 1) / ROWS);
                page = (page + 1) % pages;
                CharaClientArchive.sound(CharaSounds.UI_SELECT);
            } else if (column >= 7 && column < 110 && row >= 7 && row < 64) {
                int index = (row - 7) / 19;
                if (row >= 7 + index * 19 + 17) return;
                if (index > 0 && state.getInt("stage") < 2) return;
                ClientPlayNetworking.send(new CharaPackets.Action(CharaPackets.Choice.values()[index]));
                CharaClientArchive.sound(CharaSounds.UI_SELECT);
            }
        }

        private void line(GuiGraphics graphics, String value, int left, int top, int color, int width) {
            CharaFont.fit(graphics, value, left, top, width, color, false);
        }

        private void reading(GuiGraphics graphics, String clue, int top) {
            int divider = clue.indexOf(':');
            if (divider > 0) {
                try {
                    int atk = Integer.parseInt(clue, 0, divider, 10);
                    int def = Integer.parseInt(clue, divider + 1, clue.length(), 10);
                    int color = atk >= 15 ? 0xFFFF5050 : atk >= 8 ? 0xFFFFBC45 : def >= 10 ? 0xFF7AD7FF : -1;
                    line(graphics, "ATK " + atk + "  DEF " + def, 199, top, color, 81);
                    return;
                } catch (NumberFormatException ignored) {
                    clue = "";
                }
            }
            String text = switch (clue) {
                case "guard" -> label("guard_label");
                case "blood", "clear" -> label(clue);
                default -> "—";
            };
            line(graphics, text, 199, top, clue.equals("blood") ? 0xFFFF5050 : -1, 81);
        }

        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            var state = CharaHud.state();
            if (state.isEmpty()) return;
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
                else
                    line(graphics, label("growth", state.getInt("hope"), spared, required), 8, 66, -1, 288);
                String status = state.getBoolean("star") ? "star_auto" : state.getBoolean("peaceSaved") ? "spent" : "star_unused";
                line(graphics, star + "  " + label(status), 8, 78, 0xFFFFDD78, 134);
                CharaFont.fit(graphics, label("frisk_no_food"), 146, 78, 150, 0xFFA8A29A, true);
            } else {
                line(graphics, label("souls", state.getInt("lv"), souls(state.getInt("souls")), souls(state.getInt("threshold"))), 9, 8, 0xFFFF4747, 230);
                line(graphics, label("milestones"), 9, 22, -1, 288);
                line(graphics, label("trial", state.getInt("judges"), state.getInt("limit")), 9, 36, 0xFFFFBC45, 288);
                line(graphics, label("alive", state.getInt("survivors")), 9, 50, -1, 288);
                line(graphics, label("rival", state.getString("rival").isEmpty() ? "—" : state.getString("rival")), 9, 64, 0xFFFF9090, 288);
                int loadSec = (state.getInt("load") + 19) / 20;
                String loadText = loadSec > 0 ? label("load", loadSec) : label("load_ready");
                line(graphics, star + "  " + loadText, 8, 78, 0xFFFFDD78, 134);
                int left = state.getInt("healsLeft"), seconds = (state.getInt("healCd") + 19) / 20;
                String food = left == 0 ? label("food_limit") : seconds > 0
                        ? label("food_cooldown", left, seconds) : label("food_ready", left);
                CharaFont.fit(graphics, food, 146, 78, 150, left == 0 ? 0xFFBB8888 : 0xFFFFBC45, true);
            }
            if (CharaClientConfig.full() && !CharaHud.isHuman() && (state.getInt("lv") >= 7
                    || CharaClientArchive.isSoulless())) {
                int index = Math.floorMod(state.getInt("lv"), 3);
                line(graphics, CharaClientArchive.text("meta.inv_whisper." + index).getString(),
                        242, 8, 0x88FF2A42, 55);
            }
            graphics.pose().popPose();
        }
    }
}
