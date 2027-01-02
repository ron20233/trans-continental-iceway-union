package info.tciu.mapoverlay;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The TCIU panel without a map, for /tciu. */
final class TciuScreen extends Screen {
	private final TciuPanel panel = new TciuPanel(true);

	TciuScreen() {
		super(Component.literal("TCIU Map Overlay"));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		super.extractRenderState(g, mouseX, mouseY, partial);
		panel.render(Canvas.of(g, mouseX, mouseY, partial), width, height, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		return panel.mouseClicked(e.x(), e.y(), e.button()) || super.mouseClicked(e, twice);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		return panel.mouseScrolled(x, y, dy) || super.mouseScrolled(x, y, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		return panel.keyPressed(Compat.key(e)) || super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		return panel.charTyped(Compat.character(e)) || super.charTyped(e);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
