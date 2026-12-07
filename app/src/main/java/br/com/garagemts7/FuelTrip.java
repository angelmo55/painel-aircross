package br.com.garagemts7;

final class FuelTrip {
    private static final long MAX_SAMPLE_GAP_MS = 8000;
    private Double lastSpeed;
    private double lastRate;
    private long lastTime;
    private double distanceKm;
    private double fuelLitres;
    private boolean measured;

    static Double economy(Double speed, Double rate) {
        return speed == null || rate == null || rate <= 0 ? null : speed / rate;
    }

    void sample(Double speed, Double rate, long timeMs) {
        if (speed == null || rate == null) {
            pause();
            return;
        }
        if (lastSpeed != null) {
            long elapsed = timeMs - lastTime;
            if (elapsed > 0 && elapsed <= MAX_SAMPLE_GAP_MS) {
                double halfHours = elapsed / 7200000.0;
                distanceKm += (lastSpeed + speed) * halfHours;
                fuelLitres += (lastRate + rate) * halfHours;
                measured = true;
            }
        }
        lastSpeed = speed;
        lastRate = rate;
        lastTime = timeMs;
    }

    Double distanceKm() { return measured ? distanceKm : null; }

    Double fuelLitres() { return measured ? fuelLitres : null; }

    Double average() { return measured ? economy(distanceKm, fuelLitres) : null; }

    void pause() { lastSpeed = null; }

    void reset() {
        pause();
        distanceKm = 0;
        fuelLitres = 0;
        measured = false;
    }
}
