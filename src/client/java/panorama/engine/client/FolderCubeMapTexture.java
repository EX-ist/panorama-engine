package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Cube map whose six faces are the images inside one version folder
 * ({@code textures/panorama/Vanilla/<version>/}). The files are read straight from the mod's
 * asset directory, because those folder names contain uppercase characters and therefore
 * cannot be addressed as resource identifiers.
 */
public final class FolderCubeMapTexture extends CubeMapTexture {
	private final Path directory;

	public FolderCubeMapTexture(Identifier id, Path directory) {
		super(id);
		this.directory = directory;
	}

	@Override
	public TextureContents loadContents(ResourceManager resourceManager) throws IOException {
		List<NativeImage> faces = new ArrayList<>(PanoramaLibrary.FACE_COUNT);

		try {
			for (Path face : PanoramaLibrary.faceFiles(this.directory)) {
				try (InputStream stream = Files.newInputStream(face)) {
					faces.add(PanoramaImages.read(stream));
				}
			}

			return PanoramaFaces.stack(faces, this.directory.toString());
		} finally {
			for (NativeImage face : faces) {
				face.close();
			}
		}
	}
}
