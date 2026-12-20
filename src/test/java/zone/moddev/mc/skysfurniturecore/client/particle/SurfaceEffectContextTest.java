package zone.moddev.mc.skysfurniturecore.client.particle;

import static org.junit.Assert.*;

import java.util.Random;

import org.junit.Test;

import zone.moddev.mc.skysfurniturecore.api.lighting.LightEffectPosition;

import net.minecraft.util.math.Vec3d;

public class SurfaceEffectContextTest {

	@Test
	public void customEffectsUseTheSameRotationAndIndependentHeightScaleAsTheirModels() {
		LightEffectPosition point = LightEffectPosition.builder().xPixels(-1.5).heightPixels(6.7).zPixels(-1.5).build();
		double[][] positions = {{19.925, 59.925}, {19.925, 60.075}, {20.075, 60.075}, {20.075, 59.925}};
		for (int quarterTurn = 0; quarterTurn < 4; quarterTurn++) {
			SurfaceEffectRegistry.Context context = new SurfaceEffectRegistry.Context(null, new Vec3d(20, 40, 60), quarterTurn * 90, .8, .7, new Random(1),
					SurfaceEffectRegistry.Location.SHELF_ARRANGEMENT);
			Vec3d actual = context.at(point);
			assertEquals(positions[quarterTurn][0], actual.x, .00000001);
			assertEquals(40.293125, actual.y, .00000001);
			assertEquals(positions[quarterTurn][1], actual.z, .00000001);
		}
	}
}
