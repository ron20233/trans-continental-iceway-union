package info.tciu.mapoverlay.core;

import java.util.List;

/** @param seconds travel time including transfers, without the "fewer transfers" search penalty */
public record Route(List<Leg> legs, double seconds, double blocks) {
	/** One ride on one line. {@code stops} are node ids: stations or intersections. */
	public record Leg(String line, List<String> stops, List<Point> path, double blocks) {
		public String end() {
			return stops.get(stops.size() - 1);
		}
	}

	public int transfers() {
		return legs.size() - 1;
	}
}
