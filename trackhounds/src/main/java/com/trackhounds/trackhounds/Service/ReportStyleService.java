package com.trackhounds.trackhounds.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.trackhounds.trackhounds.Config.TrackhoundsProperties;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;

/**
 * How the printed sheets look: the size of the type and the colours of the
 * headings (the sheet's own colour, and one each for the Hunting, Trailing,
 * Speed and drive and Endurance headings). One JSON file,
 * {@code <data>/report-style.json}. Like a saved report layout it belongs to
 * the club and not to a hunt, so it lives beside the database: it survives
 * "New hunt" and opening a past hunt, and it is part of the one-folder backup.
 * <p>
 * Without the file, or for a value in it that cannot be read, the sheets have
 * their usual look ({@link #defaults()}).
 */
@Service
public class ReportStyleService {

  private static final Logger LOG = LoggerFactory.getLogger(ReportStyleService.class);
  static final String FILE = "report-style.json";

  /** The sizes the type of a sheet can be set in. */
  public static final List<String> TEXT_SIZES = List.of("SMALLER", "STANDARD", "LARGER");
  /** The colours of a sheet, each a key of the style. */
  public static final List<String> COLORS = List.of("sheetColor", "huntingColor", "trailingColor", "speedAndDriveColor", "enduranceColor");

  private static final String TEXT_SIZE = "textSize";
  private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

  private final TrackhoundsProperties properties;
  private final ObjectMapper mapper;

  public ReportStyleService(TrackhoundsProperties properties, ObjectMapper mapper) {
    this.properties = properties;
    this.mapper = mapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
  }

  /** The usual look: the page keeps the same values for the first paint (lib/reportStyle.js). */
  public static Map<String, Object> defaults() {
    Map<String, Object> style = new LinkedHashMap<>();
    style.put(TEXT_SIZE, "STANDARD");
    style.put("sheetColor", "#1f4d3a");
    style.put("huntingColor", "#2e6b4f");
    style.put("trailingColor", "#8a5a12");
    style.put("speedAndDriveColor", "#1f4e79");
    style.put("enduranceColor", "#8e2e2e");
    return style;
  }

  Path file() {
    Path dataDir = properties.getDataDir();
    return (dataDir == null ? Path.of(".").toAbsolutePath() : dataDir).resolve(FILE);
  }

  /** The look the sheets have now: what was saved, and the usual value for everything else. */
  public Map<String, Object> get() {
    Map<String, Object> style = defaults();
    Path file = file();
    if (!Files.isRegularFile(file)) {
      return style;
    }
    try {
      Map<String, Object> stored = mapper.readValue(Files.readString(file), new TypeReference<LinkedHashMap<String, Object>>() {
      });
      String size = textSize(stored.get(TEXT_SIZE));
      if (size != null) {
        style.put(TEXT_SIZE, size);
      }
      for (String key : COLORS) {
        String color = color(stored.get(key));
        if (color != null) {
          style.put(key, color);
        }
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("The report style in {} could not be read; the sheets keep their usual look", file, e);
    }
    return style;
  }

  /**
   * Save the look of the sheets. A value that is left out keeps what it was;
   * a value that is not a text size or a colour is refused, and nothing is
   * saved.
   *
   * @param submitted {@code textSize} (SMALLER, STANDARD or LARGER) and the colours as "#rrggbb"
   * @return the look as saved
   */
  public Map<String, Object> save(Map<String, Object> submitted) throws IOException {
    Map<String, Object> style = get();
    Map<String, String> errors = new LinkedHashMap<>();
    if (submitted != null && submitted.containsKey(TEXT_SIZE)) {
      String size = textSize(submitted.get(TEXT_SIZE));
      if (size == null) {
        errors.put(TEXT_SIZE, "The text size is smaller, standard or larger.");
      } else {
        style.put(TEXT_SIZE, size);
      }
    }
    for (String key : COLORS) {
      if (submitted == null || !submitted.containsKey(key)) {
        continue;
      }
      String color = color(submitted.get(key));
      if (color == null) {
        errors.put(key, "A colour is written as # and six digits or letters a to f, for example #1f4d3a.");
      } else {
        style.put(key, color);
      }
    }
    if (!errors.isEmpty()) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "The report options cannot be saved yet.", errors);
    }
    Path file = file();
    Files.createDirectories(file.getParent());
    Files.writeString(file, mapper.writeValueAsString(style));
    LOG.info("Report style saved: {}", style);
    return style;
  }

  private static String textSize(Object value) {
    if (!(value instanceof String text)) {
      return null;
    }
    String size = text.trim().toUpperCase(Locale.ROOT);
    return TEXT_SIZES.contains(size) ? size : null;
  }

  /** "#1F4D3A" as "#1f4d3a"; null for anything that is not a colour. */
  private static String color(Object value) {
    if (!(value instanceof String text)) {
      return null;
    }
    String color = text.trim();
    return COLOR.matcher(color).matches() ? color.toLowerCase(Locale.ROOT) : null;
  }
}
