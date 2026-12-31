package panorama.engine.client;

/**
 * Runs the real {@link AutoSwitchTimer} against a manual clock, without Minecraft classes.
 * Compile with the mod's client classes on the classpath and run main.
 */
public final class AutoSwitchTimerHarness {
	private static final long MINUTE = AutoSwitchTimer.NANOS_PER_MINUTE;
	private static final class Clock {
		long now = 5_000_000_000L;
		long get() { return now; }
		void advance(long nanos) { now += nanos; }
	}

	private static int checks;

	public static void main(String[] args) {
		fullIntervalSwitchesOnce();
		settingsScreensPauseAndResume();
		settingChangesRestartCountdown();
		manualSelectionRestartsButAutoswitchDoesNot();
		disabledDoesNotCount();
		dueButOffTitleDefers();
		duplicateHeartbeatsDoNotDoubleCount();
		failureAndNoCandidateBackOff();
		singlePresetDoesNotSwitch();
		clockAnomaliesNeverAdvance();
		System.out.println("AutoSwitchTimerHarness PASS " + checks + " checks");
	}

	private static void check(boolean condition, String what) {
		checks++;
		if (!condition) throw new AssertionError(what);
	}

	private static AutoSwitchTimer.Observation observe(AutoSwitchTimer timer, boolean active, boolean title, int minutes, String selection) {
		return timer.observe(active, title, minutes, selection);
	}

