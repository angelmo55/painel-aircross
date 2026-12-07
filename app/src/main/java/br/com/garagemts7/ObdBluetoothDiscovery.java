package br.com.garagemts7;

import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class ObdBluetoothDiscovery {
    private final MainActivity host;
    private final BluetoothAdapter adapter;
    private final boolean lowEnergy;
    private final Consumer<BluetoothDevice> onDevice;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<BluetoothDevice> devices = new ArrayList<>();
    private final Runnable timeout = () -> finishScan("Busca concluída.");
    private ArrayAdapter<String> rows;
    private TextView status;
    private AlertDialog dialog;
    private boolean registered;
    private boolean classicStarted;
    private BluetoothLeScanner scanner;

    ObdBluetoothDiscovery(MainActivity host, BluetoothAdapter adapter, boolean lowEnergy,
                          Consumer<BluetoothDevice> onDevice) {
        this.host = host;
        this.adapter = adapter;
        this.lowEnergy = lowEnergy;
        this.onDevice = onDevice;
    }

    void show() {
        LinearLayout content = host.driveColumn();
        status = host.driveLabel("Buscando por até 15 segundos. Mantenha o adaptador ligado.");
        content.addView(status);
        ListView list = new ListView(host);
        rows = new ArrayAdapter<>(host, android.R.layout.simple_list_item_1);
        list.setAdapter(rows);
        list.setOnItemClickListener((parent, view, position, id) -> {
            BluetoothDevice device = devices.get(position);
            close();
            onDevice.accept(device);
        });
        content.addView(list, new LinearLayout.LayoutParams(-1, host.driveDp(132)));
        dialog = new AlertDialog.Builder(host).setTitle(lowEnergy ? "Buscar OBD2 Bluetooth LE" : "Buscar OBD2 Bluetooth clássico")
                .setView(content).setNegativeButton("Fechar", null).create();
        dialog.setOnDismissListener(ignored -> { dialog = null; stopScan(); });
        dialog.show();
        try {
            if (lowEnergy) {
                scanner = adapter.getBluetoothLeScanner();
                if (scanner == null) {
                    finishScan("Esta central não disponibilizou uma busca Bluetooth LE.");
                    return;
                }
                scanner.startScan(scanCallback);
            } else {
                IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_FOUND);
                filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
                if (Build.VERSION.SDK_INT >= 33) host.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                else host.registerReceiver(receiver, filter);
                registered = true;
                classicStarted = adapter.startDiscovery();
                if (!classicStarted) {
                    finishScan("A central não iniciou a busca Bluetooth do Android. Use o pareamento nativo.");
                    return;
                }
            }
            ui.postDelayed(timeout, 15_000);
        } catch (RuntimeException unavailable) {
            finishScan("Busca indisponível. Confira o Bluetooth e as permissões da central.");
        }
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(intent.getAction())) {
                finishScan("Busca concluída.");
            } else if (BluetoothDevice.ACTION_FOUND.equals(intent.getAction())) {
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                add(device, intent.getStringExtra(BluetoothDevice.EXTRA_NAME));
            }
        }
    };

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult result) {
            String name = result.getScanRecord() == null ? null : result.getScanRecord().getDeviceName();
            ui.post(() -> { if (scanner != null) add(result.getDevice(), name); });
        }
        @Override public void onScanFailed(int errorCode) {
            ui.post(() -> finishScan("A busca Bluetooth LE falhou. Código do Android: " + errorCode));
        }
    };

    private void add(BluetoothDevice device, String advertisedName) {
        if (dialog == null || device == null || devices.contains(device)) return;
        try {
            String name = cleanName(advertisedName == null ? device.getName() : advertisedName);
            if (name.isEmpty()) return;
            String label = name + " · " + device.getAddress();
            String normalized = name.toLowerCase(java.util.Locale.ROOT);
            if (normalized.contains("obd") || normalized.contains("elm") || normalized.contains("vlink")) {
                devices.add(0, device);
                rows.insert(label, 0);
            } else {
                devices.add(device);
                rows.add(label);
            }
        } catch (SecurityException ignored) {
            finishScan("A permissão de dispositivos próximos foi retirada.");
        }
    }

    static String cleanName(String name) {
        return name == null ? "" : name.replaceAll("[\\p{Cntrl}\uFFFE\uFFFF]", "").trim();
    }

    private void finishScan(String message) {
        stopScan();
        if (dialog == null) return;
        if (devices.isEmpty() && "Busca concluída.".equals(message)) {
            status.setText("Nenhum dispositivo identificado. Desconecte o Car Scanner, ligue o adaptador e tente novamente.");
        } else {
            status.setText(message + (devices.isEmpty() ? "" : " Selecione o seu adaptador."));
        }
    }

    private void stopScan() {
        ui.removeCallbacks(timeout);
        if (registered) {
            registered = false;
            host.unregisterReceiver(receiver);
        }
        if (classicStarted) {
            classicStarted = false;
            try { adapter.cancelDiscovery(); } catch (SecurityException ignored) {}
        }
        if (scanner != null) {
            BluetoothLeScanner running = scanner;
            scanner = null;
            try { running.stopScan(scanCallback); } catch (RuntimeException ignored) {}
        }
    }

    void close() {
        stopScan();
        if (dialog != null) dialog.dismiss();
    }
}
