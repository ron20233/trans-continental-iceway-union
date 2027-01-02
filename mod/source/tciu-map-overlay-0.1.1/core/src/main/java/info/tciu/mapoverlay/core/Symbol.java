package info.tciu.mapoverlay.core;

/** A map symbol. Intersections ({@code merge == false}) also mark where riders can change lines. */
public record Symbol(boolean merge, Point pos, double angle, double w, double h) {
}
