package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Cube map whose six faces are read directly from a selected resource pack. The pack is
 * reopened on every load, so a resource reload picks up the current pack contents.
 */
public final class PackCubeMapTexture extends CubeMapTexture {
	private final String packId;

	public PackCubeMapTexture(Identifier id, String packId) {
		super(id);
		this.packId = packId;
	}

	@Override
	public TextureContents loadContents(ResourceManager resourceManager) throws IOException {
		List<NativeImage> faces = new ArrayList<>(PanoramaLibrary.FACE_COUNT);

		try {
			try (ResourcePackPanoramas.PackAccess access = ResourcePackPanoramas.openAccess(this.packId)) {
				for (int face = 0; face < PanoramaLibrary.FACE_COUNT; face++) {
					Identifier id = ResourcePackPanoramas.findFace(access, face);

					if (id == null) {
						throw new IOException("The resource pack " + this.packId + " has no panorama face " + face);
					}

					try (InputStream stream = access.open(id)) {
						faces.add(PanoramaImages.read(stream));
					}
				}
			}

			return PanoramaFaces.stack(faces, "resource pack " + this.packId);
		} finally {
			for (NativeImage face : faces) {
				face.close();
			}
		}
	}
}
