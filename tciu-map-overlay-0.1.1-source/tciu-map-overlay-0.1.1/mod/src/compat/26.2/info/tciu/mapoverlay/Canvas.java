package info.tciu.mapoverlay;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** All drawing goes through here, so that only this class changes with Minecraft's drawing API. */
public record Canvas(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
	private static final int SUB = 16;

	public static Canvas of(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		return new Canvas(g, mouseX, mouseY, partial);
	}

	int width() {
		return g.guiWidth();
	}

	int height() {
		return g.guiHeight();
	}

	void fill(int x1, int y1, int x2, int y2, int argb) {
		g.fill(x1, y1, x2, y2, argb);
	}

	void fillGradient(int x1, int y1, int x2, int y2, int top, int bottom) {
		g.fillGradient(x1, y1, x2, y2, top, bottom);
	}

	void outline(int x, int y, int w, int h, int argb) {
		g.outline(x, y, w, h, argb);
	}

	void text(Font f, String s, int x, int y, int argb) {
		g.text(f, s, x, y, argb, false);
	}

	void text(Font f, Component s, int x, int y, int argb) {
		g.text(f, s, x, y, argb, false);
	}

	void enableScissor(int x1, int y1, int x2, int y2) {
		g.enableScissor(x1, y1, x2, y2);
	}

	void disableScissor() {
		g.disableScissor();
	}

	void editBox(EditBox b) {
		b.extractRenderState(g, mouseX, mouseY, partial);
	}

	/** A straight line with square ends that reach half the width past both points, so corners join. */
	void line(double x1, double y1, double x2, double y2, double width, int argb) {
		var m = g.pose();
		m.pushMatrix();
		m.translate((float) x1, (float) y1);
		m.rotate((float) Math.atan2(y2 - y1, x2 - x1));
		m.scale(1f / SUB, 1f / SUB);
		int h = Math.max(1, (int) Math.round(width * SUB / 2));
		g.fill(-h, -h, (int) Math.round(Math.hypot(x2 - x1, y2 - y1) * SUB) + h, h, argb);
		m.popMatrix();
	}

	/** Draws textures/name.png centred on a point, with sub-pixel precision. */
	void sprite(String name, double cx, double cy, double w, double h, double angle) {
		var m = g.pose();
		m.pushMatrix();
		m.translate((float) cx, (float) cy);
		if (angle != 0) m.rotate((float) angle);
		m.scale((float) (w / 64), (float) (h / 64));
		g.blit(TciuMod.id("textures/" + name + ".png"), -32, -32, 32, 32, 0, 1, 0, 1);
		m.popMatrix();
	}
}