	private static void fullIntervalSwitchesOnce() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		check(observe(timer, true, true, 1, "current").reset() == AutoSwitchTimer.ResetReason.INITIAL, "initial starts the countdown");
		clock.advance(MINUTE - 1);
		check(!observe(timer, true, true, 1, "current").action().equals(AutoSwitchTimer.Action.SCHEDULE), "not early");
		clock.advance(1);
		AutoSwitchTimer.Observation due = observe(timer, true, true, 1, "current");
		check(due.action() == AutoSwitchTimer.Action.SCHEDULE, "due at exactly one minute");
		check(timer.isDue() && timer.hasPending() && timer.isPending(due.token()), "only one pending switch");
		check(observe(timer, true, true, 1, "current").action() == AutoSwitchTimer.Action.NONE, "not scheduled twice before completion");
		timer.finish(due.token(), true, "vanilla/1.8");
		clock.advance(MINUTE - 1);
		check(observe(timer, true, true, 1, "vanilla/1.8").action() == AutoSwitchTimer.Action.NONE, "new full interval after switch");
		clock.advance(1);
		check(observe(timer, true, true, 1, "vanilla/1.8").action() == AutoSwitchTimer.Action.SCHEDULE, "second round fires once");
	}

	private static void settingsScreensPauseAndResume() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, true, true, 2, "current"); clock.advance(60_000_000_000L);
		AutoSwitchTimer.Observation paused = observe(timer, true, false, 2, "current");
		check(paused.paused() && timer.remainingNanos() == 60_000_000_000L, "opening settings pauses, does not reset");
		for (int i = 0; i < 12; i++) { clock.advance(5 * MINUTE); observe(timer, true, false, 2, "current"); }
		check(timer.remainingNanos() == 60_000_000_000L && !timer.isDue(), "long pause never consumes time");
		AutoSwitchTimer.Observation resumed = observe(timer, true, true, 2, "current");
		check(resumed.resumed() && resumed.reset() == AutoSwitchTimer.ResetReason.NONE, "return resumes without reset");
		clock.advance(59_999_999_999L);
		check(!observe(timer, true, true, 2, "current").action().equals(AutoSwitchTimer.Action.SCHEDULE), "still short after resume");
		clock.advance(1);
		check(observe(timer, true, true, 2, "current").action() == AutoSwitchTimer.Action.SCHEDULE, "remaining second completes");
		observe(timer, true, false, 2, "current"); observe(timer, true, true, 2, "current");
		check(timer.hasPending(), "leaving and returning before main thread runs keeps the scheduled task");
	}

	private static void settingChangesRestartCountdown() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, true, true, 1, "current"); clock.advance(50_000_000_000L);
		check(observe(timer, true, true, 3, "current").reset() == AutoSwitchTimer.ResetReason.INTERVAL_CHANGED, "interval change is reported");
		check(timer.remainingNanos() == 3 * MINUTE, "new interval counts from scratch");
		clock.advance(50_000_000_000L);
		check(!observe(timer, true, true, 3, "current").action().equals(AutoSwitchTimer.Action.SCHEDULE), "old interval did not fire");
		clock.advance(130_000_000_000L);
		check(observe(timer, true, true, 3, "current").action() == AutoSwitchTimer.Action.SCHEDULE, "schedules at new interval");
		clock.advance(MINUTE); observe(timer, false, true, 3, "current");
		check(!timer.hasPending() && !timer.isDue() && timer.remainingNanos() == 0, "reaching due then switching off clears pending state");
		observe(timer, false, false, 3, "current"); clock.advance(5 * MINUTE);
		check(observe(timer, false, false, 5, "current").reset() == AutoSwitchTimer.ResetReason.NONE, "changing settings while inactive does not start time");
		AutoSwitchTimer.Observation resuming = observe(timer, true, true, 5, "current");
		check(resuming.reset() == AutoSwitchTimer.ResetReason.REENABLED && timer.remainingNanos() == 5 * MINUTE, "reactivation starts the current interval");
	}

	private static void manualSelectionRestartsButAutoswitchDoesNot() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, true, true, 1, "current"); clock.advance(40_000_000_000L);
		observe(timer, true, true, 1, "current");
		AutoSwitchTimer.Observation manual = observe(timer, true, true, 1, "vanilla/1.8");
		check(manual.reset() == AutoSwitchTimer.ResetReason.MANUAL_SELECTION && manual.action() == AutoSwitchTimer.Action.NONE, "manual selection resets and does not schedule");
		check(timer.remainingNanos() == MINUTE, "manual selection gets a full interval");
		clock.advance(40_000_000_000L);
		observe(timer, true, true, 1, "vanilla/1.8"); clock.advance(MINUTE);
		AutoSwitchTimer.Observation due = observe(timer, true, true, 1, "vanilla/1.8");
		check(due.action() == AutoSwitchTimer.Action.SCHEDULE, "manual round becomes due");
		timer.finish(due.token(), true, "special/be_preview");
		AutoSwitchTimer.Observation own = observe(timer, true, true, 1, "special/be_preview");
		check(own.reset() == AutoSwitchTimer.ResetReason.NONE && timer.remainingNanos() == MINUTE, "own switch is not seen as manual");
		clock.advance(30_000_000_000L); observe(timer, true, true, 1, "special/be_preview");
		check(timer.remainingNanos() == 30_000_000_000L, "new round is measured from its start");
	}

	private static void disabledDoesNotCount() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, false, true, 1, "current"); clock.advance(3 * MINUTE);
		check(observe(timer, true, true, 1, "current").reset() == AutoSwitchTimer.ResetReason.REENABLED, "off at start gets a fresh interval when switched on");
		observe(timer, false, true, 1, "current"); clock.advance(10 * MINUTE);
		check(!timer.isActive() && !timer.isDue() && !timer.hasPending(), "disabled discards time even on title");
		check(observe(timer, true, true, 1, "current").action() == AutoSwitchTimer.Action.NONE, "does not fire immediately on enable");
		check(timer.remainingNanos() == MINUTE, "disabled time never counted");
	}

	private static void dueButOffTitleDefers() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, true, true, 1, "current"); clock.advance(MINUTE);
		check(observe(timer, true, false, 1, "current").action() == AutoSwitchTimer.Action.NONE, "does not fire while settings are open");
		check(timer.isDue() && !timer.hasPending(), "due is remembered during pause");
		clock.advance(5 * MINUTE); observe(timer, true, false, 1, "current");
		AutoSwitchTimer.Observation back = observe(timer, true, true, 1, "current");
		check(back.action() == AutoSwitchTimer.Action.SCHEDULE && back.resumed(), "scheduled after returning to title");
	}

	private static void duplicateHeartbeatsDoNotDoubleCount() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, true, true, 1, "current"); clock.advance(MINUTE / 2);
		observe(timer, true, true, 1, "current"); observe(timer, true, true, 1, "current"); observe(timer, true, true, 1, "current");
		check(Math.abs(timer.remainingNanos() - (MINUTE - MINUTE / 2)) <= 1, "same clock instant counted only once");
		clock.advance(100_000_000L); observe(timer, true, true, 1, "current");
		clock.advance(100_000_000L); observe(timer, true, true, 1, "current");
		check(Math.abs(timer.remainingNanos() - (MINUTE - MINUTE / 2 - 200_000_000L)) <= 1, "elapsed time is shared across both heartbeats");
		clock.advance(MINUTE);
		AutoSwitchTimer.Observation a = observe(timer, true, true, 1, "current");
		AutoSwitchTimer.Observation b = observe(timer, true, true, 1, "current");
		check(a.action() == AutoSwitchTimer.Action.SCHEDULE && b.action() == AutoSwitchTimer.Action.NONE && timer.isPending(a.token()) && b.token() == 0L, "one schedule per round");
	}

	private static void failureAndNoCandidateBackOff() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, true, true, 1, "current"); clock.advance(2 * MINUTE);
		AutoSwitchTimer.Observation first = observe(timer, true, true, 1, "current");
		timer.finish(first.token(), false, "current");
		check(!timer.isDue() && timer.remainingNanos() == MINUTE, "failure waits a full round, not every tick");
		clock.advance(MINUTE - 1);
		check(observe(timer, true, true, 1, "current").action() == AutoSwitchTimer.Action.NONE, "failure does not retry early");
		clock.advance(1); AutoSwitchTimer.Observation second = observe(timer, true, true, 1, "current");
		check(second.action() == AutoSwitchTimer.Action.SCHEDULE && second.token() != first.token(), "next attempt after a full interval with a fresh token");
		timer.finish(first.token(), false, "current");
		check(timer.hasPending() && timer.isDue(), "stale completion cannot clear a newer attempt");
		timer.finish(second.token(), false, "current");
		check(!timer.hasPending() && timer.remainingNanos() == MINUTE, "no-candidate completion follows same back-off");
	}

	private static void singlePresetDoesNotSwitch() {
		// The rotator only schedules; no other preset means the completion is a failed/no-candidate round.
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, true, true, 1, "current"); clock.advance(MINUTE);
		AutoSwitchTimer.Observation o = observe(timer, true, true, 1, "current");
		timer.finish(o.token(), false, "current");
		check(timer.remainingNanos() == MINUTE && !timer.isDue(), "only preset: no switch, no spin");
	}

	private static void clockAnomaliesNeverAdvance() {
		Clock clock = new Clock(); AutoSwitchTimer timer = new AutoSwitchTimer(clock::get);
		observe(timer, true, true, 1, "current");
		clock.advance(-10 * MINUTE); check(observe(timer, true, true, 1, "current").action() == AutoSwitchTimer.Action.NONE, "backward clock does not count");
		check(timer.remainingNanos() == MINUTE, "backward clock preserves remaining time");
		clock.advance(10 * MINUTE); check(observe(timer, true, true, 1, "current").action() == AutoSwitchTimer.Action.NONE, "large forward jump is consumed but does not fire when remaining time is intact");
		check(timer.remainingNanos() == MINUTE, "forward jump after backward clock consumes the same amount");
		clock.advance(MINUTE); AutoSwitchTimer.Observation o = observe(timer, true, true, 1, "current");
		check(o.action() == AutoSwitchTimer.Action.SCHEDULE, "normal timing still works after clock anomaly");
		timer.finish(o.token(), true, "vanilla/1.8");
		observe(timer, true, true, 1, "vanilla/1.8"); clock.advance(MINUTE);
		long token = observe(timer, true, true, 1, "vanilla/1.8").token();
		check(timer.isPending(token), "token accepted");
		timer.abandon(token); check(!timer.hasPending() && timer.isDue(), "abandon keeps due without retrying on every frame");
		check(observe(timer, true, true, 1, "vanilla/1.8").action() == AutoSwitchTimer.Action.SCHEDULE, "a task abandoned because the screen changed can be scheduled again on return");
	}
}
