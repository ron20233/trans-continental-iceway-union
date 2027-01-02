package info.tciu.mapoverlay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import info.tciu.mapoverlay.core.RouteOptions;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Saved as JSON in the config folder. */
public final class Settings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public boolean worldMap = true;
	public boolean minimap = true;
	public boolean stopNames = true;
	public boolean sound = true;
	public boolean fewer = false;
	/** Percent of the normal line width. */
	public int thickness = 100;
	public int opacity = 100;
	/** 0 top, 1 bottom, 2 left, 3 right. */
	public int barPosition = 0;
	public int speed = 72;
	public int transfer = 20;
	public int crossing = 10;
	public List<String> favourites = new ArrayList<>();
	/** Recent routes as "from>to", newest first. */
	public List<String> recent = new ArrayList<>();

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("tciu_map_overlay.json");
	}

	static Settings load() {
		try {
			Settings s = GSON.fromJson(Files.readString(file()), Settings.class);
			if (s != null) return s.checked();
		} catch (IOException | RuntimeException e) {
			// First start, or a damaged file: use the defaults.
		}
		return new Settings();
	}

	private Settings checked() {
		thickness = clamp(thickness, 50, 200);
		opacity = clamp(opacity, 25, 100);
		barPosition = clamp(barPosition, 0, 3);
		speed = clamp(speed, 8, 80);
		transfer = clamp(transfer, 0, 120);
		crossing = clamp(crossing, 0, 120);
		if (favourites == null) favourites = new ArrayList<>();
		if (recent == null) recent = new ArrayList<>();
		return this;
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	void save() {
		try {
			Files.writeString(file(), GSON.toJson(this));
		} catch (IOException e) {
			TciuMod.LOG.warn("Could not save settings", e);
		}
	}

	RouteOptions options() {
		return new RouteOptions(speed, transfer, crossing, fewer);
	}
}
