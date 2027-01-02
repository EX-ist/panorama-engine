package panorama.engine.client;

import com.mojang.blaze3d.platform.NativeImage;

/**
 * Bakes the optional background effect into an RGBA texture in place. The effect runs on
 * the raw pixels returned by {@link NativeImage#getPixelsRGBA()} and is written back with
 * {@link NativeImage#setPixelRGBA(int, int, int)}, so the image keeps its size and format.
 * A strength of zero leaves the image untouched. Videos are not processed here.
 *
 * <p>The raw int layout of a NativeImage is ABGR on little-endian hosts: alpha in the
 * highest byte, then blue, green and red in the lowest byte. The helpers below read and
 * pack that layout explicitly, so channels are never swapped.</p>
 */
public final class PanoramaEffects {
	/** Radius at full strength for a 512 pixel face; smaller images scale this down. */
	private static final float REFERENCE_SIZE = 512.0F;
	private static final float MAX_BLUR_RADIUS = 24.0F;
	private static final float MAX_PIXELATE_BLOCKS = 32.0F;

	private PanoramaEffects() {
	}

	public static void apply(NativeImage image) {
		int strength = PanoramaEngineConfig.blurStrength();
		if (strength <= 0 || image == null) {
			return;
		}

		int width = image.getWidth();
		int height = image.getHeight();

		if (width <= 0 || height <= 0) {
			return;
		}

		int[] pixels = image.getPixelsRGBA();
		int[] result = PanoramaEngineConfig.blurType() == PanoramaBlurType.PIXELATE
				? pixelate(pixels, width, height, strength)
				: gaussian(pixels, width, height, strength);

		for (int y = 0; y < height; y++) {
			int row = y * width;
			for (int x = 0; x < width; x++) {
				image.setPixelRGBA(x, y, result[row + x]);
			}
		}
	}

	private static int[] gaussian(int[] src, int width, int height, int strength) {
		float scale = Math.min(width, height) / REFERENCE_SIZE;
		int radius = Math.max(1, Math.round(strength / 100.0F * MAX_BLUR_RADIUS * scale));
		double sigma = Math.max(1.0, radius / 3.0);
		float[] weights = new float[radius * 2 + 1];
		double sum = 0.0;

		for (int i = 0; i < weights.length; i++) {
			double d = i - radius;
			double value = Math.exp(-(d * d) / (2.0 * sigma * sigma));
			weights[i] = (float) value;
			sum += value;
		}

		for (int i = 0; i < weights.length; i++) {
			weights[i] = (float) (weights[i] / sum);
		}

		int[] horizontal = new int[src.length];

		for (int y = 0; y < height; y++) {
			int row = y * width;
			for (int x = 0; x < width; x++) {
				float a = 0.0F;
				float r = 0.0F;
				float g = 0.0F;
				float b = 0.0F;
				for (int k = -radius; k <= radius; k++) {
					int sampleX = clamp(x + k, 0, width - 1);
					int argb = src[row + sampleX];
					float weight = weights[k + radius];
					a += alpha(argb) * weight;
					r += red(argb) * weight;
					g += green(argb) * weight;
					b += blue(argb) * weight;
				}
				horizontal[row + x] = pack(a, r, g, b);
			}
		}

		int[] vertical = new int[src.length];

		for (int y = 0; y < height; y++) {
			int row = y * width;
			for (int x = 0; x < width; x++) {
				float a = 0.0F;
				float r = 0.0F;
				float g = 0.0F;
				float b = 0.0F;
				for (int k = -radius; k <= radius; k++) {
					int sampleY = clamp(y + k, 0, height - 1);
					int argb = horizontal[sampleY * width + x];
					float weight = weights[k + radius];
					a += alpha(argb) * weight;
					r += red(argb) * weight;
					g += green(argb) * weight;
					b += blue(argb) * weight;
				}
				vertical[row + x] = pack(a, r, g, b);
			}
		}

		return vertical;
	}

	private static int[] pixelate(int[] src, int width, int height, int strength) {
		float scale = Math.min(width, height) / REFERENCE_SIZE;
		int block = Math.max(1, Math.round(strength / 100.0F * MAX_PIXELATE_BLOCKS * scale));
		block = Math.min(block, Math.max(1, Math.min(width, height)));
		int[] result = new int[src.length];

		for (int blockY = 0; blockY < height; blockY += block) {
			int heightLeft = Math.min(block, height - blockY);
			for (int blockX = 0; blockX < width; blockX += block) {
				int widthLeft = Math.min(block, width - blockX);
				long a = 0L;
				long r = 0L;
				long g = 0L;
				long b = 0L;
				int count = 0;

				for (int y = blockY; y < blockY + heightLeft; y++) {
					int row = y * width;
					for (int x = blockX; x < blockX + widthLeft; x++) {
						int argb = src[row + x];
						a += alpha(argb);
						r += red(argb);
						g += green(argb);
						b += blue(argb);
						count++;
					}
				}

				int avg = pack(a / count, r / count, g / count, b / count);

				for (int y = blockY; y < blockY + heightLeft; y++) {
					int row = y * width;
					for (int x = blockX; x < blockX + widthLeft; x++) {
						result[row + x] = avg;
					}
				}
			}
		}

		return result;
	}

	private static int alpha(int abgr) {
		return (abgr >>> 24) & 0xFF;
	}

	private static int red(int abgr) {
		return abgr & 0xFF;
	}

	private static int green(int abgr) {
		return (abgr >>> 8) & 0xFF;
	}

	private static int blue(int abgr) {
		return (abgr >>> 16) & 0xFF;
	}

	private static int pack(float alpha, float red, float green, float blue) {
		int a = (int) Math.min(255.0F, Math.max(0.0F, Math.round(alpha)));
		int r = (int) Math.min(255.0F, Math.max(0.0F, Math.round(red)));
		int g = (int) Math.min(255.0F, Math.max(0.0F, Math.round(green)));
		int b = (int) Math.min(255.0F, Math.max(0.0F, Math.round(blue)));
		return (a << 24) | (b << 16) | (g << 8) | r;
	}

	private static int pack(long alpha, long red, long green, long blue) {
		int a = (int) Math.min(255L, Math.max(0L, alpha));
		int r = (int) Math.min(255L, Math.max(0L, red));
		int g = (int) Math.min(255L, Math.max(0L, green));
		int b = (int) Math.min(255L, Math.max(0L, blue));
		return (a << 24) | (b << 16) | (g << 8) | r;
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
