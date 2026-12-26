package panorama.engine.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

import panorama.engine.PanoramaEngine;

/**
 * Switches to another built-in panorama while the title screen is open. The countdown lives in
 * {@link AutoSwitchTimer}; both the client tick and the screen render hook report what is on
 * screen, so the timer consumes real time only while the title is active and never counts the
 * same elapsed time twice.
 */
public final class PanoramaRotator {
	private static final AutoSwitchTimer TIMER = new AutoSwitchTimer(System::nanoTime);

	private PanoramaRotator() {
	}

	/** Client tick heartbeat. */
	public static void tick(Minecraft client) {
		observe(client != null && client.gui != null ? client.gui.screen() : null);
	}

	/** Render heartbeat for the screen whose background is about to be extracted this frame. */
	public static void observeRenderedScreen(Screen screen) {
		observe(screen);
	}

	private static void observe(Screen screen) {
		boolean active = PanoramaEngineConfig.enabled() && PanoramaEngineConfig.autoSwitch();
		int interval = PanoramaEngineConfig.intervalMinutes();
		String selectedId = PanoramaManager.selected().id();
		AutoSwitchTimer.Observation observation = TIMER.observe(active, screen instanceof TitleScreen, interval, selectedId);

		if (observation.reset() != AutoSwitchTimer.ResetReason.NONE) {
			logReset(observation.reset(), selectedId, TIMER.intervalMinutes());
		}

		if (observation.paused()) {
			PanoramaEngine.LOGGER.debug("Auto-switch timer paused while another screen is shown ({} minute(s), {} remaining)", TIMER.intervalMinutes(), remainingText());
		}

		if (observation.resumed()) {
			PanoramaEngine.LOGGER.debug("Auto-switch timer resumed on the title screen ({} minute(s), {} remaining)", TIMER.intervalMinutes(), remainingText());
		}

		if (observation.action() == AutoSwitchTimer.Action.SCHEDULE) {
			PanoramaEngine.LOGGER.debug("Auto-switch timer is due; scheduling the panorama switch on the main thread");
			schedule(observation.token());
		}
	}

	private static void logReset(AutoSwitchTimer.ResetReason reason, String selectedId, int intervalMinutes) {
		switch (reason) {
			case INITIAL, REENABLED -> PanoramaEngine.LOGGER.info(
					"Auto-switch timer started: {} minute(s) on the title screen before switching away from {}",
					intervalMinutes, selectedId);
			case INTERVAL_CHANGED -> PanoramaEngine.LOGGER.debug(
					"Auto-switch timer restarted after an interval change: waiting {} minute(s) from {}",
					intervalMinutes, selectedId);
			case MANUAL_SELECTION -> PanoramaEngine.LOGGER.debug(
					"Auto-switch timer restarted after a manual panorama selection: waiting {} minute(s) from {}",
					intervalMinutes, selectedId);
			default -> {
			}
		}
	}

	private static void schedule(long token) {
		Minecraft client = Minecraft.getInstance();

		if (client == null) {
			TIMER.abandon(token);
			return;
		}

		client.execute(() -> runScheduledSwitch(client, token));
	}

	private static void runScheduledSwitch(Minecraft client, long token) {
		if (!TIMER.isPending(token)) {
			// A newer round was started after this task was queued.
			return;
		}

		if (!PanoramaEngineConfig.enabled() || !PanoramaEngineConfig.autoSwitch()
				|| client.gui == null || !(client.gui.screen() instanceof TitleScreen)) {
			TIMER.abandon(token);
			PanoramaEngine.LOGGER.debug("Auto-switch is due but postponed: the title screen is no longer active or auto-switch was changed");
			return;
		}

		PanoramaPreset current = PanoramaManager.selected();
		PanoramaPreset next = PanoramaPresets.randomOther(current.id());

		if (next == null) {
			PanoramaEngine.LOGGER.info("Auto-switch found no other built-in panorama to switch to from {}; waiting another {} minute(s)",
					current.id(), TIMER.intervalMinutes());
			TIMER.finish(token, false, current.id());
			return;
		}

		PanoramaManager.SelectionResult result;

		try {
			result = PanoramaManager.requestSelect(next);
		} catch (RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not auto-switch to panorama {} from {}", next.id(), current.id(), exception);
			TIMER.finish(token, false, PanoramaManager.selected().id());
			return;
		}

		if (result == PanoramaManager.SelectionResult.FAILED) {
			PanoramaEngine.LOGGER.warn("Could not auto-switch to panorama {} from {}; next attempt in {} minute(s)",
					next.id(), current.id(), TIMER.intervalMinutes());
			TIMER.finish(token, false, PanoramaManager.selected().id());
			return;
		}

		PanoramaEngine.LOGGER.info("Auto-switched panorama on the title screen: {} -> {}; next switch in {} minute(s)",
				current.id(), next.id(), TIMER.intervalMinutes());
		TIMER.finish(token, true, PanoramaEngineConfig.selectedId());
	}

	private static String remainingText() {
		long seconds = (TIMER.remainingNanos() + 999_999_999L) / 1_000_000_000L;
		return seconds + "s";
	}
}
