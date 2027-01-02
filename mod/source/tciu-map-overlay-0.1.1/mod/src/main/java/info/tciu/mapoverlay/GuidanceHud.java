package info.tciu.mapoverlay;

import info.tciu.mapoverlay.core.Guidance;
import info.tciu.mapoverlay.core.Line;
import info.tciu.mapoverlay.core.Point;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** The small bar shown while riding. */
final class GuidanceHud {
	private GuidanceHud() {
	}

	static Component tr(String key, Object... args) {
		return Component.translatable("tciu_map_overlay." + key, args);
	}

	static String time(double seconds) {
		long s = Math.round(seconds);
		return s >= 60 ? s / 60 + " min " + s % 60 + " s" : s + " s";
	}

	static void render(Canvas g) {
		TciuState s = TciuState.get();
		Minecraft mc = Minecraft.getInstance();
		if (!s.guiding() || !s.active() || Compat.hudHidden() || Compat.screen() != null && !(Compat.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)) return;
		double scale = TciuState.scaleFor(mc.level.dimension());
		Guidance.View v = s.view();
		String lineId = s.route().legs().get(0).line();
		Component top, bottom;
		if (scale != 1 || v == null || v.state() == Guidance.State.BOARDING) {
			String start = s.route().legs().get(0).stops().get(0);
			Point p = s.graph().nodePos(start), me = TciuState.playerPos();
			top = tr("hud.board", s.graph().nodeName(start), blocks(p.x()), blocks(p.z()));
			bottom = scale != 1 ? tr("hud.enter_nether") : tr("hud.away", blocks(me.dist(p)));
		} else if (v.state() == Guidance.State.OFF_NETWORK) {
			lineId = null;
			Point p = s.graph().nodePos(v.target());
			top = tr("hud.off_network");
			bottom = tr("hud.nearest", s.graph().nodeName(v.target()), blocks(p.x()), blocks(p.z()), blocks(v.distance()));
		} else {
			lineId = v.line();
			top = v.nextLine() != null ? tr("hud.change", lineName(s, v.nextLine()), tr("dir." + v.heading()), blocks(v.distance()))
					: tr("hud.arrive", s.graph().nodeName(v.target()), blocks(v.distance()));
			bottom = v.nextLine() != null ? tr("hud.at", s.graph().nodeName(v.target()), time(v.secondsLeft())) : tr("hud.left", time(v.secondsLeft()));
		}

		Font f = mc.font;
		String chip = lineId == null ? null : lineName(s, lineId);
		int chipW = chip == null ? 0 : f.width(chip) + 8;
		int w = Math.max(chipW + (chip == null ? 0 : 5) + f.width(top), f.width(bottom)) + 34, h = 32;
		int sw = g.width(), sh = g.height(), x, y;
		switch (s.settings.barPosition) {
			case 1 -> { x = (sw - w) / 2; y = sh - 74 - h; }
			case 2 -> { x = 4; y = (sh - h) / 2; }
			case 3 -> { x = sw - w - 4; y = (sh - h) / 2; }
			default -> { x = (sw - w) / 2; y = 4; }
		}
		boolean flash = s.alerting() && System.currentTimeMillis() / 200 % 2 == 0;
		g.fill(x, y, x + w, y + h, Draw.BG);
		g.outline(x, y, w, h, flash ? Draw.WARN : Draw.EDGE);
		g.fill(x, y, x + 2, y + h, flash ? Draw.WARN : Draw.ICE);
		g.sprite("logo", x + 15, y + h / 2.0, 20, 20, 0);
		int tx = x + 28;
		if (chip != null) tx += TciuPanel.chip(g, f, tx, y + 4, chip, rgb(s, lineId)) + 5;
		g.text(f, top, tx, y + 6, flash ? Draw.WARN : Draw.TEXT);
		g.text(f, bottom, x + 28, y + 19, Draw.MUTED);
	}

	static String lineName(TciuState s, String id) {
		Line l = s.network().lines().get(id);
		return tr("line", l == null ? id : l.id()).getString();
	}

	static int rgb(TciuState s, String id) {
		Line l = s.network().lines().get(id);
		return l == null ? 0x6FE7FF : l.rgb();
	}

	private static String blocks(double v) {
		return String.valueOf(Math.round(v));
	}
}
