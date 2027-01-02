package panorama.engine.client.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.PanoramaRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Grants access to the shared title-screen panorama renderer. On 1.21.1 it is a static field
 * on {@link Screen}; the game renderer no longer exposes a per-frame panorama render state.
 */
@Mixin(Screen.class)
public interface ScreenPanoramaAccess {
	@Accessor("PANORAMA")
	static PanoramaRenderer panoramaEngine$getPanorama() {
		throw new AssertionError();
	}
}
