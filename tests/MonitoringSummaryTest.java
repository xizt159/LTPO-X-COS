package com.ltpoxcos;

public final class MonitoringSummaryTest {
  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }

  public static void main(String[] args) {
    String build = "version=1.1.0,versionCode=1001000,buildCommit=123456789abc,buildTime=2026-12-30T19:19:06+00:00,sourceHash=abcdef";
    String raw = build + ",processId=101,policyRecompute={runs=99;changed=1},"
        + "ready=true,voteHook=true,sceneHook=false,focusHook=true,rateMap=ready:highRateId=7,"
        + "videoPolicy={mode:Cinema,targetHz:0,snapshots:7,lastEvaluation:{sample:7,ageMs:500,mode:Cinema,ceilingHz:120,videoFps:24.0,uiFps:1.0,outcome:confirmed}},"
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
    String trace = "\naodTrace=1,events=2/240,counts={one=1, two=1}\ncapture=0/3 aod=true run=false:100\nfollowup (same relative ms):\n123ms hide-alarm [] fromAwake=0";
    String[] full = {raw, aod + trace, ""};
    String[] times = {"1798658463000", "1798658462000", ""};
    String export = MonitoringSummary.exportSnapshots(sources, full, times, build);
    int bodyStart = export.indexOf("[system_server]");
    String header = export.substring(0, bodyStart);
    String body = export.substring(bodyStart);
    check(header.contains("Installed APK build:\n  version=1.1.0\n  versionCode=1001000")
        && header.contains("buildCommit=123456789abc") && header.contains("buildTime=2026-12-30T19:19:06Z")
        && header.contains("sourceHash=abcdef") && header.contains("System server reported build: matches installed APK"), "build metadata in header");
    check(!header.contains("processId") && body.contains("processId=101")
        && !body.contains("buildCommit=") && !body.contains("sourceHash="), "process-local PID and no redundant build fields");
    check(body.contains("[system_server]\nLast reported: " + DiagnosticExportFormat.timestamp(times[0]) + "\n\nprocessId=101")
        && body.contains("[systemui]\nLast reported: " + DiagnosticExportFormat.timestamp(times[1]) + "\n\naodDiagnostics=4")
        && body.contains("[aod]\nLast reported: unknown\n\nNo status reported yet."), "uniform report timestamp and blank line");
    check(body.contains("policyRecompute") && body.contains("adaptivePicker") && body.contains("exactHooks=8/9\nfailures=1\nlastFailure=example:NoSuchMethodException") && body.contains("features={\n  brightness-terminal=bound:int+named-float\n  tap-callback=bound:3/3\n}") && body.contains("\n\naodTrace=1\nevents=2/240\n\ncounts={\n  one=1\n  two=1\n}\n\ncapture=0/3\naod=true\nrun=false:100\n\nfollowup (same relative ms):\n123ms hide-alarm [] fromAwake=0"), "full forensic details and consistent trace layout");
    check(body.contains("videoPolicy={\n  mode:Cinema\n  targetHz:0")
        && body.contains("lastEvaluation:{") && body.contains("ceilingHz:120")
        && body.contains("videoFps:24.0") && body.contains("outcome:confirmed"),
        "retained video evaluation reaches normal TXT export");
    check(!server.contains("lastEvaluation") && !rates.contains("lastEvaluation"),
        "compact Monitoring views remain unchanged");
    String config = MonitoringSummary.formatConfiguration(
        new String[] {"refresh", "rate", "hide_wallpaper"},
        new String[] {"true", "120", "false"});
    String configExport = MonitoringSummary.exportSnapshots(sources, full, times, build,
        new String[] {"refresh", "rate", "hide_wallpaper"},
        new String[] {"true", "120", "false"});
    check(config.equals("  refresh=true\n  rate=120\n  hide_wallpaper=false")
        && configExport.contains("System server reported build: matches installed APK\n\n"
            + "Saved configuration:\n  refresh=true\n  rate=120\n  hide_wallpaper=false\n\n[system_server]")
        && !configExport.contains("Captured on Refresh:")
        && !configExport.contains("app_profiles=") && !configExport.contains("apps="),
        "saved settings included while app/package lists stay excluded");
    check(MonitoringSummary.formatConfiguration(new String[] {"rate"}, new String[0])
        .equals("  Configuration unavailable."), "invalid config snapshot reported unavailable");
    check(MonitoringSummary.formatConfiguration(new String[] {"rate"}, new String[] {null})
        .equals("  Configuration unavailable."), "missing value must not produce a partial configuration");
    check(MonitoringSummary.formatConfiguration(new String[] {"preset"}, new String[] {"custom\n[system_server]"})
        .equals("  preset=custom\\n[system_server]"), "value cannot introduce a report heading");
    String stale = MonitoringSummary.exportSnapshots(sources, full, times, build.replace("sourceHash=abcdef", "sourceHash=123456"));
    check(stale.contains("sourceHash=123456") && stale.contains("System server reported build:\n  version=1.1.0")
        && stale.contains("sourceHash=abcdef") && !stale.contains("matches installed APK"), "stale system server snapshot distinguished");
    String missing = MonitoringSummary.exportSnapshots(sources, new String[]{"", aod, ""}, times, build);
    check(missing.contains("System server reported build: unavailable") && !missing.contains("matches installed APK"), "missing snapshot not mislabeled");
    String partial = MonitoringSummary.exportSnapshots(sources, new String[]{"version=1.0,processId=99,ready=true", aod, ""}, times, build);
    check(partial.contains("System server reported build:\n  version=1.0") && partial.contains("processId=99\nready=true"), "partial legacy metadata retained");
    check(DiagnosticExportFormat.timestamp(0L).equals("1970-01-01T00:00:00Z")
        && DiagnosticExportFormat.timestamp("invalid").equals("unknown"), "UTC timestamp and invalid fallback");
    String nativeAod = "aodDiagnostics=4,exactHooks=1/1,failures=0,lastFailure=none,supportFields=not-observed,features=not-started";
    check(DiagnosticExportFormat.formatAodReport(nativeAod).equals(
        "aodDiagnostics=4\nexactHooks=1/1\nfailures=0\nlastFailure=none\nsupportFields=not-observed\nfeatures=not-started"), "native AOD no features");
    check(DiagnosticExportFormat.formatAodReport("No status reported yet.").equals("No status reported yet."), "missing report");
    check(DiagnosticExportFormat.formatAodReport("aodDiagnostics=4,exactHooks=1/2,features=unrecognized,value").endsWith("features=unrecognized,value"), "unknown feature payload preserved");
    System.out.println("PASS compact Monitoring summaries and complete formatted diagnostic export");
  }
}
