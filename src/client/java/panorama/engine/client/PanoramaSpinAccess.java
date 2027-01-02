package panorama.engine.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.util.Mth;
import panorama.engine.client.mixin.PanoramaRendererAccess;

/**
 * Applies the mouse-drag inertia offset to the 1.21.11 {@link PanoramaRenderer} spin.
 *
 * <p>Unlike 26.3, where the offset is written to a per-frame {@code PanoramaRenderState},
 * 1.21.11 keeps the spin in a persistent field. The inertia offset is an absolute angle, so
 * only the change since the previous frame may be added; adding the whole offset every frame
 * would compound it and make the panorama accelerate far too quickly.</p>
 */
final class PanoramaSpinAccess {
	private static PanoramaRenderer trackedRenderer;
	private static float appliedOffset;

	private PanoramaSpinAccess() {
	}

	/** Makes the renderer's spin reflect {@code absoluteOffset} degrees of inertia, once. */
	static void applyOffset(Minecraft minecraft, float absoluteOffset) {
		if (minecraft == null || minecraft.gameRenderer == null) {
			return;
		}

		PanoramaRenderer renderer = minecraft.gameRenderer.getPanorama();

		if (!(renderer instanceof PanoramaRendererAccess access)) {
			return;
		}

		if (renderer != trackedRenderer) {
			// A new renderer starts from a clean spin state; nothing has been applied to it yet.
			trackedRenderer = renderer;
			appliedOffset = 0.0F;
		}

		float target = Mth.wrapDegrees(absoluteOffset);
		float delta = Mth.wrapDegrees(target - appliedOffset);
		appliedOffset = target;

		if (delta != 0.0F) {
			access.panoramaEngine$setSpin(Mth.wrapDegrees(access.panoramaEngine$getSpin() + delta));
		}
	}
}
