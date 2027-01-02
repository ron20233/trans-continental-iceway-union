package info.tciu.mapoverlay.core;

/** Speed in blocks per second, penalties in seconds. {@code fewer} searches for fewer transfers. */
public record RouteOptions(double speed, double transfer, double crossing, boolean fewer) {
	public static final RouteOptions DEFAULT = new RouteOptions(72, 20, 10, false);
	static final double FEWER_PENALTY = 240;

	public RouteOptions withFewer(boolean fewer) {
		return new RouteOptions(speed, transfer, crossing, fewer);
	}
}
