package br.com.garagemts7;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

final class ObdSession implements Closeable {
    interface Transport extends Closeable {
        void connect() throws IOException;
        InputStream input() throws IOException;
        OutputStream output() throws IOException;
    }

    interface Listener {
        void onConnected();
        void onMetrics(EnumMap<ObdProtocol.Metric, Double> metrics);
        void onScan(List<String> codes);
        void onFailure(String message);
    }

    private final Transport transport;
    private final Listener listener;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final Thread worker = new Thread(this::poll, "OBD2");
    private volatile boolean closed;
    private volatile boolean scanRequested;
    private InputStream input;
    private OutputStream output;

    ObdSession(Transport transport, Listener listener) {
        this.transport = transport;
        this.listener = listener;
    }

    void start() {
        worker.start();
    }

    void scan() {
        scanRequested = true;
    }

    private void poll() {
        try {
            ScheduledFuture<?> deadline = timer.schedule(this::closeTransport, 10, TimeUnit.SECONDS);
            try {
                transport.connect();
                input = transport.input();
                output = transport.output();
            } finally {
                deadline.cancel(false);
            }
            command("ATZ", 4000);
            for (String setting : new String[]{"ATE0", "ATL0", "ATS0", "ATH0", "ATSP0"}) {
                if (!command(setting, 3000).contains("OK")) {
                    throw new IOException("O adaptador não aceitou a configuração ELM327.");
                }
            }
            String supported00 = command("0100", 16000);
            if (!ObdProtocol.hasVehicleResponse(supported00)) {
                throw new IOException("Sem resposta do veículo. Confira a ignição e o adaptador.");
            }
            String protocol = command("ATDPN", 3000);
            boolean canProtocol = protocol.matches("(?s).*?(?:^|[\r\n])A?[6-9A](?:[\r\n]|$).*");
            String supported20 = "";
            String supported40 = "";
            if (ObdProtocol.supports(supported00, 0, 0x20)) {
                supported20 = command("0120", 3500);
                if (ObdProtocol.supports(supported20, 0x20, 0x40)) {
                    supported40 = command("0140", 3500);
                }
            }
            listener.onConnected();
            while (!closed) {
                if (scanRequested) {
                    scanRequested = false;
                    listener.onScan(ObdProtocol.faultCodes(command("03", 7000), canProtocol));
                }
                EnumMap<ObdProtocol.Metric, Double> readings = new EnumMap<>(ObdProtocol.Metric.class);
                for (ObdProtocol.Metric metric : ObdProtocol.Metric.values()) {
                    boolean supported = metric.pid <= 0x20
                            ? ObdProtocol.supports(supported00, 0, metric.pid)
                            : metric.pid <= 0x40
                                ? ObdProtocol.supports(supported20, 0x20, metric.pid)
                                : ObdProtocol.supports(supported40, 0x40, metric.pid);
                    if (supported) readings.put(metric, metric.decode(command(metric.command(), 4500)));
                }
                listener.onMetrics(readings);
                Thread.sleep(850);
            }
        } catch (IOException | RuntimeException failure) {
            if (!closed) listener.onFailure(failure.getMessage() == null
                    ? "Conexão OBD2 interrompida." : failure.getMessage());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            close();
        }
    }

    private String command(String request, int timeoutMs) throws IOException {
        if (closed) throw new IOException("Conexão encerrada.");
        ScheduledFuture<?> deadline = timer.schedule(this::closeTransport, timeoutMs, TimeUnit.MILLISECONDS);
        try {
            output.write((request + "\r").getBytes(StandardCharsets.US_ASCII));
            output.flush();
            StringBuilder result = new StringBuilder();
            while (result.length() < 4096) {
                int value = input.read();
                if (value == '>') return result.toString().toUpperCase(Locale.ROOT);
                if (value < 0) break;
                result.append((char) value);
            }
            throw new IOException("O adaptador deixou de responder.");
        } finally {
            deadline.cancel(false);
        }
    }

    @Override
    public void close() {
        closed = true;
        timer.shutdownNow();
        worker.interrupt();
        closeTransport();
    }

    private void closeTransport() {
        try {
            transport.close();
        } catch (IOException ignored) {
            // Some adapters already close their socket after a timeout.
        }
    }
}
