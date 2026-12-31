package panorama.engine.client;

import java.io.IOException;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * A cube map loaded from the game's built-in pack rather than from the texture manager.
 * Never calls super.loadContents: the mixin on CubeMapTexture would otherwise recurse.
 */
public final class VanillaPackCubeMapTexture extends FaceCubeMapTexture {
	public VanillaPackCubeMapTexture(Identifier id) {
		super(id);
	}

	@Override
	protected NativeImage readFace(ResourceManager resourceManager, int index) throws IOException {
		return VanillaPanorama.readFace(resourceManager, index);
	}

	@Override
	protected String sourceDescription() {
		return "the vanilla pack";
	}
}
