package info.tciu.mapoverlay.test;

import com.mojang.blaze3d.platform.InputConstants;
import info.tciu.mapoverlay.Compat;
import info.tciu.mapoverlay.TciuState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import xaero.common.HudMod;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.lib.common.config.option.ConfigOption;
import xaero.map.gui.GuiMap;

/** Drives the real client with Xaero's mods and takes screenshots. Gold blocks mark where Line 1 really is. */
final class OverlayClientTest implements FabricClientGameTest {
	private ClientGameTestContext c;
	private TestInput in;

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		in = context.getInput();
		String[] size = System.getProperty("tciu.size", "1280x720").split("x");
		in.resizeWindow(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			boolean addon = FabricLoader.getInstance().isModLoaded("townymapaddon");
			if (addon) c.runOnClient(mc -> showAddonButtons());
			server.runCommand("gamemode creative @a");
			c.waitTicks(40);
			if (Boolean.getBoolean("tciu.dev")) CommandScreenTest.run(c);
			if (Boolean.getBoolean("tciu.quick")) {
				in.pressKey(InputConstants.KEY_M);
				c.waitTicks(40);
				shot("30-map");
				double k = c.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
				click((addon ? 41 : 13) * k, (addon ? 15 : 49) * k, InputConstants.MOUSE_BUTTON_LEFT);
				c.waitTicks(5);
				shot("31-map-panel");
				click(106 * k, 85 * k, InputConstants.MOUSE_BUTTON_LEFT);
				in.typeChars("que");
				c.waitTicks(3);
				in.pressKey(InputConstants.KEY_RETURN);
				c.waitTicks(3);
				shot("32-map-route");
				check("vinland-qu-bec".equals(TciuState.get().to), "the World Map tab opens and takes clicks and typing");
				return;
			}
			// Line 1 near Kaktovik runs along x=-6495 from z=-2802 to z=-2601, then east to x=-6429.
			server.runCommand("execute in minecraft:the_nether run tp @a -6495 131 -2680 180 20");
			c.waitTicks(200);
			server.runCommand("execute in minecraft:the_nether run fill -6560 128 -2760 -6420 128 -2590 minecraft:black_concrete");
			for (int z = -2760; z < -2590; z += 40) server.runCommand("execute in minecraft:the_nether run fill -6560 128 " + z + " -6420 128 " + (z + 39) + " minecraft:black_concrete");
			server.runCommand("execute in minecraft:the_nether run fill -6499 128 -2760 -6491 128 -2597 minecraft:gold_block");
			server.runCommand("execute in minecraft:the_nether run fill -6499 128 -2605 -6429 128 -2597 minecraft:gold_block");
			c.waitTicks(200);
			shot("01-minimap-north");
			server.runCommand("execute in minecraft:the_nether run tp @a -6480 131 -2640 225 20");
			c.waitTicks(60);
			shot("02-minimap-turned");

			minimapAlignment(server);

			in.pressKey(InputConstants.KEY_M);
			c.waitTicks(40);
			shot("03-worldmap-tab-closed");
			if (!Boolean.getBoolean("tciu.dev")) return; // control run: shows Xaero without our drawing
			click(addon ? 123 : 39, addon ? 45 : 147, InputConstants.MOUSE_BUTTON_LEFT);
			c.waitTicks(3);
			shot("03b-tab-opened");
			click(668, 48, InputConstants.MOUSE_BUTTON_LEFT);
			c.waitTicks(3);
			// Right-click The Eye and choose "To here".
			click(792, 475, InputConstants.MOUSE_BUTTON_RIGHT);
			c.waitTicks(3);
			shot("04-stop-menu");
			click(840, 603, InputConstants.MOUSE_BUTTON_LEFT);
			c.waitTicks(3);
			check("the-eye".equals(TciuState.get().to), "stop menu sets the destination");
			shot("05-panel");
			double zoom = c.computeOnClient(mc -> ((GuiMap) Compat.screen()).getUserScale());
			in.setCursorPos(300, 500);
			in.scroll(-3);
			c.waitTicks(10);
			check(zoom == c.computeOnClient(mc -> ((GuiMap) Compat.screen()).getUserScale()), "scrolling over the panel does not zoom the map");
			// The To box. M is Xaero's own map key and must only type while searching.
			click(250, 245, InputConstants.MOUSE_BUTTON_LEFT);
			c.waitTick();
			in.pressKey(InputConstants.KEY_M);
			in.typeChars("que");
			c.waitTicks(3);
			check(c.computeOnClient(mc -> Compat.screen() instanceof GuiMap), "typing does not reach Xaero's shortcuts");
			shot("06-search");
			in.pressKey(InputConstants.KEY_RETURN);
			c.waitTicks(3);
			check("vinland-qu-bec".equals(TciuState.get().to), "enter picks the best match");
			c.runOnClient(mc -> TciuState.get().choose("kaktovik", "vinland-qu-bec"));
			c.waitTicks(5);
			shot("07-route");
			click(360, 155, InputConstants.MOUSE_BUTTON_LEFT);
			c.waitTicks(3);
			shot("08-lines");
			click(540, 155, InputConstants.MOUSE_BUTTON_LEFT);
			c.waitTicks(3);
			shot("09-settings");
			click(185, 155, InputConstants.MOUSE_BUTTON_LEFT);
			in.setCursorPos(900, 400);
			for (int i = 0; i < 12; i++) {
				in.scroll(-1);
				c.waitTicks(3);
			}
			c.waitTicks(30);
			shot("10-route-zoomed-out");
			c.runOnClient(mc -> TciuState.get().clear());
			c.waitTicks(5);
			shot("11-network-zoomed-out");
			in.pressKey(InputConstants.KEY_ESCAPE);
			c.waitTicks(10);
			c.runOnClient(mc -> {
				TciuState.get().choose("kaktovik", "vinland-qu-bec");
				TciuState.get().startGuidance();
			});
			server.runCommand("execute in minecraft:the_nether run tp @a -6495 131 -2680 0 20");
			c.waitTicks(40);
			shot("12-guidance");
			minimapOption(MinimapProfiledConfigOptions.SHAPE, 1);
			server.runCommand("execute in minecraft:the_nether run tp @a -6495 131 -2640 30 20");
			c.waitTicks(40);
			shot("13-round-minimap");
			server.runCommand("execute in minecraft:overworld run tp @a -51960 120 -21440 0 20");
			c.waitTicks(100);
			shot("14-overworld-guidance");
			in.pressKey(InputConstants.KEY_M);
			c.waitTicks(40);
			shot("15-overworld-map");
			check(java.util.Arrays.stream(info.tciu.mapoverlay.TciuMod.Part.values()).noneMatch(info.tciu.mapoverlay.TciuMod.Part::broken), "no part of the mod failed");
		}
	}

	/** Pairs of pictures with and without our overlay: the line must run down the middle of the gold strip. */
	private void minimapAlignment(TestServerContext server) {
		server.runCommand("execute in minecraft:the_nether run tp @a -6488 131 -2612 205 20");
		for (boolean locked : new boolean[]{false, true}) {
			for (int zoom : new int[]{1, 3}) {
				minimapOption(MinimapProfiledConfigOptions.NORTH_LOCKED, locked);
				minimapOption(MinimapProfiledConfigOptions.ZOOM, zoom);
				c.waitTicks(60);
				for (boolean overlay : new boolean[]{false, true}) {
					c.runOnClient(mc -> TciuState.get().settings.minimap = overlay);
					c.waitTicks(5);
					shot("align-" + (locked ? "locked" : "turned") + "-zoom" + zoom + (overlay ? "-on" : "-off"));
				}
			}
		}
		minimapOption(MinimapProfiledConfigOptions.NORTH_LOCKED, false);
		minimapOption(MinimapProfiledConfigOptions.ZOOM, 1);
		server.runCommand("execute in minecraft:the_nether run tp @a -6480 131 -2640 225 20");
		c.waitTicks(60);
	}

	private <T> void minimapOption(ConfigOption<T> option, T value) {
		c.runOnClient(mc -> HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getCurrentProfile().set(option, value));
	}

	private void click(double x, double y, int button) {
		in.setCursorPos(x, y);
		c.waitTick();
		in.pressMouse(button);
	}

	/** Off EarthMC the addon hides its buttons. */
	private static void showAddonButtons() {
		try {
			Object config = Class.forName("net.townymap.TownyMapMod").getMethod("getConfig").invoke(null);
			config.getClass().getField("earthmcOnly").set(config, false);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Failed: " + what);
	}

	private void shot(String name) {
		c.takeScreenshot(name);
	}
}
