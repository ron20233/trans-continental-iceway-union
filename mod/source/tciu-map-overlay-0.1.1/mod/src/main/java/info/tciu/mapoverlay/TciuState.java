package info.tciu.mapoverlay;

import info.tciu.mapoverlay.core.EarthMc;
import info.tciu.mapoverlay.core.Graph;
import info.tciu.mapoverlay.core.Guidance;
import info.tciu.mapoverlay.core.Network;
import info.tciu.mapoverlay.core.NetworkStore;
import info.tciu.mapoverlay.core.Point;
import info.tciu.mapoverlay.core.Route;
import info.tciu.mapoverlay.core.Station;
import info.tciu.mapoverlay.core.StationSearch;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Everything the mod knows at runtime. Only touched on the client thread. */
public final class TciuState {
	private static final boolean DEV = Boolean.getBoolean("tciu.dev");
	private static final TciuState INSTANCE = new TciuState();

	public static TciuState get() {
		return INSTANCE;
	}

	public final Settings settings = Settings.load();
	private final NetworkStore store = new NetworkStore(
			FabricLoader.getInstance().getConfigDir().resolve("tciu_map_overlay"), TciuState::download, TciuState::bundled);
	private NetworkStore.Loaded loaded;
	private Graph graph;
	private StationSearch search;
	private boolean refreshing;
	private boolean refreshFailed;

	public String from;
	private boolean pickedFrom;
	public String to;
	/** Line shown on its own, or null for all lines. */
	public String isolated;
	private Route route;
	private Guidance guidance;
	private Guidance.View view;
	private long lastTick;
	/** When the current transfer warning stops flashing. */
	private long alertUntil;

	private TciuState() {
		apply(store.loadLocal());
	}

	private void apply(NetworkStore.Loaded l) {
		loaded = l;
		graph = new Graph(l.network());
		search = new StationSearch(l.network());
		l.network().problems().forEach(p -> TciuMod.LOG.warn("Network data: {}", p));
		if (from != null && !l.network().stations().containsKey(from)) from = null;
		if (to != null && !l.network().stations().containsKey(to)) to = null;
		if (isolated != null && !l.network().lines().containsKey(isolated)) isolated = null;
		if (guidance == null) compute();
	}

	public boolean active() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return false;
		if (DEV) return true;
		ServerData server = mc.getCurrentServer();
		return server != null && EarthMc.matches(server.ip);
	}

	/** Map blocks per network (Nether) block in a dimension, or 0 if the network is not shown there. */
	public static double scaleFor(ResourceKey<Level> dim) {
		if (dim == null) return 0;
		if (dim == Level.OVERWORLD) return 8;
		if (dim == Level.NETHER || Compat.path(dim).contains("nether")) return 1;
		return 0;
	}

	/** The player's position in network coordinates, or null where the network does not apply. */
	public static Point playerPos() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return null;
		double s = scaleFor(mc.level.dimension());
		return s == 0 ? null : new Point(mc.player.getX() / s, mc.player.getZ() / s);
	}

	public Network network() {
		return loaded.network();
	}

	public NetworkStore.Loaded loaded() {
		return loaded;
	}

	public Graph graph() {
		return graph;
	}

	public StationSearch search() {
		return search;
	}

	public Route route() {
		return guidance != null ? guidance.route() : route;
	}

	public Guidance.View view() {
		return view;
	}

	public boolean guiding() {
		return guidance != null;
	}

	public boolean alerting() {
		return System.currentTimeMillis() < alertUntil;
	}

	public boolean refreshing() {
		return refreshing;
	}

	public boolean refreshFailed() {
		return refreshFailed;
	}

	public void refresh() {
		if (refreshing) return;
		refreshing = true;
		CompletableFuture.supplyAsync(() -> {
			try {
				return store.refresh();
			} catch (Exception e) {
				TciuMod.LOG.warn("Could not update the network from tciu.info, keeping the current copy: {}", e.toString());
				return null;
			}
		}).thenAcceptAsync(l -> {
			refreshing = false;
			refreshFailed = l == null;
			if (l != null) apply(l);
		}, Minecraft.getInstance());
	}

	/** Keeps the start at the nearest stop until the player picks one or a route is shown. */
	public void defaultStart() {
		if (from != null && (pickedFrom || to != null)) return;
		Point p = playerPos();
		if (p != null) from = search.nearest(p).id();
	}

	public void choose(String newFrom, String newTo) {
		if (!java.util.Objects.equals(from, newFrom)) pickedFrom = newFrom != null;
		from = newFrom;
		to = newTo;
		stopGuidance();
		compute();
		if (route != null) {
			String key = from + ">" + to;
			settings.recent.remove(key);
			settings.recent.add(0, key);
			while (settings.recent.size() > 6) settings.recent.remove(6);
			settings.save();
		}
	}

	public void compute() {
		route = from == null || to == null ? null : graph.route(from, to, settings.options()).orElse(null);
		if (route != null) isolated = null;
	}

	public void clear() {
		stopGuidance();
		from = to = null;
		pickedFrom = false;
		route = null;
	}

	public void startGuidance() {
		if (route == null) return;
		guidance = new Guidance(graph, route, to, settings.options());
		view = null;
		lastTick = System.nanoTime();
		tick();
	}

	public void stopGuidance() {
		guidance = null;
		view = null;
		alertUntil = 0;
	}

	public void toggleFavourite(Station s) {
		if (!settings.favourites.remove(s.id())) settings.favourites.add(s.id());
		settings.save();
	}

	void tick() {
		long now = System.nanoTime();
		double dt = Math.min(1, (now - lastTick) / 1e9);
		lastTick = now;
		Minecraft mc = Minecraft.getInstance();
		// Guidance pauses outside the Nether: that is where the ice is.
		if (guidance == null || !active() || scaleFor(mc.level.dimension()) != 1) return;
		view = guidance.tick(playerPos(), dt);
		if (view.alert() != Guidance.Alert.NONE) {
			boolean urgent = view.alert() == Guidance.Alert.NOW;
			alertUntil = System.currentTimeMillis() + (urgent ? 3000 : 1500);
			if (settings.sound) Compat.sound(false, urgent ? 1.6f : 1.2f);
		}
		if (view.rerouted()) Compat.actionBar(Component.translatable("tciu_map_overlay.rerouted"));
		if (view.state() == Guidance.State.ARRIVED) {
			Compat.actionBar(Component.translatable("tciu_map_overlay.arrived", graph.nodeName(to)));
			if (settings.sound) Compat.sound(true, 1.4f);
			clear();
		}
	}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();

	private static String download(String url) throws Exception {
		HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
				.header("User-Agent", "TCIU-Map-Overlay").build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode() + " for " + url);
		return r.body();
	}

	private static String[] bundled() {
		return new String[] {resource("stations.json"), resource("lines.json")};
	}

	private static String resource(String name) {
		try (InputStream in = TciuState.class.getResourceAsStream("/assets/tciu_map_overlay/network/" + name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
