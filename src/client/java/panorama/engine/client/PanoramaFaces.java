package panorama.engine.client;

import java.io.IOException;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

/**
 * Validates the six decoded faces of a cube map before they are turned into textures. On
 * 1.21.1 the cube map is no longer a stacked 6x-high texture: vanilla's {@code CubeMap}
 * samples six separate {@code panorama_0..5.png} textures, so the faces stay separate and
 * are registered one by one as {@code DynamicTexture}s.
 */
final class PanoramaFaces {
	private PanoramaFaces() {
	}

	static void validate(List<NativeImage> faces, String source) throws IOException {
		if (faces.size() != PanoramaLibrary.FACE_COUNT) {
			throw new IOException(source + " must provide exactly " + PanoramaLibrary.FACE_COUNT + " faces, found " + faces.size());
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
	}
}
