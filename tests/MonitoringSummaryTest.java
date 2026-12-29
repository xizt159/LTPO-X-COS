package com.ltpoxcos;

public final class MonitoringSummaryTest {
  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }

  public static void main(String[] args) {
    String raw = "version=1.1.0,buildCommit=123456789abc,processId=101,policyRecompute={runs=99;changed=1},"
        + "ready=true,voteHook=true,sceneHook=false,focusHook=true,rateMap=ready:highRateId=7,"
        + "rateStatus{requestedDefaultMax=165;effectiveAppRate=120;systemPolicyCap=none;capReason=surface: lock=90;"
        + "resolvedPhysicalMax=119.999;resolvedRenderMax=60;animationRate=90;animationVotes=launcher:none;"
        + "adaptivePicker=not observed;imeBounds=old;configStatus=loads:5;panelRate=unverified}";
    String aod = "aodDiagnostics=4,exactHooks=8/9,failures=1,lastFailure=example:NoSuchMethodException,"
        + "features=brightness-terminal=bound:int+named-float,tap-callback=bound:3/3";
    check(MonitoringSummary.hasRateStatus(raw), "rate available");
    String rates = MonitoringSummary.rateStatus(raw);
    check(rates.contains("Default max: 165 Hz") && rates.contains("App policy: 120 Hz"), "rate labels");
    check(rates.contains("Policy cap: None") && rates.contains("Cap source: surface: lock=90"), "cap distinction");
    check(rates.contains("Resolved max (physical / render): 120 Hz / 60 Hz"), "format rates");
    check(rates.contains("Panel rate: Unverified"), "panel measurement caveat");
    check(!rates.contains("adaptivePicker") && !rates.contains("imeBounds") && !rates.contains("animationVotes"), "compact rate view");
    check(!MonitoringSummary.hasRateStatus("") && MonitoringSummary.rateStatus("").equals("No rate status reported yet."), "missing report");
    check(!MonitoringSummary.hasRateStatus("rateStatus{requestedDefaultMax=90"), "truncated report");
    check(!MonitoringSummary.hasRateStatus("rateStatus{otherrequestedDefaultMax=90}"), "exact field names");
    check(MonitoringSummary.rateStatus("rateStatus{requestedDefaultMax=90}").contains("App policy: Unknown"), "partial report");
    String server = MonitoringSummary.systemServer(raw);
    check(server.contains("Version: 1.1.0 (12345678)") && server.contains("Policy: Ready"), "build and readiness");
    check(server.contains("Bound / Missing / Bound") && server.contains("loads:5"), "hook health");
    check(!server.contains("policyRecompute") && !server.contains("123456789abc"), "compact server view");
    String hooks = MonitoringSummary.aodHooks(aod);
    check(hooks.contains("Exact hooks: 8/9") && hooks.contains("Failures: 1") && hooks.contains("NoSuchMethodException"), "failure visible");
    check(hooks.contains("brightness-terminal: bound:int+named-float") && hooks.contains("tap-callback: bound:3/3"), "feature bindings");
    String[] sources = {"system_server", "systemui", "aod"};
    String[] full = {"Last reported: unknown\n" + raw, "Last reported: unknown\n" + aod, "No status reported yet."};
    String export = MonitoringSummary.exportSnapshots(sources, full);
    check(export.equals("\n[system_server]\n" + DiagnosticExportFormat.format(full[0]) + "\n\n[systemui]\n" + full[1] + "\n\n[aod]\n" + full[2] + "\n"), "original export format");
    check(export.contains("123456789abc") && export.contains("policyRecompute") && export.contains("adaptivePicker") && export.contains(aod), "full forensic details");
    System.out.println("PASS compact Monitoring summaries and unchanged complete diagnostic export");
  }
}
