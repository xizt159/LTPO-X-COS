package com.ltpoxcos;

/** Presentation-only formatting of stored diagnostic snapshots. */
final class DiagnosticExportFormat {
  private static final java.util.regex.Pattern FIELD =
      java.util.regex.Pattern.compile("\\s*[A-Za-z0-9_.-]+\\s*[:=]");
  static String format(String raw) {
    StringBuilder out = new StringBuilder();
    int depth = 0, parens = 0;
    for (int i = 0; i < raw.length(); i++) {
      char c = raw.charAt(i);
      if (c == '(') parens++;
      if (c == ')' && parens > 0) parens--;
      if (parens == 0 && c == '}') {
        depth = Math.max(0, depth - 1);
        newline(out, depth);
      }
      out.append(c);
      if (parens == 0 && c == '{') {
        depth++; newline(out, depth);
        while (i + 1 < raw.length() && raw.charAt(i + 1) == ' ') i++;
      } else if (parens == 0 && (c == ',' || c == ';') && i + 1 < raw.length()
          && FIELD.matcher(raw).region(i + 1, raw.length()).lookingAt()) {
        if (depth == 0 && i > 0 && raw.charAt(i - 1) == '}') out.append('\n');
        newline(out, depth);
        while (i + 1 < raw.length() && raw.charAt(i + 1) == ' ') i++;
      } else if (parens == 0 && c == '}' && i + 1 < raw.length()
          && Character.isLetter(raw.charAt(i + 1))) {
        out.append('\n'); newline(out, depth);
      }
    }
    return out.toString();
  }
  private static void newline(StringBuilder out, int depth) {
    out.append('\n');
    for (int j = 0; j < depth; j++) out.append("  ");
  }
}
