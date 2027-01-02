package info.tciu.mapoverlay.test;

import info.tciu.mapoverlay.TciuMod;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/** Runs the map tests, or a short test of /tciu if Xaero's mods are missing. Must not refer to Xaero itself. */
public final class TestEntry implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext c) {
		if (FabricLoader.getInstance().isModLoaded("xaeroworldmap")) {
			new OverlayClientTest().runTest(c);
			return;
		}
		c.getInput().resizeWindow(1280, 720);
		try (var world = c.worldBuilder().create()) {
			c.waitTicks(40);
			CommandScreenTest.run(c);
			for (TciuMod.Part p : TciuMod.Part.values()) if (p.broken()) throw new AssertionError(p + " failed");
		}
	}
}
