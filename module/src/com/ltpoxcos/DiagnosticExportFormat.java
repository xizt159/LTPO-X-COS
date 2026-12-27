package com.ltpoxcos;

/** Presentation-only formatting; retain every original diagnostic character. */
final class DiagnosticExportFormat {
  private static final java.util.regex.Pattern FIELD =
      java.util.regex.Pattern.compile("\\s*[A-Za-z0-9_.-]+\\s*[:=]");
  static String format(String raw) {
    StringBuilder out = new StringBuilder();
    int depth = 0;
    for (int i = 0; i < raw.length(); i++) {
      char c = raw.charAt(i);
      if (c == '}') depth = Math.max(0, depth - 1);
      out.append(c);
      if (c == '{') { depth++; newline(out, depth); }
      else if ((c == ',' || c == ';') && i + 1 < raw.length()
          && FIELD.matcher(raw).region(i + 1, raw.length()).lookingAt()) newline(out, depth);
    }
    return out.toString();
  }
  private static void newline(StringBuilder out, int depth) {
    out.append('\n');
    for (int j = 0; j < depth; j++) out.append("  ");
  }
}
