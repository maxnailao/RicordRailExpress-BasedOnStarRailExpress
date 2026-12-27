package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.role.ModRoles;

import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig.*;

public final class CharaUiMeta {
    private static final int INK = 0xFFD92339;
    private static boolean bellCut;

    private static Minecraft mc() { return Minecraft.getInstance(); }
    private static String id() { return mc().getUser().getName(); }
    private static boolean running() {
        return enabled() && mc().player != null && GameUtils.isGameRunning(mc().player);
    }

    static void atmosphere(CompoundTag tag) {
        bellCut = tag.getBoolean("bellCut");
    }

    static void reset() { bellCut = false; }

    private static void cracks(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int i = 0; i < Math.min(24, h); i++) {
            int dx = i / 3 + (i / 4 % 2 == 0 ? i % 4 : 4 - i % 4);
            g.fill(x + dx, y + i, x + dx + 2, y + i + 1, color);
            g.fill(x + w - dx - 2, y + h - i - 1, x + w - dx, y + h - i, color);
            if (i > 8 && i < 16) g.fill(x + i - 5, y + i, x + i - 4, y + i + 1, color);
        }
    }

    public static void meeting(GuiGraphics g, int x, int y, int w, int h) {
        if (bellCut && running()) cracks(g, x, y, w, h, INK);
    }

    public static void note(GuiGraphics g, int x, int y) {
        if (enabled() && CharaClientArchive.isSoulless()) {
            CharaSprite.HEART.draw(g, 0, x + 12, y + 16, .5F);
            g.drawString(mc().font, CharaClientArchive.text("ink"), x + 20, y + 12, 0x65BD2334, false);
        }
    }

    public static void scar(GuiGraphics g, int x, int y, int size, boolean self, boolean settled) {
        if (!self || !settled || !enabled() || !CharaClientArchive.isSoulless()) return;
        CharaPeace.cross(g, x, y, size, size);
        CharaSprite.HEART_BREAK.draw(g, 0, x + size - 4, y + size - 4, .6F);
    }

    public static void paper(GuiGraphics g, int x, int y, int width, float scale) {
        if (!enabled() || !CharaClientArchive.isLastRoundErased()) return;
        cracks(g, x, y, width, (int) (50 * scale), 0xCC890813);
        g.pose().pushPose();
        g.pose().translate(x, y, 1);
        g.pose().scale(scale, scale, 1);
        g.fill(46, 16, 254, 31, 0xFF28060B);
        CharaSprite.CHARA_HEAD.draw(g, 0, 57, 23, .75F);
        g.drawCenteredString(mc().font, CharaClientArchive.text("paper"), 150, 19, 0xFFFF3343);
        g.pose().popPose();
    }

    public static Component map(GuiGraphics g, String name, int index, int count, int x, int y, int w, int h) {
        if (!enabled() || !CharaClientArchive.isLastRoundErased() || count == 0) return Component.literal(name);
        if (index != Math.floorMod(id().hashCode(), count)) return Component.literal(name);
        cracks(g, x, y, w, h, 0x75950817);
        CharaSprite.HEART_BREAK.draw(g, 0, x + w - 13, y + 12, .85F);
        return CharaFont.text("THE VOID");
    }

    public static void role(GuiGraphics g, SRERole role, boolean focused, int x, int y, int w, int h) {
        if (!enabled() || role == null || role != ModRoles.CHARA) return;
        cracks(g, x, y, w, h, INK);
        g.fill(x + 6, y + h - 4, x + w - 6, y + h - 3, INK);
        CharaSprite.CHARA_HEAD.draw(g, 0, x + w - 12, y + h - 11, .85F);
        if (!focused) return;
        String memory = CharaClientArchive.isSoulless() ? "soul" : CharaClientArchive.wasErased() ? "void"
                : CharaClientArchive.killedChara() ? "killer" : "new";
        var line = CharaClientArchive.text("read." + memory, id());
        int length = mc().font.width(line);
        int left = Math.max(4, Math.min(x + (w - length) / 2, g.guiWidth() - length - 4));
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(left - 3, y + 2, left + length + 3, y + 15, 0xF219090D);
        g.drawString(mc().font, line, left, y + 4, 0xFFFF475A);
        g.pose().popPose();
    }

    public static boolean isCharaId(String id) {
        return ModRoles.CHARA.identifier().toString().equals(id);
    }

    public static void onRateUpChange(String id, int oldRate, int newRate) {
        if (!isCharaId(id) || oldRate == newRate) return;
        if (newRate == 100) CharaDialogueOverlay.react("ui_rateup_max");
        else if (newRate > oldRate) CharaDialogueOverlay.react("ui_rateup_up", newRate);
        else if (newRate == 0) CharaDialogueOverlay.react("ui_rateup_remove");
        else CharaDialogueOverlay.react("ui_rateup_down", newRate);
    }

    public static void onRateUpClear(boolean hadChara) {
        if (hadChara) CharaDialogueOverlay.react("ui_rateup_remove");
    }

    public static void onRateUpToggle(boolean enabled, int charaRate) {
        if (charaRate <= 0) return;
        CharaDialogueOverlay.react(enabled ? "ui_rateup_up" : "ui_rateup_off", charaRate);
    }

    public static void onRateUpViewOpened(boolean enabled, int charaRate) {
        if (enabled && charaRate > 0) CharaDialogueOverlay.react("ui_rateup_view", charaRate);
    }

    public static void onRosterToggle(String id, boolean enabled) {
        if (!isCharaId(id)) return;
        CharaDialogueOverlay.react(enabled ? "ui_roster_on" : "ui_roster_off");
    }

    public static void onRosterClear(boolean hadChara) {
        if (hadChara) CharaDialogueOverlay.react("ui_roster_off");
    }

    public static void onRoleCardPick(SRERole role, boolean locked) {
        if (role != ModRoles.CHARA) return;
        CharaDialogueOverlay.react(locked ? "ui_select_locked" : "ui_select_pick");
    }

    public static void onRoleCardCancel(net.minecraft.resources.ResourceLocation previousRoleId) {
        if (previousRoleId != null && previousRoleId.equals(ModRoles.CHARA.identifier())) {
            CharaDialogueOverlay.react("ui_select_cancel");
        }
    }

    public static void onCustomRolePick(SRERole role) {
        if (role == ModRoles.CHARA) CharaDialogueOverlay.react("ui_select_pick");
    }

    public static void onGamblerPick(SRERole role) {
        if (role == ModRoles.CHARA) CharaDialogueOverlay.react("ui_gambler_pick");
    }

    public static void onMailCleanseChoice(boolean confirmed) {
        CharaDialogueOverlay.react(confirmed ? "ui_mail_burn" : "ui_mail_keep");
    }
}
