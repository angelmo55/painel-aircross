package br.com.garagemts7;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

final class DriveNet {
    static final String AGENT = "GaragemTS7/1.2 (br.com.garagemts7)";

    static HttpURLConnection connection(String address) throws IOException {
        URL url = new URL(address);
        if (!"https".equals(url.getProtocol())) throw new IOException("Use HTTPS.");
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setConnectTimeout(7500);
        con.setReadTimeout(8500);
        con.setInstanceFollowRedirects(false);
        con.setRequestProperty("User-Agent", AGENT);
        return con;
    }

    static String text(String address, int limit) throws IOException {
        HttpURLConnection con = connection(address);
        try (InputStream stream = con.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            for (int n; (n = stream.read(buffer)) != -1;) {
                if (out.size() + n > limit) throw new IOException("Resposta muito grande.");
                out.write(buffer,0,n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            con.disconnect();
        }
    }

    private DriveNet() {}
}
