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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.io.FormatVersion;
import com.aventura.io.Lens;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelFiles;
import com.aventura.io.ModelIOException;
import com.aventura.io.Rendering;
import com.aventura.io.SaveOptions;
import com.aventura.io.SceneCamera;
import com.aventura.io.Shot;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;

/**
 * Model files with the scenes of the demos (the aventura-io module, as the SceneViewer uses it): a scene of the
 * documentation saved and opened again renders the same image, pixel for pixel; a scene with a computed texture is
 * refused; a scene saved with its lighting renders the same image under the lighting read back; a model opened is seen
 * whole by the camera of SceneViewer.fileScene().
 */
public class TestSceneFiles {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	/** The image of a scene, whole (without the crop of the documentation) */
	private static BufferedImage render(DemoScene s, World world) {
		return new DemoScene(world, s.getLighting(), s.getEye(), s.getPoi(), s.getRenderContext(), s.getPerspective())
				.render();
	}

	private static int differentPixels(BufferedImage a, BufferedImage b) {
		int different = 0;
		for (int y = 0; y < a.getHeight(); y++) {
			for (int x = 0; x < a.getWidth(); x++) {
				if (a.getRGB(x, y) != b.getRGB(x, y)) different++;
			}
		}
		return different;
	}

	@Test
	public void testDocumentationScenesRoundTrip() throws IOException {
		// Scenes quick to render: lights and shadows, textures from files, a tree of Elements, the shapes of the cookbook
		for (String name : new String[] { "spotlights.jpg", "point_shadows.jpg", "cookbook_gallery.png", "urbanscape_street.jpg" }) {
			DemoScene scene = DocumentationImages.scenes().get(name).get();
			Path file = temp.getRoot().toPath().resolve(SceneViewer.sceneName(name) + ".av3d");
			ModelFiles.save(scene.getWorld(), file);
			ModelDocument read = ModelFiles.load(file);
			assertTrue(name + " " + read.getWarnings(), read.getWarnings().isEmpty());
			assertEquals(name, 0, differentPixels(render(scene, scene.getWorld()), render(scene, read.getWorld())));
		}
	}

	@Test
	public void testLighting() throws IOException {
		// The lighting is saved next to the World (format 1.1): directional, point and spot lights, their shadow maps.
		// Read back, the scene under its own lighting read back is the original image.
		for (String name : new String[] { "spotlights.jpg", "spot_shadows.jpg", "point_shadows.jpg", "urbanscape_street.jpg" }) {
			DemoScene scene = DocumentationImages.scenes().get(name).get();
			Path file = temp.getRoot().toPath().resolve(SceneViewer.sceneName(name) + ".av3d");
			ModelFiles.save(ModelDocument.newDocument(scene.getWorld(), scene.getLighting()), file);
			ModelDocument read = ModelFiles.load(file);
			assertEquals(name, scene.getLighting().getShadowingLights().size(),
					read.getLighting().getShadowingLights().size());
			BufferedImage opened = new DemoScene(read.getWorld(), read.getLighting(), scene.getEye(), scene.getPoi(),
					scene.getRenderContext(), scene.getPerspective()).render();
			assertEquals(name, 0, differentPixels(scene.render(), opened));
		}
	}

	@Test
	public void testShot() throws IOException {
		// The whole scene is saved: the World, its lighting, and a shot (the camera of the scene, its lens, its
		// rendering). Read back, the shot renders the original image. The scenes made with a number of pixels per unit
		// get their PerspectiveContext again from it (toPerspectiveContextWithPPU()), the one made with a width in
		// pixels from that width (toPerspectiveContext(): aventura_demo, 800 x 480, whose landmarks are not saved).
		for (String name : new String[] { "spot_shadows.jpg", "haze_avenue.jpg", "sun_street.jpg", "aventura_demo.jpg" }) {
			DemoScene scene = DocumentationImages.scenes().get(name).get();
			PerspectiveContext perspective = scene.getPerspective();
			RenderContext look = new RenderContext(scene.getRenderContext()).setDisplayLandmark(false);
			Shot shot = new Shot("shot", SceneCamera.zUp("camera", scene.getEye(), scene.getPoi(),
					Lens.of(perspective.getPerspective())), new Rendering("rendering", look));
			Path file = temp.getRoot().toPath().resolve(SceneViewer.sceneName(name) + ".av3d");
			ModelFiles.save(ModelDocument.builder(scene.getWorld()).lighting(scene.getLighting()).defaultShot(shot)
					.build(), file);

			ModelDocument document = ModelFiles.load(file);
			Shot read = document.getDefaultShot();
			Lens lens = read.camera().getLens();
			PerspectiveContext again = name.equals("aventura_demo.jpg") ? lens.toPerspectiveContext(perspective.getPixelWidth())
					: lens.toPerspectiveContextWithPPU(perspective.getPPU());
			assertEquals(name, perspective.getPixelWidth(), again.getPixelWidth());
			assertEquals(name, perspective.getPixelHeight(), again.getPixelHeight());
			BufferedImage original = new DemoScene(scene.getWorld(), scene.getLighting(), scene.getEye(), scene.getPoi(),
					look, perspective).render();
			BufferedImage opened = new DemoScene(document.getWorld(), document.getLighting(), read.camera().getEye(),
					read.camera().getPoi(), read.rendering().getContext(), again).render();
			assertEquals(name, 0, differentPixels(original, opened));
		}
	}

