package info.tciu.mapoverlay;

import com.mojang.blaze3d.platform.InputConstants;
import info.tciu.mapoverlay.core.Line;
import info.tciu.mapoverlay.core.NetworkStore;
import info.tciu.mapoverlay.core.Route;
import info.tciu.mapoverlay.core.Station;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The TCIU tab: a small logo on the screen edge that opens into the route finder. Mouse operated. */
final class TciuPanel {
	private static final int WIDTH = 210, ROW = 16, PAD = 8;
	private static final boolean ADDON = FabricLoader.getInstance().isModLoaded("townymapaddon");
	private static boolean open;
	private static int section;

	private record Area(int x, int y, int w, int h, Runnable action) {
		boolean has(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final boolean alwaysOpen;
	private final Font font = Minecraft.getInstance().font;
	private final EditBox fromBox = box("from"), toBox = box("to");
	private String shownFrom, shownTo;
	private final List<Area> areas = new ArrayList<>();
	private int px, py, pw, ph;
	private int mx, my;
	private double scroll;
	private int contentHeight, viewTop, viewBottom;
	/** Areas inside the scrolling part only react where they are visible. */
	private boolean clipping;

	TciuPanel(boolean alwaysOpen) {
		this.alwaysOpen = alwaysOpen;
	}

	private EditBox box(String key) {
		EditBox b = new EditBox(font, 0, 0, 100, 10, tr(key));
		b.setBordered(false);
		b.setMaxLength(64);
		b.setHint(tr(key + ".hint"));
		b.setTextColor(Draw.TEXT);
		return b;
	}

	private static Component tr(String key, Object... args) {
		return GuidanceHud.tr(key, args);
	}

	boolean isOpen() {
		return alwaysOpen || open;
	}

	static void openRoute() {
		open = true;
		section = 0;
	}

	boolean over(double x, double y) {
		return x >= px && x < px + pw && y >= py && y < py + ph;
	}

	// ---- drawing ----

	void render(Canvas g, int w, int h, int mouseX, int mouseY) {
		areas.clear();
		mx = mouseX;
		my = mouseY;
		if (!isOpen()) {
			// Below Xaero's settings button, or beside it if EarthMC Map Addon has its own buttons below.
			px = ADDON ? 28 : 0;
			py = ADDON ? 0 : 34;
			pw = 26;
			ph = 30;
			boolean hover = over(mx, my);
			g.fill(px, py, px + pw, py + ph, hover ? Draw.HOVER : Draw.BG);
			g.outline(px, py, pw, ph, hover ? Draw.ICE : Draw.EDGE);
			g.fill(px, py, px + 2, py + ph, Draw.ICE);
			g.sprite("logo", px + 14, py + 15, 20, 20, 0);
			area(px, py, pw, ph, () -> {
				open = true;
				TciuState.get().defaultStart();
			});
			return;
		}
		pw = WIDTH;
		ph = Math.min(300, h - 8);
		px = alwaysOpen ? (w - pw) / 2 : 26;
		py = alwaysOpen ? (h - ph) / 2 : 4;
		TciuState.get().defaultStart();
		g.fill(px, py, px + pw, py + ph, Draw.BG);
		g.outline(px, py, pw, ph, Draw.EDGE);
		g.fillGradient(px + 1, py + 1, px + pw - 1, py + 30, 0xFF123138, 0x0005080F);
		g.sprite("logo", px + 17, py + 16, 24, 24, 0);
		g.text(font, "TCIU", px + 34, py + 7, Draw.ICE);
		g.text(font, font.plainSubstrByWidth("Trans-Continental Iceway", pw - 56), px + 34, py + 18, Draw.MUTED);
		if (!alwaysOpen) button(g, px + pw - 20, py + 6, 14, 14, Component.literal("×"), false, () -> {
			open = false;
			blur();
		});

		int y = py + 33, tw = (pw - 2 * PAD) / 3;
		String[] tabs = {"tab.route", "tab.lines", "tab.settings"};
		for (int i = 0; i < 3; i++) {
			int n = i;
			button(g, px + PAD + i * tw, y, tw - 2, 15, tr(tabs[i]), section == i, () -> {
				section = n;
				scroll = 0;
				blur();
			});
		}
		y += 21;
		switch (section) {
			case 1 -> scrolled(g, y, this::lines);
			case 2 -> scrolled(g, y, this::settings);
			default -> route(g, y);
		}
	}

	private interface Body {
		int draw(Canvas g, int y);
	}

	private void scrolled(Canvas g, int top, Body body) {
		viewTop = top;
		viewBottom = py + ph - 5;
		scroll = Math.max(0, Math.min(scroll, contentHeight - (viewBottom - viewTop)));
		g.enableScissor(px + 1, viewTop, px + pw - 1, viewBottom);
		clipping = true;
		int y0 = top - (int) scroll;
		contentHeight = body.draw(g, y0) - y0;
		clipping = false;
		g.disableScissor();
		int view = viewBottom - viewTop;
		if (contentHeight > view) {
			int bar = Math.max(12, view * view / contentHeight), by = viewTop + (int) (scroll / (contentHeight - view) * (view - bar));
			g.fill(px + pw - 4, by, px + pw - 2, by + bar, Draw.TEAL);
		}
	}

	private void route(Canvas g, int y) {
		TciuState s = TciuState.get();
		sync(s);
		field(g, fromBox, y);
		field(g, toBox, y + 19);
		button(g, px + pw - PAD - 16, y + 9, 16, 16, Component.literal("⇅"), false, () -> {
			s.choose(s.to, s.from);
			blur();
		});
		y += 41;

		EditBox focused = fromBox.isFocused() ? fromBox : toBox.isFocused() ? toBox : null;
		if (focused != null) {
			scrolled(g, y, (gg, yy) -> suggestions(gg, yy, focused));
			return;
		}
		int half = (pw - 2 * PAD) / 2;
		button(g, px + PAD, y, half - 1, 15, tr("fastest"), !s.settings.fewer, () -> mode(false));
		button(g, px + PAD + half + 1, y, half - 1, 15, tr("fewer"), s.settings.fewer, () -> mode(true));
		y += 20;
		Route r = s.route();
		if (r == null) {
			scrolled(g, y, this::recent);
			return;
		}
		int bottom = py + ph - 23;
		button(g, px + PAD, bottom, half + 20, 17, tr(s.guiding() ? "stop" : "start"), true, () -> {
			if (s.guiding()) s.stopGuidance();
			else s.startGuidance();
		});
		button(g, px + PAD + half + 22, bottom, half - 22, 17, tr("clear"), false, s::clear);
		g.text(font, tr(r.transfers() == 1 ? "summary.one" : "summary", GuidanceHud.time(r.seconds()), r.transfers(), String.format("%,d", Math.round(r.blocks()))), px + PAD, y, Draw.ICE);
		y += 13;
		int full = ph;
		ph = bottom - 2 - py;
		scrolled(g, y, (gg, yy) -> legs(gg, yy, r));
		ph = full;
	}

	private int legs(Canvas g, int y, Route r) {
		TciuState s = TciuState.get();
		for (int i = 0; i < r.legs().size(); i++) {
			Route.Leg leg = r.legs().get(i);
			int rgb = GuidanceHud.rgb(s, leg.line());
			String start = s.graph().nodeName(leg.stops().get(0)), end = s.graph().nodeName(leg.end());
			if (i > 0) {
				g.text(font, clipText(tr("transfer_at", start).getString(), pw - 2 * PAD - 12), px + PAD + 10, y, Draw.MUTED);
				y += 13;
			}
			g.fill(px + PAD, y, px + PAD + 3, y + 24, 0xFF000000 | rgb);
			int cw = chip(g, font, px + PAD + 8, y, GuidanceHud.lineName(s, leg.line()), rgb);
			g.text(font, GuidanceHud.time(leg.blocks() / s.settings.speed), px + PAD + 13 + cw, y + 2, Draw.MUTED);
			g.text(font, clipText(i == 0 ? start + " → " + end : "→ " + end, pw - 2 * PAD - 14), px + PAD + 8, y + 15, Draw.TEXT);
			y += 30;
		}
		return y;
	}

	private int suggestions(Canvas g, int y, EditBox box) {
		TciuState s = TciuState.get();
		String current = box == fromBox ? s.from : s.to;
		Station chosen = current == null ? null : s.network().stations().get(current);
		boolean typing = !box.getValue().isBlank() && (chosen == null || !chosen.name().equals(box.getValue()));
		List<Station> list = new ArrayList<>();
		if (typing) list.addAll(s.search().find(box.getValue(), 30));
		else for (String id : s.settings.favourites) if (s.network().stations().containsKey(id)) list.add(s.network().stations().get(id));
		if (list.isEmpty()) {
			g.text(font, tr(typing ? "no_match" : "type_to_search"), px + PAD, y + 2, Draw.MUTED);
			return y + ROW;
		}
		for (Station st : list) {
			boolean fav = s.settings.favourites.contains(st.id());
			// The star is added first so that it wins over the row under it.
			area(px + pw - PAD - 14, y, 12, ROW, () -> s.toggleFavourite(st));
			row(g, y, () -> pick(box, st.id()));
			int x = px + PAD + 3;
			for (String l : st.lines()) {
				g.fill(x, y + 4, x + 4, y + 11, 0xFF000000 | GuidanceHud.rgb(s, l));
				x += 5;
			}
			// Coordinates tell stops with the same name apart.
			String at = Math.round(st.real().x()) + " " + Math.round(st.real().z());
			int aw = font.width(at);
			g.text(font, clipText(st.name(), px + pw - PAD - 20 - aw - x - 6), x + 3, y + 4, Draw.TEXT);
			g.text(font, at, px + pw - PAD - 18 - aw, y + 4, Draw.MUTED);
			g.text(font, "★", px + pw - PAD - 12, y + 4, fav ? Draw.WARN : Draw.EDGE);
			y += ROW;
		}
		return y;
	}

	private int recent(Canvas g, int y) {
		TciuState s = TciuState.get();
		if (s.from != null && s.to != null) {
			g.text(font, tr(s.from.equals(s.to) ? "same_stop" : "no_route"), px + PAD, y, Draw.WARN);
			y += 14;
		}
		boolean title = false;
		for (String key : List.copyOf(s.settings.recent)) {
			String[] ab = key.split(">", 2);
			Station a = s.network().stations().get(ab[0]), b = ab.length < 2 ? null : s.network().stations().get(ab[1]);
			if (a == null || b == null) continue;
			if (!title) {
				g.text(font, tr("recent"), px + PAD, y, Draw.MUTED);
				y += 12;
				title = true;
			}
			row(g, y, () -> s.choose(a.id(), b.id()));
			g.text(font, clipText(a.name() + " → " + b.name(), pw - 2 * PAD - 8), px + PAD + 4, y + 4, Draw.TEXT);
			y += ROW;
		}
		return y;
	}

	private int lines(Canvas g, int y) {
		TciuState s = TciuState.get();
		g.text(font, clipText(tr("lines.hint").getString(), pw - 2 * PAD), px + PAD, y, Draw.MUTED);
		y += 13;
		for (Line l : s.network().lines().values()) {
			boolean on = l.id().equals(s.isolated);
			row(g, y, () -> {
				if (s.route() != null) s.clear();
				s.isolated = on ? null : l.id();
			});
			if (on) g.outline(px + PAD, y, pw - 2 * PAD, ROW - 1, Draw.ICE);
			chip(g, font, px + PAD + 4, y + 2, GuidanceHud.lineName(s, l.id()), l.rgb());
			long n = s.network().stations().values().stream().filter(st -> st.lines().contains(l.id())).count();
			Component c = tr("stops", n);
			g.text(font, c, px + pw - PAD - 6 - font.width(c), y + 4, Draw.MUTED);
			y += ROW;
		}
		return y;
	}

	private int settings(Canvas g, int y) {
		TciuState s = TciuState.get();
		Settings c = s.settings;
		y = option(g, y, "set.world_map", onOff(c.worldMap), () -> c.worldMap = !c.worldMap);
		y = option(g, y, "set.minimap", onOff(c.minimap), () -> c.minimap = !c.minimap);
		y = option(g, y, "set.names", onOff(c.stopNames), () -> c.stopNames = !c.stopNames);
		y = option(g, y, "set.thickness", c.thickness + "%", () -> c.thickness = c.thickness >= 200 ? 50 : c.thickness + 25);
		y = option(g, y, "set.opacity", c.opacity + "%", () -> c.opacity = c.opacity >= 100 ? 25 : c.opacity + 25);
		y = option(g, y, "set.bar", tr("bar." + c.barPosition).getString(), () -> c.barPosition = (c.barPosition + 1) % 4);
		y = option(g, y, "set.sound", onOff(c.sound), () -> c.sound = !c.sound);
		y = option(g, y, "set.speed", c.speed + "", () -> c.speed = c.speed >= 80 ? 8 : c.speed + 8);
		y = option(g, y, "set.transfer", c.transfer + " s", () -> c.transfer = c.transfer >= 60 ? 0 : c.transfer + 5);
		y = option(g, y, "set.crossing", c.crossing + " s", () -> c.crossing = c.crossing >= 60 ? 0 : c.crossing + 5);
		y += 4;
		NetworkStore.Loaded l = s.loaded();
		Component data = s.refreshing() ? tr("data.loading") : l.source() == NetworkStore.Source.BUNDLED ? tr("data.bundled")
				: tr(s.refreshFailed() ? "data.offline" : "data.updated", age(l.fetchedAt()));
		g.text(font, clipText(data.getString(), pw - 2 * PAD), px + PAD, y, s.refreshFailed() ? Draw.WARN : Draw.MUTED);
		y += 12;
		int third = (pw - 2 * PAD) / 3;
		button(g, px + PAD, y, third - 2, 15, tr("refresh"), false, s::refresh);
		button(g, px + PAD + third, y, third - 2, 15, tr("website"), false, () -> link("https://tciu.info/map"));
		button(g, px + PAD + 2 * third, y, third, 15, Component.literal("Discord"), false, () -> link("https://tciu.info/discord"));
		return y + 18;
	}

	private int option(Canvas g, int y, String key, String value, Runnable change) {
		row(g, y, () -> {
			change.run();
			TciuState s = TciuState.get();
			s.settings.save();
			if (!s.guiding()) s.compute();
		});
		int vw = font.width(value);
		g.text(font, clipText(tr(key).getString(), pw - 2 * PAD - 14 - vw), px + PAD + 4, y + 4, Draw.TEXT);
		g.text(font, value, px + pw - PAD - 6 - vw, y + 4, Draw.ICE);
		return y + ROW;
	}

	private static String onOff(boolean b) {
		return tr(b ? "on" : "off").getString();
	}

	private static String age(long at) {
		long min = Math.max(0, System.currentTimeMillis() - at) / 60000;
		return min < 60 ? min + " min" : min < 2880 ? min / 60 + " h" : min / 1440 + " d";
	}

	private static void link(String url) {
		Compat.link(url);
	}

	private void row(Canvas g, int y, Runnable action) {
		int x = px + PAD, w = pw - 2 * PAD;
		g.fill(x, y, x + w, y + ROW - 1, hovered(x, y, w, ROW - 1) ? Draw.HOVER : Draw.SURFACE);
		area(x, y, w, ROW - 1, action);
	}

	private void button(Canvas g, int x, int y, int w, int h, Component label, boolean on, Runnable action) {
		boolean hover = hovered(x, y, w, h);
		g.fill(x, y, x + w, y + h, on ? Draw.TEAL : hover ? Draw.HOVER : Draw.SURFACE);
		if (hover) g.outline(x, y, w, h, Draw.ICE);
		String s = clipText(label.getString(), w - 2);
		g.text(font, s, x + (w - font.width(s) + 1) / 2, y + (h - 7) / 2, on || hover ? Draw.TEXT : Draw.MUTED);
		area(x, y, w, h, action);
	}

	private void field(Canvas g, EditBox b, int y) {
		int x = px + PAD, w = pw - 2 * PAD - 20;
		g.fill(x, y, x + w, y + 16, Draw.SURFACE);
		g.outline(x, y, w, 16, b.isFocused() ? Draw.ICE : hovered(x, y, w, 16) ? Draw.TEAL : Draw.EDGE);
		b.setX(x + 5);
		b.setY(y + 4);
		b.setWidth(w - 10);
		g.editBox(b);
		area(x, y, w, 16, () -> {
			blur();
			scroll = 0;
			b.setFocused(true);
			// Start with an empty search; the old stop comes back if nothing is picked.
			b.setValue("");
		});
	}

	static int chip(Canvas g, Font f, int x, int y, String text, int rgb) {
		int w = f.width(text) + 8;
		g.fill(x, y, x + w, y + 12, 0xFF000000 | rgb);
		if (!Draw.light(rgb)) g.outline(x, y, w, 12, 0x60FFFFFF);
		g.text(f, text, x + 4, y + 2, Draw.light(rgb) ? 0xFF101418 : 0xFFFFFFFF);
		return w;
	}

	private String clipText(String s, int w) {
		return font.width(s) <= w ? s : font.plainSubstrByWidth(s, Math.max(0, w - font.width("…"))) + "…";
	}

	private boolean hovered(int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h && (!clipping || my >= viewTop && my < viewBottom);
	}

	private void area(int x, int y, int w, int h, Runnable r) {
		if (clipping) {
			int b = Math.min(y + h, viewBottom);
			y = Math.max(y, viewTop);
			h = b - y;
		}
		if (h > 0) areas.add(new Area(x, y, w, h, r));
	}

	// ---- input ----

	private void mode(boolean fewer) {
		TciuState s = TciuState.get();
		s.settings.fewer = fewer;
		s.settings.save();
		boolean was = s.guiding();
		s.stopGuidance();
		s.compute();
		if (was) s.startGuidance();
	}

	private void pick(EditBox box, String id) {
		TciuState s = TciuState.get();
		if (box == fromBox) s.choose(id, s.to);
		else s.choose(s.from, id);
		blur();
		if (s.to == null) toBox.setFocused(true);
	}

	/** Shows the chosen stops in the boxes unless the player is typing. */
	private void sync(TciuState s) {
		if (!fromBox.isFocused() && !Objects.equals(shownFrom, s.from)) {
			shownFrom = s.from;
			fromBox.setValue(name(s, s.from));
			fromBox.moveCursorToStart(false);
		}
		if (!toBox.isFocused() && !Objects.equals(shownTo, s.to)) {
			shownTo = s.to;
			toBox.setValue(name(s, s.to));
			toBox.moveCursorToStart(false);
		}
	}

	private static String name(TciuState s, String id) {
		return id == null ? "" : s.graph().nodeName(id);
	}

	void blur() {
		fromBox.setFocused(false);
		toBox.setFocused(false);
		shownFrom = shownTo = "";   // forces sync to restore the names
	}

	boolean typing() {
		return isOpen() && (fromBox.isFocused() || toBox.isFocused());
	}

	/** Button numbers differ between versions (left is 1 since 26.3), so always use the constants. True if the panel used the click. Everything over the panel is used, so the map never sees it. */
	boolean mouseClicked(double x, double y, int button) {
		if (!over(x, y)) {
			if (typing()) blur();
			return false;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			for (Area a : List.copyOf(areas)) {
				if (a.has(x, y)) {
					Compat.click();
					a.action.run();
					return true;
				}
			}
			if (typing()) blur();
		}
		return true;
	}

	boolean mouseScrolled(double x, double y, double dy) {
		if (!over(x, y)) return false;
		scroll -= dy * ROW;
		return true;
	}

	boolean keyPressed(Key e) {
		if (!typing()) return false;
		EditBox b = fromBox.isFocused() ? fromBox : toBox;
		if (e.escape()) blur();
		else if (e.enter()) {
			List<Station> found = TciuState.get().search().find(b.getValue(), 1);
			if (!found.isEmpty()) pick(b, found.get(0).id());
		} else {
			String before = b.getValue();
			e.send().accept(b);
			if (!before.equals(b.getValue())) scroll = 0;
		}
		// While typing, no key may reach the map's own shortcuts.
		return true;
	}

	boolean charTyped(Key e) {
		if (!typing()) return false;
		e.send().accept(fromBox.isFocused() ? fromBox : toBox);
		scroll = 0;
		return true;
	}
}
