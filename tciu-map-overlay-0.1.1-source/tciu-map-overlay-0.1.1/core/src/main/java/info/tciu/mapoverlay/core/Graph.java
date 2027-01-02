package info.tciu.mapoverlay.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * The rideable graph and route search. This is a port of the code on tciu.info/map (between its
 * GRAPH-START and GRAPH-END markers), so stop-to-stop results match the website. The one addition is
 * {@link #routeFrom}, which starts partway along a line.
 */
public final class Graph {
	private static final double CROSSING_RADIUS = 14;

	/** The closest place on any line. */
	public record Snap(String line, Point point, double distance) {
	}

	private record Edge(String to, double len, List<Point> path) {
	}

	private record Piece(String a, String b, List<Point> path) {
	}

	private record Along(double d, int i, double s, Point q) {
	}

	private record Cut(String id, Along at) {
	}

	private record Section(String a, String b, List<Point> path, List<Cut> cuts) {
	}

	private record State(String node, String line) {
	}

	private record Step(State from, Edge edge) {
	}

	private record Seed(State state, double cost, Edge edge) {
	}

	private final Network network;
	private final Map<String, Set<String>> linesAt = new HashMap<>();
	private final Map<String, Map<String, List<Edge>>> next = new HashMap<>();
	private final Map<String, List<Piece>> pieces = new LinkedHashMap<>();
	private final Map<String, String> crossingNames = new HashMap<>();
	private final Map<String, Point> crossingPos = new HashMap<>();

	public Graph(Network network) {
		this.network = network;
		network.stations().forEach((id, s) -> linesAt.put(id, new LinkedHashSet<>(s.lines())));
		Map<String, List<Section>> sections = new LinkedHashMap<>();
		network.lines().forEach((id, l) -> sections.put(id, sections(l)));
		findCrossings(sections);
		sections.forEach((line, list) -> {
			Map<String, List<Edge>> n = new HashMap<>();
			List<Piece> ps = new ArrayList<>();
			for (Section s : list) ps.addAll(split(s));
			for (Piece p : ps) {
				double len = length(p.path);
				n.computeIfAbsent(p.a, k -> new ArrayList<>()).add(new Edge(p.b, len, p.path));
				List<Point> back = new ArrayList<>(p.path);
				Collections.reverse(back);
				n.computeIfAbsent(p.b, k -> new ArrayList<>()).add(new Edge(p.a, len, back));
				linesAt.get(p.a).add(line);
				linesAt.get(p.b).add(line);
			}
			next.put(line, n);
			pieces.put(line, ps);
		});
	}

	public Network network() {
		return network;
	}

	public boolean isCrossing(String node) {
		return crossingNames.containsKey(node);
	}

	public String nodeName(String node) {
		Station s = network.stations().get(node);
		return s != null ? s.name() : crossingNames.getOrDefault(node, node);
	}

	/** True Nether coordinates of a station or intersection. */
	public Point nodePos(String node) {
		Station s = network.stations().get(node);
		return s != null ? s.real() : crossingPos.get(node);
	}

	public Set<String> linesAt(String node) {
		return Collections.unmodifiableSet(linesAt.getOrDefault(node, Set.of()));
	}

	public Optional<Route> route(String from, String to, RouteOptions o) {
		if (from.equals(to) || !linesAt.containsKey(from) || !linesAt.containsKey(to)) return Optional.empty();
		List<Seed> seeds = new ArrayList<>();
		for (String l : linesAt.get(from)) seeds.add(new Seed(new State(from, l), 0, null));
		return search(seeds, to, o);
	}

	/** Routes from the closest place on the network to {@code pos}. */
	public Optional<Route> routeFrom(Point pos, String to, RouteOptions o) {
		if (!linesAt.containsKey(to)) return Optional.empty();
		String line = null;
		Piece piece = null;
		Along at = null;
		for (Map.Entry<String, List<Piece>> en : pieces.entrySet()) {
			for (Piece p : en.getValue()) {
				Along a = along(p.path, pos);
				if (at == null || a.d < at.d) {
					at = a;
					piece = p;
					line = en.getKey();
				}
			}
		}
		if (at == null) return Optional.empty();
		List<Point> ahead = new ArrayList<>(List.of(at.q));
		ahead.addAll(piece.path.subList(at.i + 1, piece.path.size()));
		List<Point> behind = new ArrayList<>(piece.path.subList(0, at.i + 1));
		behind.add(at.q);
		Collections.reverse(behind);
		double la = length(ahead), lb = length(behind);
		return search(List.of(
				new Seed(new State(piece.b, line), la / o.speed(), new Edge(piece.b, la, ahead)),
				new Seed(new State(piece.a, line), lb / o.speed(), new Edge(piece.a, lb, behind))), to, o);
	}

	public Snap snap(Point pos) {
		Snap best = null;
		for (Map.Entry<String, List<Piece>> en : pieces.entrySet()) {
			for (Piece p : en.getValue()) {
				Along a = along(p.path, pos);
				if (best == null || a.d < best.distance) best = new Snap(en.getKey(), a.q, a.d);
			}
		}
		return best;
	}

	private Optional<Route> search(List<Seed> seeds, String dst, RouteOptions o) {
		double extra = o.fewer() ? RouteOptions.FEWER_PENALTY : 0;
		Map<State, Double> dist = new HashMap<>();
		Map<State, Step> prev = new HashMap<>();
		Set<State> done = new HashSet<>();
		List<State> queue = new ArrayList<>();
		for (Seed s : seeds) relax(dist, prev, queue, s.state, s.cost, null, s.edge);
		State end = null;
		while (!queue.isEmpty()) {
			int mi = 0;
			for (int i = 1; i < queue.size(); i++) if (dist.get(queue.get(i)) < dist.get(queue.get(mi))) mi = i;
			State k = queue.remove(mi);
			if (!done.add(k)) continue;
			if (k.node.equals(dst)) {
				end = k;
				break;
			}
			double d = dist.get(k);
			for (Edge e : next.get(k.line).getOrDefault(k.node, List.of())) {
				relax(dist, prev, queue, new State(e.to, k.line), d + e.len / o.speed(), k, e);
			}
			double change = (isCrossing(k.node) ? o.crossing() : o.transfer()) + extra;
			for (String l : linesAt.get(k.node)) {
				if (!l.equals(k.line)) relax(dist, prev, queue, new State(k.node, l), d + change, k, null);
			}
		}
		if (end == null) return Optional.empty();

		List<State> chain = new ArrayList<>();
		for (State k = end; k != null; k = prev.get(k).from) chain.add(k);
		Collections.reverse(chain);
		List<Route.Leg> legs = new ArrayList<>();
		String line = null;
		List<String> stops = new ArrayList<>();
		List<Point> path = new ArrayList<>();
		double blocks = 0, total = 0;
		for (State k : chain) {
			if (!k.line.equals(line)) {
				if (blocks > 0 || path.size() > 1) legs.add(new Route.Leg(line, List.copyOf(stops), List.copyOf(path), blocks));
				line = k.line;
				stops.clear();
				path.clear();
				blocks = 0;
			}
			stops.add(k.node);
			Edge e = prev.get(k).edge;
			if (e != null) {
				blocks += e.len;
				total += e.len;
				for (Point p : e.path) if (path.isEmpty() || !path.get(path.size() - 1).equals(p)) path.add(p);
			}
		}
		if (blocks > 0 || path.size() > 1) legs.add(new Route.Leg(line, List.copyOf(stops), List.copyOf(path), blocks));
		if (legs.isEmpty()) return Optional.empty();
		double seconds = total / o.speed();
		for (int i = 1; i < legs.size(); i++) seconds += penalty(legs.get(i).stops().get(0), o);
		return Optional.of(new Route(List.copyOf(legs), seconds, total));
	}

	double penalty(String node, RouteOptions o) {
		return isCrossing(node) ? o.crossing() : o.transfer();
	}

	private static void relax(Map<State, Double> dist, Map<State, Step> prev, List<State> queue, State k, double d, State from, Edge e) {
		if (d < dist.getOrDefault(k, Double.POSITIVE_INFINITY)) {
			dist.put(k, d);
			prev.put(k, new Step(from, e));
			queue.add(k);
		}
	}

	/** Stretches of one line between neighbouring stations, in the order the line is drawn. */
	private List<Section> sections(Line l) {
		record On(String id, Along at) {
		}
		List<On> on = new ArrayList<>();
		for (Station s : network.stations().values()) {
			if (s.lines().contains(l.id())) on.add(new On(s.id(), along(l.points(), s.drawn())));
		}
		on.sort(Comparator.comparingDouble(a -> a.at.s));
		List<Section> out = new ArrayList<>();
		for (int k = 1; k < on.size(); k++) {
			On a = on.get(k - 1), b = on.get(k);
			List<Point> raw = new ArrayList<>(List.of(a.at.q));
			if (b.at.i > a.at.i) raw.addAll(l.points().subList(a.at.i + 1, b.at.i + 1));
			raw.add(b.at.q);
			List<Point> g = new ArrayList<>();
			for (Point p : raw) if (g.isEmpty() || p.dist(g.get(g.size() - 1)) > 0.01) g.add(p);
			if (g.size() < 2) g.add(g.get(0));
			out.add(new Section(a.id, b.id, g, new ArrayList<>()));
		}
		return out;
	}

	/** Riders can change lines where two lines cross within reach of an intersection symbol. */
	private void findCrossings(Map<String, List<Section>> sections) {
		record Seg(String line, Point a, Point b) {
		}
		List<Seg> segs = new ArrayList<>();
		sections.forEach((line, list) -> {
			for (Section s : list) for (int i = 1; i < s.path.size(); i++) segs.add(new Seg(line, s.path.get(i - 1), s.path.get(i)));
		});
		List<Symbol> symbols = network.symbols();
		Map<Integer, Set<String>> groups = new TreeMap<>();
		for (int i = 0; i < segs.size(); i++) {
			for (int j = i + 1; j < segs.size(); j++) {
				Seg s = segs.get(i), t = segs.get(j);
				if (s.line.equals(t.line)) continue;
				Point p = hit(s.a, s.b, t.a, t.b);
				if (p == null) continue;
				int best = -1;
				double bd = CROSSING_RADIUS;
				for (int k = 0; k < symbols.size(); k++) {
					if (symbols.get(k).merge()) continue;
					double d = symbols.get(k).pos().dist(p);
					if (d < bd) {
						bd = d;
						best = k;
					}
				}
				if (best >= 0) groups.computeIfAbsent(best, k -> new HashSet<>()).addAll(Arrays.asList(s.line, t.line));
			}
		}
		List<String> order = new ArrayList<>(network.lines().keySet());
		groups.forEach((k, set) -> {
			Point c = symbols.get(k).pos();
			String id = "~x" + k;
			List<String> ls = new ArrayList<>(set);
			ls.sort(Comparator.comparingInt(order::indexOf));
			crossingNames.put(id, String.join("/", ls) + " Intersection");
			crossingPos.put(id, c);
			linesAt.put(id, new LinkedHashSet<>(ls));
			for (String l : ls) {
				Section best = null;
				Along at = null;
				for (Section s : sections.get(l)) {
					Along a = along(s.path, c);
					if (at == null || a.d < at.d) {
						at = a;
						best = s;
					}
				}
				if (best != null) best.cuts.add(new Cut(id, at));
			}
		});
	}

	private static List<Piece> split(Section s) {
		if (s.cuts.isEmpty()) return List.of(new Piece(s.a, s.b, s.path));
		List<Cut> cuts = new ArrayList<>(s.cuts);
		cuts.sort(Comparator.comparingDouble(c -> c.at.s));
		List<Piece> out = new ArrayList<>();
		String node = s.a;
		List<Point> path = new ArrayList<>();
		int c = 0;
		for (int i = 0; i < s.path.size(); i++) {
			path.add(s.path.get(i));
			while (c < cuts.size() && cuts.get(c).at.i == i) {
				Cut cut = cuts.get(c++);
				path.add(cut.at.q);
				out.add(new Piece(node, cut.id, path));
				node = cut.id;
				path = new ArrayList<>(List.of(cut.at.q));
			}
		}
		out.add(new Piece(node, s.b, path));
		return out;
	}

	private static Point hit(Point a, Point b, Point c, Point e) {
		double d = (b.x() - a.x()) * (e.z() - c.z()) - (b.z() - a.z()) * (e.x() - c.x());
		if (Math.abs(d) < 1e-9) return null;
		double u = ((c.x() - a.x()) * (e.z() - c.z()) - (c.z() - a.z()) * (e.x() - c.x())) / d;
		double v = ((c.x() - a.x()) * (b.z() - a.z()) - (c.z() - a.z()) * (b.x() - a.x())) / d;
		return u < -.002 || u > 1.002 || v < -.002 || v > 1.002 ? null : new Point(a.x() + u * (b.x() - a.x()), a.z() + u * (b.z() - a.z()));
	}

	private static Along along(List<Point> g, Point p) {
		Along best = null;
		double acc = 0;
		for (int i = 1; i < g.size(); i++) {
			Point a = g.get(i - 1), b = g.get(i);
			double dx = b.x() - a.x(), dz = b.z() - a.z(), l2 = dx * dx + dz * dz, len = Math.sqrt(l2);
			double t = l2 > 0 ? Math.max(0, Math.min(1, ((p.x() - a.x()) * dx + (p.z() - a.z()) * dz) / l2)) : 0;
			Point q = new Point(a.x() + t * dx, a.z() + t * dz);
			double d = p.dist(q);
			if (best == null || d < best.d) best = new Along(d, i - 1, acc + t * len, q);
			acc += len;
		}
		return best;
	}

	static double length(List<Point> g) {
		double n = 0;
		for (int i = 1; i < g.size(); i++) n += g.get(i).dist(g.get(i - 1));
		return n;
	}
}
