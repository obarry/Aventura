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

import static org.junit.Assert.*;

import org.junit.Test;

import com.aventura.demo.ViewerCameras.Controls;
import com.aventura.demo.ViewerCameras.FlyPose;
import com.aventura.math.vector.Vector4;

/** The fly camera and the path of the helicopter tour of the SceneViewer (no window) */
public class TestViewerCameras {

	private static final float EPS = 1e-4f;

	private static void assertPoint(float x, float y, float z, Vector4 p) {
		assertEquals(x, p.getX(), EPS);
		assertEquals(y, p.getY(), EPS);
		assertEquals(z, p.getZ(), EPS);
	}

	@Test
	public void testTheFlyCameraStartsWhereTheCameraWas() {
		Vector4 eye = new Vector4(10, 0, 5, 1), poi = new Vector4(0, 0, 0, 1);
		FlyPose pose = FlyPose.looking(eye, poi);
		assertPoint(0, 0, 0, pose.target());
		assertEquals("looking toward -X", Math.PI, Math.abs(pose.yaw()), EPS);
		assertTrue("down", pose.pitch() < 0);
		assertPoint(10, 0, 5, pose.eye());
	}

	@Test
	public void testForwardGoesAlongTheLineOfSight() {
		FlyPose pose = new FlyPose(new Vector4(0, 0, 0, 1), 0, 0, 10);   // looking toward +X
		FlyPose moved = pose.apply(Controls.move(2, 0, 0), 0.5f);
		assertPoint(1, 0, 0, moved.eye());
		FlyPose up = new FlyPose(new Vector4(0, 0, 0, 1), 0, (float) Math.PI / 4, 10).apply(Controls.move(1, 0, 0), 1);
		assertEquals(Math.sqrt(0.5), up.eye().getX(), EPS);
		assertEquals(Math.sqrt(0.5), up.eye().getZ(), EPS);
	}

	@Test
	public void testRightStaysHorizontalAndUpFollowsZ() {
		// Looking toward +X (yaw 0): the right is -Y
		FlyPose pose = new FlyPose(new Vector4(0, 0, 0, 1), 0, 0.5f, 10);
		FlyPose moved = pose.apply(Controls.move(0, 3, 0), 1);
		assertPoint(0, -3, 0, moved.eye());
		assertPoint(0, 0, 2, pose.apply(Controls.move(0, 0, 2), 1).eye());
		// Looking toward +Y (yaw 90 degrees): the right is +X
		FlyPose north = new FlyPose(new Vector4(0, 0, 0, 1), (float) Math.PI / 2, 0, 10);
		assertPoint(1, 0, 0, north.apply(Controls.move(0, 1, 0), 1).eye());
	}

	@Test
	public void testTurningAndThePitchLimit() {
		FlyPose pose = new FlyPose(new Vector4(0, 0, 0, 1), 0, 0, 10);
		FlyPose turned = pose.apply(Controls.turn(0.5f, 10f), 1);
		assertEquals(0.5f, turned.yaw(), EPS);
		assertEquals("the pitch stops short of the vertical", ViewerCameras.MAX_PITCH, turned.pitch(), EPS);
		assertEquals(-ViewerCameras.MAX_PITCH, pose.apply(Controls.turn(0, -10f), 1).pitch(), EPS);
		assertPoint(0, 0, 0, turned.eye());
	}

	@Test
	public void testControlsAddUp() {
		Controls c = Controls.turn(0.1f, 0.2f).plus(Controls.move(1, 2, 3)).plus(Controls.move(1, 0, 0));
		assertEquals(new Controls(0.1f, 0.2f, 2, 2, 3), c);
		assertTrue(Controls.NONE.isNone());
		assertFalse(c.isNone());
	}

	@Test
	public void testTheTourIsALoopAroundTheCenterThroughTheStart() {
		Vector4 center = new Vector4(1, 2, 3, 1), start = new Vector4(11, 2, 8, 1);
		FlightPath path = ViewerCameras.tourAround(center, start);
		assertEquals(ViewerCameras.TOUR_WAYPOINTS, path.getNbWaypoints());
		assertPoint(11, 2, 8, path.eye(0));
		assertPoint(1, 2, 3, path.target(0));
		float radius = 10;
		for (float d = 0; d < path.getLength(); d += path.getLength() / 17) {
			Vector4 e = path.eye(d);
			float horizontal = (float) Math.hypot(e.getX() - 1, e.getY() - 2);
			// The loop is a spline through the waypoints: near the circle, not on it
			assertEquals(radius, horizontal, 0.6f);
			assertPoint(1, 2, 3, path.target(d));
		}
		assertTrue(path.getLength() > 2 * Math.PI * radius * 0.9);
	}

	@Test
	public void testTheTourOfAViewFromAboveHasARadius() {
		FlightPath path = ViewerCameras.tourAround(new Vector4(0, 0, 0, 1), new Vector4(0, 0, 10, 1));
		assertTrue(path.getLength() > 1);
	}

	@Test
	public void testAdvanceLoopsAndLimitsTheStep() {
		assertEquals(5, ViewerCameras.advance(0, 0.5f, 10, 1, 100), EPS);
		assertEquals("a long image slows the tour down", 2.5f, ViewerCameras.advance(0, 10, 10, 0.25f, 100), EPS);
		assertEquals("back to the start at the end of a lap", 5, ViewerCameras.advance(95, 1, 10, 1, 100), EPS);
	}
}
