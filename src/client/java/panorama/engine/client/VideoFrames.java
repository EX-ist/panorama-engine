package panorama.engine.client;

import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.blaze3d.platform.NativeImage;

import org.jcodec.api.FrameGrab;
import org.jcodec.api.JCodecException;
import org.jcodec.common.io.FileChannelWrapper;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.model.ColorSpace;
import org.jcodec.common.model.Picture;
import org.jcodec.common.model.Rect;
import org.jcodec.scale.Transform;
import org.jcodec.scale.Yuv420jToRgb;
import org.jcodec.scale.Yuv420pToRgb;

import panorama.engine.PanoramaEngine;

/**
 * Reads the first frame of an MP4/H.264 video with jcodec to make a picker thumbnail.
 * Playback itself is handled by WATERMeDIA. Only 8-bit YUV 4:2:0 is accepted.
 * Colour conversion is delegated to jcodec's own {@code Transform} implementations
 * ({@link Yuv420pToRgb} / {@link Yuv420jToRgb}); this class only handles cropping,
 * downscaling into the preview budget and copying the RGB bytes into a NativeImage.</p>
 */
public final class VideoFrames {
	private static final int MIN_SIZE = 2;

	private VideoFrames() {
	}

	/** Decodes the first frame into an RGBA image, scaled to fit the given budget. */
	public static NativeImage firstFrame(Path path, int maxWidth, int maxHeight) throws IOException {
		if (path == null || !Files.isRegularFile(path)) {
			throw new IOException("The panorama video " + path + " does not exist");
		}

		FileChannelWrapper channel = null;

		try {
			channel = NIOUtils.readableChannel(path.toFile());
			Picture picture;

			try {
				picture = FrameGrab.createFrameGrab(channel).getNativeFrame();
			} catch (JCodecException | RuntimeException exception) {
				throw new IOException("Cannot decode the first video frame of " + path, exception);
			}

			if (picture == null) {
				throw new IOException("The panorama video " + path + " has no decodable frame");
			}

			return convert(picture, maxWidth, maxHeight);
		} finally {
			if (channel != null) {
				try {
					channel.close();
				} catch (IOException exception) {
					PanoramaEngine.LOGGER.warn("Could not close the panorama video {}", path, exception);
				}
			}
		}
	}

	private static NativeImage convert(Picture picture, int maxWidth, int maxHeight) throws IOException {
		ColorSpace color = picture.getColor();
		Transform transform;

		if (color == ColorSpace.YUV420J) {
			transform = new Yuv420jToRgb();
		} else if (color == ColorSpace.YUV420) {
			transform = new Yuv420pToRgb();
		} else {
			throw new IOException("Unsupported video colour format " + color);
		}

		Rect crop = cropOf(picture);
		int[] size = fit(crop.getWidth(), crop.getHeight(), maxWidth, maxHeight);
		int targetWidth = size[0];
		int targetHeight = size[1];

		// jcodec's transform fills the full picture; RGB is an interleaved 3-byte-per-pixel
		// picture whose planes hold R, G and B separately (data[0..2]).
		Picture rgb = Picture.create(picture.getWidth(), picture.getHeight(), ColorSpace.RGB);
		transform.transform(picture, rgb);
		byte[][] planes = rgb.getData();

		NativeImage target = new NativeImage(NativeImage.Format.RGBA, targetWidth, targetHeight, false);

		try {
			int[] row = new int[targetWidth];
			IntBuffer pixels = target.getPixelBytes().asIntBuffer();
			pixels.clear();

			for (int y = 0; y < targetHeight; y++) {
				int sourceY = crop.getY() + (int) ((long) y * crop.getHeight() / targetHeight);

				for (int x = 0; x < targetWidth; x++) {
					int sourceX = crop.getX() + (int) ((long) x * crop.getWidth() / targetWidth);
					int index = (sourceY * picture.getWidth() + sourceX) * 3;
					int r = planes[0][index] & 0xFF;
					int g = planes[0][index + 1] & 0xFF;
					int b = planes[0][index + 2] & 0xFF;
					row[x] = 0xFF000000 | (b << 16) | (g << 8) | r;
				}

				pixels.put(row, 0, targetWidth);
			}

			return target;
		} catch (RuntimeException exception) {
			target.close();
			throw exception;
		}
	}

	private static Rect cropOf(Picture picture) {
		Rect crop = picture.getCrop();
		return crop != null ? crop : new Rect(0, 0, picture.getWidth(), picture.getHeight());
	}

	private static int[] fit(int width, int height, int maxWidth, int maxHeight) {
		if (width <= 0 || height <= 0) {
			return new int[] {MIN_SIZE, MIN_SIZE};
		}

		double scale = Math.min(1.0, Math.min((double) maxWidth / width, (double) maxHeight / height));
		return new int[] {
				Math.max(MIN_SIZE, (int) Math.round(width * scale)),
				Math.max(MIN_SIZE, (int) Math.round(height * scale))
		};
	}
}