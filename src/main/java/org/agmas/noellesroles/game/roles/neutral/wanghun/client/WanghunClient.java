package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 公共阶段缓存仅负责显示，所有技能、时间和胜负由服务端判定。 */
public final class WanghunClient {
    public static final int VISION_COLOR = 0xCF2948;
    static final Map<UUID, CompoundTag> states = new HashMap<>();
    private static Object world;
    private static float fade,previousFade;
    private WanghunClient() {}

    public static void register() {
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(WanghunChainTarget.TYPE,
                context->new net.minecraft.client.renderer.entity.EntityRenderer<WanghunChainTarget>(context){
                    @Override public net.minecraft.resources.ResourceLocation getTextureLocation(WanghunChainTarget entity){return org.agmas.noellesroles.Noellesroles.id("textures/misc/wanghun_white.png");}
                });
        WraithStashManager.setClientProbe(WanghunClient::stashed);
        WanghunRole.setClientMarkProbe(id -> states.values().stream().anyMatch(t -> t.hasUUID("mark") && t.getUUID("mark").equals(id)));
        ClientPlayNetworking.registerGlobalReceiver(WanghunPackets.State.ID, (packet, context) -> context.client().execute(() -> {
            var client = context.client();
            if (client.level == null) return;
            if (world != client.level) { clear(); world = client.level; }
            var tag = packet.data();
            if(tag.getBoolean("stats")){WanghunStatsScreen.receive(tag);return;}
            if (!client.level.dimension().location().toString().equals(tag.getString("dimension"))) return;
            if (tag.getBoolean("privateMark")) { WanghunMarkEffects.receive(tag); return; }
            if (tag.contains("effect")) { WanghunWorldEffects.effect(tag); return; }
            if (tag.getBoolean("thrust")) { WanghunWorldEffects.thrust(tag); return; }
            var previous=states.get(tag.getUUID("owner"));
            if (previous == null || !previous.getString("phase").equals(tag.getString("phase"))
                    || !java.util.Objects.equals(previous.get("mark"), tag.get("mark")))
                io.wifi.starrailexpress.util.ClientHighlightCache.clearOnClient(client.player);
            if(previous!=null&&(previous.getInt("revision")!=tag.getInt("revision")||previous.getLong("generation")!=tag.getLong("generation"))){
                WanghunWorldEffects.clear();WanghunMusic.clear();BloodScytheClient.clear();WanghunMarkEffects.clear();
                WanghunStageHud.clear();
                WanghunWallEyes.clear();
            }
            states.put(tag.getUUID("owner"), tag.copy());
            WanghunWorldEffects.state(tag);
            WanghunStageHud.receive(tag);
        }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (world != client.level) { clear(); world = client.level; }
            boolean active = trial();
            previousFade=fade;fade = Math.clamp(fade + (active ? .1F : -.2F), 0, 1);
            WanghunWorldEffects.tick(client, active);
            WanghunBloodRain.tick(client, active);
            WanghunWallEyes.tick(client);
            WanghunMusic.tick(client);
            WanghunMarkEffects.tick(client);
            if (client.level != null && SREClient.gameComponent != null && !SREClient.gameComponent.isRunning()) {
                WanghunStageHud.finishRound();
                clearGameplay(); world = client.level;
            }
            WanghunStageHud.tick();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        HudRenderCallback.EVENT.register((graphics, timer) -> hud(graphics,timer.getGameTimeDeltaPartialTick(false)));
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client,screen,width,height)->
                net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register((rendered,g,mouseX,mouseY,partial)->{
                    if(client.level!=null&&WanghunStageHud.ending())WanghunStageHud.render(g,partial);
                }));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WanghunWorldEffects::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WanghunBloodRain::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WanghunWallEyes::render);
        var visionPhase = org.agmas.noellesroles.Noellesroles.id("wanghun_private_vision");
        io.wifi.starrailexpress.event.OnGetInstinctHighlight.EVENT.addPhaseOrdering(visionPhase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        io.wifi.starrailexpress.event.OnGetInstinctHighlight.EVENT.register(visionPhase, (entity, enabled) ->
                secondPhaseTarget(entity) || markedTarget(entity) ? VISION_COLOR : hidden(entity) ? -2 : -1);
    }

    private static void clearGameplay() { states.clear(); fade = previousFade = 0; WanghunWorldEffects.clear(); WanghunMusic.clear(); WanghunMarkEffects.clear(); WanghunBloodRain.clear(); WanghunWallEyes.clear(); }
    public static void clear() { clearGameplay(); WanghunStageHud.clear(); WanghunWallEyes.clear(); }

