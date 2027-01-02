package panorama.engine.client;

import java.io.IOException;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * A cube map loaded from the game's built-in pack rather than from the texture manager.
 * Also used for the untouched vanilla faces that sit behind a still image or video.
 */
public final class VanillaPackCubeMapTexture extends FaceCubeMapTexture {
	private final boolean effects;

	public VanillaPackCubeMapTexture(ResourceLocation id) {
		this(id, true);
	}

	private VanillaPackCubeMapTexture(ResourceLocation id, boolean effects) {
		super(id);
		this.effects = effects;
	}

	/** The plain vanilla faces, exactly as the game ships them. */
	public static VanillaPackCubeMapTexture plain(ResourceLocation id) {
		return new VanillaPackCubeMapTexture(id, false);
	}

	@Override
	protected NativeImage readFace(ResourceManager resourceManager, int index) throws IOException {
		return VanillaPanorama.readFace(resourceManager, index);
	}

	@Override
	protected String sourceDescription() {
		return "the vanilla pack";
	}

	@Override
	protected boolean appliesEffects() {
		return this.effects;
	}
}
