package panorama.engine.client;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.IoSupplier;

import panorama.engine.PanoramaEngine;

/**
 * Discovers panoramas provided by installed resource packs, including packs that are not
 * currently enabled. A disabled pack is still listed and can be previewed and selected.
 *
 * Six-face packs use the standard title background files panorama_0..5. A pack without all
 * six faces is offered as a still image when it contains one of the supported still names.
 * Pack files are read in place; nothing is copied into the panorama folder.
 */
public final class ResourcePackPanoramas {
	static final String PACK_FACES_PREFIX = "pack:";
	static final String PACK_IMAGE_PREFIX = "packimage:";

	private static final String BACKGROUND = "textures/gui/title/background/";
	private static final String[] IMAGE_EXTENSIONS = { ".png", ".jpg", ".jpeg" };
	private static final String[] STILL_NAMES = { "panorama", "panorama_static" };

	private ResourcePackPanoramas() {
	}

	/** Every installed resource pack that provides a panorama, sorted by pack title. */
	public static List<PanoramaPreset> scan() {
		PackRepository repository = repository();

		if (repository == null) {
			return List.of();
		}

		List<PanoramaPreset> result = new ArrayList<>();

		for (Pack pack : repository.getAvailablePacks()) {
			String packId = pack.getId();

			if ("vanilla".equals(packId)) {
				continue;
			}

			try (PackAccess access = open(pack)) {
				String label = pack.getTitle().getString();

				if (hasAllFaces(access)) {
					result.add(PanoramaPreset.packFaces(PACK_FACES_PREFIX + packId, texture("pack", packId), label, packId));
					continue;
				}

				if (findStatic(access) != null) {
					result.add(PanoramaPreset.packImage(PACK_IMAGE_PREFIX + packId, texture("packimage", packId), label, packId));
				}
			} catch (IOException | RuntimeException exception) {
				PanoramaEngine.LOGGER.warn("Could not inspect the resource pack {}", packId, exception);
			}
		}

		result.sort(Comparator.comparing(
				preset -> preset.label() != null ? preset.label() : preset.id(),
				String.CASE_INSENSITIVE_ORDER));
		return List.copyOf(result);
	}

	/** Resolves a persisted pack id without probing the pack contents. */
	public static PanoramaPreset byId(String id) {
		if (id == null) {
			return null;
		}

		if (id.startsWith(PACK_IMAGE_PREFIX)) {
			return byPack(id.substring(PACK_IMAGE_PREFIX.length()), true);
		}

		if (id.startsWith(PACK_FACES_PREFIX)) {
			return byPack(id.substring(PACK_FACES_PREFIX.length()), false);
		}

		return null;
	}

	private static PanoramaPreset byPack(String packId, boolean still) {
		PackRepository repository = repository();

		if (repository == null) {
			return null;
		}

		Pack pack = repository.getPack(packId);

		if (pack == null) {
			return null;
		}

		String label = pack.getTitle().getString();

		if (still) {
			return PanoramaPreset.packImage(PACK_IMAGE_PREFIX + packId, texture("packimage", packId), label, packId);
		}

		return PanoramaPreset.packFaces(PACK_FACES_PREFIX + packId, texture("pack", packId), label, packId);
	}

	static PackAccess openAccess(String packId) throws IOException {
		PackRepository repository = repository();

		if (repository == null) {
			throw new IOException("The resource pack repository is not available");
		}

		Pack pack = repository.getPack(packId);

		if (pack == null) {
			throw new IOException("The resource pack " + packId + " is no longer available");
		}

		return open(pack);
	}

	static PackAccess open(Pack pack) throws IOException {
		try {
			return new PackAccess(List.of(pack.open()));
		} catch (RuntimeException exception) {
			throw new IOException("Cannot open the resource pack " + pack.getId(), exception);
		}
	}

	static ResourceLocation findFace(PackAccess access, int face) {
		for (String extension : IMAGE_EXTENSIONS) {
			ResourceLocation id = ResourceLocation.withDefaultNamespace(BACKGROUND + "panorama_" + face + extension);

			if (access.has(id)) {
				return id;
			}
		}

		return null;
	}

