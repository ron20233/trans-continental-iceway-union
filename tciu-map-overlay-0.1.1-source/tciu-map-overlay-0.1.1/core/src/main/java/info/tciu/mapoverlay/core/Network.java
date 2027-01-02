package info.tciu.mapoverlay.core;

import java.util.List;
import java.util.Map;

/** The parsed network. Maps keep the order of the data files. */
public record Network(Map<String, Station> stations, Map<String, Line> lines, List<Symbol> symbols, List<String> problems) {
}
