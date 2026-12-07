package br.com.garagemts7;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class ObdProtocol {
    enum Metric {
        RPM("Rotação do motor", "rpm", 0x0C, 2),
        SPEED("Velocidade", "km/h", 0x0D, 1),
        COOLANT("Temperatura do motor", "°C", 0x05, 1),
        INTAKE("Temperatura da admissão", "°C", 0x0F, 1),
        LOAD("Carga do motor", "%", 0x04, 1),
        THROTTLE("Posição da borboleta", "%", 0x11, 1),
        MAP("Pressão de admissão", "kPa", 0x0B, 1),
        FUEL_LEVEL("Nível de combustível", "%", 0x2F, 1),
        VOLTAGE("Tensão da ECU", "V", 0x42, 2),
        FUEL("Taxa de combustível", "L/h", 0x5E, 2);

        final String label;
        final String unit;
        final int pid;
        final int bytes;

        Metric(String label, String unit, int pid, int bytes) {
            this.label = label;
            this.unit = unit;
            this.pid = pid;
            this.bytes = bytes;
        }

        String command() {
            return String.format(Locale.ROOT, "01%02X", pid);
        }

        Double decode(String response) {
            String prefix = String.format(Locale.ROOT, "41%02X", pid);
            for (String frame : frames(response)) {
                if (!frame.startsWith(prefix) || frame.length() < 4 + bytes * 2) {
                    continue;
                }
                int raw = Integer.parseInt(frame.substring(4, 4 + bytes * 2), 16);
                switch (this) {
                    case COOLANT:
                    case INTAKE: return (double) (raw - 40);
                    case LOAD:
                    case THROTTLE:
                    case FUEL_LEVEL: return raw * 100.0 / 255;
                    case VOLTAGE: return raw / 1000.0;
                    case FUEL: return raw * 0.05;
                    case RPM: return raw / 4.0;
                    default: return (double) raw;
                }
            }
            return null;
        }
    }

    static boolean hasVehicleResponse(String response) {
        for (String frame : frames(response)) {
            if (frame.startsWith("4100") && frame.length() >= 12) {
                return true;
            }
        }
        return false;
    }

    static boolean supports(String response, int base, int pid) {
        String prefix = String.format(Locale.ROOT, "41%02X", base);
        int offset = pid - base;
        if (offset < 1 || offset > 32) return false;
        for (String frame : frames(response)) {
            if (frame.startsWith(prefix) && frame.length() >= 12) {
                long bitmap = Long.parseLong(frame.substring(4, 12), 16);
                if ((bitmap & (1L << (32 - offset))) != 0) return true;
            }
        }
        return false;
    }

    static List<String> faultCodes(String response, boolean canProtocol) {
        Set<String> codes = new LinkedHashSet<>();
        boolean validFrame = false;
        for (String frame : frames(response)) {
            if (!frame.startsWith("43")) continue;
            int first = canProtocol ? 4 : 2;
            if (frame.length() < first || (frame.length() - first) % 4 != 0) continue;
            int count = (frame.length() - first) / 4;
            if (canProtocol) {
                int reported = Integer.parseInt(frame.substring(2, 4), 16);
                if (reported > count) continue;
                count = reported;
            }
            validFrame = true;
            for (int index = 0; index < count; index++) {
                int start = first + index * 4;
                int raw = Integer.parseInt(frame.substring(start, start + 4), 16);
                if (raw == 0) continue;
                codes.add(String.format(Locale.ROOT, "%c%04X", "PCBU".charAt(raw >> 14), raw & 0x3FFF));
            }
        }
        return validFrame ? new ArrayList<>(codes) : null;
    }

    private static List<String> frames(String response) {
        List<String> result = new ArrayList<>();
        StringBuilder indexed = null;
        for (String line : response.toUpperCase(Locale.ROOT).split("[\r\n]+")) {
            String clean = line.replaceAll("\\s+", "");
            if (clean.matches("[0-9A-F]:[0-9A-F]+")) {
                if (clean.startsWith("0:")) {
                    if (indexed != null) result.add(indexed.toString());
                    indexed = new StringBuilder();
                }
                if (indexed != null) indexed.append(clean.substring(2));
            } else if (clean.matches("([0-9A-F]{2})+")) {
                if (indexed != null) {
                    result.add(indexed.toString());
                    indexed = null;
                }
                result.add(clean);
            }
        }
        if (indexed != null) result.add(indexed.toString());
        return result;
    }

}
