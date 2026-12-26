package panorama.engine.client;

import java.io.IOException;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;

/**
 * Stacks six square faces into the 6x-high cube-map image vanilla expects. Shared by the
 * folder and the archive based texture classes so the row order only lives in one place.
 */
final class PanoramaFaces {
	/** Texture row order used by vanilla CubeMapTexture: row k is face SUFFIX order k. */
	private static final int[] FACE_ORDER = { 1, 3, 5, 4, 0, 2 };

	private PanoramaFaces() {
	}

	static TextureContents stack(List<NativeImage> faces, String source) throws IOException {
		if (faces.size() != FACE_ORDER.length) {
			throw new IOException(source + " must provide exactly " + FACE_ORDER.length + " faces, found " + faces.size());
		}

		int size = faces.get(0).getWidth();

		for (int index = 0; index < faces.size(); index++) {
			NativeImage face = faces.get(index);

			if (face.getWidth() != face.getHeight()) {
				throw new IOException("Face " + index + " in " + source + " is not square: " + face.getWidth() + "x" + face.getHeight());
			}

			if (face.getWidth() != size) {
				throw new IOException("Face " + index + " in " + source + " is " + face.getWidth() + " wide, the first face is " + size);
			}
		}

		NativeImage combined = new NativeImage(size, size * FACE_ORDER.length, false);
		boolean success = false;

		try {
			for (NativeImage face : faces) {
				PanoramaEffects.apply(face);
			}

			for (int row = 0; row < FACE_ORDER.length; row++) {
				faces.get(FACE_ORDER[row]).copyRect(combined, 0, 0, 0, row * size, size, size, false, true);
			}

			TextureContents contents = new TextureContents(combined, new TextureMetadataSection(true, false, MipmapStrategy.MEAN, 0.0F));
			success = true;
			return contents;
		} finally {
			if (!success) {
				combined.close();
			}
		}
	}
}
