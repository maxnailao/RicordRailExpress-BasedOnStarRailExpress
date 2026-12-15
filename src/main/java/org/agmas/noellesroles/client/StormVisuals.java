package org.agmas.noellesroles.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import org.agmas.noellesroles.packet.StormStateS2CPacket.Kind;

final class StormVisuals {
    private static final ParticleOptions DUST = new BlockParticleOption(ParticleTypes.FALLING_DUST,
            Blocks.SAND.defaultBlockState());
    private static final ParticleOptions RED = new BlockParticleOption(ParticleTypes.FALLING_DUST,
            Blocks.RED_SAND.defaultBlockState());

    static void particles(ClientLevel world, Kind kind, float strength, boolean global) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if ((player.tickCount & 1) != 0) return;
        int count = switch (mc.options.particles().get()) {
            case ALL -> 18;
            case DECREASED -> 9;
            case MINIMAL -> 2;
        };
        var random = world.random;
        boolean sand = kind == Kind.SANDSTORM;
        double radius = sand ? 10 : 12;
        for (int i = 0; i < Math.round(count * strength); i++) {
            double x = player.getX() + (random.nextDouble() * 2 - 1.4) * radius;
            double y = player.getY() + random.nextDouble() * (sand ? 4 : 7);
            double z = player.getZ() + (random.nextDouble() * 2 - 1) * radius;
            if (!global && !world.canSeeSky(BlockPos.containing(x, y, z))) continue;
            boolean accent = random.nextInt(9) == 0;
            ParticleOptions type = sand ? (accent ? RED : DUST)
                    : (accent ? ParticleTypes.WHITE_ASH : ParticleTypes.SNOWFLAKE);
            var particle = mc.particleEngine.createParticle(type, x, y, z, 0, 0, 0);
            if (particle != null) {
                double speed = .23 + random.nextDouble() * .16;
                particle.setParticleSpeed(speed, sand ? -.025 : -.085, speed * .26);
                particle.setLifetime(18 + random.nextInt(14));
            }
        }
    }

    static void edges(GuiGraphics g, float wind, boolean sand, float time) {
        if (wind < .03f) return;
        int w = g.guiWidth(), h = g.guiHeight(), depth = Math.max(5, h / 13);
        int tint = sand ? 0xe0b678 : 0xc1dced;
        for (int i = 0; i < depth; i++) {
            float fade = 1f - (float) i / depth;
            int color = tint | ((int) (39 * wind * fade * fade) << 24);
            g.fill(i, i, w - i, i + 1, color);
            g.fill(i, h - i - 1, w - i, h - i, color);
            g.fill(i, i + 1, i + 1, h - i - 1, color);
            g.fill(w - i - 1, i + 1, w - i, h - i - 1, color);
        }
        for (int i = 0; i < 28; i++) {
            float age = (time * (sand ? 1.6f : 1) + 37 * i) % 60 / 60;
            int x = (int) ((i * 137 + age * 74) % w);
            int y = (int) ((i * 53 + age * 21) % h);
            int inset = (i * 17) % depth;
            switch (i % 4) {
                case 0 -> y = inset;
                case 1 -> y = h - inset - 1;
                case 2 -> x = (int) (age * depth);
                case 3 -> x = w - depth + (int) (age * depth);
            }
            int alpha = (int) (95 * wind * 4 * age * (1 - age));
            g.fill(x, y, x + (sand ? 2 : 1), y + 1, tint | (alpha << 24));
        }
    }

    static void banner(GuiGraphics g, Component text, int y, float alpha, boolean sand) {
        if (alpha < .04f) return;
        var font = Minecraft.getInstance().font;
        int center = g.guiWidth() / 2;
        int half = font.width(text) / 2 + 9;
        int color = (sand ? 0xffdb9c : 0xd5eeff) | ((int) (255 * alpha) << 24);
        g.fill(center - half, y, center + half, y + 17, 0x14181c | ((int) (148 * alpha) << 24));
        g.fill(center - half, y, center - half + 1, y + 17, color);
        g.fill(center + half - 1, y, center + half, y + 17, color);
        g.drawCenteredString(font, text, center, y + 5, color);
    }
}
