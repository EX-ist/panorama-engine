package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Cube map whose six faces are read from a user-supplied .zip archive instead of the
 * resource manager. The archive must contain exactly six square png/jpg images; their
 * file-name order matches the numbering of the vanilla panorama_0..5 files.
 */
public final class ZipCubeMapTexture extends CubeMapTexture {
	private final Path archive;

	public ZipCubeMapTexture(Identifier id, Path archive) {
		super(id);
		this.archive = archive;
	}

	@Override
	public TextureContents loadContents(ResourceManager resourceManager) throws IOException {
		List<NativeImage> faces = new ArrayList<>(PanoramaLibrary.FACE_COUNT);

		try {
			try (ZipFile zip = new ZipFile(this.archive.toFile())) {
				for (ZipEntry entry : imageEntries(zip, this.archive)) {
					try (InputStream stream = zip.getInputStream(entry)) {
						faces.add(PanoramaImages.read(stream));
					}
				}
			} catch (RuntimeException exception) {
				throw new IOException("Cannot read the panorama archive " + this.archive, exception);
			}

			return PanoramaFaces.stack(faces, this.archive.toString());
		} finally {
			for (NativeImage face : faces) {
				face.close();
			}
		}
	}

	/**
	 * Returns the six face entries in the same order as the vanilla panorama_0..5 files.
	 * Shared with the thumbnail extractor so both read archives the same way.
	 */
	static List<ZipEntry> imageEntries(ZipFile zip, Path archive) throws IOException {
		List<ZipEntry> entries = new ArrayList<>();

		Enumeration<? extends ZipEntry> all = zip.entries();

		while (all.hasMoreElements()) {
			ZipEntry entry = all.nextElement();

			if (entry.isDirectory()) {
				continue;
			}

			String name = entry.getName().toLowerCase(Locale.ROOT);

			if (name.startsWith("__macosx/") || !isImage(name)) {
				continue;
			}

			entries.add(entry);
		}

		entries.sort(Comparator.comparing(entry -> entry.getName().toLowerCase(Locale.ROOT)));

		if (entries.size() != PanoramaLibrary.FACE_COUNT) {
			throw new IOException("Archive " + archive + " must contain exactly 6 png/jpg images, found " + entries.size());
		}

		return entries;
	}

	private static boolean isImage(String name) {
		return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
	}
}
