package info.tciu.mapoverlay.core;

import java.util.List;

public record Line(String id, String name, int rgb, List<Point> points) {
}
