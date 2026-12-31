package panorama.engine.client;

import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Pure countdown state for automatic panorama switching. It consumes real time only while the
 * mod is enabled, auto-switch is on, and the title screen is active; every other screen pauses
 * the remaining time without clearing it. Settings or a manual selection start a fresh round.
 * A due switch is scheduled once and completed on the main thread by {@link PanoramaRotator}.
 */
final class AutoSwitchTimer {
	static final long NANOS_PER_MINUTE = 60_000_000_000L;

	enum Action {
		NONE,
		SCHEDULE
	}

	enum ResetReason {
		NONE,
		INITIAL,
		REENABLED,
		INTERVAL_CHANGED,
		MANUAL_SELECTION
	}

	/** One heartbeat result: whether to schedule a switch, why a fresh round began, and transitions. */
	record Observation(Action action, long token, ResetReason reset, boolean paused, boolean resumed) {
	}

	private final LongSupplier clock;
	private boolean initialised;
	private long lastSampleNanos;
	private boolean active;
	private boolean onTitle;
	private int intervalMinutes;
	private String observedSelectedId;
	private long remainingNanos;
	private boolean due;
	private long pendingToken;
	private long sequence;

	AutoSwitchTimer(LongSupplier clock) {
		this.clock = Objects.requireNonNull(clock, "clock");
	}

	Observation observe(boolean active, boolean onTitle, int intervalMinutes, String selectedId) {
		Objects.requireNonNull(selectedId, "selectedId");
		int interval = Math.max(1, intervalMinutes);
		long now = clock.getAsLong();

		if (!initialised) {
			initialised = true;
			lastSampleNanos = now;
			this.active = active;
			this.onTitle = onTitle;
			this.intervalMinutes = interval;
			this.observedSelectedId = selectedId;

			if (!active) {
				return new Observation(Action.NONE, 0L, ResetReason.NONE, false, false);
			}

			arm(interval);
			return new Observation(Action.NONE, 0L, ResetReason.INITIAL, false, false);
		}

		long elapsed = now - lastSampleNanos;
		if (elapsed >= 0L) {
			// Keep the high-water mark if the clock ever jumps backward, so recovering from
			// the jump cannot count the same wall time twice or fire the switch early.
			lastSampleNanos = now;
		}
		boolean wasActive = this.active;
		boolean wasOnTitle = this.onTitle;

		// Consume only time that passed while the title screen was active.
		if (wasActive && wasOnTitle && !due && elapsed > 0L) {
			remainingNanos = Math.max(0L, remainingNanos - elapsed);

			if (remainingNanos == 0L) {
				due = true;
			}
		}

		if (!active) {
			boolean paused = wasActive;
			this.active = false;
			this.onTitle = onTitle;
			this.intervalMinutes = interval;
			this.observedSelectedId = selectedId;
			pendingToken = 0L;
			due = false;
			remainingNanos = 0L;
			return new Observation(Action.NONE, 0L, ResetReason.NONE, paused, false);
		}

		ResetReason reset = ResetReason.NONE;

		if (!wasActive) {
			reset = ResetReason.REENABLED;
		} else if (interval != this.intervalMinutes) {
			reset = ResetReason.INTERVAL_CHANGED;
		} else if (!selectedId.equals(this.observedSelectedId)) {
			reset = ResetReason.MANUAL_SELECTION;
		}

		this.active = true;
		this.onTitle = onTitle;
		this.intervalMinutes = interval;
		this.observedSelectedId = selectedId;

		if (reset != ResetReason.NONE) {
			// A new round also discards a switch that was waiting for the main thread.
			arm(interval);
		}

		boolean paused = wasActive && wasOnTitle && !onTitle;
		boolean resumed = wasActive && !wasOnTitle && onTitle;

		if (due && pendingToken == 0L && onTitle) {
			long token = ++sequence;
			pendingToken = token;
			return new Observation(Action.SCHEDULE, token, reset, paused, resumed);
		}

		return new Observation(Action.NONE, 0L, reset, paused, resumed);
	}

	/** True when {@code token} is still the one scheduled switch awaiting its main-thread task. */
	boolean isPending(long token) {
		return token != 0L && token == pendingToken;
	}

	boolean hasPending() {
		return pendingToken != 0L;
	}

	boolean isDue() {
		return due;
	}

	boolean isActive() {
		return active;
	}

	long remainingNanos() {
		return remainingNanos;
	}

	int intervalMinutes() {
		return intervalMinutes;
	}

	/** The scheduled task could not run because the title screen went away; keep the elapsed timer. */
	void abandon(long token) {
		if (token == pendingToken) {
			pendingToken = 0L;
		}
	}

	/**
	 * The scheduled task finished. Success resets a full interval and adopts the new selection as
	 * the baseline; failure also waits a full interval before another attempt.
	 */
	void finish(long token, boolean switched, String selectedIdAfter) {
		if (token == 0L || token != pendingToken) {
			return;
		}

		pendingToken = 0L;
		due = false;
		observedSelectedId = Objects.requireNonNull(selectedIdAfter, "selectedIdAfter");
		remainingNanos = intervalMinutes * NANOS_PER_MINUTE;
	}

	private void arm(int interval) {
		intervalMinutes = interval;
		remainingNanos = interval * NANOS_PER_MINUTE;
		due = false;
		pendingToken = 0L;
	}
}
