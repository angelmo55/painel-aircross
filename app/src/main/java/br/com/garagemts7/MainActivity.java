package br.com.garagemts7;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.SystemClock;
import android.os.Handler;
import android.provider.Settings;
import android.service.media.MediaBrowserService;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;

import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.UUID;

public final class MainActivity extends Activity {
    private static final int[] PANELS = {
            0xff142237, 0xff132745, 0xff33271b, 0xff2c2244,
            0xff3a202c, 0xff213829, 0xff292e36, 0xff3a2421, 0xff481e28,
            0xff3e3021, 0xff15382f, 0xff2e2344, 0xff153841, 0xff48212d, 0xff463b2a
    };
    private static final int AIRCROSS = 3;
    private static final String AIRCROSS_MOTION = "aircross_motion";
    private static final String GOOGLE_MAPS = "com.google.android.apps.maps";
    private static final Locale BRAZIL = Locale.forLanguageTag("pt-BR");
    private static final int WHITE = 0xfff0f6ff;
    private static final int MUTED = 0xffa1b3cb;
    private static final int[] COLORS = {
            0xff12c8ef, 0xff75a8ff, 0xfff6b66a, 0xffd2a0ff,
            0xffff9ead, 0xffa9ed83, 0xffe0e8ee, 0xffffa48c, 0xffff4655,
            0xffffab38, 0xff47e7a9, 0xffb477ff, 0xff68dded, 0xffff6d81, 0xfff1d4a2
    };
    private static final int TEMA_VERMELHO = 8;
    private static final String[] THEMES = {"Azul elétrico", "Azul gelo", "Âmbar", "Violeta",
            "Rosa neon", "Verde rally", "Grafite", "Cobre", "Vermelho esportivo",
            "Âmbar GT", "Esmeralda Carbono", "Violeta Noturno",
            "Gelo Alpino", "Rubi Carbono", "Titânio Pérola"};
    private static final String[] MODELS = VehicleCatalog.NAMES;
    private static final UUID SERIAL = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");

    private static final String CARPLAY = "receiver_carplay";
    private static final String ANDROID_AUTO = "receiver_android_auto";
    private static final String MIRROR = "receiver_mirror";
    private static final String NAVIGATION = "navigation";
    private static final int GPS_PERMISSION = 101;
    private static final int TRIP_GPS_PERMISSION = 102;
    private static final int OBD_BLUETOOTH_PERMISSION = 103;
    private static final int TRIP_NOTIFICATION_PERMISSION = 104;
    private static final int WEATHER_PERMISSION = 105;
    private static final int OBD_DISCOVERY_PERMISSION = 106;
    private ObdBluetoothDiscovery obdDiscovery;
    private ObdPairing obdPairing;
    private boolean discoverLowEnergy;
    private static final int DASHBOARD = 0;
    private static final int DIAGNOSTICS = 1;
    private static final int TRIP = 2;

