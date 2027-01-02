package panorama.engine.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Shared template for cube maps whose six faces come from a custom source (mod folder, user
 * ZIP, resource pack, the built-in pack or the resource manager). Subclasses only describe
 * how to open each face; this class decodes all six with {@link PanoramaImages}, validates
 * them with {@link PanoramaFaces}, bakes the optional effect into each face and always
 * closes the decoded images on failure. On success the caller owns the six returned images
 * and turns them into registered textures.
 */
abstract class FaceCubeMapTexture {
	private final ResourceLocation id;

	protected FaceCubeMapTexture(ResourceLocation id) {
		this.id = id;
	}

	/** Decodes, validates and effects all six faces. The caller owns the returned images. */
	final List<NativeImage> decodeFaces(ResourceManager resourceManager) throws IOException {
		List<NativeImage> faces = new ArrayList<>(PanoramaLibrary.FACE_COUNT);
		boolean success = false;

		try {
			for (int face = 0; face < PanoramaLibrary.FACE_COUNT; face++) {
				faces.add(readFace(resourceManager, face));
			}

			PanoramaFaces.validate(faces, this.sourceDescription());
			if (this.appliesEffects()) {
				for (NativeImage face : faces) {
					PanoramaEffects.apply(face);
				}
			}
			success = true;
			return faces;
		} finally {
			if (!success) {
				for (NativeImage face : faces) {
					face.close();
				}
			}
		}
	}

	/** Opens and decodes face {@code index} (0..5). The caller owns the returned image. */
	protected abstract NativeImage readFace(ResourceManager resourceManager, int index) throws IOException;

	/** Human-readable source name used in validation errors. */
	protected String sourceDescription() {
		return String.valueOf(this.id);
	}

	/**
	 * Whether the configured blur/pixelation effect is baked into the faces. Plain vanilla
	 * faces used as a backdrop or when the feature is off must stay untouched.
	 */
	protected boolean appliesEffects() {
		return true;
	}
}
