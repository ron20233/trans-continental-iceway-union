package info.tciu.mapoverlay.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StoreAndServerTest {
	static final String SMALL = "{\"a\":{\"name\":\"A\",\"pos\":[1,2],\"lines\":[\"1\"]}}";
	@TempDir
	Path dir;

	NetworkStore store(NetworkStore.Fetcher f) {
		return new NetworkStore(dir, f, () -> new String[] {Fixtures.text("stations.json"), Fixtures.text("lines.json")});
	}

	@Test
	void goodDataIsSavedForOfflineUse() throws Exception {
		NetworkStore s = store(u -> u.endsWith("stations.json") ? SMALL : NetworkParserTest.LINES);
		assertEquals(NetworkStore.Source.BUNDLED, s.loadLocal().source());
		assertEquals(1, s.refresh().network().stations().size());
		assertEquals(NetworkStore.Source.CACHE, s.loadLocal().source());
		assertEquals(1, s.loadLocal().network().stations().size());
	}

	@Test
	void badDownloadKeepsTheSavedCopy() throws Exception {
		store(u -> u.endsWith("stations.json") ? SMALL : NetworkParserTest.LINES).refresh();
		assertThrows(Exception.class, () -> store(u -> "<html>").refresh());
		assertThrows(Exception.class, () -> store(u -> { throw new java.io.IOException("offline"); }).refresh());
		assertEquals(1, store(u -> "").loadLocal().network().stations().size());
	}

	@Test
	void corruptSavedCopyFallsBackToTheJar() throws Exception {
		Files.writeString(dir.resolve("network.txt"), "{oops");
		assertEquals(NetworkStore.Source.BUNDLED, store(u -> "").loadLocal().source());
	}

	@Test
	void recognisesOnlyEarthMc() {
		for (String ok : new String[] {"earthmc.net", "play.earthmc.net:25565", "EARTHMC.NET", "earthmc.net.", " play.EarthMC.net "}) assertTrue(EarthMc.matches(ok), ok);
		for (String no : new String[] {"notearthmc.net", "earthmc.net.evil.com", "localhost", "", null}) assertFalse(EarthMc.matches(no), no);
	}
}
