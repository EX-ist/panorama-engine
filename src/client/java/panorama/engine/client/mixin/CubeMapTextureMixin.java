package panorama.engine.client.mixin;

import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.server.packs.resources.ResourceManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import panorama.engine.client.FolderCubeMapTexture;
import panorama.engine.client.PanoramaEngineConfig;
import panorama.engine.client.PanoramaManager;
import panorama.engine.client.PanoramaPreset;
import panorama.engine.client.PanoramaPresets;
import panorama.engine.client.PackCubeMapTexture;
import panorama.engine.client.VanillaPackCubeMapTexture;
import panorama.engine.client.ZipCubeMapTexture;

/**
 * Makes the vanilla panorama slot load the selected preset. This keeps the choice
 * applied across resource reloads, because vanilla re-registers that texture on reload.
 */
@Mixin(CubeMapTexture.class)
public class CubeMapTextureMixin {
	@Inject(method = "loadContents", at = @At("HEAD"), cancellable = true)
	private void panoramaEngine$loadSelectedPreset(ResourceManager resourceManager, CallbackInfoReturnable<TextureContents> info) {
		if (!PanoramaEngineConfig.enabled()) {
			return;
		}

		CubeMapTexture self = (CubeMapTexture) (Object) this;

		if (!PanoramaPresets.VANILLA_TEXTURE.equals(self.resourceId())) {
			return;
		}

		PanoramaPreset preset = PanoramaManager.selected();

		if (preset.isStatic() || preset.isVideo()) {
			// Still images and videos are drawn over the title screen instead of filling
			// the cube slot.
			return;
		}

		if (preset.isCustom()) {
			try {
				info.setReturnValue(new ZipCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.archive()).loadContents(resourceManager));
			} catch (Exception exception) {
				PanoramaManager.logLoadFailure(preset, exception);
			}

			return;
		}

		if (preset.isFolder()) {
			try {
				info.setReturnValue(new FolderCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.directory()).loadContents(resourceManager));
			} catch (Exception exception) {
				PanoramaManager.logLoadFailure(preset, exception);
			}

			return;
		}

		if (preset.isResourcePack()) {
			try {
				info.setReturnValue(new PackCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.packId()).loadContents(resourceManager));
			} catch (Exception exception) {
				PanoramaManager.logLoadFailure(preset, exception);
			}

			return;
		}

		try {
			if (PanoramaPresets.VANILLA_TEXTURE.equals(preset.texture())) {
				// The current release is read from the built-in pack, so resource packs cannot replace it.
				info.setReturnValue(new VanillaPackCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE).loadContents(resourceManager));
			} else {
				info.setReturnValue(new CubeMapTexture(preset.texture()).loadContents(resourceManager));
			}
		} catch (Exception exception) {
			PanoramaManager.logLoadFailure(preset, exception);
		}
	}
}
