package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.StormStateS2CPacket;
import org.agmas.noellesroles.packet.StormStateS2CPacket.Kind;
import org.agmas.noellesroles.packet.StormStateS2CPacket.Phase;

public final class StormClient {
    private static final StormClient SAND = new StormClient(Kind.SANDSTORM);
    private static final StormClient SNOW = new StormClient(Kind.BLIZZARD);
    private static float outside;
    private final Kind kind;
    private final String id;
    private Phase phase = Phase.IDLE;
    private int remaining, duration, bannerTicks;
    private boolean paused;
    private float strength, finalSnow;
    private WindLoop sound;

    private StormClient(Kind kind) {
        this.kind = kind;
        id = "storm." + kind.key();
    }

    public static void accept(StormStateS2CPacket packet) {
        var storm = packet.kind() == Kind.SANDSTORM ? SAND : SNOW;
        if (packet.phase() == Phase.RESET) {
            clear();
            return;
        }
        boolean changed = storm.phase != packet.phase();
        storm.phase = packet.phase();
        storm.remaining = packet.remaining();
        storm.duration = packet.duration();
        storm.paused = packet.paused();
        if (storm.paused || storm.phase == Phase.IDLE) storm.bannerTicks = 0;
        else if (changed) storm.bannerTicks = 55;
        if (storm.paused) storm.strength = storm.finalSnow = 0;
        if (storm == SAND) updateSight();
        if (storm == SNOW && !storm.active()) {
            NoellesrolesClient.snowguaiActiveType = 0;
            NoellesrolesClient.snowguaiActiveRemainingTicks = 0;
        }
        storm.updateBar();
    }

    private static boolean blocked;

    private static void updateSight() {
        boolean next = blocksSight();
        if (next != blocked) {
            SREClient.cachedHighLightMap.clear();
            if (next) SREClient.instinctLightLevel = SREClient.prevInstinctLightLevel = -.04f;
            blocked = next;
        }
    }

    public static boolean blocksSight() {
        var player = Minecraft.getInstance().player;
        return SAND.active() && player != null && !GameUtils.isPlayerSpectatingOrCreativeIgnoreShitSplit(player);
    }

    public static boolean inStorm() {
        return SAND.active() || SNOW.active();
    }

    private boolean active() {
        return !paused && phase.active();
    }

    public static void tick(ClientLevel world) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        updateSight();
        boolean open = world.canSeeSky(player.blockPosition().above());
        outside = Mth.approach(outside, open ? 1 : 0, 1f / 15);
        SAND.advance(world, open);
        SNOW.advance(world, open);
    }

    private void advance(ClientLevel world, boolean open) {
        if (bannerTicks > 0) bannerTicks--;
        if (!paused && phase != Phase.FINAL && remaining > 1) remaining--;
        if (!paused && (phase.active() || phase == Phase.WARNING)) updateBar();
        strength = Mth.approach(strength, active() ? 1 : 0, 1f / 35);
        finalSnow = Mth.approach(finalSnow, phase == Phase.FINAL && !paused ? 1 : 0, 1f / 35);
        if (active() && (open || phase == Phase.FINAL)) {
            StormVisuals.particles(world, kind, intensity(), phase == Phase.FINAL);
        }
        updateWind();
    }

    private void updateWind() {
        var mc = Minecraft.getInstance();
        var game = SREClient.gameComponent;
        boolean ambient = !inStorm() && game != null && game.isOutsideSoundsAvailable()
                && SREClient.isTrainMoving() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(mc.player)
                && SRE.isSkyVisible(mc.player)
                && (this == SAND ? "sand_storm" : "snow_storm").equals(game.getSceneOutsideSoundType());
        float target = ambient ? .6f : 0;
        if (active()) target = (.10f + .48f * outside) * (SAND.active() && SNOW.active() ? .58f : 1);
        if (!paused && phase == Phase.WARNING && remaining <= 60) {
            target = Math.max(target, (4 - (remaining + 19) / 20) * .1f);
        }
        var manager = mc.getSoundManager();
        if (target > 0 && (sound == null || sound.isStopped())) {
            sound = new WindLoop(kind);
            manager.play(sound);
        }
        if (sound != null) sound.target = target;
    }

    private static final class WindLoop extends AbstractTickableSoundInstance {
        private float target;

        WindLoop(Kind kind) {
            super(kind == Kind.SANDSTORM ? NRSounds.SAND_STORM : NRSounds.SNOW_STORM,
                    SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = relative = true;
            attenuation = Attenuation.NONE;
            volume = .01f;
        }

        @Override
        public void tick() {
            volume = Mth.approach(volume, target, .025f);
            pitch = .82f + outside * .18f;
            if (volume <= 0) stop();
        }
    }

    private float intensity() {
        return strength * Math.max(outside, finalSnow);
    }

    public static float sand() { return SAND.intensity(); }
    public static float snow() { return SNOW.intensity(); }
    public static float snowDistance() { return 24 - 9 * SNOW.finalSnow; }
    public static float wind() { return Math.max(SAND.strength, SNOW.strength) * outside; }

    private void updateBar() {
        var hud = StatusBarHUD.getInstance();
        if (paused || (!phase.active() && phase != Phase.WARNING)) {
            hud.removeStatusBar(id);
            return;
        }
        String key = "hud.sre." + id + (phase == Phase.WARNING ? ".warning" : ".active");
        String label = phase == Phase.FINAL ? Component.translatable("hud.sre.storm.final").getString()
                : Component.translatable(key, (remaining + 19) / 20).getString();
        if (!hud.hasStatusBar(id)) hud.addStatusBar(id, label, () -> 1f, Integer.MAX_VALUE, true);
        hud.updateStatusBar(id, label, (float) remaining / duration);
    }

    public static void render(GuiGraphics graphics, float partial) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null) return;
        StormVisuals.edges(graphics, wind(), SAND.strength > SNOW.strength, mc.player.tickCount + partial);
        int y = Math.max(20, StatusBarHUD.getInstance().getOccupiedBottomEdge() + 5);
        if (SAND.banner(graphics, y, partial)) y += 19;
        SNOW.banner(graphics, y, partial);
    }

    private boolean banner(GuiGraphics g, int y, float partial) {
        if (bannerTicks <= 0 || y + 22 >= g.guiHeight() / 2) return false;
        var text = Component.translatable("message.noellesroles." + kind.key() + "." + phase.key());
        float left = bannerTicks - partial;
        float alpha = Mth.clamp(Math.min((55 - left) / 6, left / 12), 0, 1);
        StormVisuals.banner(g, text, y, alpha, this == SAND);
        return true;
    }

    public static void clear() {
        org.agmas.noellesroles.client.hud.MapStatusBarClientState.set(null, 20, 20);
        SAND.reset();
        SNOW.reset();
        outside = 0;
        blocked = false;
        SREClient.cachedHighLightMap.clear();
        NoellesrolesClient.snowguaiActiveType = 0;
        NoellesrolesClient.snowguaiNextBlizzardTicks = 0;
        NoellesrolesClient.snowguaiActiveRemainingTicks = 0;
    }

    private void reset() {
        StatusBarHUD.getInstance().removeStatusBar(id);
        if (sound != null) Minecraft.getInstance().getSoundManager().stop(sound);
        sound = null;
        paused = false;
        strength = finalSnow = 0;
        duration = remaining = bannerTicks = 0;
        phase = Phase.IDLE;
    }
}
