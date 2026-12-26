package panorama.engine.client;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import dev.isxander.yacl3.api.ButtonOption;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.LabelOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.gui.OptionListWidget;
import dev.isxander.yacl3.gui.YACLScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import panorama.engine.PanoramaEngine;

/**
 * YACL-based panorama picker. Each preset is a button option; hovering a row shows its
 * preview image in YACL's description panel. Selecting a preset applies it immediately and
 * reopens the same category so the selected state and thumbnails stay in sync.
 */
public class PanoramaSelectScreen extends YACLScreen {
	private final PanoramaCategory initialCategory;
	private final Screen returnParent;
	private boolean selectedInitialTab;
	private double pendingScroll = -1.0;

	private PanoramaSelectScreen(YetAnotherConfigLib config, Screen parent, PanoramaCategory initialCategory) {
		super(config, parent);
		this.initialCategory = initialCategory;
		this.returnParent = parent;
	}

	/** Opens the picker on the current preset's tab, or on Options while the mod is disabled. */
	public static Screen create(Screen parent) {
		PanoramaCategory initial = PanoramaEngineConfig.enabled()
				? PanoramaManager.selected().category()
				: PanoramaCategory.OPTIONS;
		return create(parent, initial, -1.0);
	}

	private static Screen create(Screen parent, PanoramaCategory initialCategory) {
		return create(parent, initialCategory, -1.0);
	}

	private static Screen create(Screen parent, PanoramaCategory initialCategory, double scroll) {
		YetAnotherConfigLib config = YetAnotherConfigLib.createBuilder()
				.title(Component.translatable("panorama-engine.screen.title"))
				.category(buildCategory(PanoramaCategory.VANILLA, parent))
				.category(buildCategory(PanoramaCategory.SPECIAL, parent))
				.category(buildCategory(PanoramaCategory.CUSTOM, parent))
				.category(buildCategory(PanoramaCategory.OPTIONS, parent))
				.save(() -> {})
				.build();
		PanoramaSelectScreen screen = new PanoramaSelectScreen(config, parent, initialCategory);
		screen.pendingScroll = scroll;
		return screen;
	}

