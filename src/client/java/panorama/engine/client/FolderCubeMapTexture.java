package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Cube map whose six faces are the images inside one version folder
 * (textures/panorama/Vanilla/<version>/). The files are read straight from the mod's
 * asset directory, because those folder names contain uppercase characters and therefore
 * cannot be addressed as resource identifiers.
 */
public final class FolderCubeMapTexture extends FaceCubeMapTexture {
	private final Path directory;

	public FolderCubeMapTexture(ResourceLocation id, Path directory) {
		super(id);
		this.directory = directory;
	}

	@Override
	protected NativeImage readFace(ResourceManager resourceManager, int index) throws IOException {
		List<Path> files = PanoramaLibrary.faceFiles(this.directory);
		Path face = files.get(index);
		try (InputStream stream = Files.newInputStream(face)) {
			return PanoramaImages.read(stream);
		}
	}

	@Override
	protected String sourceDescription() {
		return this.directory.toString();
	}
}