	@Test
	public void testSceneSavedOpensAsItWasShown() throws IOException {
		// The SceneViewer saves the scene shown (sceneDocument()): opened again (fileScene()), it is the same image
		DemoScene scene = DocumentationImages.scenes().get("haze_avenue.jpg").get();
		Path file = temp.getRoot().toPath().resolve("haze_avenue.av3d");
		ModelFiles.save(SceneViewer.sceneDocument(null, "haze_avenue", scene.getWorld(), scene.getLighting(),
				scene.getEye(), scene.getPoi(), scene.getPerspective(), scene.getRenderContext()), file);
		ModelDocument read = ModelFiles.load(file);
		assertEquals("haze_avenue", read.getDefaultShot().name());
		DemoScene opened = SceneViewer.fileScene(read);
		BufferedImage original = new DemoScene(scene.getWorld(), scene.getLighting(), scene.getEye(), scene.getPoi(),
				scene.getRenderContext(), scene.getPerspective()).render();
		assertEquals(0, differentPixels(original, opened.render()));
	}

	@Test
	public void testTempleRuinsKeepsItsNearPlane() {
		// Opened from a file without camera, TempleRuins was seen from 32 km with a near plane at 318 m (the bounding
		// box of its sea); with its shot, it keeps its own camera and its near plane at 0.10 m
		DemoScene temple = DocumentationImages.scenes().get("temple_ruins.jpg").get();
		ModelDocument document = SceneViewer.sceneDocument(null, "temple_ruins", temple.getWorld(), temple.getLighting(),
				temple.getEye(), temple.getPoi(), temple.getPerspective(), temple.getRenderContext());
		DemoScene opened = SceneViewer.fileScene(document);
		assertEquals(temple.getPerspective().getPerspective().getNear(), opened.getPerspective().getPerspective().getNear(), 0);
		assertEquals(0.1f, opened.getPerspective().getPerspective().getNear(), 1e-6f);
		assertEquals(temple.getEye(), opened.getEye());
		assertEquals(SceneViewer.FILE_IMAGE_WIDTH, opened.getPerspective().getPixelWidth());
	}

	@Test
	public void testSavedAgainKeepsTheOtherShots() {
		// A file with two shots on the same camera and a spare camera: saved again from the viewer, the default shot is
		// the scene shown, the other shot now names the camera moved, the spare camera stays
		World world = new World();
		Lens lens = new Lens(PerspectiveType.FRUSTUM, -0.4f, 0.4f, -0.225f, 0.225f, 1, 100);
		SceneCamera main = SceneCamera.zUp("main", new Vector4(10, 0, 5, 1), new Vector4(0, 0, 0, 1), lens);
		SceneCamera spare = SceneCamera.zUp("spare", new Vector4(0, 10, 5, 1), new Vector4(0, 0, 0, 1), lens);
		Rendering quality = new Rendering("quality", RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS);
		Rendering fast = new Rendering("fast", RenderContext.RENDER_STANDARD_FLAT);
		ModelDocument read = ModelDocument.builder(world).defaultShot(new Shot("overview", main, quality))
				.shot(new Shot("draft", main, fast)).camera(spare)
				.source(Path.of("scene.av3d"), new FormatVersion(1, 1), null, List.of()).build();

		Vector4 moved = new Vector4(7, 7, 5, 1);
		ModelDocument saved = SceneViewer.sceneDocument(read, "scene", world, null, moved, new Vector4(0, 0, 0, 1),
				lens.toPerspectiveContext(800), new RenderContext(RenderContext.RENDER_STANDARD_UNLIT));
		Shot overview = saved.getDefaultShot();
		assertEquals("overview", overview.name());
		assertEquals("main", overview.camera().getName());
		assertEquals(moved, overview.camera().getEye());
		assertEquals("quality", overview.rendering().getName());
		assertEquals(RenderContext.RenderingType.UNLIT, overview.rendering().getContext().getRenderingType());
		assertSame(overview.camera(), saved.getShot("draft").camera());
		assertEquals("fast", saved.getShot("draft").rendering().getName());
		assertEquals(2, saved.getCameras().size());
		assertEquals("spare", saved.getCameras().get(1).getName());
		assertEquals(Path.of("scene.av3d"), saved.getSourceFile()); // saved over its own file: not an upgrade
	}

