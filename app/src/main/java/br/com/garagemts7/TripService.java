package br.com.garagemts7;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.location.Location;
import android.os.IBinder;

public final class TripService extends Service {
    private static final String CHANNEL = "viagem";
    private static final String FINISH = "br.com.garagemts7.FINISH_TRIP";
    private static final int NOTIFICATION = 71;

    static boolean recording;
    private TripStore store;
    private GpsProvider gps;
    private long id;
    private double metres;
    private Location previous;

    @Override
    public void onCreate() {
        super.onCreate();
        store = TripStore.get(this);
        gps = new GpsProvider(this, this::onFix);
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(
                new NotificationChannel(CHANNEL, "Viagem em andamento", NotificationManager.IMPORTANCE_LOW));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (FINISH.equals(intent.getAction())) {
            TripStore.Trip active = store.active();
            if (active != null && active.id == intent.getLongExtra("trip", 0)) {
                store.finish(active.id);
                stopSelf(startId);
            } else if (!recording) {
                stopSelf(startId);
            }
            return START_NOT_STICKY;
        }
        if (recording) return START_NOT_STICKY;
        TripStore.Trip active = store.active();
        if (active == null || !GpsProvider.permitted(this)) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        id = active.id;
        metres = active.metres;
        Intent open = new Intent(this, MainActivity.class).putExtra("show_trip", true);
        Intent finish = new Intent(this, TripService.class).setAction(FINISH).putExtra("trip", id);
        Notification notification = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_location).setContentTitle("Garagem TS-7 · Viagem em andamento")
                .setContentText("Registrando distância pelo GPS").setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 71, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .addAction(new Notification.Action.Builder(null, "Finalizar",
                        PendingIntent.getService(this, (int) id, finish, PendingIntent.FLAG_IMMUTABLE)).build())
                .build();
        try {
            startForeground(NOTIFICATION, notification);
        } catch (SecurityException | IllegalStateException unavailable) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (!gps.start()) stopSelf(startId);
        else recording = true;
        return START_NOT_STICKY;
    }

    private void onFix(Location current) {
        if (!GpsProvider.usable(current)) {
            previous = null;
            return;
        }
        if (previous == null) {
            previous = current;
            return;
        }
        double elapsed = (current.getElapsedRealtimeNanos() - previous.getElapsedRealtimeNanos()) / 1e9;
        if (elapsed <= 0) return;
        double step = previous.distanceTo(current);
        if (elapsed > 20 || step > elapsed * 75) {
            previous = current;
            return;
        }
        if (current.hasSpeed() && current.getSpeed() < 0.7f) {
            previous = current;
            return;
        }
        double threshold = current.hasSpeed() ? 1.5 : Math.max(5, current.getAccuracy() * 0.6);
        if (step < threshold) return;
        previous = current;
        metres += step;
        store.distance(id, metres);
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        recording = false;
        gps.stop();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
