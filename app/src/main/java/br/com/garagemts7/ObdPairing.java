package br.com.garagemts7;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.nio.charset.StandardCharsets;

/** One user-initiated bond, scoped to the selected Bluetooth device. */
final class ObdPairing extends BroadcastReceiver {
    private static final String[] PINS = {"01234", "0000"};
    private final Context context;
    private final BluetoothDevice device;
    private final Runnable onPaired;
    private final Runnable onFailure;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::close;
    private final Runnable retry = this::beginBond;
    private boolean listening;
    private boolean pinSubmitted;
    private boolean pinAttempted;
    private int attempt;

    ObdPairing(Context context, BluetoothDevice device, Runnable onPaired, Runnable onFailure) {
        this.context = context;
        this.device = device;
        this.onPaired = onPaired;
        this.onFailure = onFailure;
    }

    void start() {
        IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_PAIRING_REQUEST);
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(this, filter, Context.RECEIVER_EXPORTED);
            else context.registerReceiver(this, filter);
            listening = true;
            ui.postDelayed(timeout, 75_000);
            beginBond();
        } catch (RuntimeException unavailable) {
            close();
            onFailure.run();
        }
    }

    private void beginBond() {
        if (!listening) return;
        try {
            if (device.createBond()) return;
        } catch (RuntimeException ignored) {}
        close();
        onFailure.run();
    }

    @Override public void onReceive(Context ignored, Intent intent) {
        BluetoothDevice target = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        if (!listening || !device.equals(target)) return;
        if (BluetoothDevice.ACTION_PAIRING_REQUEST.equals(intent.getAction())) {
            int variant = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1);
            if (pinAttempted || variant != BluetoothDevice.PAIRING_VARIANT_PIN) return;
            pinAttempted = true;
            try {
                pinSubmitted = device.setPin(PINS[attempt].getBytes(StandardCharsets.US_ASCII));
            } catch (RuntimeException denied) {
                // Android can still show its own pairing prompt.
            }
            return;
        }
        int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
        if (state == BluetoothDevice.BOND_BONDED) {
            close();
            onPaired.run();
        } else if (state == BluetoothDevice.BOND_NONE
                && intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, -1) == BluetoothDevice.BOND_BONDING) {
            if (pinSubmitted && attempt == 0) {
                attempt++;
                pinSubmitted = false;
                pinAttempted = false;
                ui.postDelayed(retry, 450);
            } else {
                close();
                onFailure.run();
            }
        }
    }

    void close() {
        ui.removeCallbacks(timeout);
        ui.removeCallbacks(retry);
        if (listening) {
            listening = false;
            context.unregisterReceiver(this);
        }
    }
}
