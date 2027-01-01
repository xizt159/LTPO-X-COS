package com.ltpoxcos;

import java.util.*;
import java.util.regex.*;

/** Read-only SF evidence, matched to the foreground process. No titles retained. */
final class VideoFrameEvidence {
  private static final Pattern HEADER = Pattern.compile("(?m)^  Layer \\[(\\d+)\\] (.+)$");
  private static final Pattern FRAME = Pattern.compile("\\bframe=(\\d+)\\b"),
      PID = Pattern.compile("\\bownerPid=(\\d+)\\b");

  private static final Pattern UI_BUFFER = Pattern.compile("(?m)^\\s*visible reason= buffer=[0-9]+ frame=[0-9]+\\b");

  static final class Sample {
    final int video, ui;
    final long videoFrame, uiFrame;

    Sample(int v, int u, long vf, long uf) {
      video = v;
      ui = u;
      videoFrame = vf;
      uiFrame = uf;
    }
  }

  // Temporary diagnostics only. Counters describe the existing parser gates; no
  // layer names, frame numbers, PIDs or dump contents are retained or exported.
  static final class Inspection {
    int headers, ownerLayers, surfaceNames, uiNames, yuvNames, surfaceOwner,
        surfaceVisible, surfaceFrame, surfaceBlast, surfaceYuv, surfaceOpaque,
        surfaceBlend, videoAccepted, uiAccepted, activityUiNames, activityUiAccepted;
    String uiPath = "none";
    String result = "not-parsed";

    String status() {
      return "result:" + result + ",headers:" + headers + ",ownerLayers:" + ownerLayers
          + ",surfaceNames:" + surfaceNames + ",uiNames:" + uiNames + ",yuvNames:" + yuvNames
          + ",surfaceOwner:" + surfaceOwner + ",surfaceVisible:" + surfaceVisible
          + ",surfaceFrame:" + surfaceFrame + ",surfaceBlast:" + surfaceBlast
          + ",surfaceYuv:" + surfaceYuv + ",surfaceOpaque:" + surfaceOpaque
          + ",surfaceBlend:" + surfaceBlend + ",videoAccepted:" + videoAccepted
          + ",uiAccepted:" + uiAccepted + ",activityUiNames:" + activityUiNames
          + ",activityUiAccepted:" + activityUiAccepted + ",uiPath:" + uiPath;
    }
  }

  static Sample parse(String dump, String pkg, int pid) {
    return parse(dump, pkg, pid, new Inspection());
  }

