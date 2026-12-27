package com.antigem.voltly;

import android.content.Context;
import android.content.res.Configuration;

/** A small, cohesive design system: dark + light surfaces with five selectable accents. */
public final class Palette {
    public final boolean dark;
    public final int bg, surface, surface2, stroke, strokeSoft;
    public final int text, muted, faint;
    public final int accent, accent2, accentText, arcStart, arcEnd, accentSoft, accentStroke, onAccent;
    public final int success, warning, danger, info;
    public final int successSoft, warningSoft, dangerSoft, infoSoft;

    public static final class Accent {
        public final String key, name;
        public final int c1, c2, light1, light2;
        Accent(String key, String name, int c1, int c2, int light1, int light2) {
            this.key = key; this.name = name; this.c1 = c1; this.c2 = c2; this.light1 = light1; this.light2 = light2;
        }
    }

    private static final Accent[] ACCENTS = {
        new Accent("lime", "Lime", 0xFFC6FF4A, 0xFF5CE1E6, 0xFF5E8C00, 0xFF0B8F98),
        new Accent("aqua", "Aqua", 0xFF4DE8E0, 0xFF5CA8FF, 0xFF087E88, 0xFF2C6BE0),
        new Accent("violet", "Violet", 0xFFB39BFF, 0xFFF48FDC, 0xFF5B3FD6, 0xFFC24AA8),
        new Accent("amber", "Amber", 0xFFFFC24B, 0xFFFF8A4C, 0xFFB36A00, 0xFFD9572B),
        new Accent("rose", "Rose", 0xFFFF7D9C, 0xFFFFB36B, 0xFFC42F56, 0xFFD9772B)
    };

    public static Accent[] accents() { return ACCENTS; }

    public static Accent accent(String key) {
        for (Accent a : ACCENTS) if (a.key.equals(key)) return a;
        return ACCENTS[0];
    }

    public static Palette of(Context ctx, Prefs prefs) {
        boolean dark;
        String mode = prefs.theme();
        if ("light".equals(mode)) dark = false;
        else if ("dark".equals(mode)) dark = true;
        else {
            int ui = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            dark = ui == Configuration.UI_MODE_NIGHT_YES;
        }
        return new Palette(dark, accent(prefs.accent()));
    }

    private Palette(boolean dark, Accent a) {
        this.dark = dark;
        this.accent = a.c1;
        this.accent2 = a.c2;
        this.accentText = dark ? a.c1 : a.light1;
        this.arcStart = dark ? a.c1 : a.light1;
        this.arcEnd = dark ? a.c2 : a.light2;
        this.onAccent = 0xFF081018;
        if (dark) {
            bg = 0xFF070B10; surface = 0xFF0F151E; surface2 = 0xFF172230;
            stroke = 0xFF223043; strokeSoft = 0xFF192433;
            text = 0xFFF2F6FB; muted = 0xFF8FA0B5; faint = 0xFF5E6F85;
            success = 0xFF5CE1A0; warning = 0xFFFFB547; danger = 0xFFFF5F6D; info = 0xFF6EC8FF;
        } else {
            bg = 0xFFF2F5F9; surface = 0xFFFFFFFF; surface2 = 0xFFE9EFF6;
            stroke = 0xFFD9E2EC; strokeSoft = 0xFFE7EDF4;
            text = 0xFF0D1723; muted = 0xFF5A6A7E; faint = 0xFF8A98AA;
            success = 0xFF128A5A; warning = 0xFFC97A00; danger = 0xFFDD3448; info = 0xFF1F7AE0;
        }
        accentSoft = Ui.alpha(dark ? a.c1 : a.light1, dark ? 0x26 : 0x1F);
        accentStroke = Ui.alpha(dark ? a.c1 : a.light1, 0x55);
        successSoft = Ui.alpha(success, dark ? 0x22 : 0x1A);
        warningSoft = Ui.alpha(warning, dark ? 0x22 : 0x1C);
        dangerSoft = Ui.alpha(danger, dark ? 0x24 : 0x1C);
        infoSoft = Ui.alpha(info, dark ? 0x1F : 0x18);
    }
}