package panorama.engine.client.mixin;

import net.minecraft.client.renderer.PanoramaRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accessors for the 1.21.11 panorama renderer spin field (26.3 uses a GUI render state). */
@Mixin(PanoramaRenderer.class)
public interface PanoramaRendererAccess {
	@Accessor("spin")
	float panoramaEngine$getSpin();

	@Accessor("spin")
	void panoramaEngine$setSpin(float spin);
}
