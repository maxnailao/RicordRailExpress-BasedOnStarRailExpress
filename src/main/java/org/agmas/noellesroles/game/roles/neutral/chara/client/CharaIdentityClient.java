package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.Util;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.ClientAmonState;
import org.agmas.noellesroles.client.ClientEmbalmerState;
import org.agmas.noellesroles.client.ClientSkincrawlerState;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

public final class CharaIdentityClient {
    private static final ResourceLocation VESSEL_SKIN = Noellesroles.id("textures/entity/chara_vessel.png");
    public record Form(int lv, int stage, int hp, int maxHp, boolean soulless) {}
    private record JumpCue(String text, long untilMs) {}
    private enum Mode { NORMAL, FRISK, CHARA, GLITCH, HOST, NINES }
    private record Sample(Mode mode, boolean useVesselSkin, int lv) {}
    private static final Map<UUID, Form> forms = new HashMap<>();
    private static Map<UUID, Form> lastRoundForms = Map.of();
    private static final Map<UUID, JumpCue> jumpCues = new HashMap<>();
    private static final Map<UUID, Long> skinFlashUntil = new HashMap<>();
    private static Map<UUID, Boolean> settlement = Map.of();
    private static long now;
    private static boolean renderingSkinPreview;
    private static long previewFlashStartMs, previewFlashEndMs, nextPreviewFlashMs;

    static void beginFrame() { now = Util.getMillis(); }

    static void clear(boolean reset) {
        if (reset) {
            resetSkinPreviewFlash();
            lastRoundForms = Map.of();
            settlement = Map.of();
        }
        else if (!forms.isEmpty()) lastRoundForms = Map.copyOf(forms);
        forms.clear();
        jumpCues.clear();
        skinFlashUntil.clear();
    }

    static boolean receive(CompoundTag tag) {
        if (tag.getBoolean("charaRoundStart")) clear(true);
        else if (tag.contains("charaSettlement")) {
            var result = tag.getCompound("charaSettlement");
            var identities = new HashMap<UUID, Boolean>();
            for (String key : result.getAllKeys()) identities.put(UUID.fromString(key), result.getBoolean(key));
            settlement = Map.copyOf(identities);
        } else if (tag.hasUUID("skinFlash")) {
            skinFlashUntil.put(tag.getUUID("skinFlash"), Util.getMillis() + tag.getInt("skinFlashMs"));
            CharaMusicClient.glitch(.34F, 600L);
        } else if (tag.contains("charaForms")) {
            var next = new HashMap<UUID, Form>();
            for (var item : tag.getList("charaForms", 10)) {
                var entry = (CompoundTag) item;
                UUID id = entry.getUUID("id");
                int lv = entry.getInt("lv");
                next.put(id, new Form(lv, entry.getInt("stage"), entry.getInt("hp"),
                        entry.getInt("maxHp"), entry.getBoolean("soulless")));
                var old = forms.get(id);
                if (old != null && lv > old.lv) {
                    String cue = lv == 2 ? "SOUL OVERWRITTEN" : lv == 19 ? "GENOCIDE PLAN" : "LV UP";
                    jumpCues.put(id, new JumpCue(cue, Util.getMillis() + 1100));
                }
            }
            forms.clear();
            forms.putAll(next);
            jumpCues.keySet().retainAll(forms.keySet());
        } else return false;
        return true;
    }

