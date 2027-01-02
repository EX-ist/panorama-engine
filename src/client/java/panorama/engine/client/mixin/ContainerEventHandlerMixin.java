package panorama.engine.client.mixin;

import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import panorama.engine.client.PanoramaMouseControl;

/**
 * Forwards the screen-level mouse gesture results to {@link PanoramaMouseControl}. On 1.21.1
 * the mouse event methods are default methods of this interface (Fabric's screen events do
 * not cover dragging), so the injection is applied to the interface itself. The mixin must be
 * an interface to target an interface.
 */
@Mixin(ContainerEventHandler.class)
public interface ContainerEventHandlerMixin {
	@Inject(method = "mouseClicked", at = @At("RETURN"))
	private void panoramaEngine$afterMouseClicked(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Screen screen) {
			PanoramaMouseControl.onMouseClicked(screen, x, y, button, cir.getReturnValueZ());
		}
	}

	@Inject(method = "mouseReleased", at = @At("RETURN"))
	private void panoramaEngine$afterMouseReleased(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Screen screen) {
			PanoramaMouseControl.onMouseReleased(screen, x, y, button);
		}
	}

	@Inject(method = "mouseDragged", at = @At("RETURN"))
	private void panoramaEngine$afterMouseDragged(double x, double y, int button, double dragX, double dragY, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Screen screen) {
			PanoramaMouseControl.onMouseDragged(screen, x, y, button);
		}
	}
}
