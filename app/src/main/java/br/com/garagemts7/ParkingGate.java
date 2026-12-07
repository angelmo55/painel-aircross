package br.com.garagemts7;

final class ParkingGate {
    private long stationarySince = -1;

    boolean update(long now, long fixAgeMs, double accuracy, double speed, double speedAccuracy) {
        boolean reliable = fixAgeMs >= 0 && fixAgeMs < 2700 && accuracy > 0 && accuracy <= 20
                && speed >= 0 && speed < .20 && speedAccuracy >= 0 && speedAccuracy <= .65;
        if (!reliable) reset();
        else if (stationarySince < 0) stationarySince = now;
        return canShow(now);
    }

    boolean canShow(long now) {
        return stationarySince >= 0 && now - stationarySince >= 5000;
    }

    void reset() {stationarySince = -1;}
}