    private static Sample sample(UUID id, boolean spectator) {
        var f = spectator ? forms.get(id) : null;
        int lv = CharaEffects.isGenocideOwner(id) ? 19 : f == null ? 0 : f.lv;
        if (!CharaClientConfig.enabled()) return new Sample(lv >= 19 ? Mode.CHARA : Mode.NORMAL, false, lv);
        long t = now + Integer.toUnsignedLong(id.hashCode());
        Mode mode = Mode.NORMAL;
        if (lv >= 19) {
            long phase = t % 3400;
            mode = phase < 140 ? Mode.HOST : phase < 220 ? Mode.NINES : Mode.CHARA;
            return new Sample(mode, t % 5200 >= 90, lv);
        }
        if (lv == 1) {
            if (f.soulless && t % 7000 < 120) mode = Mode.CHARA;
            else if (t % 3500 >= 3050) mode = Mode.FRISK;
        } else if (lv >= 2 && lv <= 6) {
            long phase = t % 2200 - (t / 2200 * 137 % 501);
            if (phase >= 0 && phase < 580)
                mode = phase < 80 ? Mode.GLITCH : phase < 430 ? Mode.CHARA : Mode.FRISK;
        } else if (lv >= 7) {
            long phase = t % 2000;
            mode = phase < 70 ? Mode.GLITCH : phase < 870 + (lv - 7) * 700 / 11 ? Mode.CHARA : Mode.NORMAL;
        }
        return new Sample(mode, mode == Mode.CHARA || skinFlashUntil.getOrDefault(id, 0L) > now, lv);
    }

    private static boolean disguised(Player target) {
        UUID id = target.getUUID();
        return target.hasEffect(ModEffects.DISGUISE) || ModRoles.isLooseEndVariant(RoleUtils.getPlayerRole(target))
                || MorphlingPlayerComponent.KEY.get(target).getMorphTicks() > 0
                || ClientAmonState.disguiseTargetFor(id) != null || ClientSkincrawlerState.stolenSkinFor(id) != null
                || ClientEmbalmerState.replacement(id) != null;
    }

    private static boolean spectatorView() {
        return SREClient.isPlayerSpectatingOrCreative()
                && !org.agmas.noellesroles.client.HuanlingClient.isPossessing();
    }

    public static void beginSkinPreviewRender(Player target) {
        if (!CharaClientConfig.full() || CharaMetaMemory.inCalm() || !CharaClientArchive.isSoulless()
                || target != Minecraft.getInstance().player) return;
        long t = Util.getMillis();
        if (nextPreviewFlashMs == 0) nextPreviewFlashMs = t + ThreadLocalRandom.current().nextLong(12_000L, 18_001L);
        if (t >= nextPreviewFlashMs) {
            previewFlashStartMs = t;
            previewFlashEndMs = t + 150L;
            nextPreviewFlashMs = t + ThreadLocalRandom.current().nextLong(12_000L, 18_001L);
        }
        renderingSkinPreview = true;
    }

    public static void endSkinPreviewRender() { renderingSkinPreview = false; }

    public static void resetSkinPreviewFlash() {
        renderingSkinPreview = false;
        previewFlashStartMs = previewFlashEndMs = nextPreviewFlashMs = 0;
    }

    private static boolean shouldUseVesselSkin(Player target) {
        if (renderingSkinPreview && CharaClientConfig.full() && !CharaMetaMemory.inCalm()
                && CharaClientArchive.isSoulless() && target == Minecraft.getInstance().player) {
            long t = Util.getMillis();
            if (t >= previewFlashStartMs && t < previewFlashEndMs) return true;
        }
        return CharaClientConfig.enabled() && SREClient.gameComponent != null && SREClient.gameComponent.isRunning()
                && GameUtils.isPlayerAliveAndSurvival(target)
                && sample(target.getUUID(), spectatorView()).useVesselSkin && !disguised(target);
    }

    private static Component name(Player target, boolean spectator) {
        var s = sample(target.getUUID(), spectator);
        String raw = target.getScoreboardName();
        return switch (s.mode) {
            case NORMAL -> s.lv >= 7 ? Component.literal(raw).withColor(0xBE858A) : null;
            case FRISK -> CharaFont.text("Frisk").withColor(s.lv == 1 ? 0xFFDA69 : 0xB19874);
            case CHARA -> CharaFont.text("Chara").withColor(0xFF263E);
            case HOST -> Component.literal(raw).withStyle(net.minecraft.ChatFormatting.STRIKETHROUGH).withColor(0xCB6674);
            case GLITCH -> Component.literal(raw).withStyle(net.minecraft.ChatFormatting.OBFUSCATED).withColor(0xFF263E);
            case NINES -> CharaFont.text("999").withColor(0xFF122C);
        };
    }

