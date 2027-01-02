package info.tciu.mapoverlay.core;

/** A position in Nether blocks, the unit used by all network data. */
public record Point(double x, double z) {
	public double dist(Point o) {
		return Math.hypot(x - o.x, z - o.z);
	}
}
