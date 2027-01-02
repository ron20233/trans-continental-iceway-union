package info.tciu.mapoverlay.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Supplier;

/** Finds network data: the site first, then the last good copy on disk, then the copy in the jar. */
public final class NetworkStore {
	public static final String BASE_URL = "https://tciu.info/map/";

	public interface Fetcher {
		String get(String url) throws Exception;
	}

	public enum Source { SITE, CACHE, BUNDLED }

	/** @param fetchedAt epoch milliseconds, 0 for the bundled copy */
	public record Loaded(Network network, Source source, long fetchedAt) {
	}

	private final Path dir;
	private final Fetcher fetcher;
	private final Supplier<String[]> bundled;

	/** @param bundled supplies {stations.json, lines.json} from the jar */
	public NetworkStore(Path dir, Fetcher fetcher, Supplier<String[]> bundled) {
		this.dir = dir;
		this.fetcher = fetcher;
		this.bundled = bundled;
	}

	public Loaded loadLocal() {
		try {
			// Both files live in one file so a crash can never leave a mismatched pair.
			Path file = dir.resolve("network.txt");
			String[] parts = Files.readString(file).split("\u0000", -1);
			return new Loaded(NetworkParser.parse(parts[0], parts[1]), Source.CACHE, Files.getLastModifiedTime(file).toMillis());
		} catch (IOException | RuntimeException e) {
			String[] b = bundled.get();
			return new Loaded(NetworkParser.parse(b[0], b[1]), Source.BUNDLED, 0);
		}
	}

	/** Downloads the current data. Throws and changes nothing if it is unreachable or unusable. */
	public Loaded refresh() throws Exception {
		String stations = fetcher.get(BASE_URL + "stations.json"), lines = fetcher.get(BASE_URL + "lines.json");
		Network n = NetworkParser.parse(stations, lines);
		try {
			Files.createDirectories(dir);
			Path tmp = dir.resolve("network.tmp");
			Files.writeString(tmp, stations + "\u0000" + lines);
			Files.move(tmp, dir.resolve("network.txt"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			// A read-only disk only costs the offline copy.
		}
		return new Loaded(n, Source.SITE, System.currentTimeMillis());
	}
}
