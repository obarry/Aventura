/*
 * ------------------------------------------------------------------------------
 * MIT License
 *
 * Copyright (c) 2016-2026 Olivier BARRY
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 * ------------------------------------------------------------------------------
 */
package com.aventura.demo;

import com.aventura.math.vector.Vector4;

/**
 * The cameras of the {@link SceneViewer} other than the orbit one: the fly camera, which moves freely, and the path of
 * the helicopter tour. Pure functions and immutable values, without a window, so that they can be tested.
 *
 * @since 3.7
 */
final class ViewerCameras {

	private ViewerCameras() {
	}

	/** The camera modes of the viewer */
	enum Mode {
		ORBIT("Orbit camera"), FLY("Fly camera"), HELICOPTER("Helicopter tour");

		final String label;

		Mode(String label) {
			this.label = label;
		}
	}

	/** The pitch of the fly camera never reaches the vertical: the "up" vector would be undefined */
	static final float MAX_PITCH = (float) Math.toRadians(89);

	/**
	 * What the user asked of the fly camera since the previous image: turn (radians), then move (in steps of the
	 * camera: forward along the line of sight, to the right, up along Z). The Swing thread adds what it receives, the
	 * rendering thread takes it all at each image.
	 */
	record Controls(float yaw, float pitch, float forward, float right, float up) {

		static final Controls NONE = new Controls(0, 0, 0, 0, 0);

		/** A turn: dragging the mouse to look around */
		static Controls turn(float yaw, float pitch) {
			return new Controls(yaw, pitch, 0, 0, 0);
		}

		/** A move: the arrow keys and the mouse wheel */
		static Controls move(float forward, float right, float up) {
			return new Controls(0, 0, forward, right, up);
		}

		Controls plus(Controls c) {
			return new Controls(yaw + c.yaw, pitch + c.pitch, forward + c.forward, right + c.right, up + c.up);
		}

		boolean isNone() {
			return yaw == 0 && pitch == 0 && forward == 0 && right == 0 && up == 0;
		}
	}

	/**
	 * The fly camera: a position and a line of sight given by two angles like for a plane, the yaw (heading, around Z,
	 * from the X axis, counter-clockwise seen from above) and the pitch (above the horizontal). The point it looks at, for
	 * what a saved model keeps of it, is on the line of sight at {@code lookDistance}.
	 */
	record FlyPose(Vector4 eye, float yaw, float pitch, float lookDistance) {

		/** The camera at eye looking at target, which is as far from it as the point looked at stays */
		static FlyPose looking(Vector4 eye, Vector4 target) {
			float dx = target.getX() - eye.getX(), dy = target.getY() - eye.getY(), dz = target.getZ() - eye.getZ();
			float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (!(distance > 0)) return new FlyPose(eye, 0, 0, 1);
			float pitch = (float) Math.asin(Math.max(-1, Math.min(1, dz / distance)));
			return new FlyPose(eye, (float) Math.atan2(dy, dx), pitch, distance);
		}

		/** The unit vector of the line of sight */
		static Vector4 lineOfSight(float yaw, float pitch) {
			float horizontal = (float) Math.cos(pitch);
			return new Vector4(horizontal * (float) Math.cos(yaw), horizontal * (float) Math.sin(yaw), (float) Math.sin(pitch), 0);
		}

		/** The point looked at */
		Vector4 target() {
			Vector4 d = lineOfSight(yaw, pitch);
			return new Vector4(eye.getX() + d.getX() * lookDistance, eye.getY() + d.getY() * lookDistance,
					eye.getZ() + d.getZ() * lookDistance, 1);
		}

		/**
		 * The camera after the controls: it turns first, then moves along its new line of sight (forward), to its right
		 * (the right of the heading: it stays horizontal) and up along Z.
		 *
		 * @param step the length of one step of movement
		 */
		FlyPose apply(Controls c, float step) {
			float newYaw = yaw + c.yaw();
			float newPitch = Math.max(-MAX_PITCH, Math.min(MAX_PITCH, pitch + c.pitch()));
			Vector4 f = lineOfSight(newYaw, newPitch);
			float rx = (float) Math.sin(newYaw), ry = -(float) Math.cos(newYaw);
			float x = eye.getX() + step * (c.forward() * f.getX() + c.right() * rx);
			float y = eye.getY() + step * (c.forward() * f.getY() + c.right() * ry);
			float z = eye.getZ() + step * (c.forward() * f.getZ() + c.up());
			return new FlyPose(new Vector4(x, y, z, 1), newYaw, newPitch, lookDistance);
		}
	}

	/** The number of waypoints of the loop of the helicopter tour */
	static final int TOUR_WAYPOINTS = 8;

	/**
	 * The loop of the helicopter tour: a circle around the point looked at, through the position of the camera, at the
	 * same distance and the same height, with the height varying gently (up and down twice in a lap) so that the
	 * tour is not a flat turntable. The camera always looks at the point, from the camera of the scene to start with.
	 *
	 * @param center the point the camera turns around and looks at
	 * @param start  the position of the camera of the scene: the first waypoint
	 * @return the path (a loop of TOUR_WAYPOINTS waypoints)
	 */
	static FlightPath tourAround(Vector4 center, Vector4 start) {
		float dx = start.getX() - center.getX(), dy = start.getY() - center.getY(), dz = start.getZ() - center.getZ();
		float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		float radius = (float) Math.sqrt(dx * dx + dy * dy);
		// Seen from straight above, the horizontal radius is nothing: the circle takes the distance, at the same height
		if (radius < 0.2f * distance) radius = Math.max(distance, 1e-3f);
		double azimuth = radius == 0 ? 0 : Math.atan2(dy, dx);
		float amplitude = 0.15f * distance;
		float[][] waypoints = new float[TOUR_WAYPOINTS][];
		for (int k = 0; k < TOUR_WAYPOINTS; k++) {
			double angle = 2 * Math.PI * k / TOUR_WAYPOINTS;
			float height = dz + amplitude * (float) Math.sin(2 * angle);
			waypoints[k] = new float[] { center.getX() + radius * (float) Math.cos(azimuth + angle),
					center.getY() + radius * (float) Math.sin(azimuth + angle), center.getZ() + height, center.getX(),
					center.getY(), center.getZ() };
		}
		return new FlightPath(waypoints);
	}

	/**
	 * The distance travelled on a closed path after one more step: the speed times the time elapsed, this time being
	 * limited to maxStepSeconds (an image that is exceptionally long to render slows the tour down instead of making it
	 * jump), back to 0 at the end of a lap.
	 */
	static float advance(float distance, float elapsedSeconds, float speed, float maxStepSeconds, float lapLength) {
		float next = distance + speed * Math.min(elapsedSeconds, maxStepSeconds);
		return next >= lapLength ? next - lapLength : next;
	}
}
