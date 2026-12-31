package panorama.engine.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Shared template for cube maps whose six faces come from a custom source (mod folder, user
 * ZIP, resource pack or the built-in pack). Subclasses only describe how to open each face;
 * this class validates the count, decodes with {@link PanoramaImages} and always closes the
 * decoded images before stacking them with {@link PanoramaFaces}.
 */
abstract class FaceCubeMapTexture extends CubeMapTexture {
	protected FaceCubeMapTexture(Identifier id) {
		super(id);
	}

	@Override
	public final TextureContents loadContents(ResourceManager resourceManager) throws IOException {
		List<NativeImage> faces = new ArrayList<>(PanoramaLibrary.FACE_COUNT);

		try {
			for (int face = 0; face < PanoramaLibrary.FACE_COUNT; face++) {
				faces.add(readFace(resourceManager, face));
			}

			return PanoramaFaces.stack(faces, this.sourceDescription());
		} finally {
			for (NativeImage face : faces) {
				face.close();
			}
		}
	}

	/** Opens and decodes face {@code index} (0..5). The caller owns the returned image. */
	protected abstract NativeImage readFace(ResourceManager resourceManager, int index) throws IOException;

	/** Human-readable source name used in validation errors. */
	protected String sourceDescription() {
		return String.valueOf(this.resourceId());
	}
}
