package panorama.engine.client;

/**
 * Horizontal drag inertia for the title-screen cube map. This is pure state and arithmetic so
 * its behaviour does not depend on rendering: a drag turns the panorama directly and tracks
 * pointer speed; releasing keeps that angular speed and lets friction slow it down. The
 * vanilla auto-rotation is a separate motion and is never changed by this class.
 */
public final class PanoramaInertia {
	/** Rotation gained per horizontal screen pixel dragged. */
	static final float DEGREES_PER_PIXEL = 0.22F;
	/** The fastest extra spin a flick can impart. */
	static final float MAX_VELOCITY = 380.0F;
	/** Time constant of the drag-to-velocity smoothing. */
	static final float VELOCITY_RESPONSE_SECONDS = 0.045F;
	/** Time constant of the friction after release. */
	static final float COAST_TIME_CONSTANT_SECONDS = 0.72F;
	/** Below this speed the remaining coast is stopped. */
	static final float STOP_VELOCITY = 0.08F;
	/** Horizontal movement needed before a press becomes a drag. */
	static final float DRAG_START_PIXELS = 2.0F;
	/** A long frame (for example, a pause) advances the coast by at most this much. */
	static final float MAX_FRAME_SECONDS = 0.1F;

	private float offsetDegrees;
	private float coastVelocity;
	private float pointerVelocity;
	private float pressX;
	private float previousX;
	private float belowThresholdSeconds;
	private boolean pressed;
	private boolean dragging;

	/** Remembers where a background press began. It does not move or stop the panorama yet. */
	public void press(float x) {
		this.pressed = true;
		this.dragging = false;
		this.pressX = x;
		this.previousX = x;
		this.pointerVelocity = 0.0F;
		this.belowThresholdSeconds = 0.0F;
	}

	/**
	 * Feeds a drag event's current horizontal position and the time since the previous one.
	 * Returns true once the pointer has moved far enough to be dragging the panorama.
	 */
	public boolean drag(float x, float secondsSincePreviousEvent) {
		if (!this.pressed) {
			return false;
		}

		float dt = clamp(secondsSincePreviousEvent, 0.0F, 0.5F);

		if (!this.dragging) {
			float fromPress = x - this.pressX;
			this.belowThresholdSeconds += dt;
			this.previousX = x;

			if (Math.abs(fromPress) < DRAG_START_PIXELS) {
				return false;
			}

			this.dragging = true;
			this.coastVelocity = 0.0F;
			this.offsetDegrees = wrap(this.offsetDegrees + fromPress * DEGREES_PER_PIXEL);
			this.observeVelocity(fromPress, this.belowThresholdSeconds);
			return true;
		}

		float dx = x - this.previousX;
		this.previousX = x;
		this.offsetDegrees = wrap(this.offsetDegrees + dx * DEGREES_PER_PIXEL);
		this.observeVelocity(dx, dt);
		return true;
	}

	/**
	 * Called once per drawn frame while the panorama is visible. While the pointer is held,
	 * the drag itself controls the turn and momentum is frozen. Otherwise the stored angular
	 * velocity coasts with exponential friction and the turn is integrated exactly.
	 */
	public void advance(float seconds) {
		if (this.dragging || this.coastVelocity == 0.0F || seconds <= 0.0F) {
			return;
		}

		float dt = Math.min(seconds, MAX_FRAME_SECONDS);
		float keep = (float) Math.exp(-dt / COAST_TIME_CONSTANT_SECONDS);
		this.offsetDegrees = wrap(this.offsetDegrees + this.coastVelocity * COAST_TIME_CONSTANT_SECONDS * (1.0F - keep));
		this.coastVelocity *= keep;

		if (Math.abs(this.coastVelocity) < STOP_VELOCITY) {
			this.coastVelocity = 0.0F;
		}
	}

	/** Ends the drag and releases its last horizontal pointer speed as coasting spin. */
	public void release(float secondsSinceLastDragEvent) {
		if (!this.pressed) {
			return;
		}

		if (this.dragging) {
			float idle = Math.max(0.0F, secondsSinceLastDragEvent);
			this.coastVelocity = clamp(this.pointerVelocity * (float) Math.exp(-idle / VELOCITY_RESPONSE_SECONDS), -MAX_VELOCITY, MAX_VELOCITY);
			if (Math.abs(this.coastVelocity) < STOP_VELOCITY) {
				this.coastVelocity = 0.0F;
			}
		}

		this.endPointer();
	}

	/** Ends a pointer gesture without applying momentum; any current coast is unchanged. */
	public void cancelPointer() {
		this.endPointer();
	}

	/** Forgets the gesture and returns to the unchanged vanilla panorama. */
	public void reset() {
		this.endPointer();
		this.coastVelocity = 0.0F;
		this.offsetDegrees = 0.0F;
	}

	public float offsetDegrees() {
		return this.offsetDegrees;
	}

	private void endPointer() {
		this.pressed = false;
		this.dragging = false;
		this.pointerVelocity = 0.0F;
		this.belowThresholdSeconds = 0.0F;
	}

	private void observeVelocity(float dx, float dt) {
		if (dt <= 0.0001F) {
			return;
		}

		float speed = clamp(dx / dt * DEGREES_PER_PIXEL, -MAX_VELOCITY, MAX_VELOCITY);
		float blend = 1.0F - (float) Math.exp(-dt / VELOCITY_RESPONSE_SECONDS);
		this.pointerVelocity += (speed - this.pointerVelocity) * blend;
	}

	private static float wrap(float degrees) {
		float wrapped = degrees % 360.0F;

		if (wrapped >= 180.0F) {
			wrapped -= 360.0F;
		} else if (wrapped < -180.0F) {
			wrapped += 360.0F;
		}

		return wrapped;
	}

	private static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}
}