  static Sample parse(String dump, String pkg, int pid, Inspection info) {
    if (dump == null || pkg == null || pkg.isEmpty() || pid <= 0 || dump.length() > 1_500_000) {
      info.result = "invalid-input";
      return null;
    }
    dump = dump.replace("\r", "");
    Set<String> yuv = new HashSet<>();
    for (String line : dump.split("\n"))
      if (line.contains("layer:")
          && line.contains("name:")
          && line.contains("SurfaceView[" + pkg + "/")
          && line.matches(".*format:.*(Y_CBCR|YUV|YCrCb|YCbCr|NV12|NV21).*")) {
        String name = line.substring(line.indexOf("name:") + 5).trim();
        int end = name.indexOf(']');
        if (end > 0) yuv.add(name.substring(0, end + 1));
      }
    info.yuvNames = yuv.size();
    Map<Integer, Long> videos = new HashMap<>(), uis = new HashMap<>();
    Map<Integer, String> videoActivities = new HashMap<>();
    Map<String, Map<Integer, Long>> activityUis = new HashMap<>();
    Set<String> conflictingActivityUis = new HashSet<>();
    Matcher h = HEADER.matcher(dump);
    while (h.find()) {
      info.headers++;
      int id = Integer.parseInt(h.group(1));
      String name = h.group(2);
      int start = h.end();
      Matcher next = HEADER.matcher(dump);
      int end = next.find(start) ? next.start() : dump.length();
      String body = dump.substring(start, Math.min(end, start + 8000));
      Matcher f = FRAME.matcher(body), p = PID.matcher(body);
      boolean surface = name.contains("SurfaceView[" + pkg + "/");
      boolean ui = name.startsWith("VRI-" + pkg + "/");
      if (surface) info.surfaceNames++;
      if (ui) info.uiNames++;
      // A window may use its component name instead of a VRI-prefixed name.
      // Consider only the exact component of the already verified video, below.
      String activityUi = activityWindow(name, pkg, id);
      if (activityUi != null) info.activityUiNames++;
      boolean owner = p.find() && Integer.parseInt(p.group(1)) == pid;
      if (owner) info.ownerLayers++;
      if (!owner) continue;
      if (surface) info.surfaceOwner++;
      if (!body.contains("isVisible=true")) continue;
      if (surface) info.surfaceVisible++;
      if (!f.find()) continue;
      if (surface) info.surfaceFrame++;
      long frame = Long.parseLong(f.group(1));
      if (activityUi != null && UI_BUFFER.matcher(body).find()
          && (body.contains("blend=PREMULTIPLIED (2) alpha=1.000000")
              || body.contains("blend=NONE (1) alpha=1.000000"))) {
        Map<Integer, Long> candidates =
            activityUis.computeIfAbsent(activityUi, ignored -> new HashMap<>());
        Long before = candidates.put(id, frame);
        if (before != null && before.longValue() != frame)
          conflictingActivityUis.add(activityUi);
      }
      Map<Integer, Long> selected = null;
      if (ui) selected = uis;
      int bracket = name.indexOf(']');
      if (surface && bracket > 0 && name.contains("(BLAST)#")) {
        info.surfaceBlast++;
        if (yuv.contains(name.substring(0, bracket + 1))) {
          info.surfaceYuv++;
          if (body.contains("isOpaque=true")) {
            info.surfaceOpaque++;
            if (body.contains("blend=NONE (1) alpha=1.000000")) {
              info.surfaceBlend++;
              selected = videos;
              int componentStart = name.indexOf("SurfaceView[") + "SurfaceView[".length();
              String component = name.substring(componentStart, bracket);
              String beforeActivity = videoActivities.put(id, component);
              if (beforeActivity != null && !beforeActivity.equals(component)) {
                info.result = "duplicate-conflict";
                return null;
              }
            }
          }
        }
      }
      if (selected != null) {
        Long before = selected.put(id, frame);
        info.videoAccepted = videos.size();
        info.uiAccepted = uis.size();
        if (before != null && before.longValue() != frame) {
          info.result = "duplicate-conflict";
          return null;
        }
      }
    }
    // Keep the original VRI path authoritative. If the dump contains no VRI
    // names for this package, allow a single visible, buffered activity window
    // with an exact component match to the sole accepted YUV video surface.
    // No package-only or arbitrary same-PID fallback.
    if (videos.size() == 1 && uis.isEmpty() && info.uiNames == 0) {
      String component = videoActivities.get(videos.keySet().iterator().next());
      Map<Integer, Long> candidates = activityUis.get(component);
      if (candidates != null) {
        info.activityUiAccepted = candidates.size();
        if (candidates.size() == 1 && !conflictingActivityUis.contains(component)
            && !videos.containsKey(candidates.keySet().iterator().next())) {
          uis.putAll(candidates);
          info.uiAccepted = uis.size();
          info.uiPath = "activity-window";
        }
      }
    }
    if (videos.size() != 1 || uis.size() != 1) {
      info.result = "layer-count-mismatch";
      return null;
    }
    info.result = "matched";
    if (info.uiPath.equals("none")) info.uiPath = "vri";
    int v = videos.keySet().iterator().next(), u = uis.keySet().iterator().next();
    return new Sample(v, u, videos.get(v), uis.get(u));
  }

  private static String activityWindow(String name, String pkg, int id) {
    if (!name.startsWith(pkg + "/") || !name.endsWith("#" + id)) return null;
    String component = name.substring(0, name.lastIndexOf('#'));
    if (component.endsWith("(BLAST)"))
      component = component.substring(0, component.length() - "(BLAST)".length()).trim();
    // Reject task/container/decor qualifiers and unknown naming conventions.
    String cls = component.substring(pkg.length() + 1);
    return cls.matches("[A-Za-z0-9_.$]+") ? component : null;
  }

  static boolean stablePlayback(Sample previous, Sample current, long elapsed) {
    return stablePlayback(previous, current, elapsed, false);
  }

  static boolean stablePlayback(Sample previous, Sample current, long elapsed, boolean ambientUi) {
    if (previous == null
        || current == null
        || elapsed < 300
        || elapsed > 2500
        || previous.video != current.video
        || previous.ui != current.ui
        || current.uiFrame < previous.uiFrame
        || current.videoFrame <= previous.videoFrame) return false;
    double fps = (current.videoFrame - previous.videoFrame) * 1000d / elapsed;
    // YouTube refreshes progress/ambient UI without user interaction.
    // Keep the independent pointer/held-finger gate; reject sustained UI animation.
    double uiFps = (current.uiFrame - previous.uiFrame) * 1000d / elapsed;
    return fps >= 2 && fps <= 70 && uiFps <= (ambientUi ? 72d : 6d);
  }
}
