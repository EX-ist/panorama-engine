package panorama.engine.client;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The small title-screen button next to Options. It keeps vanilla's button background and
 * hover state and draws the painting item icon, which on 1.21.1 is the item model used by
 * the vanilla item renderer. When the item renderer is not usable (for example while a
 * resource reload is swapping atlases), it falls back to a text glyph instead of crashing
 * the title screen.
 */
public final class PanoramaTitleButton extends Button {
	private static final int ICON_SIZE = 16;
	private static final int FALLBACK_COLOR = 0xFFFFFF;
	private static final ResourceLocation BUTTON_SPRITE = ResourceLocation.withDefaultNamespace("widget/button");
	private static final ResourceLocation BUTTON_HIGHLIGHTED_SPRITE = ResourceLocation.withDefaultNamespace("widget/button_highlighted");

	public PanoramaTitleButton(int x, int y, int width, int height, Component message, OnPress onPress) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
	}

	/**
	 * Mirrors the vanilla button background (same sprites and alpha handling) and then draws
	 * the painting icon in its centre. 1.21.1 has no separate "render contents" hook: the
	 * whole widget is painted here.
	 */
	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.setColor(1.0F, 1.0F, 1.0F, this.alpha);
		RenderSystem.enableBlend();
		RenderSystem.enableDepthTest();
		ResourceLocation sprite = isHoveredOrFocused() ? BUTTON_HIGHLIGHTED_SPRITE : BUTTON_SPRITE;
		graphics.blitSprite(sprite, getX(), getY(), getWidth(), getHeight());
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);

		try {
			int iconX = getX() + (getWidth() - ICON_SIZE) / 2;
			int iconY = getY() + (getHeight() - ICON_SIZE) / 2;
			graphics.renderItem(new ItemStack(Items.PAINTING), iconX, iconY);
		} catch (RuntimeException atlasUnavailable) {
			// The item renderer can be temporarily unavailable while resource reloads swap
			// atlases. Never let a decorative icon take the whole render thread down.
			renderFallbackGlyph(graphics);
		}
	}

	private void renderFallbackGlyph(GuiGraphics graphics) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.font == null) {
			return;
		}

		Component glyph = Component.literal("⇆");
		int textX = getX() + (getWidth() - minecraft.font.width(glyph)) / 2;
		int textY = getY() + (getHeight() - 8) / 2;
		graphics.drawString(minecraft.font, glyph, textX, textY, FALLBACK_COLOR, false);
	}
}
