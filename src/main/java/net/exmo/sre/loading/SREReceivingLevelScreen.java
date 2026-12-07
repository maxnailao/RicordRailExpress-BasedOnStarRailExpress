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
        TrainVoxelScene.shared().renderExterior(graphics);
        TrainLoadingPresentation.letterbox(graphics, 0);
        TrainLoadingPresentation.foreground(graphics, clock.elapsed(), -1, 1,
                TrainLoadingPresentation.text("multiplayer.downloadingTerrain", "Loading terrain"));
    }
}
