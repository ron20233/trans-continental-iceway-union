package info.tciu.mapoverlay.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GraphTest {
	static final Graph GRAPH = new Graph(Fixtures.network());

	@Test
	void everyRouteMatchesTheWebsite() {
		int n = 0;
		for (JsonElement el : JsonParser.parseString(Fixtures.text("routes.json")).getAsJsonObject().getAsJsonArray("routes")) {
			JsonObject o = el.getAsJsonObject();
			String a = o.get("a").getAsString(), b = o.get("b").getAsString(), what = a + " > " + b + " fewer=" + o.get("fewer");
			Route r = GRAPH.route(a, b, RouteOptions.DEFAULT.withFewer(o.get("fewer").getAsBoolean())).orElseThrow(() -> new AssertionError(what));
			List<String> lines = new ArrayList<>();
			o.getAsJsonArray("lines").forEach(l -> lines.add(l.getAsString()));
			assertEquals(o.get("sec").getAsDouble(), r.seconds(), 0.01, what);
			assertEquals(o.get("blocks").getAsDouble(), r.blocks(), 0.01, what);
			assertEquals(lines, r.legs().stream().map(Route.Leg::line).toList(), what);
			for (int i = 0; i < lines.size(); i++) {
				List<String> stops = new ArrayList<>();
				o.getAsJsonArray("stops").get(i).getAsJsonArray().forEach(s -> stops.add(s.getAsString()));
				assertEquals(stops, r.legs().get(i).stops().stream().map(GRAPH::nodeName).toList(), what);
				assertEquals(r.legs().get(i).blocks(), Graph.length(r.legs().get(i).path()), 0.01, what);
			}
			n++;
		}
		assertTrue(n > 700);
	}

	@Test
	void sameStopUnknownStopAndNoConnectionGiveNoRoute() {
		assertTrue(GRAPH.route("kaktovik", "kaktovik", RouteOptions.DEFAULT).isEmpty());
		assertTrue(GRAPH.route("kaktovik", "nope", RouteOptions.DEFAULT).isEmpty());
		Graph split = new Graph(NetworkParser.parse(
				"{\"a\":{\"name\":\"A\",\"pos\":[0,0],\"lines\":[\"1\"]},\"b\":{\"name\":\"B\",\"pos\":[9,0],\"lines\":[\"1\"]},"
						+ "\"c\":{\"name\":\"C\",\"pos\":[0,50],\"lines\":[\"2\"]},\"d\":{\"name\":\"D\",\"pos\":[9,50],\"lines\":[\"2\"]},"
						+ "\"lost\":{\"name\":\"L\",\"pos\":[5,5]}}",
				"{\"lines\":[{\"id\":\"1\",\"color\":\"#000000\",\"points\":[[0,0],[9,0]]},{\"id\":\"2\",\"color\":\"#000000\",\"points\":[[0,50],[9,50]]}]}"));
		assertTrue(split.route("a", "d", RouteOptions.DEFAULT).isEmpty());
		assertTrue(split.route("lost", "a", RouteOptions.DEFAULT).isEmpty());
		assertTrue(split.routeFrom(new Point(4, 0), "lost", RouteOptions.DEFAULT).isEmpty());
	}

	@Test
	void startingPartwayAlongALine() {
		// Kaktovik to The Eye is the first stretch of Line 1: 201 blocks south, then 66 east.
		Route r = GRAPH.routeFrom(new Point(-6490, -2702), "the-eye", RouteOptions.DEFAULT).orElseThrow();
		assertEquals(101 + 66, r.blocks(), 0.01);
		assertEquals(new Point(-6495, -2702), r.legs().get(0).path().get(0));
		Route full = GRAPH.route("kaktovik", "the-eye", RouteOptions.DEFAULT).orElseThrow();
		assertEquals(full.seconds(), GRAPH.routeFrom(new Point(-6495, -2802), "the-eye", RouteOptions.DEFAULT).orElseThrow().seconds(), 0.01);
	}

	@Test
	void searchIgnoresCaseAndAccentsAndPrefersPrefixes() {
		StationSearch s = new StationSearch(GRAPH.network());
		assertEquals("Quebec", s.find("quebec", 5).get(0).name());
		assertEquals("Quebec", s.find(" QUÉBEC", 5).get(0).name());
		assertEquals("Edmonton", s.find("edm", 5).get(0).name());
		assertTrue(s.find("winchester", 5).stream().anyMatch(x -> x.name().equals("London/Winchester")));
		assertTrue(s.find("  ", 5).isEmpty());
		assertTrue(s.find("zzzz", 5).isEmpty());
		assertEquals("Kaktovik", s.nearest(new Point(-6480, -2800)).name());
	}
}
