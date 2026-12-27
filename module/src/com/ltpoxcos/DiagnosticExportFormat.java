package com.ltpoxcos;

/** Presentation-only formatter for the legacy diagnostic field stream. */
final class DiagnosticExportFormat {
  private static final java.util.regex.Pattern FIELD =
      java.util.regex.Pattern.compile("\\s*[A-Za-z0-9_.-]+\\s*[:={]");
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
  private static void newline(StringBuilder out, int depth, boolean blank) {
    while (out.length() > 0 && Character.isWhitespace(out.charAt(out.length()-1))) out.setLength(out.length()-1);
    out.append(blank ? "\n\n" : "\n");
    for (int j = 0; j < depth; j++) out.append("  ");
  }
}
