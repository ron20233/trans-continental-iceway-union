package info.tciu.mapoverlay.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class StationSearch {
	private record Entry(Station station, String key) {
	}

	private final List<Entry> entries = new ArrayList<>();

	public StationSearch(Network network) {
		for (Station s : network.stations().values()) entries.add(new Entry(s, normal(s.name())));
		entries.sort(Comparator.comparing(Entry::key));
	}

	/** Names starting with the query come first, then names with a word starting with it, then the rest. */
	public List<Station> find(String query, int limit) {
		String q = normal(query.trim());
		if (q.isEmpty()) return List.of();
		return entries.stream().filter(e -> e.key.contains(q)).sorted(Comparator.comparingInt(e -> rank(e.key, q)))
				.limit(limit).map(Entry::station).toList();
	}

	public Station nearest(Point pos) {
		Station best = null;
		for (Entry e : entries) if (best == null || e.station.real().dist(pos) < best.real().dist(pos)) best = e.station;
		return best;
	}

	private static int rank(String key, String q) {
		if (key.startsWith(q)) return 0;
		int i = key.indexOf(q);
		return Character.isLetterOrDigit(key.charAt(i - 1)) ? 2 : 1;
	}

	static String normal(String s) {
		return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
	}
}
