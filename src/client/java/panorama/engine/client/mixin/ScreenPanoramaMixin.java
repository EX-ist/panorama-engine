package panorama.engine.client.mixin;

import net.minecraft.client.gui.GuiGraphics;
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
	@Inject(method = "renderWithTooltip", at = @At("HEAD"))
	private void panoramaEngine$beginFrame(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo info) {
		PanoramaMouseControl.beginFrame((Screen) (Object) this);
		// A frame is a second timer heartbeat, independent of the 20 Hz client tick.
		PanoramaRotator.observeRenderedScreen((Screen) (Object) this);
	}

	@Inject(method = "renderWithTooltip", at = @At("RETURN"))
	private void panoramaEngine$finishFrame(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo info) {
		PanoramaMouseControl.finishFrame((Screen) (Object) this);
	}

	@Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
	private void panoramaEngine$renderFullscreenBackground(GuiGraphics graphics, float partialTick, CallbackInfo info) {
		// renderFullscreenBackground first makes sure the configured cube faces (or the restored
		// vanilla faces) are the ones registered, because the title screen preloads the six
		// vanilla face textures asynchronously. When a still image or video is drawn over the
		// cube, the vanilla PANORAMA.render call is cancelled.
		if (PanoramaManager.renderFullscreenBackground(graphics)) {
			info.cancel();
		}
	}
}
