package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.lwjgl.glfw.GLFW;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientArchive.*;

public final class CharaEraseChoiceScreen extends Screen {
    private final boolean preview, deciding;
    private long opened, chosen, revealed;
    private boolean upgraded, handingOff;
    void handoff() { handingOff = true; }
    boolean handingOff() { return handingOff; }
    private final boolean victim = CharaAfterlife.won();
    private record History(boolean hijack, String firstSavedName, int loads) {
        String line() {
            if (hijack) return "hijack";
            if (!firstSavedName.isEmpty()) return "saved";
            return loads >= 2 ? "loads" : loads == 0 ? "never" : "";
        }
    }

    private static History pendingHistory;
    private final History history;

    static void remember(net.minecraft.nbt.CompoundTag data) {
        pendingHistory = new History(data.getBoolean("hijack"), data.getString("firstSavedName"),
                data.getInt("finaleLoads"));
    }

    boolean hijacked() { return history != null && history.hijack(); }

    public boolean preview() { return preview; }
    public boolean victim() { return victim; }
    public boolean refused() { return refused; }
    public boolean deciding() { return deciding; }
    private boolean refused, sent, stingPlayed, cutPlayed;
    private static final int CUT_DURATION = 880;

    static float cutPhase() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.screen instanceof CharaEraseChoiceScreen screen && screen.cinematic() && screen.opened > 0) {
            float t = (Util.getMillis() - screen.opened) / (float)CUT_DURATION;
            if (t > 0 && t < 1) return t;
        }
        return 0;
    }

    private boolean cinematic() {
        return deciding && !preview && revealed == 0 && chosen == 0 && CharaEraseTheater.full();
    }

    private void lastCut(GuiGraphics g, float t) {
        int x = width / 2, y = height / 2;
        int shade = Math.round(148 * Math.min(1F, t * 4));
        g.fill(0, 0, width, height, shade << 24);
        if (t >= .42F && !cutPlayed) {
            sound(CUT_BUTTON);
            cutPlayed = true;
        }
        if (t > .11F && t < .6F)
            (t < .43F ? CharaSprite.HEART : CharaSprite.HEART_BREAK).draw(g, 0, x, y, 1.35F);
        float extend = Math.clamp((t - .19F) * 4.9F, 0F, 1F);
        float flash = Math.clamp(1 - (t - .42F) * 4.6F, 0F, 1F);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-23));
        int end = Math.round((extend * 2 - 1) * width);
        if (t >= .19F) g.fill(-width, -1, end, 1, 0xFFFF1138);
        if (t >= .42F) {
            float sweep = Math.clamp((t - .42F) / .52F, 0F, 1F);
            int gap = 1 + Math.round(sweep * sweep * (width + height) * .57F);
            g.fill(-width, -gap, width, gap, 0xFF000000);
            int core = Math.round(flash * height * .036F);
            if (core > 0) g.fill(-width, -core, width, core, -1);
            for (int side = -1; side <= 1; side += 2)
                g.fill(-width, side * gap, width, side * gap + 1, 0xFFEA0828);
        }
        g.pose().popPose();
        if (t >= .49F && t < .935F) {
            float u = (t - .49F) / .445F;
            for (int i = -8; i <= 8; i++) {
                int dir = i % 2 == 0 ? 1 : -1;
                float px = x + i * width * (.014F + .056F * u);
                float py = y - (px - x) * .425F + dir * (8 + u * u * (height * .43F + 13 * (i & 3)));
                g.setColor(1, .045F, .13F, Math.min(1, 3 * (1 - u)));
                CharaSprite.DMG_NUM.draw(g, 9, px, py, .32F + (i & 3) * .07F);
            }
            g.setColor(1, 1, 1, 1);
        }
        if (t > .84F) g.fill(0, 0, width, height, Math.clamp((int)((t - .84F) * 1700), 0, 255) << 24);
    }
    private String line;
    private int typed, selectedIndex;

    CharaEraseChoiceScreen(boolean preview, boolean deciding) {
        super(text("contract"));
        this.preview = preview;
        this.deciding = deciding;
        history = deciding && !preview ? pendingHistory : null;
        pendingHistory = null;
    }

    @Override protected void init() {
        if (opened == 0) {
            opened = Util.getMillis();
            String memory = history == null ? "" : history.line();
            line = msg("greet") + (!memory.isEmpty() ? "\n" + msg(memory) : "")
                    + "\n" + msg("end");
            if (!deciding) silence();
        }
        if (!deciding || chosen != 0) return;
        addRenderableWidget(new Choice(0, "erase_button", button -> choose(false)));
        addRenderableWidget(new Choice(1, "do_not", button -> choose(true)));
    }

    private boolean skip() {
        if (!deciding || chosen != 0 || revealed != 0) return false;
        if (Util.getMillis() - opened < intro()) return true;
        typed = CharaFont.plain(line).length();
        revealed = Util.getMillis();
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        return chosen != 0 || skip() || super.mouseClicked(x, y, button);
    }

    private void choose(boolean refuse) {
        if (chosen != 0 || skip()) return;
        chosen = Util.getMillis();
        refused = refuse;
        stingPlayed = false;
        if (!preview) send(refuse ? CharaPackets.SoulAction.REFUSE_ERASE : CharaPackets.SoulAction.ACCEPT_ERASE);
        typed = 0;
        clearWidgets();
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (chosen != 0) return true;
        if (deciding && chosen == 0) {
            if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A
                    || keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
                int next = (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) ? 0 : 1;
                if (next != selectedIndex) {
                    selectedIndex = next;
                    sound(UI_HOVER);
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER
                    || keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_Z) {
                if (skip()) return true;
                sound(UI_SELECT);
                choose(selectedIndex == 1);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private int intro() { return (preview || !CharaEraseTheater.full() ? 0 : CUT_DURATION) + 1200; }

    private String msg(String key) { return text("finale." + key).getString(); }

    private void silence() {
        var sounds = minecraft.getSoundManager();
        for (var source : net.minecraft.sounds.SoundSource.values())
            if (source != net.minecraft.sounds.SoundSource.MASTER && source != net.minecraft.sounds.SoundSource.VOICE)
                sounds.stop(null, source);
    }

    @Override public void tick() {
        long now = Util.getMillis();
        if (chosen != 0 && refused && !stingPlayed && now - chosen >= 3440) {
            stingPlayed = true;
            if (CharaClientConfig.enabled()) sound(FEAR_STING);
        }
        if (sent || !(chosen != 0 && now - chosen >= (refused ? 3550 : 2320)
                || preview && chosen == 0 && now - opened >= 14000)) return;
        sent = true;
        if (preview) {
            minecraft.setScreen(null);
            CharaCombatOverlay.previewErase();
        } else send(CharaPackets.SoulAction.ADVANCE);
    }

    private final class Choice extends Button {
        private final int index;
        private boolean over;

        Choice(int index, String key, OnPress action) {
            super(CharaEraseChoiceScreen.this.width / 2 + (index == 0 ? -146 : 6),
                    CharaEraseChoiceScreen.this.height - 40, 140, 28, text(key), action, DEFAULT_NARRATION);
            this.index = index;
        }

        @Override public void playDownSound(SoundManager manager) { sound(UI_SELECT); }

        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean hovered = isHovered();
            if (hovered && !over) {
                if (selectedIndex != index) selectedIndex = index;
                sound(UI_HOVER);
            }
            over = hovered;
            boolean active = selectedIndex == index;
            int labelWidth = font.width(getMessage());
            int centerX = getX() + width / 2;
            if (active) CharaSprite.HEART.draw(graphics, 0, centerX - labelWidth / 2F - 14, getY() + 14, .75F);
            graphics.drawCenteredString(font, getMessage(), centerX, getY() + 10, active ? 0xFFFFFF00 : -1);
        }
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return preview; }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        long age = now - opened;
        if (!deciding) {
            waiting(graphics, age);
            return;
        }
        boolean cut = cinematic();
        if (cut && age < CUT_DURATION) {
            lastCut(graphics, age / (float)CUT_DURATION);
            return;
        }
        if (!upgraded) {
            upgraded = true;
            silence();
            if (CharaClientConfig.enabled()) sound(LEVEL_UP);
        }
        graphics.fill(0, 0, width, height, 0xFF000000);
        int x = width / 2, y = height / 2;
        if (chosen != 0) {
            answer(graphics, now - chosen, x, y);
            return;
        }
        long elapsed = age - intro();
        float bloom = Math.clamp((elapsed + 1200) / 310F, 0, 1);
        int rise = Math.round(Math.clamp((elapsed + 240) / 380F, 0, 1) * 34);
        CharaSprite.HEART.draw(graphics, 0, x, y - rise, bloom * (2.3F + .12F * (float)Math.cos(age * .007)));
        if (elapsed < 0) {
            center(graphics, "LV 19 → LV 20", y + 26, 0xFFFF263E);
            if (elapsed > -890) center(graphics, msg("quiet"), y + 42, -1);
            return;
        }
        String plain = CharaFont.plain(line);
        int count = revealed == 0 ? Math.min(plain.length(), (int)(elapsed / 32)) : plain.length();
        if (count > typed) CharaDialogueOverlay.voice(plain.charAt(count - 1), TXT_CHARA);
        typed = count;
        int w = Math.min(410, width - 24);
        int box = font.wordWrapHeight(CharaFont.text(plain), w - 24) + 22;
        int top = height - box - 48;
        CharaSprite.box(graphics, x - w / 2, top, w, box);
        graphics.drawWordWrap(font, CharaFont.rich(line, count), x - w / 2 + 12, top + 10, w - 24, -1);
        if (count == plain.length()) {
            if (revealed == 0) revealed = now;
            graphics.setColor(1, 1, 1, Math.clamp((now - revealed) / 180F, 0, 1));
            super.render(graphics, mouseX, mouseY, delta);
            graphics.setColor(1, 1, 1, 1);
        }
    }

    private void center(GuiGraphics g, String value, int y, int color) {
        g.drawCenteredString(font, CharaFont.text(value), width / 2, y, color);
    }

    private void waiting(GuiGraphics g, long age) {
        int x = width / 2, y = height / 2;
        g.fill(0, 0, width, height, Math.clamp((int)(age * .52), 0, 255) << 24);
        if (!victim) {
            if (age > 490) center(g, msg("carriage"), y, -1);
        } else if (age < 1600) {
            center(g, msg("zero"), 16, -1);
            CharaAfterlife.whiteHeart(g, x, y, Math.clamp((1600 - age) / 610F, 0, 1));
            if (age > 300) center(g, msg("stopped"), y + 22, -1);
        } else {
            center(g, minecraft.player.getScoreboardName() + (age % 1100 < 600 ? "_" : " "), y - 4, -1);
            center(g, msg(age > 7600 ? "still" : "name"), y + 20, -1);
        }
    }

    private void answer(GuiGraphics g, long ms, int x, int y) {
        if (!refused) {
            float t = Math.clamp((ms - 690) / 870F, 0, 1);
            if (t < 1) {
                g.pose().pushPose();
                g.pose().translate(x, y - 34 * (1 - t), 0);
                g.pose().scale(1 - t, 1 + t * .7F, 1);
                CharaSprite.HEART.draw(g, 0, 0, 0, 2.3F);
                g.pose().popPose();
            }
            if (t > .7F) g.fill(x - 1, y - 26, x + 1, y + 26, 0xFFFF152D);
            if (ms < 2200) center(g, msg(ms < 710 ? "knew" : ms < 1560 ? "thanks" : "bye"), y + 44, -1);
            return;
        }
        if (ms >= 3440) {
            if (ms < 3550 && CharaEraseTheater.full()) g.fill(0, 0, width, height, 0xFFFFE4E6);
            return;
        }
        String yes = text("erase_button").getString(), no = text("do_not").getString();
        float t = Math.clamp((ms - 900) / 2200F, 0, 1);
        t = t * t * (3 - 2 * t);
        int ny = height - 30;
        int dx = x + 76 - font.width(no) / 2 - 14;
        int end = x - 76 - font.width(yes) / 2 - 14;
        int keep = Math.clamp((int)((1060 - ms) * no.length() / 520), 0, no.length());
        g.drawString(font, CharaFont.text(no.substring(0, keep)), dx + 14, ny, -1);
        g.drawString(font, CharaFont.text(yes), end + 14, ny, ms > 3260 ? 0xFFFF233A : -1);
        CharaSprite.HEART.draw(g, 0, dx + t * (end - dx), ny + 4, .75F);
        center(g, msg(ms < 880 ? "pause" : ms < 1570 ? "strange" : ms < 2370 ? "since" : "control"),
                y, ms >= 2370 ? 0xFFFF263E : -1);
    }
}
