package br.com.garagemts7;

final class DrivingMotion {
    private static final float MIN_SPEED_KMH = 2.5f;
    private static final float MAX_SPEED_KMH = 140f;
    private static final long MAX_FRAME_MS = 65;

    private float speed;
    private float roadPhase;
    private float wheelPhase;
    private float bodyPhase;

    boolean setSpeed(float kmh) {
        float next = Float.isFinite(kmh) && kmh >= MIN_SPEED_KMH ? Math.min(kmh, MAX_SPEED_KMH) : 0;
        if (speed == next) return false;
        speed = next;
        return true;
    }

    boolean rolling() {
        return speed > 0;
    }

    void advance(long elapsedMillis) {
        if (!rolling() || elapsedMillis <= 0) return;
        float seconds = Math.min(elapsedMillis, MAX_FRAME_MS) / 1000f;
        roadPhase = (1f + roadPhase - speed * 0.018f * seconds) % 1f;
        // Keep rotation legible at 30 fps with the five-spoke wheels.
        wheelPhase = (wheelPhase + Math.min(speed * 0.019f, 1.45f) * seconds) % 1f;
        bodyPhase = (bodyPhase + speed * 0.029f * seconds) % 1f;
    }

    float roadPhase() { return roadPhase; }
    float wheelAngle(boolean facesLeft) { return wheelPhase * (facesLeft ? -360f : 360f); }

    float bodyOffset() {
        return rolling() ? (float) Math.sin(bodyPhase * Math.PI * 2) * Math.min(speed * 0.026f, 2) : 0;
    }
}
