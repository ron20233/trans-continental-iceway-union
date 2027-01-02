package info.tciu.mapoverlay;

import com.mojang.blaze3d.platform.InputConstants;
import info.tciu.mapoverlay.TciuMod.Part;
import info.tciu.mapoverlay.core.Point;
import info.tciu.mapoverlay.core.Station;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.BooleanSupplier;

/** One per open World Map screen: draws the network on it and owns the TCIU tab and stop menu. */
public final class WorldMapHook {
	private static final String[] MENU = {"from_here", "to_here", "copy", "favourite"};
	private static final int MENU_ROW = 14;

	private final TciuPanel panel = new TciuPanel(false);
	private NetworkRenderer.Projection view;
	private Station menu;
	private int menuX, menuY, menuW, menuH;
	private int swallowRelease = -1;

	/** @param scale screen pixels (GUI scaled) per block of the viewed dimension */
	public void drawNetwork(Canvas g, ResourceKey<Level> dim, double camX, double camZ, double scale, int w, int h) {
		view = null;
		TciuMod.guard(Part.WORLD_MAP, () -> {
			TciuState s = TciuState.get();
			double k = TciuState.scaleFor(dim);
			if (!s.active() || !s.settings.worldMap || k == 0 || !(scale > 0)) return;
			NetworkRenderer.Projection p = new NetworkRenderer.Projection(camX / k, camZ / k, scale * k, 1, 0, w / 2.0, h / 2.0, w / 2.0 + 8, h / 2.0 + 8, 0);
			view = p;
			// Lines and stops grow a little with zoom but stay readable when zoomed out.
			double width = Math.max(1.5, Math.min(4, 1.5 + p.scale() * 2)), size = stopSize();
			boolean near = p.scale() > 0.12;
			NetworkRenderer.lines(g, p, width);
			if (near) NetworkRenderer.symbols(g, p, size * 1.6);
			NetworkRenderer.stops(g, p, size);
			arrow(g, p);
			Station hover = panel.over(g.mouseX(), g.mouseY()) ? null : NetworkRenderer.at(p, g.mouseX(), g.mouseY(), size);
			NetworkRenderer.names(g, p, size, hover == null ? null : hover.id(), s.settings.stopNames && p.scale() > 0.2);
		});
	}

	/** Our lines cover Xaero's arrow, so draw one on top while riding on a line. */
	private static void arrow(Canvas g, NetworkRenderer.Projection p) {
		Minecraft mc = Minecraft.getInstance();
		double k = TciuState.scaleFor(mc.level.dimension());
		if (k == 0) return;
		Vec3 pos = mc.player.getPosition(g.partial());
		// Exact position, without the half block that the projection adds to block coordinates.
		Point me = new Point(pos.x / k - 0.5, pos.z / k - 0.5);
		if (TciuState.get().graph().snap(me).distance() * p.scale() < 8 && p.shows(p.x(me), p.y(me), 0)) {
			g.sprite("arrow", p.x(me), p.y(me), 11, 11, Math.toRadians(mc.player.getYRot() - 180));
		}
	}

	private double stopSize() {
		return Math.max(4, Math.min(11, 4 + view.scale() * 12));
	}

	public void drawPanel(Canvas g, int w, int h) {
		TciuMod.guard(Part.WORLD_MAP, () -> {
			if (!TciuState.get().active()) return;
			if (menu != null) drawMenu(g, w, h);
			panel.render(g, w, h, g.mouseX(), g.mouseY());
		});
	}

