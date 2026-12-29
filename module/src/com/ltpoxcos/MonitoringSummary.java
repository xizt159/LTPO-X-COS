package com.ltpoxcos;

import java.util.LinkedHashMap;
import java.util.Map;

/** UI-only summaries. Full diagnostic reports remain available through Export. */
final class MonitoringSummary {
  private MonitoringSummary() {}

  private static Map<String, String> fields(String raw, String separators) {
    Map<String, String> values = new LinkedHashMap<>();
    for (String part : raw.split(separators)) {
      int equal = part.indexOf('=');
      if (equal > 0) values.putIfAbsent(part.substring(0, equal).trim(), part.substring(equal + 1).trim());
    }
    return values;
  }

  private static Map<String, String> rates(String status) {
    int start = status.indexOf("rateStatus{");
    int end = start < 0 ? -1 : status.indexOf('}', start);
    if (start < 0 || end < 0) return new LinkedHashMap<>();
    return fields(status.substring(start + "rateStatus{".length(), end), "[;\n]");
  }

  static boolean hasRateStatus(String status) {
    return rates(status).containsKey("requestedDefaultMax");
  }

  private static String value(Map<String, String> fields, String key) {
    String value = fields.get(key);
    return value == null || value.isEmpty() ? "Unknown" : value;
  }

  private static String rate(Map<String, String> fields, String key) {
    return DiagnosticRate.label(value(fields, key));
  }

  static String rateStatus(String status) {
    Map<String, String> fields = rates(status);
    if (!fields.containsKey("requestedDefaultMax")) return "No rate status reported yet.";
    return "Default max: " + rate(fields, "requestedDefaultMax")
        + "\nApp policy: " + rate(fields, "effectiveAppRate")
        + "\nPolicy cap: " + rate(fields, "systemPolicyCap")
        + "\nCap source: " + value(fields, "capReason")
        + "\nResolved max (physical / render): " + rate(fields, "resolvedPhysicalMax")
        + " / " + rate(fields, "resolvedRenderMax")
        + "\nAnimation: " + rate(fields, "animationRate")
        + "\nPanel rate: " + ("unverified".equals(value(fields, "panelRate"))
            ? "Unverified" : value(fields, "panelRate"));
  }

  static String systemServer(String status) {
    Map<String, String> fields = fields(DiagnosticExportFormat.format(status), "\n");
    if (!fields.containsKey("ready")) return DiagnosticExportFormat.format(status);
    String commit = value(fields, "buildCommit");
    if (commit.length() > 8) commit = commit.substring(0, 8);
    return "Version: " + value(fields, "version") + " (" + commit + ")"
        + "\nPolicy: " + ("true".equals(value(fields, "ready")) ? "Ready"
            : "false".equals(value(fields, "ready")) ? "Not ready" : "Unknown")
        + "\nHooks (vote / scene / focus): " + hook(fields, "voteHook") + " / "
        + hook(fields, "sceneHook") + " / " + hook(fields, "focusHook")
        + "\nRate map: " + value(fields, "rateMap")
        + "\nConfiguration: " + value(rates(status), "configStatus");
  }

  private static String hook(Map<String, String> fields, String key) {
    String state = value(fields, key);
    return "true".equals(state) ? "Bound" : "false".equals(state) ? "Missing" : "Unknown";
  }

  static String aodHooks(String status) {
    // All binding fields are comma-separated; the legacy features field is a list of name=value.
    Map<String, String> fields = fields(status, "[,\n]");
    if (!fields.containsKey("exactHooks")) return DiagnosticExportFormat.format(status);
    StringBuilder result = new StringBuilder("Exact hooks: ").append(value(fields, "exactHooks"))
        .append("\nFailures: ").append(value(fields, "failures"));
    String failure = value(fields, "lastFailure");
    if (!"none".equals(failure) && !"Unknown".equals(failure))
      result.append("\nLast failure: ").append(failure);
    int featureStart = status.indexOf(",features=");
    if (featureStart >= 0) {
      String raw = status.substring(featureStart + ",features=".length());
      int newline = raw.indexOf('\n');
      if (newline >= 0) raw = raw.substring(0, newline);
      for (Map.Entry<String, String> entry : fields(raw, ",").entrySet())
        result.append('\n').append(entry.getKey()).append(": ").append(entry.getValue());
    }
    return result.toString();
  }

  static String exportSnapshots(String[] sources, String[] fullReports) {
    StringBuilder snapshot = new StringBuilder();
    for (int i = 0; i < sources.length; i++)
      snapshot.append("\n[").append(sources[i]).append("]\n")
          .append(i == 0 ? DiagnosticExportFormat.format(fullReports[i]) : fullReports[i])
          .append('\n');
    return snapshot.toString();
  }
}
