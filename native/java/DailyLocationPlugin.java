package com.ali.dailyhabits;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.util.List;

/**
 * The phone's location for the prayer times, read through Android itself.
 * It only reads: it never opens or changes the location switch.
 * Answers {lat,lng}, or {denied:true}, {off:true} (location switched off) or {none:true} (no fix yet).
 */
@CapacitorPlugin(name = "DailyLocation", permissions = {
        @Permission(alias = "location", strings = {
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION })
})
public class DailyLocationPlugin extends Plugin {
    private static final long WAIT_MS = 30000;
    private static final long FRESH_MS = 10 * 60 * 1000;

    @PluginMethod
    public void get(PluginCall call) {
        if (allowed()) find(call);
        else requestPermissionForAlias("location", call, "answered");
    }

    @PermissionCallback
    private void answered(PluginCall call) {
        // "approximate only" is enough for prayer times
        if (allowed()) find(call);
        else reply(call, "denied");
    }

    /** Tells the page as soon as the person switches location on, so the times update at once. */
    private final BroadcastReceiver switched = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            notifyListeners("changed", new JSObject());
        }
    };

    @Override
    public void load() {
        getContext().registerReceiver(switched, new IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION));
    }

    @Override
    protected void handleOnDestroy() {
        try {
            getContext().unregisterReceiver(switched);
        } catch (Exception ignored) {
            // already gone
        }
    }

    private boolean allowed() {
        return granted(Manifest.permission.ACCESS_COARSE_LOCATION) || granted(Manifest.permission.ACCESS_FINE_LOCATION);
    }

    private boolean granted(String permission) {
        return getContext().checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void reply(PluginCall call, String problem) {
        JSObject result = new JSObject();
        result.put(problem, true);
        call.resolve(result);
    }

    private void reply(PluginCall call, Location at) {
        JSObject result = new JSObject();
        result.put("lat", at.getLatitude());
        result.put("lng", at.getLongitude());
        call.resolve(result);
    }

    /** Asks every provider that is switched on and takes the first answer. */
    private void find(PluginCall call) {
        final LocationManager manager = (LocationManager) getContext().getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) {
            reply(call, "none");
            return;
        }
        List<String> providers = manager.getProviders(true);
        providers.remove(LocationManager.PASSIVE_PROVIDER);
        if (providers.isEmpty()) {
            reply(call, "off");
            return;
        }
        Location best = null;
        for (String provider : manager.getProviders(true)) {
            try {
                Location last = manager.getLastKnownLocation(provider);
                if (last != null && (best == null || last.getTime() > best.getTime())) best = last;
            } catch (SecurityException ignored) {
                // GPS is closed to "approximate only"
            }
        }
        if (best != null && System.currentTimeMillis() - best.getTime() < FRESH_MS) {
            reply(call, best);
            return;
        }
        final Location old = best;
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] done = { false };
        final LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location at) {
                if (done[0]) return;
                done[0] = true;
                manager.removeUpdates(this);
                reply(call, at);
            }

            // older Android versions require these
            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {
            }

            @Override
            public void onProviderEnabled(String provider) {
            }

            @Override
            public void onProviderDisabled(String provider) {
            }
        };
        handler.post(() -> {
            for (String provider : providers) {
                try {
                    manager.requestLocationUpdates(provider, 0, 0, listener, Looper.getMainLooper());
                } catch (Exception ignored) {
                    // this provider is not open to us
                }
            }
        });
        handler.postDelayed(() -> {
            if (done[0]) return;
            done[0] = true;
            manager.removeUpdates(listener);
            if (old != null) reply(call, old);
            else reply(call, "none");
        }, WAIT_MS);
    }
}
