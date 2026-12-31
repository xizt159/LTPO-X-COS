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
    return value == null || value.isEmpty() ? MonitoringTexts.UNKNOWN : value;
  }

  private static String rate(Map<String, String> fields, String key) {
    return DiagnosticRate.label(value(fields, key));
  }

  static String rateStatus(String status) {
    Map<String, String> fields = rates(status);
    if (!fields.containsKey("requestedDefaultMax")) return MonitoringTexts.NO_RATE_REPORT;
    return MonitoringTexts.DEFAULT_MAX_PREFIX + rate(fields, "requestedDefaultMax")
        + MonitoringTexts.APP_POLICY_LINE + rate(fields, "effectiveAppRate")
        + MonitoringTexts.POLICY_CAP_LINE + rate(fields, "systemPolicyCap")
        + MonitoringTexts.CAP_SOURCE_LINE + value(fields, "capReason")
        + MonitoringTexts.RESOLVED_MAX_LINE + rate(fields, "resolvedPhysicalMax")
        + " / " + rate(fields, "resolvedRenderMax")
        + MonitoringTexts.ANIMATION_LINE + rate(fields, "animationRate")
        + MonitoringTexts.PANEL_RATE_LINE + ("unverified".equals(value(fields, "panelRate"))
            ? MonitoringTexts.UNVERIFIED : value(fields, "panelRate"));
  }

  static String systemServer(String status) {
    Map<String, String> fields = fields(DiagnosticExportFormat.format(status), "\n");
    if (!fields.containsKey("ready")) return DiagnosticExportFormat.format(status);
    String commit = value(fields, "buildCommit");
    if (commit.length() > 8) commit = commit.substring(0, 8);
    return MonitoringTexts.VERSION_PREFIX + value(fields, "version") + " (" + commit + MonitoringTexts.POLICY_LINE + ("true".equals(value(fields, "ready")) ? MonitoringTexts.READY
            : "false".equals(value(fields, "ready")) ? MonitoringTexts.NOT_READY : MonitoringTexts.UNKNOWN)
        + MonitoringTexts.HOOKS_LINE + hook(fields, "voteHook") + " / "
        + hook(fields, "sceneHook") + " / " + hook(fields, "focusHook")
        + MonitoringTexts.RATE_MAP_LINE + value(fields, "rateMap")
        + MonitoringTexts.CONFIG_LINE + value(rates(status), "configStatus");
  }

  private static String hook(Map<String, String> fields, String key) {
    String state = value(fields, key);
    return "true".equals(state) ? MonitoringTexts.BOUND : "false".equals(state) ? MonitoringTexts.MISSING : MonitoringTexts.UNKNOWN;
  }

  static String aodHooks(String status) {
    // All binding fields are comma-separated; the legacy features field is a list of name=value.
    Map<String, String> fields = fields(status, "[,\n]");
    if (!fields.containsKey("exactHooks")) return DiagnosticExportFormat.format(status);
    StringBuilder result = new StringBuilder(MonitoringTexts.EXACT_HOOKS_PREFIX).append(value(fields, "exactHooks"))
        .append(MonitoringTexts.FAILURES_LINE).append(value(fields, "failures"));
    String failure = value(fields, "lastFailure");
    if (!"none".equals(failure) && !MonitoringTexts.UNKNOWN.equals(failure))
      result.append(MonitoringTexts.LAST_FAILURE_LINE).append(failure);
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

  static String exportSnapshots(String[] sources, String[] fullReports, String[] reportedAt,
      String installedBuild) {
    return exportSnapshots(sources, fullReports, reportedAt, installedBuild, new String[0],
        new String[0]);
  }

  static String formatConfiguration(String[] keys, String[] values) {
    if (keys == null || values == null || keys.length == 0 || keys.length != values.length)
      return "  " + MonitoringTexts.CONFIGURATION_UNAVAILABLE;
    StringBuilder result = new StringBuilder();
    for (int i = 0; i < keys.length; i++) {
      if (keys[i] == null || values[i] == null)
        return "  " + MonitoringTexts.CONFIGURATION_UNAVAILABLE;
      if (result.length() > 0) result.append('\n');
      result.append("  ").append(keys[i]).append('=')
          .append(values[i].replace("\r", "\\r").replace("\n", "\\n"));
    }
    return result.toString();
  }

  static String exportSnapshots(String[] sources, String[] fullReports, String[] reportedAt,
      String installedBuild, String[] configKeys, String[] configValues) {
    DiagnosticExportFormat.BuildFields installed = new DiagnosticExportFormat.BuildFields(installedBuild);
    DiagnosticExportFormat.BuildFields loaded = new DiagnosticExportFormat.BuildFields("");
    StringBuilder snapshot = new StringBuilder();
    for (int i = 0; i < sources.length; i++) {
      String raw = fullReports[i] == null ? "" : fullReports[i];
      if ("system_server".equals(sources[i])) {
        loaded = new DiagnosticExportFormat.BuildFields(raw);
        raw = loaded.payload;
      }
      snapshot.append("\n[").append(sources[i]).append("]\n")
          .append(MonitoringTexts.LAST_REPORTED)
          .append(DiagnosticExportFormat.timestamp(reportedAt[i] == null ? "" : reportedAt[i]))
          .append("\n\n")
          .append(raw.isEmpty() ? MonitoringTexts.NO_REPORT
              : "system_server".equals(sources[i]) ? DiagnosticExportFormat.format(raw)
              : DiagnosticExportFormat.formatAodReport(raw))
          .append('\n');
    }
    String header = "\n" + MonitoringTexts.INSTALLED_BUILD + "\n" + installed.lines()
        + "\n\n" + MonitoringTexts.REPORTED_BUILD
        + (loaded.matches(installed) ? " " + MonitoringTexts.BUILD_MATCH
            : loaded.values.isEmpty() ? " " + MonitoringTexts.BUILD_UNAVAILABLE : "\n" + loaded.lines());
    String configuration = "\n\n" + MonitoringTexts.CONFIGURATION + "\n"
        + formatConfiguration(configKeys, configValues) + "\n";
    return header + configuration + snapshot;
  }
}
