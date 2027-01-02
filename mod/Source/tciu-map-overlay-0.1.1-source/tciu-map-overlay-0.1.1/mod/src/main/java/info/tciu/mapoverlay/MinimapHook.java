package info.tciu.mapoverlay;

import info.tciu.mapoverlay.TciuMod.Part;
import info.tciu.mapoverlay.core.Point;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import xaero.common.HudMod;
import xaero.common.minimap.MinimapProcessor;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.hud.minimap.config.util.MinimapConfigClientUtils;
import xaero.hud.minimap.module.MinimapSession;

/** Draws the network over Xaero's minimap, following its zoom, rotation and shape. */
public final class MinimapHook {
	private MinimapHook() {
	}

	/** Parameters as Xaero passes them to renderOutsidePip: x and y are the minimap's GUI position. */
	public static void draw(Canvas g, MinimapSession session, int x, int y, double screenScale, float minimapScale) {
		TciuMod.guard(Part.MINIMAP, () -> {
			TciuState s = TciuState.get();
			Minecraft mc = Minecraft.getInstance();
			if (!s.active() || !s.settings.minimap) return;
			double k = TciuState.scaleFor(mc.level.dimension());
			if (k == 0) return;
			MinimapProcessor proc = session.getProcessor();
			// Xaero can show another dimension's map (the Overworld while in the Nether), at that map's scale.
			ResourceKey<Level> shown = proc.getLastMapDimension();
			double mapK = shown != null && TciuState.scaleFor(shown) != 0 ? TciuState.scaleFor(shown) : k;

			// Xaero lays the minimap out in its own units; "unit" of them make one GUI pixel.
			double unit = screenScale / minimapScale;
			int mapSize = proc.getMinimapSize();
			double zoom = proc.getMinimapZoom();
			double size = (mapSize / 2.0) / unit;
			double ox = x + 9 / unit + size / 2, oy = y + 9 / unit + size / 2;
			double scale = size / (mapSize / zoom) * mapK;
			if (!(scale > 0) || size < 12) return;

			int shape = HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(MinimapProfiledConfigOptions.SHAPE);
			boolean locked = MinimapConfigClientUtils.getEffectiveNorthLocked(mapSize / 2, shape);
			double angle = locked ? 0 : Math.toRadians(180 - Compat.cameraYaw());
			Vec3 pos = mc.getCameraEntity().getPosition(g.partial());
			double half = size / 2 + 1;
			NetworkRenderer.Projection p = new NetworkRenderer.Projection(pos.x / k, pos.z / k, scale, Math.cos(angle), Math.sin(angle), ox, oy, half, half, shape == 1 ? half : 0);

			g.enableScissor((int) Math.ceil(ox - half), (int) Math.ceil(oy - half), (int) (ox + half), (int) (oy + half));
			try {
				NetworkRenderer.lines(g, p, 2);
				NetworkRenderer.stops(g, p, 6);
				// Our lines cover Xaero's own arrow, so draw one on top when riding on a line.
				if (s.graph().snap(new Point(pos.x / k, pos.z / k)).distance() * scale < 7) {
					g.sprite("arrow", ox, oy, 8, 8, Math.toRadians(Compat.cameraYaw() - 180) + angle);
				}
			} finally {
				g.disableScissor();
			}
		});
	}
}