    private static Component nametagFor(Player self, Player target) {
        var label = name(target, GameUtils.isPlayerSpectatingOrCreative(self)
                && !org.agmas.noellesroles.client.HuanlingClient.isPossessing());
        return label == null || disguised(target) ? null : label;
    }

    public static Form inspectorState(Player target) {
        return spectatorView() && SREClient.gameComponent != null
                && SREClient.gameComponent.getRole(target) == ModRoles.CHARA ? forms.get(target.getUUID()) : null;
    }

    public static int nameOffset(Player target) {
        if (!CharaClientConfig.enabled() || !spectatorView()) return 0;
        var s = sample(target.getUUID(), true);
        return s.lv >= 7 && s.mode == Mode.NORMAL ? (int) (now / 63 % 3) - 1 : 0;
    }

    public static Component inspectorName(Player target) {
        var label = name(target, true);
        return label == null ? target.getName() : label;
    }

    public static Component spectatorRoleLabel(Player target) {
        var f = inspectorState(target);
        if (f == null) return null;
        var s = sample(target.getUUID(), true);
        if (s.lv >= 2) return CharaFont.text("Chara · LV " + s.lv).withColor(s.lv >= 19 ? 0xFF263E : 0xDF1931);
        if (s.mode == Mode.CHARA) return CharaFont.text("Chara?").withColor(0xFF263E);
        return CharaFont.text("Frisk · HOPE " + "I".repeat(Math.clamp(f.stage, 1, 3))).withColor(0xFFDA69);
    }

    public static boolean frisk(UUID id) {
        var f = lastRoundForms.get(id);
        return !settlement.getOrDefault(id, f == null || f.lv >= 2);
    }

    public static Component settlementName(UUID id, String raw, String prefix, boolean self, boolean erased) {
        var f = lastRoundForms.get(id);
        if (!erased && !settlement.getOrDefault(id, f != null && f.lv >= 2)) return null;
        if (erased) return CharaFont.text("♥ Chara" + (self ? " [你]" : "")).withColor(0xFF263E);
        return CharaFont.text(prefix + "Chara" + (self ? " [你]" : "")).withColor(0xFF263E);
    }

    private static Component jumpCueFor(UUID id) {
        var cue = jumpCues.get(id);
        return cue != null && cue.untilMs > now ? CharaFont.text(cue.text) : null;
    }

    static void register() {
        OnGettingPlayerSkin.EVENT.register(target -> shouldUseVesselSkin(target)
                ? OnGettingPlayerSkin.PlayerSkinResult.playerSkin(VESSEL_SKIN, PlayerSkin.Model.SLIM)
                : OnGettingPlayerSkin.PlayerSkinResult.SKIP);
        OnRenderRoleName.RENDER_PLAYER_NAME.register((self, target, g, delta, font) -> {
            if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) return TrueFalseAndCustomResult.pass();
            var label = nametagFor(self, target);
            return label == null ? TrueFalseAndCustomResult.pass() : TrueFalseAndCustomResult.custom(label);
        });
        OnRenderRoleName.RENDER_PLAYER_EXTRA.register((self, target, g, delta, font) -> {
            if (!GameUtils.isPlayerSpectatingOrCreative(self)
                    || org.agmas.noellesroles.client.HuanlingClient.isPossessing()) return;
            var cue = jumpCueFor(target.getUUID());
            if (cue != null) {
                g.pose().translate(0, 12, 0);
                g.drawString(font, cue, -font.width(cue) / 2, (int) ((now / 80) % 3), 0xFFFF263E);
            }
        });
    }
}
