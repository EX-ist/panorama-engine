package panorama.engine.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import panorama.engine.client.PanoramaManager;
import panorama.engine.client.PanoramaMouseControl;
import panorama.engine.client.PanoramaRotator;

/**
 * Replaces the panorama at its own render stage, so a still image or video is drawn before
 * the menu background overlay and before any buttons or widgets. When the normal cube is
 * drawn instead, the optional mouse inertia adjusts only the panorama rotation state.
 */
@Mixin(Screen.class)
public abstract class ScreenPanoramaMixin {
	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"))
	private void panoramaEngine$beginFrame(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo info) {
		PanoramaMouseControl.beginFrame((Screen) (Object) this);
		// A frame is a second timer heartbeat, independent of the 20 Hz client tick.
		PanoramaRotator.observeRenderedScreen((Screen) (Object) this);
	}

	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("RETURN"))
	private void panoramaEngine$finishFrame(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo info) {
		PanoramaMouseControl.finishFrame((Screen) (Object) this);
	}

	@Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
	private void panoramaEngine$renderFullscreenBackground(GuiGraphicsExtractor graphics, float partialTick, CallbackInfo info) {
		if (PanoramaManager.renderFullscreenBackground(graphics)) {
			info.cancel();
		}
	}
}
