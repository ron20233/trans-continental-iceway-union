package info.tciu.mapoverlay.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NetworkParserTest {
	static final String LINES = "{\"lines\":[{\"id\":\"1\",\"color\":\"#ff0000\",\"points\":[[0,0],[100,0]]}]}";

	@Test
	void readsTheRealSiteData() {
		Network n = Fixtures.network();
		assertEquals(252, n.stations().size());
		assertEquals(23, n.lines().size());
		assertEquals(79, n.symbols().size());
		assertEquals(0xff0000, n.lines().get("1").rgb());
		assertEquals(new Point(-6488, -2795), n.stations().get("kaktovik").real());
		assertEquals(new Point(-6495, -2802), n.stations().get("kaktovik").drawn());
	}

	@Test
	void missingNetherFallsBackToPos() {
		Network n = NetworkParser.parse("{\"a\":{\"name\":\"A\",\"pos\":[1,2],\"lines\":[\"1\"]}}", LINES);
		assertEquals(new Point(1, 2), n.stations().get("a").real());
	}

	@Test
	void skipsBadEntriesAndKeepsTheRest() {
		Network n = NetworkParser.parse("{\"bad\":{\"name\":\"B\"},\"a\":{\"name\":\"A\",\"pos\":[1,2],\"lines\":[\"1\",\"zz\"]}}", LINES);
		assertEquals(1, n.stations().size());
		assertEquals(java.util.List.of("1"), n.stations().get("a").lines());
		assertEquals(2, n.problems().size());
	}

	@Test
	void unusableDataThrows() {
		assertThrows(IllegalArgumentException.class, () -> NetworkParser.parse("<html>404</html>", LINES));
		assertThrows(IllegalArgumentException.class, () -> NetworkParser.parse("{}", LINES));
		assertThrows(IllegalArgumentException.class, () -> NetworkParser.parse("{\"a\":{\"name\":\"A\",\"pos\":[1,2]}}", "{\"lines\":[]}"));
	}
}