    private final EnumMap<ObdProtocol.Metric, TextView> readouts = new EnumMap<>(ObdProtocol.Metric.class);
    private final FuelTrip trip = new FuelTrip();
    private final EnumMap<ObdProtocol.Metric, Double> readings = new EnumMap<>(ObdProtocol.Metric.class);
    private SharedPreferences preferences;
    private LinearLayout root;
    private DriveCenter drive;
    private boolean resumed;
    private TextView statusView;
    private TextView scanResult;
    private TextView instantFuel;
    private TextView tripTotals;
    private Button scanButton;
    private ObdSession session;
    private boolean connected;
    private int page;
    private GaragemView garage;
    private boolean renderedDaylight;
    private TripStore journey;
    private GpsProvider gps;
    private Location fix;
    private final android.location.LocationListener weatherLocationListener = new android.location.LocationListener() {
        @Override public void onLocationChanged(Location location) {
            if (garage != null && resumed && preferences.getBoolean("local_weather", false)
                    && weatherLocationPermitted()) {
                weather.update(location, MainActivity.this::refreshWeather);
            }
        }
        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {}
    };
    private boolean listeningForWeather;
    private Double fillAverage;
    private TextView tripProgress;
    private Button tripAction;
    private long renderedTripId = -1;
    private boolean renderedRecording;
    private final Handler ui = new Handler(android.os.Looper.getMainLooper());
    private final DashboardWeather weather = new DashboardWeather(ui);
    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            if (!resumed) return;
            if (garage != null && !drive.map.isOpen() && renderedDaylight != daylight()) show(DASHBOARD);
            else refreshJourney();
            drive.tick();
            ui.postDelayed(this, 1000);
        }
    };
    private int generation;
    private String status = "OBD2 desconectado";
    private String scanText = "Conecte um adaptador para ler os códigos do motor.";
    private int accent;
    private int theme;
    private int model;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("garagem", MODE_PRIVATE);
        if (preferences.contains("background") || preferences.contains("background_motion")) {
            preferences.edit().remove("background").remove("background_motion").apply();
        }
        drive = new DriveCenter(this, preferences);
        journey = TripStore.get(this);
        fillAverage = journey.average();
        gps = new GpsProvider(this, location -> {
            fix = location;
            refreshJourney();
            drive.tick();
        });
        loadAppearance();
        int firstPage = getIntent().getBooleanExtra("show_trip", false) ? TRIP : DASHBOARD;
        show(state == null ? firstPage : state.getInt("page", firstPage));
    }

    private void loadAppearance() {
        theme = preferences.getInt("theme", 0);
        if (theme < 0 || theme >= COLORS.length) theme = 0;
        accent = COLORS[theme];
        model = preferences.getInt("model", AIRCROSS);
        if (model < 0 || model >= MODELS.length) model = AIRCROSS;
    }

    private void show(boolean showDiagnostics) {
        show(showDiagnostics ? DIAGNOSTICS : DASHBOARD);
    }

    private void show(int nextPage) {
        if (drive.map.isOpen()) drive.map.dismiss();
        page = nextPage;
        garage = null;
        stopWeatherLocation();
        tripProgress = null;
        tripAction = null;
        statusView = null;
        readouts.clear();
        scanResult = null;
        scanButton = null;
        instantFuel = null;
        tripTotals = null;
        boolean light = daylight();
        renderedDaylight = light;
        if (page == DASHBOARD) {
            buildDashboard(light);
        } else {
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.setBackground(new PanelBackground(0));
            root = column();
            root.setPadding(dp(18), dp(9), dp(18), dp(10));
            scroll.addView(root);
            setContentView(scroll);
            LinearLayout header = row();
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.addView(label(page == TRIP ? "Viagem" : "Diagnóstico", 24, WHITE, true), weighted());
            if (page == DIAGNOSTICS) {
                statusView = label(status, 13, connected ? accent : MUTED, true);
                header.addView(statusView);
            }
            root.addView(header);
            if (page == DIAGNOSTICS) buildDiagnostics();
            else buildJourney();
        }
        refresh();
    }

    private void buildDashboard(boolean light) {
        boolean red = theme == TEMA_VERMELHO;
        garage = new GaragemView(this, accent, light, red, stageArtwork(), model, MODELS[model], dashboardScale(),
                this::showForecast, this::personalize,
                new String[]{red ? "Principal" : "Início", "Diagnóstico", "Configurações"},
                new int[]{R.drawable.ic_home, R.drawable.ic_engine, R.drawable.ic_settings},
                new Runnable[]{null, () -> show(DIAGNOSTICS), this::personalize},
                new String[]{"Mapa", "CarPlay", "YouTube", "Android Auto", "Aplicativos"},
                new int[]{R.drawable.ic_maps, R.drawable.brand_carplay, R.drawable.brand_youtube, R.drawable.brand_android_auto, R.drawable.ic_apps},
                new Runnable[]{() -> drive.map.show(null), () -> openReceiver(CARPLAY), this::openYouTube,
                        () -> openReceiver(ANDROID_AUTO), this::allApps});
        setContentView(garage);
    }

    private int stageArtwork() {
        switch (theme) {
            case 0: return R.drawable.palco_azul;
            case TEMA_VERMELHO: return R.drawable.palco_vermelho;
            case 9: return R.drawable.palco_ambar;
            case 10: return R.drawable.palco_esmeralda;
            case 11: return R.drawable.palco_violeta;
            case 12: return R.drawable.palco_gelo_alpino;
            case 13: return R.drawable.palco_rubi_carbono;
            case 14: return R.drawable.palco_titanio_perola;
            default: return 0;
        }
    }

    private void showForecast() {
        if (!preferences.getBoolean("local_weather", false)) {
            new AlertDialog.Builder(this).setTitle("Ativar clima local")
                    .setMessage("O painel usa sua localização aproximada para consultar a previsão no Open-Meteo.")
                    .setPositiveButton("Ativar", (dialog, which) -> {
                        preferences.edit().putBoolean("local_weather", true).apply();
                        requestWeatherLocation();
                    }).setNegativeButton("Cancelar", null).show();
            return;
        }
        if (!weatherLocationPermitted()) {
            requestWeatherLocation();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Previsão do tempo").setMessage(weather.details())
                .setNeutralButton("Desativar", (dialog, which) -> {
                    preferences.edit().putBoolean("local_weather", false).apply();
                    refreshWeather();
                }).setPositiveButton("Fechar", null).show();
    }

    private void refreshWeather() {
        if (garage == null) return;
        boolean enabled = preferences.getBoolean("local_weather", false);
        if (enabled && weatherLocationPermitted()) {
            garage.updateWeather(weather.icon(), weather.temperature(), weather.caption(), weather.description(),
                    weather.available(), isDayOutside());
        } else garage.updateWeather(R.drawable.ic_weather, "— °C", "Clima local", "Clima local", false, isDayOutside());
        if (enabled && resumed && weatherLocationPermitted()) {
            Location location = weatherLocation();
            if (location == null) listenForWeatherLocation();
            else {
                stopWeatherLocation();
                weather.update(location, this::refreshWeather);
            }
        } else stopWeatherLocation();
    }

    private boolean weatherLocationPermitted() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || GpsProvider.permitted(this);
    }

    private void requestWeatherLocation() {
        if (!weatherLocationPermitted()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, WEATHER_PERMISSION);
        } else refreshWeather();
    }

    private Location weatherLocation() {
        if (GpsProvider.usable(fix)) return fix;
        android.location.LocationManager manager = getSystemService(android.location.LocationManager.class);
        if (manager == null) return null;
        Location newest = null;
        long recent = android.os.SystemClock.elapsedRealtimeNanos() - 30L * 60 * 1_000_000_000;
        for (String provider : manager.getProviders(true)) {
            try {
                Location last = manager.getLastKnownLocation(provider);
                if (last != null && last.getElapsedRealtimeNanos() > recent) {
                    recent = last.getElapsedRealtimeNanos();
                    newest = last;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
                // A previsão também funciona com a localização aproximada de outro provedor.
            }
        }
        return newest;
    }

    private void listenForWeatherLocation() {
        if (listeningForWeather) return;
        android.location.LocationManager manager = getSystemService(android.location.LocationManager.class);
        if (manager == null || !manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)) return;
        try {
            manager.requestLocationUpdates(android.location.LocationManager.NETWORK_PROVIDER,
                    20_000, 0, weatherLocationListener);
            listeningForWeather = true;
        } catch (SecurityException | IllegalArgumentException ignored) {
            // O Android pode disponibilizar apenas GPS.
        }
    }

    private void stopWeatherLocation() {
        if (!listeningForWeather) return;
        listeningForWeather = false;
        android.location.LocationManager manager = getSystemService(android.location.LocationManager.class);
        if (manager != null) manager.removeUpdates(weatherLocationListener);
    }

    private void openAndroidMonitor() {
        startActivity(new Intent(this, CanPanelActivity.class));
    }

    private void vehicleProfile() {
        message("Perfil da central TS7",
                "Citroën Aircross 2015\nCaixa CAN: 02 · Raise\nFabricante: 96 · PSA Peugeot Citroën"
                + "\nPerfil da central: 12 · 2015 408\nConfiguração: Public"
                + "\nFirmware: Ts7.4.6-100-991-A3A39D-241228-TS.zip"
                + "\n\nFaróis, portas, setas, ré e ignição aguardam uma fonte CAN compatível.");
    }

    private void previewHeadlights() {
        LinearLayout layout = column();
        layout.setPadding(dp(12), 0, dp(12), dp(5));
        AircrossView preview = new AircrossView(this, accent, daylight(), R.drawable.aircross_estudio);
        preview.setHeadlights(true);
        layout.addView(preview, new LinearLayout.LayoutParams(-1, dp(181)));
        android.widget.Switch toggle = new android.widget.Switch(this);
        toggle.setText("Faróis na demonstração");
        toggle.setChecked(true);
        toggle.setOnCheckedChangeListener((button, active) -> preview.setHeadlights(active));
        layout.addView(toggle);
        new AlertDialog.Builder(this).setTitle("Prévia dos faróis")
                .setView(layout).setPositiveButton("Fechar", null).show();
    }

    private void openYouTube() {
        Intent youtube = getPackageManager().getLaunchIntentForPackage("com.google.android.youtube");
        if (!(youtube != null && open(youtube))
                && !open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/")))) {
            message("YouTube", "Instale o YouTube ou um navegador na central.");
        }
    }

    private boolean isDayOutside() {
        if (preferences.getBoolean("local_weather", false) && weatherLocationPermitted()) {
            Boolean localDay = weather.isDay();
            if (localDay != null) return localDay;
        }
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return hour >= 6 && hour < 18;
    }

    private boolean dashboardHeadlights() {
        int day = preferences.getInt("headlight_day_brightness", -1);
        int night = preferences.getInt("headlight_night_brightness", -1);
        if (day >= 0 && night >= 0) {
            int current = screenBrightness();
            if (current >= 0) {
                return Math.abs(current - night) <= Math.abs(current - day);
            }
        }
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return hour >= 18 || hour < 6;
    }

    private int screenBrightness() {
        return Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
    }

    private void calibrateHeadlights() {
        new AlertDialog.Builder(this)
                .setTitle("Faróis pelo brilho")
                .setMessage("Salve o brilho da tela com os faróis do carro desligados e depois ligados. A animação acompanha o nível de brilho mais próximo. Pelo horário, ela acende das 18h às 6h.")
                .setPositiveButton("Calibrar dia e noite", (dialog, choice) -> captureHeadlightBrightness(null))
                .setNeutralButton("Usar horário", (dialog, choice) -> {
                    preferences.edit().remove("headlight_day_brightness")
                            .remove("headlight_night_brightness").apply();
                    refreshJourney();
                })
                .setNegativeButton("Voltar", null)
                .show();
    }

    private void captureHeadlightBrightness(Integer day) {
        new AlertDialog.Builder(this)
                .setTitle(day == null ? "Brilho de dia" : "Brilho de noite")
                .setMessage(day == null
                        ? "Desligue os faróis ou ajuste a tela para o brilho de dia. Depois toque em Salvar."
                        : "Ligue os faróis ou ajuste a tela para o brilho de noite. Depois toque em Salvar.")
                .setPositiveButton("Salvar", (dialog, choice) -> {
                    int brightness = screenBrightness();
                    if (brightness < 0) {
                        message("Faróis pelo brilho", "A central não disponibilizou o brilho da tela ao Android.");
                    } else if (day == null) {
                        captureHeadlightBrightness(brightness);
                    } else if (day == brightness) {
                        message("Faróis pelo brilho", "O Android registrou o mesmo brilho nos dois passos. Ajuste níveis diferentes na central e repita a calibração.");
                    } else {
                        preferences.edit().putInt("headlight_day_brightness", day)
                                .putInt("headlight_night_brightness", brightness).apply();
                        refreshJourney();
                        Toast.makeText(this, "Brilho de dia e de noite salvo", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private float dashboardScale() {
        switch (preferences.getInt("dashboard_scale", 0)) {
            case 1: return 1.30f;
            case 2: return 1.50f;
            case 3: return 1.70f;
            default: return 1f;
        }
    }

    private boolean daylight() {
        int mode = preferences.getInt("lighting", 0);
        return mode == 2 ? isDayOutside() : mode == 1;
    }

    private void openMaps() {
        if (openSaved(NAVIGATION)) return;
        Intent maps = getPackageManager().getLaunchIntentForPackage(GOOGLE_MAPS);
        if (maps != null && open(maps)) return;
        new AlertDialog.Builder(this).setTitle("Google Maps indisponível")
                .setMessage("Ative ou instale o Google Maps na central. Você também pode abrir o mapa no navegador.")
                .setNegativeButton("Fechar", null)
                .setPositiveButton("Abrir no navegador", (dialog, choice) -> {
                    if (!open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps")))) {
                        message("Navegador indisponível", "Nenhum aplicativo pode abrir o Google Maps.");
                    }
                }).show();
    }

    private void openBluetooth() {
        String selected = preferences.getString("bluetooth", "");
        Intent launch = selected.isEmpty() ? null : getPackageManager().getLaunchIntentForPackage(selected);
        if (launch == null || !open(launch)) openBluetoothSettings();
    }

    private void openBluetoothSettings() {
        if (!open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) {
            message("Configuração indisponível", "Use o aplicativo Bluetooth da sua central para parear o celular ou o adaptador.");
        }
    }

    private boolean open(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    private void mediaKey(int code) {
        AudioManager audio = getSystemService(AudioManager.class);
        if (audio == null) return;
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private void buildDiagnostics() {
        addBlock(actions(
                action("Voltar", () -> show(false)),
                action("Bluetooth", this::openBluetooth),
                action("OBD2 Bluetooth", this::selectBluetooth),
                action("Wi-Fi", this::selectWifi),
                action("Desconectar", () -> disconnect("OBD2 desconectado"))), 8);
        LinearLayout signals = card();
        signals.addView(label("Sinais do veículo · Central TS7", 19, WHITE, true));
        String[] labels = {"Faróis", "Portas", "Setas", "Ré", "Ignição", "Freio de mão"};
        int[] icons = {R.drawable.ic_headlights, R.drawable.ic_door, R.drawable.ic_turn,
                R.drawable.ic_reverse, R.drawable.ic_key, R.drawable.ic_brake};
        for (int start = 0; start < labels.length; start += 3) {
            LinearLayout stateRow = row();
            for (int i = start; i < start + 3; i++) {
                LinearLayout tile = card();
                TextView signal = label(labels[i], 14, WHITE, true);
                Drawable icon = getDrawable(icons[i]);
                icon.setBounds(0, 0, dp(18), dp(18));
                signal.setCompoundDrawablePadding(dp(6));
                signal.setCompoundDrawablesRelative(icon, null, null, null);
                tile.addView(signal);
                tile.addView(label("Sem sinal CAN", 12, MUTED, false));
                stateRow.addView(tile, weighted());
            }
            signals.addView(stateRow);
        }
        signals.addView(actions(action("Perfil da central", this::vehicleProfile),
                action("Prévia dos faróis", this::previewHeadlights),
                action("Monitoramento", this::openAndroidMonitor)));
        addBlock(signals, 6);
        addBlock(label("Leituras OBD2 · adaptador opcional", 17, WHITE, true), 5);
        ObdProtocol.Metric[] values = ObdProtocol.Metric.values();
        for (int start = 0; start < values.length; start += 3) {
            LinearLayout gridRow = row();
            for (int i = start; i < Math.min(start + 3, values.length); i++) {
                LinearLayout tile = card();
                metricText(tile, values[i]);
                gridRow.addView(tile, weighted());
            }
            addBlock(gridRow, 5);
        }
        LinearLayout fuel = card();
        fuel.addView(label("Consumo do trajeto", 15, WHITE, true));
        tripTotals = label("", 16, accent, true);
        fuel.addView(tripTotals);
        fuel.addView(label("O cálculo exige velocidade e vazão de combustível via OBD2. “—” indica que não há dados suficientes.", 12, MUTED, false));
        instantFuel = label("", 14, WHITE, false);
        fuel.addView(instantFuel);
        addBlock(fuel, 5);
        scanButton = action("Ler códigos de falha", () -> {
            if (!connected || session == null) return;
            scanText = "Consultando códigos armazenados…";
            scanResult.setText(scanText);
            scanButton.setEnabled(false);
            session.scan();
        });
        scanButton.setEnabled(connected);
        addBlock(actions(scanButton,
                action("Zerar trajeto", () -> {
                    trip.reset();
                    refresh();
                })), 5);
        scanResult = label(scanText, 14, WHITE, false);
        addBlock(scanResult, 4);
        refresh();
    }

    private void metricText(LinearLayout tile, ObdProtocol.Metric metric) {
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.addView(label(metric.label, 12, MUTED, false));
        TextView text = label(readout(metric), 17, accent, true);
        tile.addView(text);
        readouts.put(metric, text);
    }

    private String readout(ObdProtocol.Metric metric) {
        int precision = metric == ObdProtocol.Metric.FUEL || metric == ObdProtocol.Metric.VOLTAGE ? 1 : 0;
        return quantity(readings.get(metric), precision, metric.unit);
    }

    private String quantity(Double value, int precision, String unit) {
        return (value == null ? "—" : String.format(BRAZIL, "%." + precision + "f", value)) + " " + unit;
    }

    private void refresh() {
        if (statusView != null) {
            statusView.setText(status);
            statusView.setTextColor(connected ? accent : MUTED);
        }
        for (ObdProtocol.Metric metric : readouts.keySet()) readouts.get(metric).setText(readout(metric));
        if (instantFuel != null) {
            Double economy = FuelTrip.economy(readings.get(ObdProtocol.Metric.SPEED), readings.get(ObdProtocol.Metric.FUEL));
            instantFuel.setText("Consumo instantâneo: " + quantity(economy, 1, "km/L"));
        }
        if (tripTotals != null) {
            tripTotals.setText(quantity(trip.average(), 1, "km/L") + "   ·   "
                    + quantity(trip.fuelLitres(), 3, "L") + "   ·   " + quantity(trip.distanceKm(), 2, "km"));
        }
        if (scanResult != null) scanResult.setText(scanText);
        if (scanButton != null) scanButton.setEnabled(connected && !scanText.startsWith("Consultando"));
        refreshJourney();
    }

    private void personalize() {
        menu("Configurações",
                new String[]{"Aparência", "Atalhos", "Tela inicial do Android", "Ativar velocidade por GPS", "Central multimídia", "Mapas", "Todos os aplicativos"},
                () -> menu("Aparência", new String[]{"Modo dia/noite", "Tema do painel", "Tamanho do painel", "Modelo do carro", "Movimento do veículo", "Prévia da animação", "Faróis pelo brilho", "Monitor de eventos Android"},
                        () -> chooseSetting("Aparência", new String[]{"Noite", "Dia", "Automático pelo horário"}, "lighting"),
                        () -> chooseSetting("Tema do painel", THEMES, "theme"),
                        () -> chooseSetting("Tamanho do painel", new String[]{"Padrão", "+30%", "+50%", "+70%"}, "dashboard_scale"),
                        () -> chooseSetting("Modelo do carro", MODELS, "model"),
                        this::chooseAircrossMotion, this::previewAircrossMotion, this::calibrateHeadlights, () -> startActivity(new Intent(this, CanPanelActivity.class))),
                () -> menu("Configurar atalhos", new String[]{"Navegação", "Música", "CarPlay", "Android Auto",
                                "Espelhamento", "Áudio Bluetooth"},
                        this::chooseNavigation, () -> chooseSpecialShortcut(ShortcutApps.MUSIC, false, false),
                        () -> chooseReceiver(CARPLAY, false), () -> chooseReceiver(ANDROID_AUTO, false),
                        () -> chooseReceiver(MIRROR, false), () -> selectApp("bluetooth", "Áudio Bluetooth")),
                () -> {
                    if (!open(new Intent(Settings.ACTION_HOME_SETTINGS))) {
                        message("Tela inicial", "Use as configurações da TS-7 para escolher o Painel Aircross como início, se o firmware oferecer essa opção.");
                    }
                }, () -> requireGps(false), drive::show, () -> drive.map.show(null), this::allApps);
    }

    private void chooseAircrossMotion() {
        int active = preferences.getBoolean(AIRCROSS_MOTION, true) ? 0 : 1;
        new AlertDialog.Builder(this).setTitle("Movimento do veículo")
                .setSingleChoiceItems(new String[]{"Automático por GPS ou OBD2", "Desativado"}, active, (dialog, choice) -> {
                    preferences.edit().putBoolean(AIRCROSS_MOTION, choice == 0).apply();
                    refreshJourney();
                    dialog.dismiss();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void previewAircrossMotion() {
        LinearLayout layout = column();
        layout.setPadding(dp(14), dp(3), dp(14), dp(3));
        if (VehicleCatalog.image(model) == 0) {
            message("Prévia da animação", "Selecione um modelo com imagem para visualizar a animação.");
            return;
        }
        AircrossView preview = new AircrossView(this, accent, daylight(), VehicleCatalog.image(model));
        preview.setHeadlights(dashboardHeadlights());
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.setBackground(new PanelBackground(daylight() ? 11 : 10));
        int viewHeight = Math.max(74, Math.min(210, getResources().getConfiguration().screenHeightDp - 170));
        layout.addView(preview, new LinearLayout.LayoutParams(-1, dp(viewHeight)));
        TextView simulatedSpeed = label("55 km/h · simulação", 14, WHITE, true);
        simulatedSpeed.setGravity(Gravity.CENTER);
        layout.addView(simulatedSpeed);

        SeekBar speedControl = new SeekBar(this);
        speedControl.setContentDescription("Velocidade simulada em quilômetros por hora");
        speedControl.setMax(120);
        speedControl.setProgress(55);
        layout.addView(speedControl, new LinearLayout.LayoutParams(-1, dp(38)));
        preview.setMotion(true, 55);
        speedControl.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int kmh, boolean fromUser) {
                preview.setMotion(true, kmh);
                simulatedSpeed.setText(String.format(BRAZIL, "%d km/h · simulação", kmh));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle("Prévia da animação")
                .setView(layout).setPositiveButton("Fechar", null);
        boolean supportsDoors = VehicleCatalog.image(model) == R.drawable.aircross_estudio;
        if (supportsDoors) builder.setNeutralButton("Abrir portas", null);
        AlertDialog dialog = builder.create();
        dialog.setOnDismissListener(closed -> preview.setMotion(false, 0));
        dialog.show();
        if (supportsDoors) {
            Button doors = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            doors.setOnClickListener(view -> {
                boolean opening = speedControl.isEnabled();
                doors.setEnabled(false);
                if (opening) {
                    speedControl.setEnabled(false);
                    preview.setMotion(false, 0);
                    simulatedSpeed.setText("Parado · prévia das portas");
                }
                preview.showDoors(opening, () -> {
                    doors.setText(opening ? "Fechar portas" : "Abrir portas");
                    doors.setEnabled(true);
                    if (!opening) {
                        speedControl.setEnabled(true);
                        int kmh = speedControl.getProgress();
                        preview.setMotion(true, kmh);
                        simulatedSpeed.setText(String.format(BRAZIL, "%d km/h · simulação", kmh));
                    }
                });
            });
        }
    }

    private void chooseSetting(String title, String[] items, String key) {
        new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(items, "model".equals(key) ? model : preferences.getInt(key, 0), (dialog, choice) -> {
                    preferences.edit().putInt(key, choice).apply();
                    loadAppearance();
                    dialog.dismiss();
                    show(false);
                }).setNegativeButton("Cancelar", null).show();
    }

    private void chooseSpecialShortcut(String key, boolean openAfterChoice, boolean showOther) {
        PackageManager manager = getPackageManager();
        boolean music = ShortcutApps.MUSIC.equals(key);
        Set<String> declaredMusic = new HashSet<>();
        Intent musicIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC);
        for (ResolveInfo info : manager.queryIntentActivities(musicIntent, 0)) {
            declaredMusic.add(info.activityInfo.packageName);
        }
        for (ResolveInfo info : manager.queryIntentServices(new Intent(MediaBrowserService.SERVICE_INTERFACE), 0)) {
            declaredMusic.add(info.serviceInfo.packageName);
        }

        List<ResolveInfo> choices = new ArrayList<>();
        List<ResolveInfo> other = new ArrayList<>();
        for (ResolveInfo info : launcherApps()) {
            String pkg = info.activityInfo.packageName;
            String name = info.loadLabel(manager).toString();
            if (ShortcutApps.isNavigation(pkg, name)) continue;
            boolean musicApp = ShortcutApps.isMusic(pkg, name, declaredMusic.contains(pkg));
            boolean phoneApp = ShortcutApps.isPhoneConnection(name);
            if (music ? musicApp : phoneApp) choices.add(info);
            else if (!musicApp && !phoneApp && !pkg.startsWith("com.android.settings")) other.add(info);
        }

        String title = music ? "Escolher aplicativo de música" : "Escolher aplicativo de conexão";
        List<ResolveInfo> displayed = showOther ? other : choices;
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(title)
                .setNegativeButton("Cancelar", null);
        if (displayed.isEmpty()) {
            dialog.setMessage(music ? "Nenhum player de música foi identificado na central."
                    : "Nenhum app CarPlay ou Android Auto foi identificado. Em “Outros aplicativos”, selecione o app que você já usa para conectar o celular.");
        } else {
            String[] labels = new String[displayed.size()];
            for (int i = 0; i < labels.length; i++) {
                ResolveInfo info = displayed.get(i);
                labels[i] = info.loadLabel(manager).toString();
                if (showOther) labels[i] += "\n" + info.activityInfo.packageName;
            }
            dialog.setItems(labels, (picker, index) -> {
                ResolveInfo selected = displayed.get(index);
                ComponentName target = new ComponentName(selected.activityInfo.packageName, selected.activityInfo.name);
                if (openAfterChoice && !open(launcherIntent().setComponent(target))) {
                    message("Aplicativo indisponível", "Não foi possível abrir o aplicativo na central.");
                    return;
                }
                preferences.edit().putString(key, target.flattenToString()).apply();
                if (!openAfterChoice) Toast.makeText(this, selected.loadLabel(manager) + " salvo como atalho.", Toast.LENGTH_SHORT).show();
            });
        }
        if (!showOther && !other.isEmpty()) {
            dialog.setNeutralButton("Outros aplicativos", (picker, choice) -> chooseSpecialShortcut(key, openAfterChoice, true));
        }
        dialog.show();
    }

    private Intent launcherIntent() {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private List<ResolveInfo> launcherApps() {
        List<ResolveInfo> installed = new ArrayList<>(getPackageManager().queryIntentActivities(launcherIntent(), 0));
        installed.removeIf(info -> info.activityInfo.packageName.equals(getPackageName()));
        installed.sort(Comparator.comparing(info -> info.loadLabel(getPackageManager()).toString(), String.CASE_INSENSITIVE_ORDER));
        return installed;
    }

    private void selectApp(String key, String title) {
        List<ResolveInfo> installed = launcherApps();
        if (installed.isEmpty()) {
            message("Nenhum aplicativo disponível", "Instale ou habilite o aplicativo desejado na central.");
            return;
        }
        String[] labels = new String[installed.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = installed.get(i).loadLabel(getPackageManager()).toString();
        new AlertDialog.Builder(this).setTitle(title).setItems(labels, (dialog, index) -> {
            preferences.edit().putString(key, installed.get(index).activityInfo.packageName).apply();
            Toast.makeText(this, labels[index] + " salvo como atalho.", Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Cancelar", null).show();
    }

    private BluetoothAdapter bluetoothAdapter() {
        BluetoothManager manager = getSystemService(BluetoothManager.class);
        return manager == null ? null : manager.getAdapter();
    }

    private boolean canConnectBluetooth() {
        return Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void selectBluetooth() {
        BluetoothAdapter adapter = bluetoothAdapter();
        if (adapter != null && !canConnectBluetooth()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, OBD_BLUETOOTH_PERMISSION);
            return;
        }
        if (adapter == null || !adapter.isEnabled()) {
            showPairing("Bluetooth indisponível", "Ative o Bluetooth da central para buscar o adaptador.");
            return;
        }
        menu("OBD2 Bluetooth",
                new String[]{"Adaptadores pareados", "Buscar Bluetooth clássico", "Buscar Bluetooth LE", "Parear no Android"},
                () -> selectBondedObd(adapter), () -> discoverObd(false), () -> discoverObd(true),
                this::openBluetoothSettings);
    }

    private void discoverObd(boolean lowEnergy) {
        BluetoothAdapter adapter = bluetoothAdapter();
        if (adapter == null || !canConnectBluetooth() || !adapter.isEnabled()) {
            selectBluetooth();
            return;
        }
        discoverLowEnergy = lowEnergy;
        if (!canDiscoverObd()) {
            String[] permissions = Build.VERSION.SDK_INT >= 31
                    ? new String[]{Manifest.permission.BLUETOOTH_SCAN}
                    : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
            requestPermissions(permissions, OBD_DISCOVERY_PERMISSION);
            return;
        }
        if (Build.VERSION.SDK_INT < 31 && Settings.Secure.getInt(getContentResolver(),
                Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF) == Settings.Secure.LOCATION_MODE_OFF) {
            new AlertDialog.Builder(this).setTitle("Ative a localização")
                    .setMessage("Esta versão do Android usa a localização do sistema para buscar dispositivos Bluetooth próximos.")
                    .setPositiveButton("Abrir configurações", (d, w) ->
                            open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Cancelar", null).show();
            return;
        }
        if (obdDiscovery != null) obdDiscovery.close();
        obdDiscovery = new ObdBluetoothDiscovery(this, adapter, lowEnergy, device -> {
            if (lowEnergy) begin(new ObdBleTransport(this, device));
            else if (device.getBondState() == BluetoothDevice.BOND_BONDED) connectObdBluetooth(adapter, device);
            else pairFoundObd(device);
        });
        obdDiscovery.show();
    }

    private boolean canDiscoverObd() {
        return Build.VERSION.SDK_INT >= 31
                ? checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                : checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void pairFoundObd(BluetoothDevice device) {
        new AlertDialog.Builder(this).setTitle("Parear adaptador")
                .setMessage("O Painel tenta 01234 e, se essa tentativa falhar, tenta 0000. Se a central pedir confirmação, siga o aviso do Android.")
                .setPositiveButton("Parear", (dialog, choice) -> {
                    if (obdPairing != null) obdPairing.close();
                    obdPairing = new ObdPairing(this, device,
                            () -> {
                                if (resumed && page == DIAGNOSTICS) connectObdBluetooth(bluetoothAdapter(), device);
                            },
                            () -> {
                                if (resumed && page == DIAGNOSTICS) showPairing("Pareamento não concluído",
                                        "Use o Bluetooth da central. O manual da linha HHOBD indica 1234 ou 0000.");
                            });
                    obdPairing.start();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void selectBondedObd(BluetoothAdapter adapter) {
        List<BluetoothDevice> devices = new ArrayList<>(adapter.getBondedDevices());
        if (devices.isEmpty()) {
            showPairing("Nenhum adaptador pareado", "Ligue o adaptador, escolha o nome dele no Bluetooth do Android e informe o PIN indicado pelo fabricante. Depois, volte a Diagnóstico e toque em OBD2 Bluetooth.");
            return;
        }
        String[] labels = new String[devices.size()];
        for (int i = 0; i < labels.length; i++) {
            BluetoothDevice device = devices.get(i);
            String name = ObdBluetoothDiscovery.cleanName(device.getName());
            labels[i] = (name.isEmpty() ? "Dispositivo Bluetooth" : name) + " · " + device.getAddress();
        }
        String rememberedAddress = preferences.getString("obd_bluetooth_adapter", "");
        BluetoothDevice remembered = null;
        for (BluetoothDevice device : devices) {
            if (rememberedAddress.equals(device.getAddress())) {
                remembered = device;
                break;
            }
        }
        BluetoothDevice last = remembered;
        AlertDialog.Builder picker = new AlertDialog.Builder(this)
                .setTitle("Adaptador OBD2 Bluetooth clássico")
                .setItems(labels, (dialog, choice) -> connectObdBluetooth(adapter, devices.get(choice)))
                .setNeutralButton("Parear dispositivo", (dialog, choice) -> openBluetoothSettings())
                .setNegativeButton("Cancelar", null);
        if (last != null) {
            picker.setPositiveButton("Conectar ao último", (dialog, choice) -> connectObdBluetooth(adapter, last));
        }
        picker.show();
    }

    private void connectObdBluetooth(BluetoothAdapter adapter, BluetoothDevice device) {
        try {
            BluetoothSocket socket = device.createRfcommSocketToServiceRecord(SERIAL);
            begin(new ObdSession.Transport() {
                public void connect() throws IOException {
                    if (Build.VERSION.SDK_INT < 31) adapter.cancelDiscovery();
                    socket.connect();
                }
                public InputStream input() throws IOException { return socket.getInputStream(); }
                public OutputStream output() throws IOException { return socket.getOutputStream(); }
                public void close() throws IOException { socket.close(); }
            }, device.getAddress());
        } catch (IOException | RuntimeException failure) {
            message("Falha no Bluetooth", "Confira o pareamento e se o adaptador oferece Bluetooth clássico SPP.");
        }
    }

    private void showPairing(String title, String details) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(details)
                .setPositiveButton("Abrir Bluetooth", (dialog, choice) -> openBluetoothSettings())
                .setNegativeButton("Cancelar", null).show();
    }

    private void selectWifi() {
        LinearLayout fields = column();
        fields.setPadding(dp(22), 0, dp(22), 0);
        fields.addView(label("Conecte a central à rede do adaptador. Use o IP e a porta informados no manual.", 14, WHITE, false));
        EditText host = new EditText(this);
        host.setSingleLine(true);
        host.setHint("Endereço IP");
        host.setInputType(InputType.TYPE_CLASS_PHONE);
        host.setText(preferences.getString("host", "192.168.0.10"));
        fields.addView(host);
        EditText port = new EditText(this);
        port.setSingleLine(true);
        port.setHint("Porta");
        port.setInputType(InputType.TYPE_CLASS_NUMBER);
        port.setText(preferences.getString("port", "35000"));
        fields.addView(port);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Adaptador OBD2 Wi-Fi")
                .setView(fields).setNegativeButton("Cancelar", null).setPositiveButton("Conectar", null).create();
        dialog.setOnShowListener(event -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String ip = host.getText().toString().trim();
            String portText = port.getText().toString().trim();
            if (!validIp(ip)) {
                host.setError("Informe um endereço IPv4 válido.");
                return;
            }
            int number;
            try {
                number = Integer.parseInt(portText);
                if (number < 1 || number > 65535) throw new NumberFormatException();
            } catch (NumberFormatException invalid) {
                port.setError("Informe uma porta de 1 a 65535.");
                return;
            }
            preferences.edit().putString("host", ip).putString("port", portText).apply();
            dialog.dismiss();
            Socket socket = new Socket();
            begin(new ObdSession.Transport() {
                public void connect() throws IOException { socket.connect(new InetSocketAddress(ip, number), 8000); }
                public InputStream input() throws IOException { return socket.getInputStream(); }
                public OutputStream output() throws IOException { return socket.getOutputStream(); }
                public void close() throws IOException { socket.close(); }
            });
        }));
        dialog.show();
    }

    private boolean validIp(String ip) {
        if (!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) return false;
        for (String chunk : ip.split("\\.")) if (Integer.parseInt(chunk) > 255) return false;
        return true;
    }

    private void begin(ObdSession.Transport transport) {
        begin(transport, null);
    }

    private void begin(ObdSession.Transport transport, String bluetoothAddress) {
        disconnect("Conectando ao OBD2…");
        int connection = generation;
        session = new ObdSession(transport, new ObdSession.Listener() {
            public void onConnected() {
                update(connection, () -> {
                    connected = true;
                    if (bluetoothAddress != null) {
                        preferences.edit().putString("obd_bluetooth_adapter", bluetoothAddress).apply();
                    }
                    status = "OBD2 conectado";
                    scanText = "Pronto para ler códigos de falha armazenados.";
                });
            }
            public void onMetrics(EnumMap<ObdProtocol.Metric, Double> values) {
                long captured = SystemClock.elapsedRealtime();
                update(connection, () -> {
                    readings.clear();
                    readings.putAll(values);
                    trip.sample(values.get(ObdProtocol.Metric.SPEED), values.get(ObdProtocol.Metric.FUEL), captured);
                });
            }
            public void onScan(List<String> codes) {
                update(connection, () -> {
                    if (codes == null) scanText = "O veículo não retornou uma resposta válida ao escaneamento.";
                    else if (codes.isEmpty()) scanText = "Nenhum código de falha armazenado foi retornado.";
                    else scanText = "Códigos armazenados: " + android.text.TextUtils.join(", ", codes);
                });
            }
            public void onFailure(String reason) {
                update(connection, () -> {
                    disconnect("Falha na conexão OBD2");
                    scanText = reason;
                    if (page == DIAGNOSTICS) message(status, reason);
                });
            }
        });
        session.start();
    }

    private void update(int connection, Runnable action) {
        runOnUiThread(() -> {
            if (connection != generation || isDestroyed()) return;
            action.run();
            refresh();
        });
    }

    private void disconnect(String nextStatus) {
        generation++;
        if (session != null) {
            session.close();
            session = null;
        }
        readings.clear();
        trip.pause();
        connected = false;
        status = nextStatus;
        scanText = "Conecte um adaptador para ler os códigos do motor.";
        refresh();
    }

    @Override
    public void onBackPressed() {
        if (drive.map.isOpen()) drive.map.dismiss();
        else if (page != DASHBOARD) show(false);
        else super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        drive.resume();
        if (GpsProvider.permitted(this)) gps.start();
        ui.removeCallbacks(pulse);
        pulse.run();
    }

    @Override
    protected void onPause() {
        resumed = false;
        drive.pause();
        gps.stop();
        stopWeatherLocation();
        fix = null;
        ui.removeCallbacks(pulse);
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (obdDiscovery != null) obdDiscovery.close();
        if (session != null) disconnect("OBD2 desconectado");
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        out.putInt("page", page);
        super.onSaveInstanceState(out);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("show_trip", false)) show(TRIP);
        else if (Intent.CATEGORY_HOME != null && intent.hasCategory(Intent.CATEGORY_HOME)) show(DASHBOARD);
    }

    private void menu(String title, String[] labels, Runnable... choices) {
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(labels, (dialog, index) -> choices[index].run())
                .setNegativeButton("Fechar", null).show();
    }

    private void phoneMenu() {
        menu("Conectar celular", new String[]{"CarPlay", "Android Auto", "Espelhamento", "Áudio Bluetooth"},
                () -> openReceiver(CARPLAY), () -> openReceiver(ANDROID_AUTO),
                () -> openReceiver(MIRROR), this::openBluetooth);
    }

    private String receiverName(String key) {
        if (CARPLAY.equals(key)) return "CarPlay";
        if (ANDROID_AUTO.equals(key)) return "Android Auto";
        return "Espelhamento";
    }

    private void openReceiver(String key) {
        if (openSaved(key)) return;
        chooseReceiver(key, true);
    }

    private void chooseReceiver(String key, boolean launch) {
        String name = receiverName(key);
        List<ResolveInfo> installed = launcherApps();
        installed.removeIf(info -> ShortcutApps.isNavigation(info.activityInfo.packageName,
                info.loadLabel(getPackageManager()).toString()));
        installed.sort(Comparator.comparing(info ->
                !ShortcutApps.isPhoneConnection(info.loadLabel(getPackageManager()).toString())));
        String help = MIRROR.equals(key)
                ? "Selecione o receptor que oferece espelhamento. Se ele abrir no menu principal, escolha “Espelhar” nele."
                : "Selecione o receptor instalado na TS-7 que você já usa para " + name + ".";
        if (installed.isEmpty()) {
            message(name + " indisponível", "É necessário um receptor compatível instalado na central.");
            return;
        }
        new AlertDialog.Builder(this).setTitle(name).setMessage(help)
                .setPositiveButton("Escolher aplicativo", (d, w) -> pickActivity(name, key, installed, launch))
                .setNegativeButton("Cancelar", null).show();
    }

    private void chooseNavigation() {
        List<ResolveInfo> installed = launcherApps();
        installed.removeIf(info -> !ShortcutApps.isNavigation(info.activityInfo.packageName,
                info.loadLabel(getPackageManager()).toString()));
        pickActivity("Aplicativo de navegação", NAVIGATION, installed, false);
    }

    private void allApps() {
        if (openNativeLauncher(new Intent(Intent.ACTION_ALL_APPS))) return;
        if (openNativeLauncher(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))) return;
        message("Aplicativos", "A central não disponibilizou um launcher externo.");
    }

    private boolean openNativeLauncher(Intent intent) {
        PackageManager packages = getPackageManager();
        List<ResolveInfo> candidates = new ArrayList<>(packages.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY));
        candidates.removeIf(info -> getPackageName().equals(info.activityInfo.packageName));
        ResolveInfo preferred = packages.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (preferred != null) {
            ComponentName component = new ComponentName(preferred.activityInfo.packageName, preferred.activityInfo.name);
            for (ResolveInfo info : candidates) {
                if (component.getPackageName().equals(info.activityInfo.packageName)
                        && component.getClassName().equals(info.activityInfo.name)
                        && open(new Intent(intent).setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
                    return true;
                }
            }
        }
        candidates.sort(Comparator.comparing(info ->
                (info.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0));
        for (ResolveInfo info : candidates) {
            ComponentName component = new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
            if (open(new Intent(intent).setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) return true;
        }
        return false;
    }

    private void pickActivity(String title, String key, List<ResolveInfo> apps, boolean launch) {
        if (apps.isEmpty()) {
            message(title, "Nenhum aplicativo compatível foi encontrado na central.");
            return;
        }
        String[] names = new String[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            ResolveInfo info = apps.get(i);
            names[i] = info.loadLabel(getPackageManager()).toString()
                    + (key == null ? "" : "\n" + info.activityInfo.packageName);
        }
        new AlertDialog.Builder(this).setTitle(title).setItems(names, (dialog, choice) -> {
            ResolveInfo info = apps.get(choice);
            String component = new ComponentName(info.activityInfo.packageName, info.activityInfo.name)
                    .flattenToString();
            if (launch && !launchComponent(component)) {
                message(title, "Não foi possível abrir o aplicativo selecionado.");
                return;
            }
            if (key != null) {
                preferences.edit().putString(key, component).apply();
                if (!launch) Toast.makeText(this, "Atalho salvo.", Toast.LENGTH_SHORT).show();
            }
        }).setNegativeButton("Cancelar", null).show();
    }

    private boolean openSaved(String key) {
        return launchComponent(preferences.getString(key, ""));
    }

    private boolean launchComponent(String value) {
        ComponentName component = ComponentName.unflattenFromString(value);
        return component != null && open(launcherIntent().setComponent(component));
    }

    private void openMusic() {
        LinearLayout content = column();
        content.setPadding(dp(15), dp(7), dp(15), dp(9));
        content.addView(label("Controle a reprodução ou abra seu aplicativo de música.", 15, WHITE, false));
        content.addView(actions(
                mediaButton("Faixa anterior", R.drawable.ic_previous, KeyEvent.KEYCODE_MEDIA_PREVIOUS),
                mediaButton("Reproduzir", R.drawable.ic_play, KeyEvent.KEYCODE_MEDIA_PLAY),
                mediaButton("Pausar", R.drawable.ic_pause, KeyEvent.KEYCODE_MEDIA_PAUSE),
                mediaButton("Próxima faixa", R.drawable.ic_next, KeyEvent.KEYCODE_MEDIA_NEXT)));
        new AlertDialog.Builder(this).setTitle("Música").setView(content)
                .setPositiveButton("Abrir player", (picker, choice) -> {
                    if (!openSaved(ShortcutApps.MUSIC)) chooseSpecialShortcut(ShortcutApps.MUSIC, true, false);
                }).setNeutralButton("Escolher player", (picker, choice) ->
                        chooseSpecialShortcut(ShortcutApps.MUSIC, false, false))
                .setNegativeButton("Fechar", null).show();
    }

    private void buildJourney() {
        TripStore.Trip active = journey.active();
        renderedTripId = active == null ? 0 : active.id;
        renderedRecording = TripService.recording;
        tripProgress = label("", 15, WHITE, false);
        LinearLayout summary = card();
        summary.addView(label("Trajeto atual", 16, accent, true));
        summary.addView(tripProgress);
        addBlock(summary, 5);
        tripAction = action("", this::journeyAction);
        addBlock(actions(action("Voltar", () -> show(DASHBOARD)), tripAction,
                action("Registrar tanque cheio", this::registerFill)), 7);
        if (active != null && !TripService.recording) {
            addBlock(actions(action("Salvar trajeto interrompido", this::finishJourney)), 6);
        }

        List<TripStore.Fill> fills = journey.fills(10);
        LinearLayout efficiency = card();
        efficiency.addView(label("Abastecimentos", 16, accent, true));
        efficiency.addView(label("Média entre dois tanques cheios: " + quantity(fillAverage, 1, "km/L"), 16, WHITE, true));
        if (fills.size() >= 2 && fills.get(0).paid != null) {
            double perKm = fills.get(0).paid / (fills.get(0).odometer - fills.get(1).odometer);
            efficiency.addView(label("Custo no último intervalo: R$ " + String.format(BRAZIL, "%.2f/km", perKm), 14, WHITE, false));
        }
        if (fills.isEmpty()) efficiency.addView(label("Registre dois abastecimentos completos para calcular a média.", 13, MUTED, false));
        for (TripStore.Fill fill : fills) {
            String cost = fill.paid == null ? "" : String.format(BRAZIL, "  ·  R$ %.2f", fill.paid);
            efficiency.addView(label(date(fill.at) + "  ·  " + quantity(fill.odometer, 1, "km")
                    + "  ·  " + quantity(fill.litres, 2, "L") + cost, 13, MUTED, false));
        }
        addBlock(efficiency, 7);
        LinearLayout history = card();
        history.addView(label("Últimas viagens", 16, accent, true));
        List<TripStore.Trip> trips = journey.history();
        if (trips.isEmpty()) history.addView(label("Nenhuma viagem salva.", 13, MUTED, false));
        for (TripStore.Trip tripItem : trips) {
            history.addView(label(date(tripItem.started) + "  ·  " + quantity(tripItem.metres / 1000, 1, "km"),
                    14, WHITE, false));
        }
        addBlock(history, 7);
    }

    private String date(long millis) {
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, BRAZIL).format(new Date(millis));
    }

    private void refreshJourney() {
        if (garage == null && tripProgress == null) return;
        TripStore.Trip active = journey.active();
        boolean gpsFix = GpsProvider.usable(fix);
        if (garage != null) {
            Double gpsSpeed = gpsFix && fix.hasSpeed() ? fix.getSpeed() * 3.6 : null;
            Double obdSpeed = readings.get(ObdProtocol.Metric.SPEED);
            Double speed = obdSpeed == null ? gpsSpeed : obdSpeed;
            garage.updateSpeed(speed);
            garage.updateHeadlights(dashboardHeadlights());
            refreshWeather();
            garage.updateMotion(preferences.getBoolean(AIRCROSS_MOTION, true),
                    resumed && speed != null ? speed.floatValue() : 0f);
        }
        if (tripProgress == null) return;
        long sequence = active == null ? 0 : active.id;
        if (sequence != renderedTripId || renderedRecording != TripService.recording) {
            show(TRIP);
            return;
        }
        String locationStatus = !GpsProvider.permitted(this) ? "Localização não autorizada."
                : gpsFix ? "GPS com sinal." : "Aguardando sinal GPS.";
        tripProgress.setText(active == null ? locationStatus : quantity(active.metres / 1000, 2, "km") + "  ·  " + locationStatus);
        tripAction.setText(active == null ? "Iniciar viagem" : TripService.recording ? "Finalizar viagem" : "Retomar viagem");
    }

    private void journeyAction() {
        if (TripService.recording) finishJourney();
        else requireGps(true);
    }

    private void requireGps(boolean record) {
        if (!gps.available()) {
            message("GPS indisponível", "O Android da central não disponibilizou um provedor GPS.");
            return;
        }
        if (!GpsProvider.permitted(this)) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    record ? TRIP_GPS_PERMISSION : GPS_PERMISSION);
            return;
        }
        if (!gps.enabled()) {
            new AlertDialog.Builder(this).setTitle("Ative a localização")
                    .setMessage("Ative o GPS nas configurações da central e volte ao painel.")
                    .setPositiveButton("Configurações", (dialog, which) -> open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Voltar", null).show();
            return;
        }
        gps.start();
        if (!record) return;
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !preferences.getBoolean("trip_notification_prompted", false)) {
            preferences.edit().putBoolean("trip_notification_prompted", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, TRIP_NOTIFICATION_PERMISSION);
            return;
        }
        TripStore.Trip active = journey.active();
        long created = active == null ? journey.start() : 0;
        try {
            startForegroundService(new Intent(this, TripService.class));
        } catch (IllegalStateException | SecurityException problem) {
            if (created != 0) journey.discard(created);
            message("Viagem indisponível", "A central não permitiu iniciar o registro pelo GPS.");
        }
        show(TRIP);
    }

    private void finishJourney() {
        TripStore.Trip active = journey.active();
        if (active == null) return;
        journey.finish(active.id);
        stopService(new Intent(this, TripService.class));
        show(TRIP);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == WEATHER_PERMISSION) {
            refreshWeather();
            return;
        }
        if (requestCode == OBD_DISCOVERY_PERMISSION) {
            if (canDiscoverObd()) discoverObd(discoverLowEnergy);
            else message("Busca não autorizada", "Permita a busca de dispositivos próximos para localizar o adaptador.");
            return;
        }
        if (requestCode == OBD_BLUETOOTH_PERMISSION) {
            if (canConnectBluetooth()) selectBluetooth();
            else message("Bluetooth não autorizado", "Permita dispositivos próximos para conectar o adaptador OBD2 pareado.");
            return;
        }
        if (requestCode == TRIP_NOTIFICATION_PERMISSION) {
            if (results.length > 0) requireGps(true);
            return;
        }
        if (requestCode != GPS_PERMISSION && requestCode != TRIP_GPS_PERMISSION) return;
        if (GpsProvider.permitted(this)) requireGps(requestCode == TRIP_GPS_PERMISSION);
        else message("Localização não autorizada", "Ative a localização nas permissões do Garagem TS-7 para usar o GPS.");
    }

    private void registerFill() {
        LinearLayout form = column();
        form.setPadding(dp(15), 0, dp(15), dp(4));
        EditText odometer = decimalInput("Hodômetro (km)");
        EditText litres = decimalInput("Litros abastecidos");
        EditText paid = decimalInput("Valor em reais (opcional)");
        form.addView(odometer);
        form.addView(litres);
        form.addView(paid);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Registrar tanque cheio")
                .setMessage("Preencha os dados de um abastecimento completo.")
                .setView(form).setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            Double km = positiveDecimal(odometer, true);
            Double volume = positiveDecimal(litres, false);
            boolean hasCost = paid.length() > 0;
            Double cost = hasCost ? positiveDecimal(paid, true) : null;
            if (km == null || volume == null || (hasCost && cost == null)) return;
            try {
                journey.addFill(km, volume, cost);
            } catch (IllegalArgumentException invalid) {
                odometer.setError(invalid.getMessage());
                return;
            }
            fillAverage = journey.average();
            dialog.dismiss();
            show(TRIP);
        }));
        dialog.show();
    }

    private EditText decimalInput(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789,."));
        return field;
    }

    private Double positiveDecimal(EditText field, boolean allowZero) {
        try {
            String input = field.getText().toString().trim().replace(',', '.');
            if (input.length() <= 12 && input.matches("[0-9]+(\\.[0-9]+)?")) {
                double value = Double.parseDouble(input);
                if (value > 0 || allowZero) return value;
            }
        } catch (NumberFormatException ignored) {
            // Let the driver correct the amount in the field.
        }
        field.setError(allowZero ? "Informe um número válido." : "Informe um valor maior que zero.");
        return null;
    }

    @Override
    protected void onDestroy() {
        if (obdPairing != null) obdPairing.close();
        drive.close();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        drive.result(request, result, data);
    }

    void driveForResult(Intent intent, int request) {
        try { startActivityForResult(intent, request); }
        catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            message("Função indisponível", "A central não tem um aplicativo Android compatível para esta ação.");
        }
    }

    void driveMountMap(View map) {
        if (garage == null) show(DASHBOARD);
        garage.mountMap(map);
    }

    void driveUnmountMap(View map) {
        if (garage != null) garage.unmountMap(map);
    }

    void driveRequestGps() { requireGps(false); }
    Location driveFix() { return GpsProvider.usable(fix) ? fix : null; }
    LinearLayout driveColumn() {
        LinearLayout view = column();
        view.setPadding(dp(10), 0, dp(10), 0);
        return view;
    }
    Button driveButton(String text, Runnable action) { return action(text, action); }
    TextView driveLabel(String text) { return label(text, 15, WHITE, false); }
    int driveDp(int size) { return dp(size); }
    void driveMessage(String title, String text) { message(title, text); }
    void driveMenu(String title, String[] labels, Runnable... choices) { menu(title, labels, choices); }
    void driveSpeak(String text) { drive.speak(text); }
    void driveBluetooth() { openBluetooth(); }
    void driveExternalMusic() { openMusic(); }
    void driveMedia(int code) { mediaKey(code); }
    boolean driveOpen(Intent intent) { return open(intent); }

    void driveDestination(double latitude, double longitude) {
        String coords = latitude + "," + longitude;
        if (!open(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(coords)))) &&
            !open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + coords)))) {
            message("Navegação indisponível", "Instale um app de mapas ou abra o Mapa da Garagem.");
        }
    }

    private LinearLayout row() { return new LinearLayout(this); }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout card() {
        LinearLayout view = column();
        view.setPadding(dp(10), dp(4), dp(10), dp(4));
        view.setBackground(shape(PANELS[theme]));
        return view;
    }

    private GradientDrawable shape(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(12));
        drawable.setStroke(dp(1), (accent & 0x00ffffff) | 0x48000000);
        return drawable;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button action(String name, Runnable click) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(name);
        button.setTextSize(13);
        button.setTextColor(WHITE);
        button.setPadding(dp(5), 0, dp(5), 0);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffffff), shape(PANELS[theme]), null));
        button.setOnClickListener(view -> click.run());
        return button;
    }

    private Button mediaButton(String description, int iconId, int keyCode) {
        Button button = action("", () -> mediaKey(keyCode));
        button.setContentDescription(description);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{shape(PANELS[theme]), getDrawable(iconId)});
        layers.setLayerSize(1, dp(23), dp(23));
        layers.setLayerGravity(1, Gravity.CENTER);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffffff), layers, null));
        return button;
    }

    private LinearLayout actions(Button... buttons) {
        LinearLayout line = row();
        for (Button button : buttons) {
            LinearLayout.LayoutParams params = weighted();
            params.height = dp(44);
            line.addView(button, params);
        }
        return line;
    }

    private LinearLayout.LayoutParams weighted() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMarginEnd(dp(4));
        return params;
    }

    private void addBlock(View view, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(gap);
        root.addView(view, params);
    }

    private void message(String title, String text) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("OK", null).show();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
