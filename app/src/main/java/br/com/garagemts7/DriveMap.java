package br.com.garagemts7;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.location.Location;
import android.location.Address;
import android.location.Geocoder;
import android.os.Build;
import android.net.Uri;
import android.view.View;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

final class DriveMap {
    private final MainActivity host;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Map<String, JSONArray> cache = new LinkedHashMap<>();
    private WebView web;
    private LinearLayout mapScreen;
    private EditText search;
    private TextView status;
    private TextView gpsState;
    private LinearLayout routeTools;
    private String[] directions = {};
    private double[] destination;
    private Button guidanceButton;
    private boolean guiding;
    private int nextManeuver;
    private String routeSummary;
    private final List<double[]> maneuverPoints = new ArrayList<>();
    private final float[] maneuverDistance = new float[1];
    private double[] routeOrigin;
    private final ArrayList<String> pending = new ArrayList<>();
    private boolean ready;
    private boolean busy;
    private long lastSearch;
    private double lastLat = Double.NaN, lastLon = Double.NaN;
    private float lastBearing = Float.NaN;

    DriveMap(MainActivity host) {this.host=host;}

    void show(String query) {
        if (isOpen()) return;
        LinearLayout content = host.driveColumn();
        android.graphics.drawable.GradientDrawable body = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff152638, 0xff0b1521});
        body.setCornerRadius(host.driveDp(11));
        body.setStroke(host.driveDp(1), 0xff28516b);
        content.setBackground(body);
        content.setClipToOutline(true);
        content.setPadding(host.driveDp(12), host.driveDp(4), host.driveDp(12), host.driveDp(6));
        content.setFocusableInTouchMode(true);
        LinearLayout bar = new LinearLayout(host);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(host.driveButton("Voltar ao carro", this::dismiss));
        search = new EditText(host);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setHint("Rua, número, bairro, cidade ou CEP");
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            searchDestination();
            return true;
        });
        bar.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(host.driveButton("Buscar", this::searchDestination));
        bar.addView(host.driveButton("Próximos", () -> new AlertDialog.Builder(host)
                .setTitle("Locais próximos").setItems(new String[]{"Postos", "Restaurantes", "Estacionamentos"},
                        (d, i) -> find(new String[]{"posto de combustível", "restaurante", "estacionamento"}[i], "perto")).show()));
        content.addView(bar);
        LinearLayout info = new LinearLayout(host);
        info.setGravity(Gravity.CENTER_VERTICAL);
        status = host.driveLabel("Mapa online");
        status.setMaxLines(2);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        gpsState = host.driveLabel("");
        info.addView(gpsState);
        info.addView(host.driveButton("Origem", this::chooseOrigin));
        info.addView(host.driveButton("Minha posição", () -> {
            if (host.driveFix() == null) {
                host.driveRequestGps();
                return;
            }
            js("locate()");
        }));
        content.addView(info);
        try {web=new WebView(host);}
        catch(RuntimeException unavailable){host.driveMessage("Mapa da Garagem","WebView indisponível na central.");return;}
        web.setBackgroundColor(Color.rgb(20,33,51));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setUserAgentString(DriveNet.AGENT);
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView view,String url){
                if(web!=view)return;
                ready=true;
                for(String call:pending)web.evaluateJavascript(call,null);
                pending.clear();
                tick();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request){
                if("https://www.openstreetmap.org/copyright".equals(request.getUrl().toString()))
                    host.driveOpen(new Intent(Intent.ACTION_VIEW,request.getUrl()));
                return true;
            }
        });
        content.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        routeTools = new LinearLayout(host);
        routeTools.setGravity(Gravity.END);
        guidanceButton = host.driveButton("Iniciar rota", this::toggleGuidance);
        addRouteButton(guidanceButton);
        addRouteButton(host.driveButton("Ver rota", () -> {
            if (guiding) stopGuidance(routeSummary);
            js("fitRoute()");
        }));
        addRouteButton(host.driveButton("Manobras", this::showDirections));
        addRouteButton(host.driveButton("Atualizar rota", () -> {
            if (destination != null) route(destination[0], destination[1]);
        }));
        routeTools.setVisibility(View.GONE);
        content.addView(routeTools);
        host.driveMountMap(content);
        mapScreen = content;
        content.requestFocus();
        tick();
        try (java.io.InputStream in=host.getAssets().open("drive_map.html")) {
            java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
            byte[] part=new byte[4096];int n;
            while((n=in.read(part))!=-1)data.write(part,0,n);
            web.loadDataWithBaseURL("https://garagemts7.local/",data.toString("UTF-8"),"text/html","UTF-8",null);
        } catch(Exception e) {status.setText("Não foi possível abrir o mapa.");}
        if(query!=null&&!query.trim().isEmpty()){
            search.setText(query);
            find(query,host.driveFix()!=null&&(query.equals("posto de combustível")||query.equals("estacionamento")
                    ||query.equals("restaurante"))?"perto":null);
        }
    }

    private void addRouteButton(Button button) {
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(host.driveDp(4), 0, host.driveDp(4), 0);
        button.setMaxLines(2);
        button.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        routeTools.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void toggleGuidance() {
        if (guiding) {
            stopGuidance(routeSummary);
            js("fitRoute()");
            return;
        }
        if (destination == null || busy) return;
        guiding = true;
        // The departure instruction describes the route origin, not a turn ahead.
        nextManeuver = directions.length > 1 ? 1 : 0;
        guidanceButton.setText("Encerrar rota");
        Location fix = host.driveFix();
        if (fix == null) {
            status.setText("Rota iniciada · aguardando GPS");
        } else {
            updateMapPosition(fix, mapBearing(fix));
            js("locate()");
            announceGuidance();
        }
    }

    private void stopGuidance(String message) {
        guiding = false;
        guidanceButton.setText("Iniciar rota");
        status.setText(message);
    }

    private void announceGuidance() {
        String instruction = nextManeuver < directions.length
                ? directions[nextManeuver] : "Siga o traçado da rota";
        status.setText("Em rota · " + instruction);
        host.driveSpeak(instruction);
    }

    private void trackGuidance(Location fix, boolean firstFix) {
        if (nextManeuver < maneuverPoints.size()) {
            double[] target = maneuverPoints.get(nextManeuver);
            if (target != null) {
                Location.distanceBetween(fix.getLatitude(), fix.getLongitude(),
                        target[0], target[1], maneuverDistance);
                if (maneuverDistance[0] <= 20) {
                    nextManeuver++;
                    if (nextManeuver == maneuverPoints.size()) {
                        stopGuidance("Destino alcançado");
                        host.driveSpeak("Destino alcançado");
                        return;
                    }
                    announceGuidance();
                    return;
                }
            }
        }
        if (firstFix) announceGuidance();
    }

    private void searchDestination() {
        InputMethodManager keyboard = host.getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        search.setSelection(0);
        search.scrollTo(0, 0);
        find(search.getText().toString(), null);
    }

    void tick() {
        if (!isOpen()) return;
        Location fix = host.driveFix();
        gpsState.setText(fix == null ? "GPS aguardando" : "GPS ativo");
        if (!ready) return;
        if (fix == null) {
            if (Double.isFinite(lastLat)) {
                js("clearGps()");
                lastLat = lastLon = Double.NaN;
                lastBearing = Float.NaN;
                if (guiding) status.setText("Em rota · aguardando GPS");
            }
            return;
        }
        double lat = fix.getLatitude(), lon = fix.getLongitude();
        float bearing = mapBearing(fix);
        if (lat != lastLat || lon != lastLon || Float.compare(bearing, lastBearing) != 0) {
            boolean firstFix = !Double.isFinite(lastLat);
            updateMapPosition(fix, bearing);
            if (guiding) {
                if (firstFix) js("locate()");
                trackGuidance(fix, firstFix);
            }
        }
    }

    private float mapBearing(Location fix) {
        return fix.hasBearing() && fix.hasSpeed() && fix.getSpeed() >= 1.5f
                ? fix.getBearing() : Float.NaN;
    }

    private void updateMapPosition(Location fix, float bearing) {
        lastLat = fix.getLatitude();
        lastLon = fix.getLongitude();
        lastBearing = bearing;
        js("setGps(" + lastLat + "," + lastLon + ","
                + (Float.isFinite(bearing) ? Float.toString(bearing) : "null") + ")");
    }

    private void chooseOrigin() {
        EditText address = new EditText(host);
        address.setSingleLine(true);
        address.setHint("Rua, número, bairro, cidade ou CEP");
        new AlertDialog.Builder(host).setTitle("Origem da rota")
                .setView(address)
                .setPositiveButton("Buscar origem", (d, w) -> find(address.getText().toString(), null, true))
                .setNeutralButton("Usar GPS", (d, w) -> {
                    routeOrigin = null;
                    status.setText("Origem da rota: GPS");
                }).setNegativeButton("Cancelar", null).show();
    }

    private void find(String value, String nearby) {
        find(value, nearby, false);
    }

    private void find(String value, String nearby, boolean choosingOrigin) {
        String query = value.trim();
        if (busy) return;
        if (query.isEmpty()) {
            status.setText("Digite um endereço ou local.");
            return;
        }
        Location location=host.driveFix();
        if(nearby!=null&&location==null){status.setText("Aguarde o GPS para buscar aqui perto.");return;}
        String bounds="";
        if(nearby!=null){
            double x=location.getLongitude(),y=location.getLatitude();
            bounds=String.format(Locale.US,"&bounded=1&viewbox=%.3f,%.3f,%.3f,%.3f",x-.12,y+.12,x+.12,y-.12);
        }
        String cep = postalCode(query);
        String number = houseNumber(cep.isEmpty() ? query : query.replaceFirst("\\b" + cep.substring(0, 5)
                + "-?" + cep.substring(5) + "\\b", ""));
        String key=query+bounds;
        String request="https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&addressdetails=1&accept-language=pt-BR&q="
                +Uri.encode(query)+bounds;
        final LinearLayout screen=mapScreen;
        busy=true;
        status.setText("Buscando locais…");
        io.execute(()->{
            JSONArray result;
            try{
                result=cache.get(key);
                if(result==null){
                    long wait=1100-(android.os.SystemClock.elapsedRealtime()-lastSearch);
                    if(wait>0)Thread.sleep(wait);
                    lastSearch=android.os.SystemClock.elapsedRealtime();
                    result=new JSONArray(DriveNet.text(request,512*1024));
                    if(cache.size()>=24)cache.remove(cache.keySet().iterator().next());
                    cache.put(key,result);
                }
            } catch(Exception e){result=null;}
            if (nearby == null && !number.isEmpty() && !hasExactAddress(result, number, cep)) {
                JSONArray exactFromDevice = exactAndroidAddresses(query, number, cep);
                if (exactFromDevice.length() > 0) {
                    if (result != null) {
                        for (int i = 0; i < result.length(); i++) exactFromDevice.put(result.opt(i));
                    }
                    result = exactFromDevice;
                }
            }
            JSONArray found = result;
            host.runOnUiThread(() -> {
                if (mapScreen == screen) {
                    busy = false;
                    results(found, choosingOrigin, number, cep);
                }
            });
        });
    }

    private static String postalCode(String input) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\b([0-9]{5})-?([0-9]{3})\\b").matcher(input);
        return matcher.find() ? matcher.group(1) + matcher.group(2) : "";
    }

    private static String houseNumber(String input) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\b([0-9]{1,5}[a-zA-Z]?)(?=\\s|,|$)").matcher(input);
        String number = "";
        while (matcher.find()) number = matcher.group(1);
        return number;
    }

    private static boolean exactAddress(JSONObject place, String number, String cep) {
        JSONObject address = place == null ? null : place.optJSONObject("address");
        return address != null && number.equalsIgnoreCase(address.optString("house_number").trim())
                && (cep.isEmpty() || cep.equals(postalCode(address.optString("postcode"))));
    }

    private static boolean hasExactAddress(JSONArray found, String number, String cep) {
        if (found == null) return false;
        for (int i = 0; i < found.length(); i++) {
            if (exactAddress(found.optJSONObject(i), number, cep)) return true;
        }
        return false;
    }

    private JSONArray exactAndroidAddresses(String query, String number, String cep) {
        JSONArray result = new JSONArray();
        if (!Geocoder.isPresent()) return result;
        Geocoder geocoder = new Geocoder(host, Locale.forLanguageTag("pt-BR"));
        try {
            List<Address> addresses;
            if (Build.VERSION.SDK_INT >= 33) {
                java.util.concurrent.CompletableFuture<List<Address>> pending = new java.util.concurrent.CompletableFuture<>();
                geocoder.getFromLocationName(query, 5, new Geocoder.GeocodeListener() {
                    @Override public void onGeocode(List<Address> found) { pending.complete(found); }
                    @Override public void onError(String error) { pending.complete(Collections.emptyList()); }
                });
                addresses = pending.get(6, java.util.concurrent.TimeUnit.SECONDS);
            } else {
                addresses = geocoder.getFromLocationName(query, 5);
            }
            if (addresses == null) return result;
            for (Address address : addresses) {
                if (!address.hasLatitude() || !address.hasLongitude() || address.getAddressLine(0) == null) continue;
                JSONObject candidate = new JSONObject().put("lat", address.getLatitude())
                        .put("lon", address.getLongitude()).put("display_name", address.getAddressLine(0))
                        .put("address", new JSONObject().put("house_number", address.getSubThoroughfare())
                                .put("postcode", address.getPostalCode()));
                if (exactAddress(candidate, number, cep)) result.put(candidate);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception unavailable) {
            // The standard search results remain available when Android geocoding is absent.
        }
        return result;
    }

    private void results(JSONArray all, boolean choosingOrigin, String number, String cep) {
        if(all==null||all.length()==0){status.setText(all==null
                ?"Busca indisponível. Confira a conexão.":"Nenhum local encontrado.");return;}
        ArrayList<String> names=new ArrayList<>();
        ArrayList<double[]> coords=new ArrayList<>();
        JSONArray pins=new JSONArray();
        List<JSONObject> ordered = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject place = all.optJSONObject(i);
            if (place != null) ordered.add(place);
        }
        if (!number.isEmpty()) ordered.sort(Comparator.comparing(place -> !exactAddress(place, number, cep)));
        for (JSONObject place : ordered) {
            double lat = place.optDouble("lat"), lon = place.optDouble("lon");
            if (!Double.isFinite(lat) || !Double.isFinite(lon)) continue;
            String precision = number.isEmpty() ? ""
                    : exactAddress(place, number, cep) ? " · número confirmado" : " · ponto aproximado";
            names.add(place.optString("display_name") + precision);
            coords.add(new double[]{lat,lon});
            try { pins.put(new JSONArray().put(lat).put(lon)); } catch (JSONException ignored) {}
        }
        if(names.isEmpty()){status.setText("Nenhum local válido.");return;}
        js("setPins("+pins+")");
        status.setText(choosingOrigin ? "Escolha a origem." : "Escolha um destino.");
        new AlertDialog.Builder(host).setTitle("Resultados").setItems(names.toArray(new String[0]),(d,i)->{
            double[] to=coords.get(i);
            if (choosingOrigin) {
                routeOrigin = to;
                status.setText("Origem definida. Busque o destino.");
                return;
            }
            new AlertDialog.Builder(host).setTitle("Destino").setMessage(names.get(i))
                    .setPositiveButton("Traçar rota",(x,y)->route(to[0],to[1]))
                    .setNegativeButton("Voltar",null).show();
        }).show();
    }

    private void route(double lat,double lon) {
        Location from = routeOrigin == null ? host.driveFix() : null;
        if (routeOrigin == null && from == null) {
            status.setText("Aguarde o GPS ou escolha uma origem.");
            return;
        }
        double fromLatitude = routeOrigin == null ? from.getLatitude() : routeOrigin[0];
        double fromLongitude = routeOrigin == null ? from.getLongitude() : routeOrigin[1];
        if(busy)return;
        if (guiding) stopGuidance(routeSummary);
        busy=true;
        status.setText("Calculando rota…");
        LinearLayout screen=mapScreen;
        String url=String.format(Locale.US,"https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=simplified&geometries=geojson&steps=true",
                fromLongitude, fromLatitude, lon, lat);
        io.execute(()->{
            JSONObject route=null;
            try{route=new JSONObject(DriveNet.text(url,1024*1024)).getJSONArray("routes").optJSONObject(0);}
            catch(Exception ignored){}
            JSONObject data=route;
            host.runOnUiThread(()->{if(mapScreen==screen){busy=false;showRoute(data,lat,lon);}});
        });
    }

    private void showRoute(JSONObject route, double lat, double lon) {
        if(route==null){status.setText("Rota indisponível. Confira a conexão e tente novamente.");return;}
        try{
            JSONArray coords=route.getJSONObject("geometry").getJSONArray("coordinates");
            JSONArray line=new JSONArray();
            for(int i=0;i<coords.length();i++){
                JSONArray p=coords.getJSONArray(i);
                line.put(new JSONArray().put(p.getDouble(1)).put(p.getDouble(0)));
            }
            js("setRoute("+line+")");
            destination = new double[]{lat, lon};
            directions = instructions(route.optJSONArray("legs"));
            routeTools.setVisibility(View.VISIBLE);
            routeSummary=String.format(Locale.forLanguageTag("pt-BR"),"%.1f km · %d min estimados",
                    route.getDouble("distance")/1000,Math.max(1,Math.round(route.getDouble("duration")/60)));
            stopGuidance(routeSummary);
            host.driveSpeak(routeSummary);
        }catch(JSONException invalid){status.setText("Resposta de rota inválida.");}
    }

    private void showDirections() {
        if (directions.length == 0) {
            host.driveMessage("Manobras", "Esta rota veio sem instruções detalhadas.");
            return;
        }
        new AlertDialog.Builder(host).setTitle("Manobras da rota")
                .setItems(directions, null).setPositiveButton("Voltar ao mapa", null).show();
    }

    private String[] instructions(JSONArray legs) {
        List<String> result = new ArrayList<>();
        maneuverPoints.clear();
        if (legs == null) return new String[0];
        for (int leg = 0; leg < legs.length(); leg++) {
            JSONObject part = legs.optJSONObject(leg);
            JSONArray steps = part == null ? null : part.optJSONArray("steps");
            if (steps == null) continue;
            for (int i = 0; i < steps.length(); i++) {
                JSONObject step = steps.optJSONObject(i);
                JSONObject maneuver = step == null ? null : step.optJSONObject("maneuver");
                if (maneuver == null) continue;
                String instruction = maneuverText(maneuver);
                String road = step.optString("name");
                if (!road.isEmpty()) instruction += " · " + road;
                double metres = step.optDouble("distance", 0);
                if (metres >= 1000) instruction += String.format(Locale.forLanguageTag("pt-BR"), " · %.1f km", metres / 1000);
                else if (metres > 0) instruction += " · " + Math.round(metres) + " m";
                JSONArray location = maneuver.optJSONArray("location");
                double longitude = location == null ? Double.NaN : location.optDouble(0);
                double latitude = location == null ? Double.NaN : location.optDouble(1);
                maneuverPoints.add(Double.isFinite(latitude) && Double.isFinite(longitude)
                        ? new double[]{latitude, longitude} : null);
                result.add(instruction);
            }
        }
        return result.toArray(new String[0]);
    }

    private String maneuverText(JSONObject maneuver) {
        switch (maneuver.optString("type")) {
            case "depart": return "Inicie o trajeto";
            case "arrive": return "Chegue ao destino";
            case "roundabout":
            case "rotary":
                int exit = maneuver.optInt("exit");
                return exit > 0 ? "Na rotatória, pegue a saída " + exit : "Siga pela rotatória";
            default:
                switch (maneuver.optString("modifier")) {
                    case "left": return "Vire à esquerda";
                    case "right": return "Vire à direita";
                    case "slight left": return "Mantenha-se à esquerda";
                    case "slight right": return "Mantenha-se à direita";
                    case "sharp left": return "Faça a curva fechada à esquerda";
                    case "sharp right": return "Faça a curva fechada à direita";
                    case "uturn": return "Faça o retorno";
                    default: return "Siga em frente";
                }
        }
    }

    private void js(String script){
        if(web==null)return;
        if(ready)web.evaluateJavascript(script,null);
        else pending.add(script);
    }

    boolean isOpen() { return mapScreen != null; }

    void dismiss() {
        if (!isOpen()) return;
        LinearLayout previous = mapScreen;
        mapScreen = null;
        host.driveUnmountMap(previous);
        if(web!=null){
            if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);
            web.destroy();
        }
        web=null;ready=false;busy=false;pending.clear();lastLat=lastLon=Double.NaN;lastBearing=Float.NaN;
        directions = new String[0];
        maneuverPoints.clear();
        guiding = false;
        routeSummary = null;
        destination = null;
        routeOrigin = null;
    }

    void close(){dismiss();io.shutdownNow();}
}
