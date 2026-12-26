package panorama.engine.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The small title-screen button next to Options. It keeps vanilla's button background and
 * hover state and draws the sprite that the vanilla painting item model uses for its GUI icon.
 * The sprite is looked up from the loaded items GUI atlas at render time: an ItemStack cannot
 * be created during the first TitleScreen.init(), before built-in item components are bound.
 */
public final class PanoramaTitleButton extends Button {
	private static final int ICON_SIZE = 16;
	/** The painting item's model uses {@code minecraft:item/painting} from the items GUI atlas. */
	private static final SpriteId PAINTING_ICON = Sheets.ITEMS_MAPPER.apply(Identifier.withDefaultNamespace("painting"));

	public PanoramaTitleButton(int x, int y, int width, int height, Component message, OnPress onPress) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		extractDefaultSprite(graphics);
		// Resolve every frame: a resource reload replaces the atlas and its sprite objects.
		TextureAtlasSprite icon = graphics.getSprite(PAINTING_ICON);
		int iconX = getX() + (getWidth() - ICON_SIZE) / 2;
		int iconY = getY() + (getHeight() - ICON_SIZE) / 2;
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, icon, iconX, iconY, ICON_SIZE, ICON_SIZE);
	}
}
