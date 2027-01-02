package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules;

/** 已确认的地狱裂隙顶部条。服务端决定倒计时，客户端只推进短暂的开合演出。 */
public final class WanghunStageHud {
    private static final double ANIMATION_TICKS = 8;
    private static CompoundTag displayed, outgoing;
    private static double entered, leaving;
    private static boolean victory;
    private static int endingFrames;
    private static final int[] UPPER = new int[64], LOWER = new int[64];
    static {
        for (int i = 0; i < UPPER.length; i++) {
            UPPER[i] = 3 + (i * 17 + i * i * 3) % 5;
            LOWER[i] = 3 + (i * 11 + i * i * 7) % 4;
        }
    }
    private WanghunStageHud() {}
    private static double animationTime() { return Util.getMillis() / 50D; }
    private static float smooth(double t) { t = Math.clamp(t, 0, 1); return (float)(t * t * (3 - 2 * t)); }
    public static void clear() { displayed = outgoing = null; entered = leaving = 0; victory = false; endingFrames = 0; }
    public static boolean active() { return displayed != null || outgoing != null; }
    public static boolean ending() { return outgoing != null && displayed == null; }
    public static int endingFrames() { return endingFrames; }

    /** 只有召唤倒计时中的其他参战者显示反制提示，亡魂、旁观者和收尾动画不显示。 */
    public static Component counterplayHint() {
        var client = Minecraft.getInstance();
        if (displayed == null || !"SUMMONING".equals(displayed.getString("phase"))
                || !org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole.rawAlive(client.player)
                || io.wifi.starrailexpress.client.SREClient.gameComponent == null
                || !io.wifi.starrailexpress.client.SREClient.gameComponent.isRunning()
                || displayed.getUUID("owner").equals(client.player.getUUID())) return null;
        var role = io.wifi.starrailexpress.client.SREClient.gameComponent.getRole(client.player);
        return role == null || role instanceof org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole ? null
                : Component.translatable("hud.noellesroles.wanghun.counterplay").withStyle(net.minecraft.ChatFormatting.RED);
    }

    public static void receive(CompoundTag tag) {
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        String phase = tag.getString("phase");
        boolean active = phase.equals("SUMMONING") || phase.equals("TRIAL");
        double now = animationTime();
        if (active) {
            if (displayed == null || !phase.equals(displayed.getString("phase"))) {
                boolean transition = displayed != null;
                outgoing = displayed; leaving = now; victory = false;
                entered = now + (transition ? ANIMATION_TICKS : 0);
            }
            displayed = tag.copy();
        } else if (displayed != null && tag.getUUID("owner").equals(displayed.getUUID("owner"))) {
            beginEnding(tag.getBoolean("won"));
        }
    }

    private static void beginEnding(boolean won) {
        if (displayed == null) return;
        outgoing = displayed; displayed = null; leaving = animationTime();
        victory = won; endingFrames = 0;
    }

    /** 结算立即清理玩法缓存，保留已经收到的胜负收尾，禁止每刻重新启动。 */
    static void finishRound() { beginEnding(false); }

    /** 即使隐藏 HUD 或打开菜单也回收结束条，动画不依赖已停止的服务器刻。 */
    static void tick() {
        if (outgoing != null && animationTime() - leaving >= ANIMATION_TICKS) outgoing = null;
    }

    public static float remaining(CompoundTag tag, double now) {
        int duration = "SUMMONING".equals(tag.getString("phase")) ? WanghunRules.SUMMON_TICKS : WanghunRules.TRIAL_TICKS;
        return (float)Math.clamp((tag.getLong("end") - now) / duration, 0, 1);
    }

    public static void render(GuiGraphics g, float partial) {
        var client = Minecraft.getInstance();
        if (client.level == null || !active()) return;
        double now = animationTime(), serverNow = (double)client.level.getGameTime() + partial;
        g.pose().pushPose();
        g.pose().setIdentity();
        g.pose().translate(0,0,1000);
        try {
        if (outgoing != null) {
            float t = smooth((now - leaving) / ANIMATION_TICKS);
            draw(g, outgoing, serverNow, now, 1 - t, victory ? 1 + .12F * t : 1 - t,
                    victory ? 1 + t * .65F : 1 - t, victory, false);
            if (t < .99F) endingFrames++;
        }
        if (displayed != null && now >= entered) {
            float t = smooth((now - entered) / ANIMATION_TICKS);
            draw(g, displayed, serverNow, now, t, t, t, false, now - entered < ANIMATION_TICKS);
        }
        } finally {
            g.pose().popPose();
        }
    }