	private void drawMenu(Canvas g, int w, int h) {
		TciuState s = TciuState.get();
		Font f = Minecraft.getInstance().font;
		Component at = GuidanceHud.tr("nether_at", Math.round(menu.real().x()), Math.round(menu.real().z()));
		menuW = Math.max(f.width(menu.name()), f.width(at));
		for (String m : MENU) menuW = Math.max(menuW, f.width(GuidanceHud.tr(m)));
		int chips = 0;
		for (String l : menu.lines()) chips += f.width(GuidanceHud.lineName(s, l)) + 11;
		menuW = Math.max(menuW, chips) + 12;
		menuH = 44 + MENU.length * MENU_ROW;
		int x = Math.max(2, Math.min(menuX, w - menuW - 2)), y = Math.max(2, Math.min(menuY, h - menuH - 2));
		menuX = x;
		menuY = y;
		g.fill(x, y, x + menuW, y + menuH, Draw.BG);
		g.outline(x, y, menuW, menuH, Draw.ICE);
		g.text(f, menu.name(), x + 6, y + 5, Draw.ICE);
		int cx = x + 6;
		for (String l : menu.lines()) cx += TciuPanel.chip(g, f, cx, y + 16, GuidanceHud.lineName(s, l), GuidanceHud.rgb(s, l)) + 3;
		g.text(f, at, x + 6, y + 31, Draw.MUTED);
		for (int i = 0; i < MENU.length; i++) {
			int ry = y + 42 + i * MENU_ROW;
			if (menuRow(g.mouseX(), g.mouseY()) == i) g.fill(x + 1, ry, x + menuW - 1, ry + MENU_ROW, Draw.HOVER);
			boolean fav = i == 3 && s.settings.favourites.contains(menu.id());
			g.text(f, GuidanceHud.tr(fav ? "unfavourite" : MENU[i]), x + 6, ry + 3, Draw.TEXT);
		}
	}

	private int menuRow(double x, double y) {
		if (x < menuX || x >= menuX + menuW || y < menuY + 42 || y >= menuY + 42 + MENU.length * MENU_ROW) return -1;
		return (int) (y - menuY - 42) / MENU_ROW;
	}

	public boolean mouseClicked(double x, double y, int button) {
		boolean used = ask(() -> {
			if (panel.mouseClicked(x, y, button)) {
				menu = null;
				return true;
			}
			if (menu != null) {
				int row = button == InputConstants.MOUSE_BUTTON_LEFT ? menuRow(x, y) : -1;
				boolean inside = x >= menuX && x < menuX + menuW && y >= menuY && y < menuY + menuH;
				if (row >= 0) act(row);
				if (row >= 0 || !inside) menu = null;
				if (row >= 0 || inside) return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_RIGHT && view != null) {
				menu = NetworkRenderer.at(view, x, y, stopSize());
				menuX = (int) x + 4;
				menuY = (int) y + 4;
				return menu != null;
			}
			return false;
		});
		swallowRelease = used ? button : -1;
		return used;
	}

	private void act(int row) {
		TciuState s = TciuState.get();
		switch (row) {
			case 0 -> s.choose(menu.id(), s.to);
			case 1 -> {
				s.defaultStart();
				s.choose(s.from, menu.id());
			}
			case 2 -> Minecraft.getInstance().keyboardHandler.setClipboard(Math.round(menu.real().x()) + " " + Math.round(menu.real().z()));
			default -> s.toggleFavourite(menu);
		}
		if (row < 2) TciuPanel.openRoute();
	}

	/** The map must not see the release of a click it never saw. */
	public boolean mouseReleased(int button) {
		if (swallowRelease != button) return false;
		swallowRelease = -1;
		return true;
	}

	public boolean mouseScrolled(double x, double y, double dy) {
		return ask(() -> {
			if (panel.mouseScrolled(x, y, dy)) return true;
			menu = null;
			return false;
		});
	}

	public boolean keyPressed(Key e) {
		return ask(() -> {
			if (panel.keyPressed(e)) return true;
			if (menu != null && e.escape()) {
				menu = null;
				return true;
			}
			return false;
		});
	}

	public boolean charTyped(Key e) {
		return ask(() -> panel.charTyped(e));
	}

	private static boolean ask(BooleanSupplier b) {
		boolean[] r = {false};
		TciuMod.guard(Part.WORLD_MAP, () -> r[0] = TciuState.get().active() && b.getAsBoolean());
		return r[0];
	}
}
