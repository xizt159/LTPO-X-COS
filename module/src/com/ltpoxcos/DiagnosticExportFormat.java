package com.ltpoxcos;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Presentation-only formatter for the legacy diagnostic field stream. */
final class DiagnosticExportFormat {
  private static final java.util.regex.Pattern FIELD =
      java.util.regex.Pattern.compile("\\s*[A-Za-z0-9_.-]+\\s*[:={]");
  private static final DateTimeFormatter UTC = new DateTimeFormatterBuilder()
      .appendInstant(0).toFormatter();
  private static final String[] BUILD_KEYS = {
      "version", "versionCode", "buildCommit", "buildTime", "sourceHash"
  };

  static String timestamp(long millis) {
    return UTC.format(Instant.ofEpochMilli(millis));
  }

  static String timestamp(String millis) {
    try {
      return timestamp(Long.parseLong(millis));
    } catch (NumberFormatException error) {
      return MonitoringTexts.UNKNOWN_TIME;
    }
  }

  /** Only the leading generated metadata fields are moved. PID and runtime fields stay local. */
  static final class BuildFields {
    final Map<String, String> values = new LinkedHashMap<>();
    final String payload;

    BuildFields(String raw) {
      int start = 0;
      while (start < raw.length()) {
        int end = raw.indexOf(',', start);
        if (end < 0) end = raw.length();
        String entry = raw.substring(start, end);
        int equals = entry.indexOf('=');
        if (equals <= 0) break;
        String key = entry.substring(0, equals);
        boolean known = "buildMetadata".equals(key);
        for (String buildKey : BUILD_KEYS) known |= buildKey.equals(key);
        if (!known || values.containsKey(key)) break;
        String value = entry.substring(equals + 1);
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) break;
        if ("buildTime".equals(key)) {
          try {
            value = UTC.format(Instant.parse(value));
          } catch (DateTimeParseException ignored) {
            // Preserve a legacy or malformed value rather than inventing a time.
          }
        }
        values.put(key, value);
        start = end == raw.length() ? end : end + 1;
      }
      payload = raw.substring(start);
    }

    boolean matches(BuildFields other) {
      for (String key : BUILD_KEYS) {
        String value = values.get(key);
        if (value == null || value.isEmpty() || "unavailable".equals(value)
            || !value.equals(other.values.get(key))) return false;
      }
      return !values.containsKey("buildMetadata") && values.equals(other.values);
    }

    String lines() {
      if (values.isEmpty()) return "  " + MonitoringTexts.BUILD_UNAVAILABLE;
      StringBuilder out = new StringBuilder();
      for (Map.Entry<String, String> field : values.entrySet()) {
        if (out.length() > 0) out.append('\n');
        out.append("  ").append(field.getKey()).append('=').append(field.getValue());
      }
      return out.toString();
    }
  }

  static String format(String raw) {
    StringBuilder out = new StringBuilder();
    int depth = 0, parens = 0;
    for (int i = 0; i < raw.length(); i++) {
      char c = raw.charAt(i);
      if (c == '(') parens++;
      if (c == ')' && parens > 0) parens--;
      if (parens == 0 && c == '}') {
        depth = Math.max(0, depth - 1);
        newline(out, depth, false);
        out.append(c);
        if (i + 1 < raw.length() && FIELD.matcher(raw).region(i + 1, raw.length()).lookingAt())
          newline(out, depth, true);
      } else if (parens == 0 && (c == ',' || c == ';') && i + 1 < raw.length()
          && FIELD.matcher(raw).region(i + 1, raw.length()).lookingAt()) {
        boolean group = i > 0 && raw.charAt(i - 1) == '}';
        int next = i + 1;
        while (next < raw.length() && Character.isWhitespace(raw.charAt(next))) next++;
        int brace = raw.indexOf('{', next);
        if (brace >= next && raw.substring(next, brace).matches("[A-Za-z0-9_.-]+\\s*=?\\s*")) group = true;
        newline(out, depth, group);
        i = next - 1;
      } else {
        out.append(c);
        if (parens == 0 && c == '{') {
          depth++;
          newline(out, depth, false);
          while (i + 1 < raw.length() && Character.isWhitespace(raw.charAt(i + 1))) i++;
        }
      }
    }
    return out.toString().trim();
  }
  /** Format known report headers; never parse or rewrite individual timed events. */
  static String formatAodReport(String raw) {
    StringBuilder out = new StringBuilder();
    String[] lines = raw.split("\n", -1);
    boolean previousObject = false;
    for (int i = 0; i < lines.length; i++) {
      String line = lines[i];
      if (i > 0) {
        out.append('\n');
        boolean heading = line.equals("followup (same relative ms):")
            || line.equals("transitionTrace (same relative ms):");
        // Preserve existing blank lines; add one only when a block needs separation.
        if (!line.isEmpty() && (previousObject || heading)
            && out.length() > 1 && out.charAt(out.length() - 2) != '\n') {
          out.append('\n');
        }
      }
      String formatted = line;
      boolean structured = false;
      if (line.startsWith("aodDiagnostics=") || line.startsWith("exactHooks=")) {
        int featureStart = line.indexOf(",features=");
        if (featureStart < 0) {
          formatted = format(line);
        } else {
          String header = format(line.substring(0, featureStart));
          String features = line.substring(featureStart + ",features=".length());
          if (features.matches("[A-Za-z0-9_.-]+=[^,]*(,[A-Za-z0-9_.-]+=[^,]*)*")) {
            formatted = header + "\n\nfeatures={\n  "
                + features.replace(",", "\n  ") + "\n}";
          } else {
            formatted = header + "\nfeatures=" + features;
          }
        }
        structured = true;
      } else if (line.startsWith("aodTrace=")) {
        // Reuse the system_server formatter for this known comma-separated counter block.
        formatted = format(line);
        structured = true;
      } else if (line.matches("capture=[^\\s]+( +[A-Za-z0-9_.-]+=[^\\s]+)*")) {
        // A capture is a space-separated configuration snapshot, not an event.
        // Leave unrecognized or truncated free-text variants untouched.
        formatted = line.replaceAll(" +(?=[A-Za-z0-9_.-]+=)", "\n");
      }
      out.append(formatted);
      previousObject = structured && formatted.endsWith("\n}");
    }
    return out.toString();
  }

  private static void newline(StringBuilder out, int depth, boolean blank) {
    while (out.length() > 0 && Character.isWhitespace(out.charAt(out.length()-1))) out.setLength(out.length()-1);
    out.append(blank ? "\n\n" : "\n");
    for (int j = 0; j < depth; j++) out.append("  ");
  }
}
