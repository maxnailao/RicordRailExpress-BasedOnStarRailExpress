package net.exmo.sre.loading;

import net.minecraft.util.Mth;

final class LoadingFx {
    private LoadingFx() { }

    static final class FrameClock {
        private long lastNanos;
        private float elapsed;

        float tick() {
            long now = System.nanoTime();
            float delta = lastNanos == 0 ? 1F / 60F : Mth.clamp((now - lastNanos) * 1.0e-9F, 0, 0.05F);
            lastNanos = now;
            elapsed += delta;
            return delta;
        }

        float elapsed() { return elapsed; }
    }

    static final class Spring {
        private float value, velocity;
        private final float stiffness, damping;

        Spring(float initial, float stiffness, float damping) {
            value = initial;
            this.stiffness = stiffness;
            this.damping = damping;
        }

        float step(float target, float delta) {
            int steps = Math.max(1, (int) Math.ceil(delta * 120));
            float interval = delta / steps;
            for (int index = 0; index < steps; index++) {
                velocity += ((target - value) * stiffness - velocity * damping) * interval;
                value += velocity * interval;
            }
            if (Math.abs(target - value) < 0.0004F && Math.abs(velocity) < 0.0004F) snap(target);
            return value;
        }

        void snap(float target) { value = target; velocity = 0; }
    }

    static float clamp01(float value) { return Mth.clamp(value, 0, 1); }

    static float smoothstep(float value) {
        float progress = clamp01(value);
        return progress * progress * (3 - 2 * progress);
    }

    static float easeOutQuart(float value) {
        float remaining = 1 - clamp01(value);
        float squared = remaining * remaining;
        return 1 - squared * squared;
    }

    static float easeOutCubic(float value) {
        float remaining = 1 - clamp01(value);
        return 1 - remaining * remaining * remaining;
    }
}
