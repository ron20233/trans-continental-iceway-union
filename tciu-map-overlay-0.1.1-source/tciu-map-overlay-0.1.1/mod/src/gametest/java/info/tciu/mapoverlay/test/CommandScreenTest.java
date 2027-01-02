package info.tciu.mapoverlay.test;

import com.mojang.blaze3d.platform.InputConstants;
import info.tciu.mapoverlay.Compat;
import info.tciu.mapoverlay.TciuState;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Uses /tciu the way a player does: typed in chat, then mouse and keyboard. */
final class CommandScreenTest {
	private CommandScreenTest() {
	}

	static void run(ClientGameTestContext c) {
		var in = c.getInput();
		c.runOnClient(mc -> TciuState.get().clear());
		in.pressKey(InputConstants.KEY_T);
		c.waitTicks(5);
		in.typeChars("/tciu");
		c.waitTicks(3);
		in.pressKey(InputConstants.KEY_RETURN);
		c.waitTicks(20);
		c.takeScreenshot("20-command");
		check(c.computeOnClient(mc -> Compat.screen() != null), "/tciu opens the panel");
		double[] at = c.computeOnClient(mc -> {
			double k = mc.getWindow().getGuiScale();
			int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
			return new double[]{w / 2.0 * k, ((h - Math.min(300, h - 8)) / 2.0 + 81) * k};
		});
		in.setCursorPos(at[0], at[1]);
		c.waitTicks(2);
		in.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTicks(3);
		in.typeChars("que");
		c.waitTicks(5);
		c.takeScreenshot("21-command-search");
		in.pressKey(InputConstants.KEY_RETURN);
		c.waitTicks(5);
		c.takeScreenshot("22-command-route");
		check("vinland-qu-bec".equals(TciuState.get().to), "clicking and typing work in /tciu");
		in.pressKey(InputConstants.KEY_ESCAPE);
		c.waitTicks(5);
		check(c.computeOnClient(mc -> Compat.screen() == null), "escape closes /tciu");
		c.runOnClient(mc -> TciuState.get().clear());
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Failed: " + what);
	}
}
