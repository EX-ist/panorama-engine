package panorama.engine.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import panorama.engine.client.PanoramaSelectScreen;
import panorama.engine.client.PanoramaManager;
import panorama.engine.client.PanoramaTitleButton;

/**
 * Adds the small panorama button right of the vanilla Accessibility button (matching the
 * historical layout of this branch), falling back to the left of Options when the
 * Accessibility button cannot be found. Also draws the still image or video panorama in
 * place of the vanilla cube map while the title screen fades in.
 */
@Mixin(TitleScreen.class)
public class TitleScreenMixin {
	@Shadow
	private float panoramaFade;

	@Inject(method = "init", at = @At("TAIL"))
	private void panoramaEngine$addPanoramaButton(CallbackInfo info) {
		Screen screen = (Screen) (Object) this;
		Component optionsLabel = Component.translatable("menu.options");
		Component accessibilityLabel = Component.translatable("options.accessibility");
		AbstractWidget options = null;
		AbstractWidget accessibility = null;

		for (GuiEventListener child : screen.children()) {
			if (!(child instanceof AbstractWidget widget)) {
				continue;
			}

			if (widget.getWidth() == 98 && widget.getMessage().getString().equals(optionsLabel.getString())) {
				options = widget;
			} else if (widget instanceof SpriteIconButton
					&& widget.getMessage().getString().equals(accessibilityLabel.getString())) {
				accessibility = widget;
			}
		}

		if (options == null && accessibility == null) {
			return;
		}

		Component tooltip = Component.translatable("panorama-engine.button.tooltip");
		// The message is not drawn: the button renders the vanilla painting item icon.
		// It stays as the label so narration and the tooltip both describe the button.
		PanoramaTitleButton button = new PanoramaTitleButton(0, 0, 20, 20, tooltip,
				pressed -> Minecraft.getInstance().setScreen(PanoramaSelectScreen.create(screen)));
		button.setTooltip(Tooltip.create(tooltip));

		if (accessibility != null) {
			button.setPosition(accessibility.getX() + accessibility.getWidth() + 4, accessibility.getY());
		} else {
			button.setPosition(options.getX() - 24, options.getY());
		}

		((ScreenAccess) screen).panoramaEngine$addRenderableWidget(button);
	}

	@Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
	private void panoramaEngine$renderFullscreenBackground(GuiGraphics graphics, float partialTick, CallbackInfo info) {
		float fade = this.panoramaFade;

		if (fade < 1.0F) {
			graphics.setColor(1.0F, 1.0F, 1.0F, fade);
		}

		boolean drawn = PanoramaManager.renderFullscreenBackground(graphics);

		if (fade < 1.0F) {
			graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
		}

		if (drawn) {
			info.cancel();
		}
	}
}
