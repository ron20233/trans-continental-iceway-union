package info.tciu.mapoverlay;

import info.tciu.mapoverlay.core.Line;
import info.tciu.mapoverlay.core.Point;
import info.tciu.mapoverlay.core.Route;
import info.tciu.mapoverlay.core.Station;
import info.tciu.mapoverlay.core.Symbol;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import java.util.ArrayList;
import java.util.List;

/** Draws the network. Used by both maps with a different {@link Projection}. */
final class NetworkRenderer {
	private static final String STOP = "stop", TRANSFER = "stop_transfer", TOWN = "town", CROSS = "cross", MERGE = "merge";

	/**
	 * Network to screen: scale around (cx, cz), then rotate, then move to (ox, oy).
	 * Points are blocks and are drawn at the middle of the block.
	 *
	 * @param scale  pixels per network block
	 * @param radius if positive, clip to a circle of this radius; otherwise to the halfW x halfH box
	 */
	record Projection(double cx, double cz, double scale, double cos, double sin, double ox, double oy, double halfW, double halfH, double radius) {
		double x(Point p) {
			return ox + ((p.x() + 0.5 - cx) * cos - (p.z() + 0.5 - cz) * sin) * scale;
		}

		double y(Point p) {
			return oy + ((p.x() + 0.5 - cx) * sin + (p.z() + 0.5 - cz) * cos) * scale;
		}

		boolean shows(double x, double y, double margin) {
			double dx = x - ox, dy = y - oy;
			return radius > 0 ? Math.hypot(dx, dy) <= radius + margin : Math.abs(dx) <= halfW + margin && Math.abs(dy) <= halfH + margin;
		}
	}

	private NetworkRenderer() {
	}

	static void lines(Canvas g, Projection p, double width) {
		TciuState s = TciuState.get();
		Route route = s.route();
		double op = s.settings.opacity / 100.0;
		width *= s.settings.thickness / 100.0;
		// Outlines first, so that a crossing line never gets cut by another line's outline.
		for (int pass = 0; pass < 2; pass++) {
			for (Line l : s.network().lines().values()) {
				boolean faded = route != null || s.isolated != null && !s.isolated.equals(l.id());
				if (faded && pass == 0) continue;
				int color = pass == 0 ? outline(l.rgb(), op) : Draw.alpha(l.rgb(), faded ? op * 0.3 : op);
				path(g, p, l.points(), pass == 0 ? width + 1.5 : width, color);
			}
		}
		if (route != null) {
			for (Route.Leg leg : route.legs()) path(g, p, leg.path(), width * 1.5 + 2.5, 0xFFFFFFFF);
			for (Route.Leg leg : route.legs()) path(g, p, leg.path(), width * 1.5, Draw.alpha(s.network().lines().containsKey(leg.line()) ? s.network().lines().get(leg.line()).rgb() : 0x6FE7FF, 1));
		}
	}

	private static int outline(int rgb, double op) {
		return Draw.alpha(Draw.light(rgb) ? 0x05080F : 0xEAF2F8, op * 0.75);
	}

	private static void path(Canvas g, Projection p, List<Point> pts, double width, int color) {
		for (int i = 1; i < pts.size(); i++) {
			double[] c = clip(p, p.x(pts.get(i - 1)), p.y(pts.get(i - 1)), p.x(pts.get(i)), p.y(pts.get(i)), width / 2);
			if (c != null) g.line(c[0], c[1], c[2], c[3], width, color);
		}
	}

