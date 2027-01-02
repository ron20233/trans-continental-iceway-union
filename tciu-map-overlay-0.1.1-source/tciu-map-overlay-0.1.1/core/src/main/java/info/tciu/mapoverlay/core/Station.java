package info.tciu.mapoverlay.core;

import java.util.List;

/** @param drawn where the map draws the stop; @param real its true Nether coordinates */
public record Station(String id, String name, Point drawn, Point real, List<String> lines, boolean transfer, boolean town) {
}
