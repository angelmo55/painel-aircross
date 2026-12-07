package br.com.garagemts7;

import android.location.Location;
import android.os.Handler;
import android.os.SystemClock;
import java.util.Locale;
import org.json.JSONObject;

final class DashboardWeather {
    private final Handler ui;
    private boolean fetching;
    private long nextAttempt;
    private long expiresAt;
    private int weatherCode;
    private Boolean localDay;
    private long daylightExpiresAt;
    private String temperature;
    private String outlook = "";

    DashboardWeather(Handler ui) {
        this.ui = ui;
    }

    String temperature() {
        return available() ? temperature : "— °C";
    }

    String caption() { return available() ? condition(weatherCode) : "Clima local"; }

    String description() {
        return available() ? condition(weatherCode) + ", " + temperature : "Clima local";
    }

    Boolean isDay() {
        return SystemClock.elapsedRealtime() < daylightExpiresAt ? localDay : null;
    }

    int icon() {
        if (!available()) return R.drawable.ic_weather;
        if (weatherCode == 0) return R.drawable.ic_weather_sun;
        if (weatherCode <= 2) return R.drawable.ic_weather;
        if (weatherCode == 3) return R.drawable.ic_weather_cloud;
        if (weatherCode <= 48) return R.drawable.ic_weather_fog;
        if (weatherCode >= 95) return R.drawable.ic_weather_thunder;
        if ((weatherCode >= 71 && weatherCode <= 77) || weatherCode == 85 || weatherCode == 86) {
            return R.drawable.ic_weather_snow;
        }
        return R.drawable.ic_weather_rain;
    }

    String details() {
        return available() ? temperature + "  ·  " + condition(weatherCode) + "\n\n" + outlook + "\n\nFonte: Open-Meteo"
                : "Aguardando localização e internet para consultar a previsão. Os dados são atualizados com o painel aberto.";
    }

    boolean available() {
        return temperature != null && SystemClock.elapsedRealtime() < expiresAt;
    }

    void update(Location location, Runnable refresh) {
        if (location == null || fetching || SystemClock.elapsedRealtime() < nextAttempt) return;
        fetching = true;
        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                + "&current=temperature_2m,weather_code,is_day"
                + "&daily=weather_code,temperature_2m_min,temperature_2m_max&timezone=auto&forecast_days=3",
                location.getLatitude(), location.getLongitude());
        new Thread(() -> {
            try {
                JSONObject forecast = new JSONObject(DriveNet.text(url, 65536));
                JSONObject now = forecast.getJSONObject("current");
                String current = Math.round(now.getDouble("temperature_2m")) + " °C";
                int code = now.getInt("weather_code");
                int daylight = now.optInt("is_day", -1);
                JSONObject daily = forecast.getJSONObject("daily");
                StringBuilder days = new StringBuilder();
                String[] labels = {"Hoje", "Amanhã", "Depois de amanhã"};
                for (int i = 0; i < labels.length; i++) {
                    if (i > 0) days.append('\n');
                    days.append(labels[i]).append("  ·  ")
                            .append(condition(daily.getJSONArray("weather_code").getInt(i))).append("  ·  ")
                            .append(Math.round(daily.getJSONArray("temperature_2m_min").getDouble(i)))
                            .append(" a ")
                            .append(Math.round(daily.getJSONArray("temperature_2m_max").getDouble(i))).append(" °C");
                }
                ui.post(() -> {
                    temperature = current;
                    weatherCode = code;
                    localDay = daylight < 0 ? null : daylight == 1;
                    daylightExpiresAt = SystemClock.elapsedRealtime() + 15 * 60_000;
                    outlook = days.toString();
                    expiresAt = SystemClock.elapsedRealtime() + 60 * 60_000;
                    finish(10 * 60_000, refresh);
                });
            } catch (java.io.IOException | org.json.JSONException error) {
                ui.post(() -> finish(60_000, refresh));
            }
        }, "previsao-clima").start();
    }

    private void finish(long delay, Runnable refresh) {
        fetching = false;
        nextAttempt = SystemClock.elapsedRealtime() + delay;
        refresh.run();
    }

    private static String condition(int code) {
        if (code == 0) return "Céu limpo";
        if (code == 1 || code == 2) return "Parcialmente nublado";
        if (code == 3) return "Encoberto";
        if (code == 45 || code == 48) return "Neblina";
        if (code >= 51 && code <= 57) return "Garoa";
        if (code >= 61 && code <= 67) return "Chuva";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "Neve";
        if (code >= 80 && code <= 82) return "Pancadas de chuva";
        if (code >= 95 && code <= 99) return "Trovoadas";
        return "Condição indisponível";
    }
}