	/** Cuts a segment to the visible area. Null if none of it is visible. */
	static double[] clip(Projection p, double x1, double y1, double x2, double y2, double half) {
		double dx = x2 - x1, dy = y2 - y1, t0 = 0, t1 = 1;
		if (p.radius > 0) {
			double r = p.radius - half, fx = x1 - p.ox, fy = y1 - p.oy;
			double a = dx * dx + dy * dy, b = 2 * (fx * dx + fy * dy), c = fx * fx + fy * fy - r * r;
			if (a < 1e-9) return c <= 0 ? new double[] {x1, y1, x2, y2} : null;
			double disc = b * b - 4 * a * c;
			if (disc <= 0) return null;
			double q = Math.sqrt(disc);
			t0 = Math.max(0, (-b - q) / (2 * a));
			t1 = Math.min(1, (-b + q) / (2 * a));
		} else {
			double[] d = {-dx, dx, -dy, dy};
			double[] e = {x1 - p.ox + p.halfW, p.ox + p.halfW - x1, y1 - p.oy + p.halfH, p.oy + p.halfH - y1};
			for (int i = 0; i < 4; i++) {
				if (Math.abs(d[i]) < 1e-9) {
					if (e[i] < 0) return null;
				} else if (d[i] < 0) t0 = Math.max(t0, e[i] / d[i]);
				else t1 = Math.min(t1, e[i] / d[i]);
			}
		}
		return t0 > t1 ? null : new double[] {x1 + dx * t0, y1 + dy * t0, x1 + dx * t1, y1 + dy * t1};
	}

	static void symbols(Canvas g, Projection p, double size) {
		TciuState s = TciuState.get();
		if (s.route() != null || s.isolated != null) return;
		for (Symbol y : s.network().symbols()) {
			double x = p.x(y.pos()), z = p.y(y.pos());
			if (p.shows(x, z, size)) g.sprite(y.merge() ? MERGE : CROSS, x, z, y.w() * size / 20, y.h() * size / 20, Math.toRadians(y.angle()));
		}
	}

	/** True if this stop should stand out with the current route or isolated line. */
	static boolean relevant(Station st) {
		TciuState s = TciuState.get();
		Route r = s.route();
		if (r != null) return r.legs().stream().anyMatch(l -> l.stops().contains(st.id()));
		return s.isolated == null || st.lines().contains(s.isolated);
	}

	static void stops(Canvas g, Projection p, double size) {
		TciuState s = TciuState.get();
		for (Station st : s.network().stations().values()) {
			double x = p.x(st.drawn()), y = p.y(st.drawn());
			if (!p.shows(x, y, -size / 2) || !relevant(st)) continue;
			boolean end = s.route() != null && (st.id().equals(s.from) || st.id().equals(s.to));
			double z = end ? size * 1.5 : size;
			g.sprite(st.transfer() || s.graph().linesAt(st.id()).size() > 1 ? TRANSFER : STOP, x, y, z, z, 0);
			if (st.town()) g.sprite(TOWN, x, y, z * 0.4, z * 0.4, 0);
		}
	}

	/** Stop names. Names that would cover an earlier one are left out. */
	static void names(Canvas g, Projection p, double size, String hovered, boolean all) {
		TciuState s = TciuState.get();
		Font font = Minecraft.getInstance().font;
		List<int[]> used = new ArrayList<>();
		List<Station> order = new ArrayList<>(s.network().stations().values());
		order.sort(java.util.Comparator.comparingInt(a -> a.id().equals(hovered) ? 0 : a.id().equals(s.from) || a.id().equals(s.to) ? 1 : 2));
		for (Station st : order) {
			boolean hover = st.id().equals(hovered), end = s.route() != null && (st.id().equals(s.from) || st.id().equals(s.to));
			if (!hover && !end && (!all || !relevant(st))) continue;
			double x = p.x(st.drawn()), y = p.y(st.drawn());
			if (!p.shows(x, y, 0)) continue;
			int tx = (int) (x + size / 2 + 3), ty = (int) (y - 4), w = font.width(st.name());
			int[] box = {tx - 2, ty - 2, tx + w + 2, ty + 10};
			if (used.stream().anyMatch(u -> box[0] < u[2] && box[2] > u[0] && box[1] < u[3] && box[3] > u[1])) continue;
			used.add(box);
			g.fill(box[0], box[1], box[2], box[3], hover ? 0xF005080F : 0xA005080F);
			g.text(font, st.name(), tx, ty, hover || end ? Draw.ICE : Draw.TEXT);
		}
	}

	/** The stop under the cursor, or null. */
	static Station at(Projection p, double mx, double my, double reach) {
		Station best = null;
		double bd = reach;
		for (Station st : TciuState.get().network().stations().values()) {
			double d = Math.hypot(p.x(st.drawn()) - mx, p.y(st.drawn()) - my);
			if (d <= bd && relevant(st)) {
				bd = d;
				best = st;
			}
		}
		return best;
	}
}
