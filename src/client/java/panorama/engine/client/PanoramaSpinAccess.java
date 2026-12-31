package panorama.engine.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.util.Mth;
import panorama.engine.client.mixin.PanoramaRendererAccess;

/** Adds mouse-drag and coasting offset to the 1.21.11 PanoramaRenderer spin. */
final class PanoramaSpinAccess {
	private PanoramaSpinAccess() {
	}

	static void addSpinOffset(Minecraft minecraft, float offset) {
		if (minecraft == null || minecraft.gameRenderer == null) {
			return;
		}

		PanoramaRenderer renderer = minecraft.gameRenderer.getPanorama();

		if (renderer instanceof PanoramaRendererAccess access) {
			// 1.21.11 renders with -spin, matching 26.3's negative PanoramaRenderState spin.
			access.panoramaEngine$setSpin(Mth.wrapDegrees(access.panoramaEngine$getSpin() + offset));
		}
	}
}