	@Test
	public void testFileSceneUsesTheLightingOfTheFile() throws IOException {
		// The SceneViewer saves the scene shown with its lighting; opened again, the scene is lit by it
		DemoScene scene = DocumentationImages.scenes().get("spot_shadows.jpg").get();
		Path file = temp.getRoot().toPath().resolve("spots.av3d");
		ModelFiles.save(ModelDocument.newDocument(scene.getWorld(), scene.getLighting()), file);
		ModelDocument read = ModelFiles.load(file);
		assertSame(read.getLighting(), SceneViewer.fileScene(read.getWorld(), read.getLighting()).getLighting());
		// Without lighting in the file, the default lighting
		ModelFiles.save(scene.getWorld(), file);
		read = ModelFiles.load(file);
		assertNull(read.getLighting());
		assertEquals(1, SceneViewer.fileScene(read.getWorld(), read.getLighting()).getLighting().getDirectionalLights()
				.size());
	}

	@Test
	public void testComputedTextures() throws IOException {
		// The studio of the metals is a texture computed texel by texel: it has no image file to refer to
		DemoScene metals = DocumentationImages.scenes().get("metals.jpg").get();
		Path file = temp.getRoot().toPath().resolve("metals.av3d");
		try {
			ModelFiles.save(metals.getWorld(), file);
			fail("by default, a computed texture cannot be saved");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("texel by texel"));
		}

		// With the option, written as a PNG image next to the model, and read back to the same image
		ModelFiles.save(metals.getWorld(), file, new SaveOptions().writeComputedMaps(true));
		assertTrue(file.resolveSibling("metals.maps").toFile().isDirectory());
		assertEquals(0, differentPixels(render(metals, metals.getWorld()), render(metals, ModelFiles.load(file).getWorld())));
	}

	@Test
	public void testFileLightingIsTheSunOfUrbanScape() throws IOException {
		// A model holds no light (format 1.0): opened, it gets fileLighting(), the sun of UrbanScape with its 2000 pixel,
		// filtered shadow map. The street read back, under that lighting, is the original image, shadows included.
		DemoScene scene = DocumentationImages.scenes().get("urbanscape_street.jpg").get();
		Path file = temp.getRoot().toPath().resolve("street.av3d");
		ModelFiles.save(scene.getWorld(), file);
		World read = ModelFiles.load(file).getWorld();
		BufferedImage original = scene.render();
		BufferedImage opened = new DemoScene(read, SceneViewer.fileLighting(), scene.getEye(), scene.getPoi(),
				scene.getRenderContext(), scene.getPerspective()).render();
		assertEquals(0, differentPixels(original, opened));
	}

	@Test
	public void testAtmosphere() throws IOException {
		// The haze of the avenue is saved with the World (format 1.1): read back, the same image, the haze drawn
		DemoScene avenue = DocumentationImages.scenes().get("haze_avenue.jpg").get();
		assertTrue(avenue.getRenderContext().isAtmosphere());
		Path file = temp.getRoot().toPath().resolve("avenue.av3d");
		ModelFiles.save(avenue.getWorld(), file);
		World read = ModelFiles.load(file).getWorld();
		assertNotNull(read.getAtmosphere().getHaze());
		assertEquals(0, differentPixels(render(avenue, avenue.getWorld()), render(avenue, read)));
		// The atmosphere is drawn in a model opened in the SceneViewer
		assertTrue(SceneViewer.fileScene(read).getRenderContext().isAtmosphere());

		// A kind of fog of the application (the ground mist of the Atmosphere Cookbook) cannot be saved
		DemoScene mist = DocumentationImages.scenes().get("ground_mist.jpg").get();
		try {
			ModelFiles.save(mist.getWorld(), temp.getRoot().toPath().resolve("mist.av3d"));
			fail("the format knows the spherical fogs only");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("GroundMist"));
		}
	}

	@Test
	public void testBoundingBox() {
		World world = new World();
		Box box = new Box(2, 4, 6); // centered on its origin
		box.setTransformation(new Transformation(new Translation(new Vector3(10, 0, 0))));
		world.addElement(box);
		world.build();
		float[] b = SceneViewer.boundingBox(world);
		assertArrayEquals(new float[] { 9, -2, -3, 11, 2, 3 }, b, 1e-5f);
		assertTrue(Float.isNaN(SceneViewer.boundingBox(new World())[0]));
	}

	@Test
	public void testFileSceneSeesTheWholeModel() throws IOException {
		DemoScene scene = DocumentationImages.scenes().get("cookbook_gallery.png").get();
		Path file = temp.getRoot().toPath().resolve("gallery.av3d");
		ModelFiles.save(scene.getWorld(), file);
		BufferedImage image = SceneViewer.fileScene(ModelFiles.load(file).getWorld()).render();
		assertEquals(800, image.getWidth());
		assertEquals(450, image.getHeight());
		int background = image.getRGB(0, 0), drawn = 0, onTheBorder = 0;
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				if (image.getRGB(x, y) == background) continue;
				drawn++;
				if (x == 0 || y == 0 || x == image.getWidth() - 1 || y == image.getHeight() - 1) onTheBorder++;
			}
		}
		assertTrue("the model is in view (" + drawn + " pixels)", drawn > image.getWidth() * image.getHeight() / 50);
		assertEquals("the model is whole, not cut by the border of the image", 0, onTheBorder);
	}
}
