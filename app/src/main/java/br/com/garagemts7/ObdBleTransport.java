package br.com.garagemts7;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.os.Build;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class ObdBleTransport implements ObdSession.Transport {
    private static final UUID SUBSCRIPTION = bluetoothUuid("2902");
    private static final int EOF = -1;
    private static final String[][] UART_PROFILES = {
            {"fff0", "fff1", "fff2"},
            {"ffe0", "ffe1", "ffe1"},
            {"18f0", "2af0", "2af1"},
            {"6e400001-b5a3-f393-e0a9-e50e24dcca9e",
                    "6e400003-b5a3-f393-e0a9-e50e24dcca9e",
                    "6e400002-b5a3-f393-e0a9-e50e24dcca9e"}
    };

    private final Context context;
    private final BluetoothDevice device;
    private final CompletableFuture<Void> connected = new CompletableFuture<>();
    private final ArrayBlockingQueue<Integer> received = new ArrayBlockingQueue<>(8192);
    private volatile BluetoothGatt gatt;
    private volatile BluetoothGattCharacteristic transmit;
    private volatile BluetoothGattCharacteristic receive;
    private volatile CompletableFuture<Void> writeResult;
    private volatile boolean closed;

    ObdBleTransport(Context context, BluetoothDevice device) {
        this.context = context.getApplicationContext();
        this.device = device;
    }

    @Override public void connect() throws IOException {
        try {
            synchronized (this) {
                if (closed) throw new IOException("Conexão Bluetooth LE encerrada.");
                gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE);
                if (gatt == null) throw new IOException("O Android não iniciou a conexão Bluetooth LE.");
            }
            await(connected, 8, "O adaptador não respondeu à conexão Bluetooth LE.");
        } catch (RuntimeException error) {
            throw new IOException("Não foi possível abrir o Bluetooth LE.", error);
        }
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt link, int status, int state) {
            if (closed) return;
            if (status != BluetoothGatt.GATT_SUCCESS || state == BluetoothProfile.STATE_DISCONNECTED) {
                fail("O adaptador Bluetooth LE desconectou. Desconecte o Car Scanner e tente novamente.");
            } else if (state == BluetoothProfile.STATE_CONNECTED && !link.discoverServices()) {
                fail("Não foi possível consultar os serviços Bluetooth LE.");
            }
        }

        @Override public void onServicesDiscovered(BluetoothGatt link, int status) {
            if (closed) return;
            if (status != BluetoothGatt.GATT_SUCCESS || !subscribe(link)) {
                fail("O dispositivo não expôs um serviço serial ELM327 Bluetooth LE compatível.");
            }
        }

        @Override public void onDescriptorWrite(BluetoothGatt link, BluetoothGattDescriptor descriptor, int status) {
            if (closed || !SUBSCRIPTION.equals(descriptor.getUuid())) return;
            if (status == BluetoothGatt.GATT_SUCCESS) connected.complete(null);
            else fail("O adaptador recusou as notificações Bluetooth LE.");
        }

        @Override public void onCharacteristicChanged(BluetoothGatt link, BluetoothGattCharacteristic characteristic) {
            accept(characteristic, characteristic.getValue());
        }

        @Override public void onCharacteristicChanged(BluetoothGatt link, BluetoothGattCharacteristic characteristic,
                                                       byte[] value) {
            accept(characteristic, value);
        }

        @Override public void onCharacteristicWrite(BluetoothGatt link, BluetoothGattCharacteristic characteristic, int status) {
            CompletableFuture<Void> pending = writeResult;
            if (characteristic != transmit || pending == null) return;
            if (status == BluetoothGatt.GATT_SUCCESS) pending.complete(null);
            else pending.completeExceptionally(new IOException("O adaptador recusou o comando Bluetooth LE."));
        }
    };

    private boolean subscribe(BluetoothGatt link) {
        try {
            for (String[] profile : UART_PROFILES) {
                BluetoothGattService service = link.getService(bluetoothUuid(profile[0]));
                if (service == null) continue;
                BluetoothGattCharacteristic rx = service.getCharacteristic(bluetoothUuid(profile[1]));
                BluetoothGattCharacteristic tx = service.getCharacteristic(bluetoothUuid(profile[2]));
                if (rx == null || tx == null) continue;
                int properties = rx.getProperties();
                boolean notify = (properties & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0;
                boolean indicate = (properties & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0;
                if ((!notify && !indicate) || (tx.getProperties() & (BluetoothGattCharacteristic.PROPERTY_WRITE
                        | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) == 0) continue;
                BluetoothGattDescriptor descriptor = rx.getDescriptor(SUBSCRIPTION);
                if (descriptor == null || !link.setCharacteristicNotification(rx, true)) continue;
                receive = rx;
                transmit = tx;
                byte[] value = notify ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        : BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
                if (Build.VERSION.SDK_INT >= 33) {
                    return link.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS;
                }
                return descriptor.setValue(value) && link.writeDescriptor(descriptor);
            }
        } catch (RuntimeException unavailable) {
            return false;
        }
        return false;
    }

    private void accept(BluetoothGattCharacteristic characteristic, byte[] value) {
        if (closed || characteristic != receive || value == null) return;
        for (byte item : value) {
            if (!received.offer(item & 0xff)) {
                fail("O adaptador enviou dados em excesso.");
                return;
            }
        }
    }

    @Override public InputStream input() {
        return new InputStream() {
            @Override public int read() throws IOException {
                try {
                    int value = received.take();
                    if (value == EOF) received.offer(EOF);
                    return value;
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Leitura Bluetooth LE interrompida.", interrupted);
                }
            }
        };
    }

    @Override public OutputStream output() {
        return new OutputStream() {
            @Override public void write(int value) throws IOException {
                write(new byte[]{(byte) value}, 0, 1);
            }

            @Override public void write(byte[] data, int offset, int count) throws IOException {
                for (int i = 0; i < count; i += 20) {
                    send(Arrays.copyOfRange(data, offset + i, offset + i + Math.min(20, count - i)));
                }
            }
        };
    }

    private void send(byte[] bytes) throws IOException {
        BluetoothGatt link = gatt;
        BluetoothGattCharacteristic tx = transmit;
        if (closed || link == null || tx == null) throw new IOException("Bluetooth LE desconectado.");
        int type = (tx.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        CompletableFuture<Void> pending = new CompletableFuture<>();
        writeResult = pending;
        try {
            boolean accepted;
            if (Build.VERSION.SDK_INT >= 33) {
                accepted = link.writeCharacteristic(tx, bytes, type) == BluetoothStatusCodes.SUCCESS;
            } else {
                tx.setWriteType(type);
                accepted = tx.setValue(bytes) && link.writeCharacteristic(tx);
            }
            if (!accepted) throw new IOException("O Android recusou o envio Bluetooth LE.");
            await(pending, 3, "Tempo esgotado ao enviar comando Bluetooth LE.");
        } catch (RuntimeException error) {
            throw new IOException("Falha ao transmitir ao adaptador Bluetooth LE.", error);
        } finally {
            writeResult = null;
        }
    }

    private static void await(CompletableFuture<Void> result, int seconds, String timeout) throws IOException {
        try {
            result.get(seconds, TimeUnit.SECONDS);
        } catch (TimeoutException expired) {
            throw new IOException(timeout, expired);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Conexão Bluetooth LE interrompida.", interrupted);
        } catch (ExecutionException failure) {
            throw new IOException(failure.getCause().getMessage(), failure.getCause());
        }
    }

    private void fail(String reason) {
        IOException error = new IOException(reason);
        connected.completeExceptionally(error);
        CompletableFuture<Void> pending = writeResult;
        if (pending != null) pending.completeExceptionally(error);
        close();
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        connected.completeExceptionally(new IOException("Conexão Bluetooth LE encerrada."));
        CompletableFuture<Void> pending = writeResult;
        if (pending != null) pending.completeExceptionally(new IOException("Conexão Bluetooth LE encerrada."));
        received.clear();
        received.offer(EOF);
        if (gatt != null) {
            try { gatt.close(); } catch (RuntimeException ignored) {}
            gatt = null;
        }
    }

    private static UUID bluetoothUuid(String value) {
        return UUID.fromString(value.length() == 4 ? "0000" + value + "-0000-1000-8000-00805f9b34fb" : value);
    }
}
