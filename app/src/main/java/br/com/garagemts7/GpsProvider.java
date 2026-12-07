package br.com.garagemts7;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.SystemClock;

final class GpsProvider implements LocationListener {
    interface Receiver {
        void accept(Location location);
    }

    private final LocationManager manager;
    private final Receiver receiver;
    private boolean subscribed;

    GpsProvider(Context context, Receiver receiver) {
        manager = context.getSystemService(LocationManager.class);
        this.receiver = receiver;
    }

    static boolean permitted(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    boolean available() {
        return manager != null && manager.getAllProviders().contains(LocationManager.GPS_PROVIDER);
    }

    boolean enabled() {
        return available() && manager.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    boolean start() {
        if (subscribed) return true;
        if (!available()) return false;
        try {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
            subscribed = true;
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    void stop() {
        if (!subscribed) return;
        subscribed = false;
        manager.removeUpdates(this);
    }

    static boolean usable(Location location) {
        if (location == null || !location.hasAccuracy() || location.getAccuracy() > 35) return false;
        long age = SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos();
        return age >= 0 && age < 6_000_000_000L;
    }

    @Override public void onLocationChanged(Location location) { receiver.accept(location); }
    @Override public void onProviderDisabled(String provider) { receiver.accept(null); }
    @Override public void onProviderEnabled(String provider) { }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
}