	static ResourceLocation findStatic(PackAccess access) {
		for (String name : STILL_NAMES) {
			for (String extension : IMAGE_EXTENSIONS) {
				ResourceLocation id = ResourceLocation.withDefaultNamespace(BACKGROUND + name + extension);

				if (access.has(id)) {
					return id;
				}
			}
		}

		// A pack that ships only the first face is treated as a single still image.
		return findFace(access, 0);
	}

	/** Opens face {@code face} of a pack, keeping the pack open until the stream is closed. */
	static InputStream openFace(String packId, int face) throws IOException {
		PackAccess access = openAccess(packId);

		try {
			ResourceLocation id = findFace(access, face);

			if (id == null) {
				throw new IOException("The resource pack " + packId + " has no panorama face " + face);
			}

			return keepAccess(access, id);
		} catch (IOException | RuntimeException exception) {
			access.close();
			throw exception;
		}
	}

	/** Opens the still image of a pack, keeping the pack open until the stream is closed. */
	static InputStream openStatic(String packId) throws IOException {
		PackAccess access = openAccess(packId);

		try {
			ResourceLocation id = findStatic(access);

			if (id == null) {
				throw new IOException("The resource pack " + packId + " has no still panorama image");
			}

			return keepAccess(access, id);
		} catch (IOException | RuntimeException exception) {
			access.close();
			throw exception;
		}
	}

	private static boolean hasAllFaces(PackAccess access) {
		for (int face = 0; face < PanoramaLibrary.FACE_COUNT; face++) {
			if (findFace(access, face) == null) {
				return false;
			}
		}

		return true;
	}

	private static InputStream keepAccess(PackAccess access, ResourceLocation id) throws IOException {
		InputStream stream = access.open(id);

		return new FilterInputStream(stream) {
			@Override
			public void close() throws IOException {
				try {
					super.close();
				} finally {
					access.close();
				}
			}
		};
	}

	private static ResourceLocation texture(String prefix, String key) {
		String hash = Integer.toHexString(key.hashCode());
		return PanoramaEngine.id("textures/imported/" + prefix + "_" + PanoramaLibrary.safeToken(key) + "_" + hash);
	}

	private static PackRepository repository() {
		return Minecraft.getInstance().getResourcePackRepository();
	}

	/** All pack layers opened for one pack; every layer is closed together. */
	static final class PackAccess implements AutoCloseable {
		private final List<PackResources> resources;

		private PackAccess(List<PackResources> resources) {
			this.resources = resources;
		}

		boolean has(ResourceLocation id) {
			for (PackResources resource : this.resources) {
				try {
					if (resource.getResource(PackType.CLIENT_RESOURCES, id) != null) {
						return true;
					}
				} catch (RuntimeException exception) {
					PanoramaEngine.LOGGER.warn("Could not probe {} in resource pack {}", id, resource.packId(), exception);
				}
			}

			return false;
		}

		InputStream open(ResourceLocation id) throws IOException {
			IOException failure = null;

			for (PackResources resource : this.resources) {
				try {
					IoSupplier<InputStream> supplier = resource.getResource(PackType.CLIENT_RESOURCES, id);

					if (supplier == null) {
						continue;
					}

					InputStream stream = supplier.get();

					if (stream != null) {
						return stream;
					}
				} catch (IOException exception) {
					failure = exception;
				} catch (RuntimeException exception) {
					failure = new IOException("Cannot read " + id + " from resource pack " + resource.packId(), exception);
				}
			}

			if (failure != null) {
				throw failure;
			}

			throw new IOException("Resource pack does not contain " + id);
		}

		@Override
		public void close() {
			for (PackResources resource : this.resources) {
				try {
					resource.close();
				} catch (RuntimeException exception) {
					PanoramaEngine.LOGGER.warn("Could not close resource pack {}", resource.packId(), exception);
				}
			}
		}
	}
}