	@Override
	protected void init() {
		super.init();

		if (!this.selectedInitialTab) {
			this.selectedInitialTab = true;
			int index = this.initialCategory.ordinal();

			if (this.tabNavigationBar != null && index > 0 && index < this.tabNavigationBar.getTabs().size()) {
				this.tabNavigationBar.selectTab(index, false);
			}
		}

		if (this.pendingScroll >= 0.0) {
			OptionListWidget list = currentOptionList();

			if (list != null) {
				list.setScrollAmount(this.pendingScroll);
			}

			this.pendingScroll = -1.0;
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		if (PanoramaManager.renderFullscreenBackground(graphics)) {
			if (tabManager.getCurrentTab() instanceof dev.isxander.yacl3.gui.tab.TabExt tab) {
				tab.renderBackground(graphics);
			}

			return;
		}

		super.extractBackground(graphics, mouseX, mouseY, partialTick);
	}

	private OptionListWidget currentOptionList() {
		if (!(this.tabManager.getCurrentTab() instanceof YACLScreen.CategoryTab tab)) {
			return null;
		}

		OptionListWidget[] result = new OptionListWidget[1];
		tab.visitChildren(widget -> {
			if (widget instanceof OptionListWidget list) {
				result[0] = list;
			}
		});
		return result[0];
	}

	private double currentScroll() {
		OptionListWidget list = currentOptionList();
		return list != null ? list.scrollAmount() : 0.0;
	}

	private PanoramaCategory currentCategory() {
		if (this.tabManager.getCurrentTab() instanceof YACLScreen.CategoryTab tab) {
			String title = tab.getTabTitle().getString();

			for (PanoramaCategory category : PanoramaCategory.values()) {
				if (category.label().getString().equals(title)) {
					return category;
				}
			}
		}

		return this.initialCategory;
	}

	private static ConfigCategory buildCategory(PanoramaCategory category, Screen parent) {
		ConfigCategory.Builder builder = ConfigCategory.createBuilder().name(category.label());

		if (category == PanoramaCategory.OPTIONS) {
			builder.group(OptionGroup.createBuilder()
					.name(Component.translatable("panorama-engine.group.behavior"))
					.option(enabledOption(parent))
					.option(staticBackgroundOption(parent))
					.option(mousePanoramaOption(parent))
					.option(launchOption(parent))
					.option(autoSwitchOption(parent))
					.option(intervalOption(parent))
					.build());
			builder.group(OptionGroup.createBuilder()
					.name(Component.translatable("panorama-engine.group.effects"))
					.option(blurStrengthOption())
					.option(blurTypeOption())
					.build());
			builder.group(OptionGroup.createBuilder()
					.name(Component.translatable("panorama-engine.group.display"))
					.option(waterMediaStatusOption())
					.build());
			return builder.build();
		}

		List<PanoramaPreset> presets = PanoramaPresets.forCategory(category);

		if (category == PanoramaCategory.CUSTOM) {
			builder.option(uploadOption(parent));

			if (presets.isEmpty()) {
				builder.option(LabelOption.create(Component.translatable("panorama-engine.screen.custom_empty")));
			}
		}

		for (PanoramaPreset preset : presets) {
			builder.option(presetOption(preset, parent));
		}

		return builder.build();
	}

	private static ButtonOption presetOption(PanoramaPreset preset, Screen parent) {
		boolean available = PanoramaEngineConfig.enabled();
		boolean selected = preset.equals(PanoramaManager.selected());
		boolean videoUnavailable = preset.isVideo() && !WaterMediaSupport.available();
		OptionDescription description = descriptionFor(preset);
		Component text;

		if (!available) {
			text = Component.translatable("panorama-engine.screen.disabled");
		} else if (videoUnavailable) {
			text = Component.translatable(WaterMediaSupport.installed()
					? "panorama-engine.video.watermedia_not_ready"
					: "panorama-engine.video.needs_watermedia");
		} else if (selected) {
			text = Component.translatable("panorama-engine.screen.current");
		} else {
			text = Component.translatable("panorama-engine.screen.switch");
		}

		boolean canClick = available && !selected && !videoUnavailable;
		return ButtonOption.createBuilder()
				.name(preset.name())
				.text(text)
				.description(description)
				.action((screen, option) -> select(preset, parent, screen))
				.available(canClick)
				.build();
	}

	private static OptionDescription descriptionFor(PanoramaPreset preset) {
		OptionDescription.Builder description = OptionDescription.createBuilder()
				.text(Component.translatable("panorama-engine.screen.preview"));

		Path thumbnail = PanoramaThumbnails.pathFor(preset);

		if (thumbnail != null) {
			description.image(thumbnail, preset.texture().withSuffix("_preview"));
		}

		return description.build();
	}

	private static void select(PanoramaPreset preset, Screen parent, YACLScreen screen) {
		PanoramaManager.SelectionResult result = PanoramaManager.requestSelect(preset);

		if (result == PanoramaManager.SelectionResult.FAILED) {
			PanoramaEngine.LOGGER.warn("Could not select the panorama preset {}", preset.id());
			return;
		}

		reopen(parent, preset.category(), scrollOf(screen));
	}

	private static ButtonOption enabledOption(Screen parent) {
		boolean enabled = PanoramaEngineConfig.enabled();

		return ButtonOption.createBuilder()
				.name(Component.translatable("panorama-engine.option.enabled"))
				.text(Component.translatable(enabled
						? "panorama-engine.option.enabled.on"
						: "panorama-engine.option.enabled.off"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.enabled.hint")))
				.action((screen, option) -> setEnabled(!enabled, parent, screen))
				.build();
	}

	private static void setEnabled(boolean enabled, Screen parent, YACLScreen screen) {
		double scroll = scrollOf(screen);
		PanoramaEngineConfig.setEnabled(enabled);

		if (enabled) {
			if (PanoramaManager.requestSelect(PanoramaManager.selected()) == PanoramaManager.SelectionResult.FAILED) {
				PanoramaEngine.LOGGER.warn("Could not re-apply the panorama after enabling the mod");
			}
		} else {
			PanoramaManager.applyTo(Minecraft.getInstance().getTextureManager());
		}

		reopen(parent, PanoramaCategory.OPTIONS, scroll);
	}

	private static ButtonOption staticBackgroundOption(Screen parent) {
		boolean enabled = PanoramaEngineConfig.staticBackground();

		return ButtonOption.createBuilder()
				.name(Component.translatable("panorama-engine.option.static_background"))
				.text(Component.translatable(enabled
						? "panorama-engine.option.static_background.on"
						: "panorama-engine.option.static_background.off"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.static_background.hint")))
				.action((screen, option) -> {
					PanoramaEngineConfig.setStaticBackground(!enabled);
					reopen(parent, PanoramaCategory.OPTIONS, scrollOf(screen));
				})
				.build();
	}

	private static ButtonOption mousePanoramaOption(Screen parent) {
		boolean enabled = PanoramaEngineConfig.mousePanorama();

		return ButtonOption.createBuilder()
				.name(Component.translatable("panorama-engine.option.mouse_panorama"))
				.text(Component.translatable(enabled
						? "panorama-engine.option.mouse_panorama.on"
						: "panorama-engine.option.mouse_panorama.off"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.mouse_panorama.hint")))
				.action((screen, option) -> {
					PanoramaEngineConfig.setMousePanorama(!enabled);
					reopen(parent, PanoramaCategory.OPTIONS, scrollOf(screen));
				})
				.build();
	}

	private static ButtonOption launchOption(Screen parent) {
		boolean random = PanoramaEngineConfig.launchMode() == PanoramaEngineConfig.LaunchMode.RANDOM;

		return ButtonOption.createBuilder()
				.name(Component.translatable("panorama-engine.option.launch"))
				.text(Component.translatable(random
						? "panorama-engine.option.launch.random"
						: "panorama-engine.option.launch.default"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.launch.hint")))
				.action((screen, option) -> {
					PanoramaEngineConfig.setLaunchMode(random
							? PanoramaEngineConfig.LaunchMode.DEFAULT
							: PanoramaEngineConfig.LaunchMode.RANDOM);
					reopen(parent, PanoramaCategory.OPTIONS, scrollOf(screen));
				})
				.build();
	}

	private static ButtonOption autoSwitchOption(Screen parent) {
		boolean enabled = PanoramaEngineConfig.autoSwitch();

		return ButtonOption.createBuilder()
				.name(Component.translatable("panorama-engine.option.auto_switch"))
				.text(Component.translatable(enabled
						? "panorama-engine.option.auto_switch.on"
						: "panorama-engine.option.auto_switch.off"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.auto_switch.hint")))
				.action((screen, option) -> {
					PanoramaEngineConfig.setAutoSwitch(!enabled);
					reopen(parent, PanoramaCategory.OPTIONS, scrollOf(screen));
				})
				.build();
	}

	private static Option<Integer> intervalOption(Screen parent) {
		int defaultValue = PanoramaEngineConfig.intervalMinutes();

		return Option.<Integer>createBuilder()
				.name(Component.translatable("panorama-engine.option.interval"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.interval.hint")))
				.binding(defaultValue, PanoramaEngineConfig::intervalMinutes, value -> {
					PanoramaEngineConfig.setIntervalMinutes(value);
				})
				.controller(option -> IntegerSliderControllerBuilder.create(option)
						.range(PanoramaEngineConfig.MIN_INTERVAL, PanoramaEngineConfig.MAX_INTERVAL)
						.step(1)
						.formatValue(value -> Component.translatable("panorama-engine.option.interval.minutes", value)))
				.build();
	}

	private static Option<Integer> blurStrengthOption() {
		int defaultValue = PanoramaEngineConfig.blurStrength();

		return Option.<Integer>createBuilder()
				.name(Component.translatable("panorama-engine.option.blur_strength"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.blur_strength.hint")))
				.binding(defaultValue, PanoramaEngineConfig::blurStrength, value -> {
					PanoramaEngineConfig.setBlurStrength(value);
					PanoramaManager.scheduleEffectRefresh();
				})
				.controller(option -> IntegerSliderControllerBuilder.create(option)
						.range(PanoramaEngineConfig.MIN_BLUR_STRENGTH, PanoramaEngineConfig.MAX_BLUR_STRENGTH)
						.step(1)
						.formatValue(value -> Component.translatable("panorama-engine.option.blur_strength.value", value)))
				.build();
	}

	private static Option<PanoramaBlurType> blurTypeOption() {
		PanoramaBlurType defaultValue = PanoramaEngineConfig.blurType();

		return Option.<PanoramaBlurType>createBuilder()
				.name(Component.translatable("panorama-engine.option.blur_type"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.blur_type.hint")))
				.binding(defaultValue, PanoramaEngineConfig::blurType, value -> {
					PanoramaEngineConfig.setBlurType(value);
					PanoramaManager.scheduleEffectRefresh();
				})
				.controller(option -> EnumControllerBuilder.create(option).enumClass(PanoramaBlurType.class))
				.build();
	}

		private static ButtonOption waterMediaStatusOption() {
		return ButtonOption.createBuilder()
				.name(Component.translatable("panorama-engine.option.watermedia"))
				.text(Component.translatable("panorama-engine.option.watermedia.status." + WaterMediaSupport.statusMessage()))
				.description(OptionDescription.of(Component.translatable("panorama-engine.option.watermedia.hint")))
				.action((screen, option) -> reopen(screen instanceof PanoramaSelectScreen picker ? picker.returnParent : null,
						PanoramaCategory.OPTIONS, scrollOf(screen)))
				.build();
	}

	private static void reopen(Screen parent, PanoramaCategory category, double scroll) {
		Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(create(parent, category, scroll)));
	}

	/** Re-renders an open picker when the optional WATERMeDIA video state changes. */
	static void refreshOpenScreen() {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft == null || minecraft.gui == null
				|| !(minecraft.gui.screen() instanceof PanoramaSelectScreen picker)) {
			return;
		}

		Screen parent = picker.returnParent;
		PanoramaCategory category = picker.currentCategory();
		double scroll = picker.currentScroll();
		minecraft.execute(() -> {
			if (minecraft.gui.screen() == picker) {
				minecraft.gui.setScreen(create(parent, category, scroll));
			}
		});
	}

	private static double scrollOf(YACLScreen screen) {
		return screen instanceof PanoramaSelectScreen picker ? picker.currentScroll() : 0.0;
	}

	private static ButtonOption uploadOption(Screen parent) {
		return ButtonOption.createBuilder()
				.name(Component.translatable("panorama-engine.screen.upload"))
				.text(Component.translatable("panorama-engine.screen.upload"))
				.description(OptionDescription.of(Component.translatable("panorama-engine.screen.upload_hint")))
				.action((screen, option) -> openUploadDialog(parent))
				.available(PanoramaEngineConfig.enabled())
				.build();
	}

	private static void openUploadDialog(Screen parent) {
		Component title = Component.translatable("panorama-engine.screen.upload_title");
		Thread thread = new Thread(() -> {
			try {
				FileDialog dialog = new FileDialog((Frame) null, title.getString(), FileDialog.LOAD);
				dialog.setFile("*.*");
				dialog.setFilenameFilter((directory, name) -> CustomPanoramas.isSupportedFileName(name));
				dialog.setVisible(true);
				String fileName = dialog.getFile();
				String directory = dialog.getDirectory();
				dialog.dispose();

				if (fileName != null && directory != null) {
					Path source = Paths.get(directory, fileName);
					Minecraft.getInstance().execute(() -> importFileAsync(source, parent));
				}
			} catch (Throwable throwable) {
				PanoramaEngine.LOGGER.error("Could not open the file dialog", throwable);
			}
		}, "panorama-engine-upload");
		thread.setDaemon(true);
		thread.start();
	}

	private static void importFileAsync(Path source, Screen parent) {
		PanoramaNotifications.progress(Component.translatable("panorama-engine.screen.importing"));

		Thread worker = new Thread(() -> {
			Path target = null;

			try {
				target = CustomPanoramas.importFile(source);
				Path imported = target;
				Minecraft.getInstance().execute(() -> finishImport(imported, source, parent));
			} catch (Throwable throwable) {
				cleanup(target, source);
				PanoramaEngine.LOGGER.error("Could not import the panorama file {}", source, throwable);
				showOverlayLater(Component.translatable("panorama-engine.screen.import_failed"));
			}
		}, "panorama-engine-import");
		worker.setDaemon(true);
		worker.start();
	}

	private static void finishImport(Path target, Path source, Screen parent) {
		for (PanoramaPreset preset : PanoramaPresets.forCategory(PanoramaCategory.CUSTOM)) {
			if (!target.equals(preset.archive()) && !target.equals(preset.image()) && !target.equals(preset.video())) {
				continue;
			}

			if (PanoramaManager.requestSelect(preset) == PanoramaManager.SelectionResult.FAILED) {
				cleanup(target, source);
				showOverlay(Component.translatable("panorama-engine.screen.import_failed"));
				return;
			}

			PanoramaNotifications.dismissProgress();
			Minecraft minecraft = Minecraft.getInstance();

			if (minecraft.gui.screen() instanceof PanoramaSelectScreen) {
				minecraft.gui.setScreen(create(parent, PanoramaCategory.CUSTOM));
			}

			return;
		}

		cleanup(target, source);
		PanoramaEngine.LOGGER.warn("Imported file {} was not found in the custom panorama list", source);
		showOverlay(Component.translatable("panorama-engine.screen.import_failed"));
	}

	private static void cleanup(Path target, Path source) {
		if (target == null) {
			return;
		}

		try {
			if (Files.deleteIfExists(target)) {
				PanoramaEngine.LOGGER.info("Deleted rejected panorama file {} (uploaded from {})", target, source);
			}
		} catch (IOException exception) {
			PanoramaEngine.LOGGER.warn("Could not delete the rejected panorama file {}", target, exception);
		}
	}

	private static void showOverlay(Component message) {
		if (Minecraft.getInstance() != null) {
			PanoramaNotifications.show(message);
		}
	}

	private static void showOverlayLater(Component message) {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft != null) {
			minecraft.execute(() -> showOverlay(message));
		}
	}
}