    /** 召唤与审判自动透视全部有效对手，仅亡魂本人客户端着色，不给目标设置全局发光。 */
    public static boolean secondPhaseTarget(Entity entity) {
        var client = Minecraft.getInstance();
        if (client.level == null || !WanghunRole.rawAlive(client.player) || !(entity instanceof Player target)
                || target == client.player || target.level() != client.level || !WanghunRole.rawAlive(target)
                || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()
                || SREClient.gameComponent.getRole(target) == null || stashed(target.getUUID())
                || stashed(client.player.getUUID())) return false;
        var data = WanghunRole.data(client.player);
        return data != null && data.secondPhase();
    }

    /** 仅本地亡魂透视自己的有效印记，不打开本能或给目标施加全局发光。 */
    public static boolean markedTarget(Entity entity) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || !(entity instanceof Player target)
                || target == client.player || !target.isAlive() || target.isSpectator() || target.level() != client.level
                || client.player.isSpectator() || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()
                || stashed(target.getUUID())) return false;
        var data = WanghunRole.data(client.player);
        return data != null && (data.phase == WanghunRules.Phase.PHASE_ONE || data.phase == WanghunRules.Phase.SUMMONING)
                && target.getUUID().equals(data.mark);
    }

    /** 禁用态、实际冷却和就绪文本分别显示，避免倒计时归零仍显示零秒。 */
    public static Component cooldownText(long ticks, boolean available) {
        if (!available) return Component.translatable("hud.noellesroles.wanghun.unavailable");
        return ticks <= 0 ? Component.translatable("hud.noellesroles.wanghun.skill_ready")
                : Component.translatable("hud.noellesroles.wanghun.cooldown_remaining", (ticks + 19) / 20);
    }
    public static boolean stashed(UUID id) {
        for (var tag : states.values()) {
            var list = tag.getList("stash", 8);
            for (int i = 0; i < list.size(); i++) if (list.getString(i).equals(id.toString())) return true;
        }
        return false;
    }
    public static boolean trial() {
        return states.values().stream().anyMatch(t -> "TRIAL".equals(t.getString("phase")));
    }

    /** 每个观察者独立决定实体和名牌是否渲染，不影响实体命中盒。 */
    public static boolean hidden(Entity entity) {
        return hidden(entity, Minecraft.getInstance().player);
    }

    /** 可见性查询必须使用传入的观察者，避免镜头及其他模组查询串用本地玩家。 */
    public static boolean hidden(Entity entity, Player observer) {
        var client = Minecraft.getInstance();
        if (!(entity instanceof Player target) || observer == null || target == observer
                || observer.isSpectator() || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) return false;
        var state = states.get(target.getUUID());
        var targetRole = SREClient.gameComponent.getRole(target);
        if (targetRole != null && !(targetRole instanceof WanghunRole)) return false;
        boolean first = state != null ? "PHASE_ONE".equals(state.getString("phase"))
                : targetRole instanceof WanghunRole;
        if (!first || CharaRole.isGenocideActive(observer)) return false;
        var role = SREClient.gameComponent.getRole(observer);
        return WanghunRules.hiddenFrom(WanghunRules.Phase.PHASE_ONE, role != null && role.canUseKiller(),
                io.wifi.starrailexpress.cca.SREGameTimeComponent.KEY.get(observer.level()).getTime(),
                io.wifi.starrailexpress.cca.SREPlayerMoodComponent.KEY.get(observer).getMood(),
                observer.getBoundingBox().getCenter().distanceToSqr(target.getBoundingBox().getCenter()));
    }

    private static String clock(long ticks) {
        long seconds = Math.max(0, (ticks + 19) / 20);
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static void hud(GuiGraphics g,float partial) {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        if (client.screen != null) return;
        int width = g.guiWidth(), height = g.guiHeight();
        float visualFade=net.minecraft.util.Mth.lerp(partial,previousFade,fade);
        if (visualFade > 0) {
            // 两层独立呼吸的边缘渐变，不接管现有后处理器，也不覆盖中心准星。
            double time = ((double)client.level.getGameTime()+partial) / 20D;
            edge(g, width, height, .23F + .02F * (float) Math.sin(time * 1.7),
                    visualFade * (.30F + .035F * (float) Math.sin(time * 1.7)), 0x59051A);
            edge(g, width, height, .095F + .012F * (float) Math.sin(time * 2.1 + 1),
                    visualFade * (.33F + .05F * (float) Math.sin(time * 2.1 + 1)), 0xE21A32);
        }
        WanghunStageHud.render(g,partial);
        var data = WanghunRole.data(client.player);
        if (data == null || data.phase == WanghunRules.Phase.FINISHED || client.player.isSpectator()) return;
        var lines = new java.util.ArrayList<Component>();
        lines.add(Component.translatable("hud.noellesroles.wanghun.phase." + data.phase.name().toLowerCase(java.util.Locale.ROOT)));
        lines.add(Component.translatable("hud.noellesroles.wanghun.progress", data.sacrificeCount));
        var definitions = RoleSkill.getSelectableDefinitions(SREClient.gameComponent.getRole(client.player));
        var ability = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.get(client.player);
        int selected = ability.getSelectedSkill();
        if (data.phase == WanghunRules.Phase.TRIAL && data.shieldBroken) {
            lines.add(Component.translatable("hud.noellesroles.wanghun.blessing"));
            lines.add(Component.translatable("skill.noellesroles.wanghun.scythe"));
            long cooldown = Math.round(client.player.getCooldowns().getCooldownPercent(BloodScytheAssets.ITEM, 0) * WanghunRules.SCYTHE_COOLDOWN);
            lines.add(cooldownText(cooldown, true));
        } else if (selected >= 0 && selected < definitions.size()) {
            var skill = definitions.get(selected);
            long now = client.level.getGameTime();
            long cooldown = selected == 0 ? data.markReady - now : selected == 1 ? data.chainReady - now
                    : selected == 3 ? data.thrustReady - now : 0;
            lines.add(Component.translatable(skill.nameKey()));
            lines.add(cooldownText(cooldown, data.selectableSlots().contains(selected)));
        }
        if (data.phase == WanghunRules.Phase.PHASE_ONE && data.sacrificeCount >= WanghunRules.SACRIFICES)
            lines.add(Component.translatable("hud.noellesroles.wanghun.ready"));
        if (data.phase == WanghunRules.Phase.TRIAL) {
            lines.add(Component.translatable("hud.noellesroles.wanghun.holes", data.remainingHoles()));
            if(!data.shieldBroken&&data.remainingHoles()==0)
                lines.add(Component.translatable("hud.noellesroles.wanghun.blessing_ready"));
            if (data.shieldBroken) lines.add(Component.translatable("hud.noellesroles.wanghun.scythe",
                    data.scytheKills, String.format(java.util.Locale.ROOT, "%.1f", data.bloodScytheReachBonus())));
        }
        lines.add(Component.translatable("hud.noellesroles.wanghun.switch_hint",
                org.agmas.noellesroles.client.NoellesrolesClient.abilityBind.getTranslatedKeyMessage()));
        float scale = 1.3F;
        int wrapWidth = Math.max(100, Math.min(220, (int)((width - 36) / scale) - 16));
        var wrapped = new java.util.ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (var line : lines) wrapped.addAll(client.font.split(line, wrapWidth));
        int panelWidth = Math.max(154, wrapped.stream().mapToInt(client.font::width).max().orElse(154)) + 16;
        int panelHeight = 30 + wrapped.size() * 12;
        float y = Math.max(6, height - 38 - panelHeight * scale);
        g.pose().pushPose();
        g.pose().translate(10, y, 0); g.pose().scale(scale, scale, 1);
        g.fill(0, 0, panelWidth, panelHeight, 0xB5120B14);
        g.fill(0, 0, 2, panelHeight, 0xFF9B3049);
        g.blitSprite(org.agmas.noellesroles.Noellesroles.id("hud/mood_wanghun"), 8, 5, 14, 17);
        g.drawString(client.font, Component.translatable("announcement.star.role.wanghun"), 28, 10, 0xFFFFD4DB);
        for (int i = 0; i < wrapped.size(); i++) g.drawString(client.font, wrapped.get(i), 8, 27 + i * 12, 0xFFF0A0A7);
        g.pose().popPose();
        // 审判音乐由同一份服务端阶段状态驱动，独立于 HUD 是否显示。
    }

    private static void edge(GuiGraphics g, int w, int h, float size, float opacity, int rgb) {
        int band = Math.max(1, (int) (Math.min(w, h) * size));
        for (int i = 0; i < band; i += 2) {
            float u = 1F - i / (float) band;
            int color = ((int) (255 * opacity * u * u) << 24) | rgb;
            g.fill(i, i, w - i, i + 2, color);
            g.fill(i, h - i - 2, w - i, h - i, color);
            g.fill(i, i + 2, i + 2, h - i - 2, color);
            g.fill(w - i - 2, i + 2, w - i, h - i - 2, color);
        }
    }
}
