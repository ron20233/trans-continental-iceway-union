package info.tciu.mapoverlay.core;

import info.tciu.mapoverlay.core.Guidance.Alert;
import info.tciu.mapoverlay.core.Guidance.State;
import info.tciu.mapoverlay.core.Guidance.View;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GuidanceTest {
	static final Graph G = GraphTest.GRAPH;
	static final double DT = 0.05;

	static Guidance start(String a, String b) {
		return new Guidance(G, G.route(a, b, RouteOptions.DEFAULT).orElseThrow(), b, RouteOptions.DEFAULT);
	}

	/** Rides the route at 72 blocks/s, one game tick per step. */
	static List<View> ride(Guidance g, double offset) {
		List<View> out = new ArrayList<>();
		for (Route.Leg leg : g.route().legs()) {
			for (int i = 1; i < leg.path().size(); i++) {
				Point a = leg.path().get(i - 1), b = leg.path().get(i);
				double len = a.dist(b);
				for (double d = 0; d < len; d += 72 * DT) {
					out.add(g.tick(new Point(a.x() + (b.x() - a.x()) * d / len + offset, a.z() + (b.z() - a.z()) * d / len + offset), DT));
				}
			}
		}
		out.add(g.tick(G.nodePos(g.route().legs().get(g.route().legs().size() - 1).end()), DT));
		return out;
	}

	@Test
	void everyRideArrivesWithOneWarningPairPerTransfer() {
		String[] ids = G.network().stations().keySet().toArray(new String[0]);
		for (int i = 0; i < 60; i++) {
			String a = ids[(i * 37) % ids.length], b = ids[(i * 101 + 50) % ids.length];
			if (a.equals(b)) continue;
			Guidance g = start(a, b);
			Route r = g.route();
			List<View> v = ride(g, 12);   // real iceways are a few blocks off the drawn line
			String what = a + " > " + b;
			assertEquals(State.ARRIVED, v.get(v.size() - 1).state(), what);
			assertTrue(v.stream().noneMatch(View::rerouted), what);
			assertEquals(r.transfers(), v.stream().filter(x -> x.alert() == Alert.NOW).count(), what);
			assertTrue(v.stream().filter(x -> x.alert() == Alert.SOON).count() <= r.transfers(), what);
			for (View x : v) assertTrue(Double.isFinite(x.distance()) && x.distance() >= 0 && Double.isFinite(x.secondsLeft()), what);
		}
	}

	@Test
	void distanceCountsDownAndNamesTheTransfer() {
		Guidance g = start("kaktovik", "the-eye");
		assertEquals(State.RIDING, g.tick(new Point(-6495, -2802), DT).state());
		View v = g.tick(new Point(-6495, -2702), 1.4);
		assertEquals(167, v.distance(), 0.1);
		assertEquals("the-eye", v.target());
		assertNull(v.nextLine());
	}

	@Test
	void boardingShowsTheStartStation() {
		Guidance g = start("kaktovik", "the-eye");
		View v = g.tick(new Point(-6488, -3095), DT);
		assertEquals(State.BOARDING, v.state());
		assertEquals("kaktovik", v.target());
		assertEquals(300, v.distance(), 0.1);
	}

	@Test
	void reroutesOnceAfterThreeSecondsOffRoute() {
		Guidance g = start("yellowknife", "edmonton");
		Point on = new Point(-5137, -2000), other = new Point(-5512, -1800);   // the second is on Line 1
		g.tick(on, DT);
		int n = 0;
		for (int i = 0; i < 200; i++) if (g.tick(other, DT).rerouted()) {
			n++;
			assertTrue(i * DT >= 2.9);
		}
		assertEquals(1, n);
		assertEquals("1", g.tick(other, DT).line());
	}

	@Test
	void shortExcursionsDoNotReroute() {
		Guidance g = start("yellowknife", "edmonton");
		g.tick(new Point(-5137, -2000), DT);
		for (int i = 0; i < 40; i++) assertFalse(g.tick(new Point(-5512, -1800), DT).rerouted());
		for (int i = 0; i < 40; i++) assertFalse(g.tick(new Point(-5137, -1900), DT).rerouted());
		for (int i = 0; i < 40; i++) assertFalse(g.tick(new Point(-5512, -1800), DT).rerouted());
	}

	@Test
	void farFromEveryLineIsOffNetworkAndRecovers() {
		Guidance g = start("kaktovik", "the-eye");
		g.tick(new Point(-6495, -2790), DT);
		for (int i = 0; i < 200; i++) {
			View v = g.tick(new Point(-7200, -3400), DT);
			assertEquals(State.OFF_NETWORK, v.state());
			assertFalse(v.rerouted());
		}
		assertEquals(State.RIDING, g.tick(new Point(-6495, -2700), DT).state());
	}

	@Test
	void standingStillNeverAlerts() {
		Route r = G.route("kaktovik", "vinland-qu-bec", RouteOptions.DEFAULT).orElseThrow();
		assertTrue(r.transfers() > 0);
		Guidance g = new Guidance(G, r, "vinland-qu-bec", RouteOptions.DEFAULT);
		List<Point> p = r.legs().get(0).path();
		Point near = new Point(p.get(p.size() - 1).x() + 20, p.get(p.size() - 1).z());
		for (int i = 0; i < 100; i++) {
			View v = g.tick(near, i % 2 == 0 ? 0 : DT);
			assertEquals(Alert.NONE, v.alert());
			assertTrue(Double.isFinite(v.secondsLeft()));
		}
	}
}
