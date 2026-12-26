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

import panorama.engine.PanoramaEngine;

/**
 * Reads the first frame of an MP4/H.264 video with jcodec to make a picker thumbnail.
 * Playback itself is handled by WATERMeDIA. Only 8-bit YUV 4:2:0 is accepted.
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

			Rect crop = cropOf(picture);
			int[] size = fit(crop.getWidth(), crop.getHeight(), maxWidth, maxHeight);
			NativeImage target = new NativeImage(NativeImage.Format.RGBA, size[0], size[1], false);

			try {
				convert(picture, target);
				return target;
			} catch (IOException | RuntimeException exception) {
				target.close();
				throw exception;
			}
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

	private static void convert(Picture picture, NativeImage target) throws IOException {
		ColorSpace color = picture.getColor();
		boolean fullRange = color == ColorSpace.YUV420J;

		if ((!fullRange && color != ColorSpace.YUV420) || picture.isHiBD()) {
			throw new IOException("Unsupported video colour format " + color);
		}

		Rect crop = cropOf(picture);
		int lumaStride = picture.getPlaneWidth(0);
		int chromaStride = picture.getPlaneWidth(1);
		byte[] luma = picture.getPlaneData(0);
		byte[] blue = picture.getPlaneData(1);
		byte[] red = picture.getPlaneData(2);

		if (crop.getX() < 0 || crop.getY() < 0
				|| crop.getX() + crop.getWidth() > picture.getWidth()
				|| crop.getY() + crop.getHeight() > picture.getHeight()
				|| lumaStride <= 0 || chromaStride <= 0
				|| luma == null || blue == null || red == null) {
			throw new IOException("The video frame has an invalid layout");
		}

		int width = target.getWidth();
		int height = target.getHeight();
		int[] row = new int[width];
		IntBuffer pixels = target.getPixelBytes().asIntBuffer();
		pixels.clear();

		for (int y = 0; y < height; y++) {
			int sourceY = crop.getY() + (int) ((long) y * crop.getHeight() / height);
			int lumaRow = sourceY * lumaStride;
			int chromaRow = (sourceY >> 1) * chromaStride;

			for (int x = 0; x < width; x++) {
				int sourceX = crop.getX() + (int) ((long) x * crop.getWidth() / width);
				int lumaIndex = lumaRow + sourceX;
				int chromaIndex = chromaRow + (sourceX >> 1);
				// jcodec stores decoded H.264 samples as signed bytes offset by -128.
				int yv = luma[lumaIndex];
				int u = blue[chromaIndex];
				int v = red[chromaIndex];
				int r;
				int g;
				int b;

				if (fullRange) {
					int c = (yv + 128) << 10;
					r = clamp((c + 1436 * v + 512) >> 10);
					g = clamp((c - 352 * u - 731 * v + 512) >> 10);
					b = clamp((c + 1815 * u + 512) >> 10);
				} else {
					int c = yv + 112;
					r = clamp((298 * c + 409 * v + 128) >> 8);
					g = clamp((298 * c - 100 * u - 208 * v + 128) >> 8);
					b = clamp((298 * c + 516 * u + 128) >> 8);
				}

				row[x] = 0xFF000000 | (b << 16) | (g << 8) | r;
			}

			pixels.put(row, 0, width);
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

	private static int clamp(int value) {
		return value < 0 ? 0 : Math.min(value, 255);
	}
}
