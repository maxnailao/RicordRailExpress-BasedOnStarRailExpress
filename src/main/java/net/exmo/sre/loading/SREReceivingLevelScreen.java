package net.exmo.sre.loading;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;

import java.util.function.BooleanSupplier;

public class SREReceivingLevelScreen extends ReceivingLevelScreen {
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();

    public SREReceivingLevelScreen(BooleanSupplier levelReceived, Reason reason) {
        super(levelReceived, reason);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        clock.tick();
        float time = clock.elapsed();
        MidnightWindowRenderer.render(graphics, MidnightWindowRenderer.STORM, time, time * 0.41F, 0.41F);
        TrainLoadingPresentation.letterbox(graphics, 0);
        TrainLoadingPresentation.renderDeparture(graphics, time, -1, 0,
                TrainLoadingPresentation.text("multiplayer.downloadingTerrain", "Loading terrain"));
    }
}