    private static void draw(GuiGraphics g, CompoundTag state, double serverNow, double time, float alpha,
                             float expansion, float aperture, boolean won, boolean opening) {
        if (alpha <= .01F) return;
        var client = Minecraft.getInstance();
        int width = Math.min(256, g.guiWidth() - 32);
        if (width < 16) return;
        float center = g.guiWidth() / 2F, left = center - width / 2F;
        int y = 58;
        float progress = remaining(state, serverNow);
        long seconds = Math.max(0, (long)Math.ceil((state.getLong("end") - serverNow) / 20D));
        String clock = String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
        var title = Component.translatable("hud.noellesroles.wanghun."
                + state.getString("phase").toLowerCase(java.util.Locale.ROOT), "");
        // 标题与时钟保持原比例，只有裂隙从中央撕开。
        int textWidth = client.font.width(title);
        float textScale = Math.min(1F, (g.guiWidth() - 24F) / Math.max(1, textWidth));
        g.pose().pushPose();
        g.pose().translate(center, y - 26, 0); g.pose().scale(textScale, textScale, 1);
        text(g,title,0,0,color(0xFFD1D8,alpha));
        g.pose().popPose();
        text(g,Component.literal(clock),center,y-13,color(0xF4ACB8,alpha));
        float filled = width * progress;
        float pulse = progress < .12F ? .85F + .15F * (float)Math.sin(time * .45) : 1F;
        for (int i = 0; i < UPPER.length; i++) {
            float a = i * width / 64F, b = (i + 1) * width / 64F;
            int x1 = Math.round(center + (left + a - center) * expansion);
            int x2 = Math.round(center + (left + b - center) * expansion);
            if (x2 <= x1) continue;
            int top = y - Math.round(UPPER[i] * aperture), bottom = y + Math.round(LOWER[i] * aperture);
            if (bottom <= top) continue;
            g.fill(RenderType.guiOverlay(),x1, top - 2, x2, bottom + 2, color(0x481027, alpha * .4F));
            g.fill(RenderType.guiOverlay(),x1, top, x2, bottom, color(0x9B2142, alpha * .9F));
            g.fill(RenderType.guiOverlay(),x1, top + 1, x2, bottom - 1, color(0x1C0714, alpha));
            float end = Math.min(b, filled);
            if (end > a) {
                int fx = Math.round(center + (left + end - center) * expansion);
                int shade = net.minecraft.util.Mth.lerpInt((float)i / 63, 0x68, 0xEF);
                int rgb = shade << 16 | (18 + i / 2) << 8 | (47 + i / 2);
                int half = Math.max(1, Math.round(2 * aperture));
                g.fill(RenderType.guiOverlay(),x1, y - half, fx, y + half, color(won ? 0xFF8991 : rgb, alpha * pulse));
                g.fill(RenderType.guiOverlay(),x1, y - half, fx, y - half + 1, color(0xF26376, alpha * pulse));
            }
        }
        // 固定数量的二维余烬，无实体、无网络粒子、无逐帧随机分配。
        for (int i = 0; i < 20; i++) {
            double drift = (time * .7 + i * 37) % width;
            double age = (time * .018 + i * .31) % 1;
            int x = Math.round(center + (float)(left + drift - center) * expansion);
            int py = y + 4 - (int)(age * (won ? 25 : 14));
            float glow = alpha * (float)Math.sin(age * Math.PI) * (drift <= filled ? .8F : .25F);
            g.fill(RenderType.guiOverlay(),x, py, x + 1, py + 2, color(i % 3 == 0 ? 0xFF9A8D : 0xBB2948, glow));
        }
        var hint = state == displayed ? counterplayHint() : null;
        if (hint != null) {
            float scale = Math.min(1F, (g.guiWidth() - 24F) / Math.max(1, client.font.width(hint)));
            g.pose().pushPose();
            g.pose().translate(center, y + 13, 0);
            g.pose().scale(scale, scale, 1);
            text(g, hint, 0, 0, color(0xFF5555, alpha));
            g.pose().popPose();
        }
        if (opening || won) g.fill(RenderType.guiOverlay(),0, 0, g.guiWidth(), 2, color(0xD1445B, alpha * (1 - alpha)));
    }

    private static int color(int rgb, float alpha) { return Math.round(Math.clamp(alpha, 0, 1) * 255) << 24 | rgb; }
    /** 顶部条不参与深度写入，避免局末透明 HUD 的深度遮住裂隙与文字。 */
    private static void text(GuiGraphics g,Component text,float center,int y,int color) {
        var font=Minecraft.getInstance().font;
        font.drawInBatch(text.getVisualOrderText(),center-font.width(text)/2F,y,color,true,g.pose().last().pose(),
                g.bufferSource(),Font.DisplayMode.SEE_THROUGH,0,15728880);
    }
}
