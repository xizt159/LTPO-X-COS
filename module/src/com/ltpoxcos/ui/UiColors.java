package com.ltpoxcos;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;

final class UiColors {
  private static final int DOCK_SHADE = 0x14000000;
  final int background, card, text, muted, divider, accent, onAccent;
  final int accentContainer, onAccentContainer;

  private UiColors(Context context) {
    boolean dark =
        (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    if (Build.VERSION.SDK_INT >= 31) {
      background =
          context.getColor(
              dark ? android.R.color.system_neutral1_900 : android.R.color.system_neutral1_10);
      card =
          context.getColor(
              dark ? android.R.color.system_neutral1_800 : android.R.color.system_neutral1_0);
      text =
          context.getColor(
              dark ? android.R.color.system_neutral1_50 : android.R.color.system_neutral1_900);
      muted =
          context.getColor(
              dark ? android.R.color.system_neutral2_200 : android.R.color.system_neutral2_700);
      divider =
          context.getColor(
              dark ? android.R.color.system_neutral2_700 : android.R.color.system_neutral2_100);
      accent =
          context.getColor(
              dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
      onAccent =
          context.getColor(
              dark ? android.R.color.system_accent1_900 : android.R.color.system_accent1_0);
      accentContainer =
          context.getColor(
              dark ? android.R.color.system_accent1_800 : android.R.color.system_accent1_100);
      onAccentContainer =
          context.getColor(
              dark ? android.R.color.system_accent1_100 : android.R.color.system_accent1_800);
    } else {
      background = dark ? 0xff101214 : 0xfff3f5f7;
      card = dark ? 0xff1d2226 : Color.WHITE;
      text = dark ? 0xffedf3f5 : 0xff172327;
      muted = dark ? 0xffa3b1b9 : 0xff62737b;
      divider = dark ? 0xff30363b : 0xffe3e8eb;
      accent = 0xff56c8d7;
      onAccent = 0xff102327;
      accentContainer = 0xffdcebed;
      onAccentContainer = 0xff20505a;
    }
  }

  static UiColors from(Context context) {
    return new UiColors(context);
  }

  boolean samePalette(UiColors other) {
    return background == other.background
        && card == other.card
        && text == other.text
        && muted == other.muted
        && divider == other.divider
        && accent == other.accent
        && onAccent == other.onAccent
        && accentContainer == other.accentContainer
        && onAccentContainer == other.onAccentContainer;
  }

  static int alpha(int color, int alpha) {
    return (color & 0x00ffffff) | (alpha << 24);
  }

  static int dockBackground(int background) {
    int scale = 255 - Color.alpha(DOCK_SHADE);
    return Color.rgb(
        (Color.red(background) * scale + 127) / 255,
        (Color.green(background) * scale + 127) / 255,
        (Color.blue(background) * scale + 127) / 255);
  }
}
