package panorama.engine.client;

import java.util.ArrayList;
import java.util.List;

/** Pure-Java checks that WATERMeDIA GL work is owned by a pump that survives a video release. */
public final class VideoRenderPumpHarness {
	public static void main(String[] args) {
		int[] checks = {0};
		VideoRenderPump pump = new VideoRenderPump();
		List<Integer> ran = new ArrayList<>();
		pump.submit(() -> ran.add(1));
		pump.submit(() -> ran.add(2));
		tap: {
			if (pump.drain(64, failure -> { throw new AssertionError(failure); }) != 2) throw new AssertionError("first drain count");
			checks[0]++;
			if (!ran.equals(List.of(1, 2))) throw new AssertionError("first drain order " + ran);
			checks[0]++;
		}
		// Simulates dropping an old video: the queue is shared and has no owner to clear.
		pump.submit(() -> ran.add(3));
		if (pump.drain(1, failure -> { throw new AssertionError(failure); }) != 1) throw new AssertionError("second drain count");
		checks[0]++;
		if (!ran.equals(List.of(1, 2, 3))) throw new AssertionError("new owner's task was lost " + ran);
		checks[0]++;
		pump.submit(() -> { throw new IllegalStateException("fake GL failure"); });
		pump.submit(() -> ran.add(4));
		int[] failures = {0};
		if (pump.drain(64, failure -> failures[0]++) != 2) throw new AssertionError("failed task stops queue");
		checks[0]++;
		if (failures[0] != 1 || !ran.equals(List.of(1, 2, 3, 4))) throw new AssertionError("bad failure isolation");
		checks[0]++;
		for (int i = 0; i < 70; i++) { int value = i; pump.submit(() -> ran.add(10 + value)); }
		if (pump.drain(64, failure -> {}) != 64 || pump.pending() != 6) throw new AssertionError("budget limit");
		checks[0]++;
		if (pump.drain(100, failure -> {}) != 6 || pump.pending() != 0) throw new AssertionError("remainder drain");
		checks[0]++;
		// The shared pump is owned by the mod, reachable without the WATERMeDIA types.
		VideoRenderPump.enqueue(() -> ran.add(99));
		VideoRenderPump.enqueue(() -> { throw new IllegalArgumentException("shared failure"); });
		int[] sharedFailures = {0};
		if (VideoRenderPump.drainShared(failure -> sharedFailures[0]++) != 2) throw new AssertionError("shared drain count");
		checks[0]++;
		if (sharedFailures[0] != 1 || ran.get(ran.size() - 1) != 99) throw new AssertionError("shared drain behavior");
		checks[0]++;
		if (VideoRenderPump.drainShared(failure -> {}) != 0) throw new AssertionError("shared queue should be empty");
		checks[0]++;
		System.out.println("VideoRenderPumpHarness PASS " + checks[0] + " checks");
	}
}