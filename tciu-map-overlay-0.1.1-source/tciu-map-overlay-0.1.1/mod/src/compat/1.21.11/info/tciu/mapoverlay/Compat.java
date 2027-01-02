package info.tciu.mapoverlay;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;

import java.net.URI;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Small Minecraft calls whose names or types differ between versions. */
public final class Compat {
	private Compat() {
	}

	public static Screen screen() {
		return Minecraft.getInstance().screen;
	}

	static void setScreen(Screen s) {
		Minecraft.getInstance().setScreen(s);
	}

	static boolean hudHidden() {
		return Minecraft.getInstance().options.hideGui;
	}

	static float cameraYaw() {
		return Minecraft.getInstance().gameRenderer.getMainCamera().yRot();
	}

	static String path(ResourceKey<Level> dim) {
		return dim.identifier().getPath();
	}

	static void chat(Component c) {
		Minecraft.getInstance().player.displayClientMessage(c, false);
	}

	static void actionBar(Component c) {
		Minecraft.getInstance().player.displayClientMessage(c, true);
	}

	static void sound(boolean bell, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(bell ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 0.8f));
	}

	static void click() {
		AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
	}

	static void link(String url) {
		ConfirmLinkScreen.confirmLinkNow(screen(), URI.create(url));
	}

	static void hud(Consumer<Canvas> draw) {
		HudElementRegistry.addLast(TciuMod.id("guidance"), (g, time) -> draw.accept(Canvas.of(g, -1, -1, time.getGameTimeDeltaPartialTick(true))));
	}

	/** @param run gets a way to report an error, and returns whether it worked */
	static void command(String name, Predicate<Consumer<Component>> run) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(ClientCommandManager.literal(name)
				.executes(c -> run.test(c.getSource()::sendError) ? 1 : 0)));
	}

	public static Key key(KeyEvent e) {
		return new Key(e.isEscape(), e.isConfirmation(), b -> b.keyPressed(e));
	}

	public static Key character(CharacterEvent e) {
		return new Key(false, false, b -> b.charTyped(e));
	}
}
