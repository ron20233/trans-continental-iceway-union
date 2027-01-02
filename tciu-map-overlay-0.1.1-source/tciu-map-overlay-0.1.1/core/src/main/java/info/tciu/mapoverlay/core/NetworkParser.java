package info.tciu.mapoverlay.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads stations.json and lines.json. One bad entry is skipped; an unusable file throws. */
public final class NetworkParser {
	private NetworkParser() {
	}

	public static Network parse(String stationsJson, String linesJson) {
		JsonObject sj, lj;
		try {
			sj = JsonParser.parseString(stationsJson).getAsJsonObject();
			lj = JsonParser.parseString(linesJson).getAsJsonObject();
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("Network data is not valid JSON", e);
		}
		if (!lj.has("lines") || !lj.get("lines").isJsonArray()) {
			throw new IllegalArgumentException("lines.json has no lines");
		}

		List<String> problems = new ArrayList<>();
		Map<String, Line> lines = new LinkedHashMap<>();
		for (JsonElement el : lj.getAsJsonArray("lines")) {
			try {
				JsonObject o = el.getAsJsonObject();
				String id = o.get("id").getAsString();
				List<Point> points = new ArrayList<>();
				for (JsonElement p : o.getAsJsonArray("points")) points.add(point(p));
				if (points.size() < 2) throw new IllegalArgumentException("needs at least two points");
				int rgb = Integer.parseInt(o.get("color").getAsString().substring(1), 16) & 0xFFFFFF;
				lines.put(id, new Line(id, o.has("name") ? o.get("name").getAsString() : "Line " + id, rgb, List.copyOf(points)));
			} catch (RuntimeException e) {
				problems.add("Skipped a line: " + e.getMessage());
			}
		}

		Map<String, Station> stations = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> en : sj.entrySet()) {
			try {
				JsonObject o = en.getValue().getAsJsonObject();
				String name = o.get("name").getAsString();
				Point drawn = point(o.get("pos"));
				Point real = o.has("nether") ? point(o.get("nether")) : drawn;
				List<String> at = new ArrayList<>();
				if (o.has("lines")) {
					for (JsonElement l : o.getAsJsonArray("lines")) {
						String id = l.getAsString();
						if (lines.containsKey(id)) at.add(id);
						else problems.add(name + " lists unknown line " + id);
					}
				}
				stations.put(en.getKey(), new Station(en.getKey(), name, drawn, real, List.copyOf(at), flag(o, "transfer"), flag(o, "town")));
			} catch (RuntimeException e) {
				problems.add("Skipped station " + en.getKey() + ": " + e.getMessage());
			}
		}
		if (lines.isEmpty() || stations.isEmpty()) throw new IllegalArgumentException("Network data has no usable lines or stations");

		List<Symbol> symbols = new ArrayList<>();
		if (lj.has("symbols") && lj.get("symbols").isJsonArray()) {
			for (JsonElement el : lj.getAsJsonArray("symbols")) {
				try {
					JsonObject o = el.getAsJsonObject();
					boolean merge = "merge".equals(o.get("type").getAsString());
					JsonArray size = o.has("size") ? o.getAsJsonArray("size") : null;
					symbols.add(new Symbol(merge, point(o.get("pos")), o.has("angle") ? o.get("angle").getAsDouble() : 0,
							size != null ? size.get(0).getAsDouble() : merge ? 14.5 : 13.2, size != null ? size.get(1).getAsDouble() : 20));
				} catch (RuntimeException e) {
					problems.add("Skipped a symbol: " + e.getMessage());
				}
			}
		}
		return new Network(Collections.unmodifiableMap(stations), Collections.unmodifiableMap(lines), List.copyOf(symbols), List.copyOf(problems));
	}

	private static boolean flag(JsonObject o, String key) {
		return o.has(key) && o.get(key).getAsBoolean();
	}

	private static Point point(JsonElement e) {
		if (e == null || !e.isJsonArray()) throw new IllegalArgumentException("missing position");
		JsonArray a = e.getAsJsonArray();
		double x = a.get(0).getAsDouble(), z = a.get(1).getAsDouble();
		if (!Double.isFinite(x) || !Double.isFinite(z)) throw new IllegalArgumentException("bad position");
		return new Point(x, z);
	}
}
