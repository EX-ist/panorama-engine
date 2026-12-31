package panorama.engine.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import com.mojang.blaze3d.platform.NativeImage;

/**
 * Decodes a still image or a cube-map face. PNG is handled by NativeImage so the normal
 * Minecraft path is unchanged; anything else (most importantly JPEG, including JPEG data
 * stored under a .png name) goes through ImageIO and is converted to PNG bytes first.
 */
final class PanoramaImages {
	private PanoramaImages() {
	}

	static NativeImage read(InputStream stream) throws IOException {
		byte[] data = stream.readAllBytes();

		try {
			return NativeImage.read(new ByteArrayInputStream(data));
		} catch (IOException | RuntimeException pngFailure) {
			try {
				BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));

				if (image == null) {
					throw new IOException("Unsupported image format");
				}

				ByteArrayOutputStream encoded = new ByteArrayOutputStream();

				if (!ImageIO.write(image, "png", encoded)) {
					throw new IOException("No PNG encoder is available");
				}

				return NativeImage.read(new ByteArrayInputStream(encoded.toByteArray()));
			} catch (IOException | RuntimeException decodeFailure) {
				decodeFailure.addSuppressed(pngFailure);
				throw new IOException("Cannot decode image (" + data.length + " bytes)", decodeFailure);
			}
		}
	}
}
