package info.tciu.mapoverlay;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TciuMod implements ClientModInitializer {
	public static final String ID = "tciu_map_overlay";
	public static final Logger LOG = LoggerFactory.getLogger("TCIU Map Overlay");
	private static boolean openScreen;

	@Override
	public void onInitializeClient() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
			if (TciuState.get().active()) TciuState.get().refresh();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			guard(Part.GUIDANCE, () -> TciuState.get().tick());
			if (openScreen) {
				// Opened a tick later, because closing the chat would close it again.
				openScreen = false;
				Compat.setScreen(new TciuScreen());
			}
		});
		Compat.hud(g -> guard(Part.GUIDANCE, () -> GuidanceHud.render(g)));
		Compat.command("tciu", error -> {
			if (TciuState.get().active()) openScreen = true;
			else error.accept(Component.translatable("tciu_map_overlay.not_earthmc"));
			return openScreen;
		});
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	public enum Part {
		WORLD_MAP, MINIMAP, GUIDANCE;
		private boolean broken;

		public boolean broken() {
			return broken;
		}
	}

	/** Runs one part of the mod. If it fails, only that part is turned off, with one notice. */
	public static void guard(Part part, Runnable r) {
		if (part.broken) return;
		try {
			r.run();
		} catch (Throwable t) {
			part.broken = true;
			LOG.error("{} turned off after an error. Is there a newer version of this mod?", part, t);
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) Compat.chat(Component.translatable("tciu_map_overlay.broken." + part.name().toLowerCase(java.util.Locale.ROOT)));
		}
	}
}
