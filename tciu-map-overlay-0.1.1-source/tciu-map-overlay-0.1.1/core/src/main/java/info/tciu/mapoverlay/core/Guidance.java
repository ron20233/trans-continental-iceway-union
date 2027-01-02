package info.tciu.mapoverlay.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Follows a rider along a route. Call {@link #tick} regularly with the rider's own position. */
public final class Guidance {
	static final double OFF_ROUTE = 100, OFF_ROUTE_SECONDS = 3, OFF_NETWORK = 250, ARRIVAL = 40, BOARDED = 60;
	static final double SOON_SECONDS = 10, NOW_SECONDS = 3, MIN_SPEED = 5;

	public enum State { BOARDING, RIDING, OFF_NETWORK, ARRIVED }

	public enum Alert { NONE, SOON, NOW }

	/**
	 * @param nextLine line to change to, or null if the target is the destination
	 * @param heading  compass direction (N, E, S, W) to take on the next line, or null
	 * @param target   node id the distance refers to
	 */
	public record View(State state, String line, String nextLine, String heading, String target, double distance,
			double secondsLeft, Alert alert, boolean rerouted) {
	}

	private record Hit(double distance, double progress) {
	}

	private final Graph graph;
	private final String dest;
	private final RouteOptions options;
	private final StationSearch search;
	private Route route;
	private List<Point> path;
	private double[] at;
	private double[] legEnd;
	private State state = State.BOARDING;
	private double progress;
	private double offFor;
	private double speed;
	private Point last;
	private int soonLeg = -1, nowLeg = -1;

	public Guidance(Graph graph, Route route, String dest, RouteOptions options) {
		this.graph = graph;
		this.dest = dest;
		this.options = options;
		this.search = new StationSearch(graph.network());
		use(route);
	}

	public Route route() {
		return route;
	}

	private void use(Route r) {
		route = r;
		path = new ArrayList<>();
		legEnd = new double[r.legs().size()];
		double total = 0;
		for (int i = 0; i < legEnd.length; i++) {
			path.addAll(r.legs().get(i).path());
			total += r.legs().get(i).blocks();
			legEnd[i] = total;
		}
		at = new double[path.size()];
		for (int i = 1; i < at.length; i++) at[i] = at[i - 1] + path.get(i).dist(path.get(i - 1));
		// Legs can join with a small gap at an intersection; measure leg ends on the joined path.
		int k = -1;
		for (int i = 0; i < legEnd.length; i++) legEnd[i] = at[k += r.legs().get(i).path().size()];
		progress = 0;
		offFor = 0;
		soonLeg = nowLeg = -1;
	}

	/** @param seconds time since the previous call */
	public View tick(Point pos, double seconds) {
		if (state == State.ARRIVED) return view(pos, Alert.NONE, false);
		if (last != null && seconds > 0) {
			double v = pos.dist(last) / seconds;
			// Ignore teleports; smooth the rest so one lag spike does not trigger a warning.
			if (v < 200) speed += (v - speed) * Math.min(1, seconds * 3);
		}
		last = pos;

		boolean rerouted = false;
		Hit hit = closest(pos, progress - 150, progress + 300 + speed * Math.max(0, seconds) * 3);
		if (hit == null || hit.distance > OFF_ROUTE) {
			Hit any = closest(pos, 0, Double.POSITIVE_INFINITY);
			if (hit == null || any.distance <= OFF_ROUTE) hit = any;
		}

		if (state == State.BOARDING) {
			if (hit.distance > BOARDED) return view(pos, Alert.NONE, false);
			state = State.RIDING;
		}
		if (hit.distance <= OFF_ROUTE) {
			progress = hit.progress;
			offFor = 0;
			state = State.RIDING;
		} else {
			offFor += Math.max(0, seconds);
			Graph.Snap snap = graph.snap(pos);
			if (snap.distance() > OFF_NETWORK) {
				state = State.OFF_NETWORK;
			} else {
				state = State.RIDING;
				// Only worth rerouting if some line is clearly closer than the current route.
				if (offFor >= OFF_ROUTE_SECONDS && snap.distance() + 50 < hit.distance) {
					Optional<Route> r = graph.routeFrom(pos, dest, options);
					if (r.isPresent()) {
						use(r.get());
						rerouted = true;
					}
					offFor = 0;
				}
			}
		}

		Point end = graph.nodePos(dest);
		if (pos.dist(end) <= ARRIVAL || state == State.RIDING && offFor == 0 && at[at.length - 1] - progress <= 5) {
			state = State.ARRIVED;
			return view(pos, Alert.NONE, rerouted);
		}

		Alert alert = Alert.NONE;
		int leg = leg();
		if (state == State.RIDING && offFor == 0 && leg < legEnd.length - 1 && speed > MIN_SPEED) {
			double eta = (legEnd[leg] - progress) / speed;
			if (eta <= NOW_SECONDS && nowLeg != leg) {
				nowLeg = soonLeg = leg;
				alert = Alert.NOW;
			} else if (eta <= SOON_SECONDS && soonLeg != leg) {
				soonLeg = leg;
				alert = Alert.SOON;
			}
		}
		return view(pos, alert, rerouted);
	}

	/** The current leg. A leg counts as finished a few blocks early, as riders cut the corner. */
	private int leg() {
		int i = 0;
		while (i < legEnd.length - 1 && progress >= legEnd[i] - 3) i++;
		return i;
	}

	private View view(Point pos, Alert alert, boolean rerouted) {
		if (state == State.ARRIVED) return new View(state, route.legs().get(legEnd.length - 1).line(), null, null, dest, 0, 0, alert, rerouted);
		if (state == State.BOARDING) {
			String start = route.legs().get(0).stops().get(0);
			return new View(state, route.legs().get(0).line(), null, heading(0), start, pos.dist(graph.nodePos(start)), route.seconds(), alert, rerouted);
		}
		if (state == State.OFF_NETWORK) {
			Station s = search.nearest(pos);
			return new View(state, null, null, null, s.id(), pos.dist(s.real()), 0, alert, rerouted);
		}
		int i = leg();
		double left = (at[at.length - 1] - progress) / options.speed();
		for (int k = i + 1; k < legEnd.length; k++) left += graph.penalty(route.legs().get(k).stops().get(0), options);
		boolean more = i < legEnd.length - 1;
		return new View(state, route.legs().get(i).line(), more ? route.legs().get(i + 1).line() : null, more ? heading(i + 1) : null,
				route.legs().get(i).end(), Math.max(0, legEnd[i] - progress), left, alert, rerouted);
	}

	private String heading(int leg) {
		List<Point> p = route.legs().get(leg).path();
		if (p.size() < 2) return null;
		double dx = p.get(1).x() - p.get(0).x(), dz = p.get(1).z() - p.get(0).z();
		return Math.abs(dx) > Math.abs(dz) ? dx > 0 ? "E" : "W" : dz > 0 ? "S" : "N";
	}

	/** Closest place on the route between two progress values, or null if there is none. */
	private Hit closest(Point p, double from, double to) {
		Hit best = null;
		for (int i = 1; i < path.size(); i++) {
			if (at[i] < from || at[i - 1] > to) continue;
			Point a = path.get(i - 1), b = path.get(i);
			double len = at[i] - at[i - 1];
			double t = len > 0 ? ((p.x() - a.x()) * (b.x() - a.x()) + (p.z() - a.z()) * (b.z() - a.z())) / (len * len) : 0;
			double lo = len > 0 ? Math.max(0, (from - at[i - 1]) / len) : 0, hi = len > 0 ? Math.min(1, (to - at[i - 1]) / len) : 0;
			t = Math.max(lo, Math.min(hi, t));
			double d = p.dist(new Point(a.x() + t * (b.x() - a.x()), a.z() + t * (b.z() - a.z())));
			if (best == null || d < best.distance) best = new Hit(d, at[i - 1] + t * len);
		}
		return best;
	}
}
