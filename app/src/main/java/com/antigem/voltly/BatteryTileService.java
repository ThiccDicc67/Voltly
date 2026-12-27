package com.antigem.voltly;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: shows live level and opens Voltly on tap. */
public class BatteryTileService extends TileService {
    @Override public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile == null) return;
        BatterySnapshot s = BatteryReader.read(this);
        String state = s.isCharging() ? "Charging" : s.isFull() ? "Full" : s.isPlugged() ? "Plugged in" : "On battery";
        if (Build.VERSION.SDK_INT >= 29) {
            tile.setLabel("Voltly");
            tile.setSubtitle(s.percent() + "% • " + state);
        } else {
            tile.setLabel("Voltly • " + s.percent() + "%");
        }
        tile.setIcon(Icon.createWithResource(this, R.drawable.ic_bolt));
        tile.setState(Tile.STATE_INACTIVE);
        tile.updateTile();
    }

    @Override public void onClick() {
        super.onClick();
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 30, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(pi);
            else {
                //noinspection deprecation
                startActivityAndCollapse(i);
            }
        } catch (Exception e) {
            try { startActivity(i); } catch (Exception ignored) { }
        }
    }
}