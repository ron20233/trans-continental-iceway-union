package info.tciu.mapoverlay.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class Fixtures {
	static String text(String name) {
		try (InputStream in = Fixtures.class.getResourceAsStream("/" + name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	static Network network() {
		return NetworkParser.parse(text("stations.json"), text("lines.json"));
	}
}
