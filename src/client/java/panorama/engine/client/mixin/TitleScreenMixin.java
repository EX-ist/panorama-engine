package panorama.engine.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import panorama.engine.client.PanoramaSelectScreen;
import panorama.engine.client.PanoramaTitleButton;

/** Adds the small panorama button to the title screen. */
@Mixin(TitleScreen.class)
public class TitleScreenMixin {
	@Inject(method = "init", at = @At("TAIL"))
	private void panoramaEngine$addPanoramaButton(CallbackInfo info) {
		Screen screen = (Screen) (Object) this;
		Component optionsLabel = Component.translatable("menu.options");
		AbstractWidget options = null;

		for (GuiEventListener child : screen.children()) {
			if (child instanceof AbstractWidget widget
					&& widget.getWidth() == 98
					&& widget.getMessage().getString().equals(optionsLabel.getString())) {
				options = widget;
				break;
			}
		}

		if (options == null) {
			return;
		}

		Component tooltip = Component.translatable("panorama-engine.button.tooltip");
		// The message is not drawn: the button renders the vanilla painting item icon.
		// It stays as the label so narration and the tooltip both describe the button.
		PanoramaTitleButton button = new PanoramaTitleButton(0, 0, 20, 20, tooltip,
				pressed -> Minecraft.getInstance().gui.setScreen(PanoramaSelectScreen.create(screen)));
		button.setTooltip(Tooltip.create(tooltip));
		button.setPosition(options.getX() - 24, options.getY());

		((ScreenAccess) screen).panoramaEngine$addRenderableWidget(button);
	}
}
