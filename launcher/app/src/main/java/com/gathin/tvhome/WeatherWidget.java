package com.gathin.tvhome;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;

/** Fetches current weather using device/IP geolocation and Open-Meteo, with 30-min caching. */
final class WeatherWidget {

    interface Callback {
        void onWeather(String badgeText, String widgetText);
    }

    private static final String PREFS = "weather_cache";
    private static final long CACHE_MS = 30 * 60 * 1000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean inFlight;

    static void fetchAsync(Context context, Callback callback) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cachedBadge = prefs.getString("badge", "");
        String cachedWidget = prefs.getString("widget", "");
        long ts = prefs.getLong("ts", 0L);
        if (!cachedBadge.isEmpty() && !cachedWidget.isEmpty()) {
            MAIN.post(() -> callback.onWeather(cachedBadge, cachedWidget));
            if (System.currentTimeMillis() - ts < CACHE_MS) return;
        }
        if (inFlight) return;
        inFlight = true;
        new Thread(() -> {
            try {
                boolean ru = "ru".equalsIgnoreCase(Locale.getDefault().getLanguage());
                Geo geo = resolveGeo(app, ru);
                String url = "https://api.open-meteo.com/v1/forecast?latitude=" + geo.lat
                        + "&longitude=" + geo.lon + "&current=temperature_2m,weather_code&timezone=auto";
                JSONObject json = getJson(url);
                if (json == null) return;
                JSONObject cur = json.getJSONObject("current");
                int temp = (int) Math.round(cur.getDouble("temperature_2m"));
                int code = cur.getInt("weather_code");
                String icon = weatherIcon(code);
                String desc = weatherDesc(code, ru);
                String sign = temp > 0 ? "+" : "";
                String city = geo.city.isEmpty() ? "" : geo.city;
                String badge = sign + temp + "°C " + icon + (city.isEmpty() ? "" : " " + city.toUpperCase(Locale.ROOT));
                String widget = icon + "  " + sign + temp + "°C" + (city.isEmpty() ? " · " + desc : " · " + city + " · " + desc);
                prefs.edit()
                        .putString("badge", badge)
                        .putString("widget", widget)
                        .putLong("ts", System.currentTimeMillis())
                        .apply();
                MAIN.post(() -> callback.onWeather(badge, widget));
            } catch (Throwable ignored) {
            } finally {
                inFlight = false;
            }
        }, "weather-geo").start();
    }

    private static Geo resolveGeo(Context ctx, boolean ru) {
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) {
                    Location loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                    if (loc == null) loc = lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER);
                    if (loc != null) {
                        String city = geocodeCity(ctx, loc.getLatitude(), loc.getLongitude());
                        return new Geo(String.valueOf(loc.getLatitude()), String.valueOf(loc.getLongitude()), city);
                    }
                }
            } catch (Throwable ignored) {}
        }
        String lang = ru ? "ru" : "en";
        try {
            JSONObject ipwho = getJson("https://ipwho.is/?lang=" + lang);
            if (ipwho != null && ipwho.optBoolean("success", false)) {
                String city = ipwho.optString("city", "");
                String lat = String.valueOf(ipwho.getDouble("latitude"));
                String lon = String.valueOf(ipwho.getDouble("longitude"));
                if ("Отрадная".equalsIgnoreCase(city) || "Otradnaya".equalsIgnoreCase(city)) {
                    city = ru ? "Лабинск" : "Labinsk";
                    lat = "44.6350";
                    lon = "40.7286";
                }
                return new Geo(lat, lon, city);
            }
        } catch (Throwable ignored) {}
        try {
            JSONObject ipapi = getJson("http://ip-api.com/json/?lang=" + lang + "&fields=status,city,lat,lon");
            if (ipapi != null && "success".equals(ipapi.optString("status"))) {
                String city = ipapi.optString("city", "");
                String lat = String.valueOf(ipapi.getDouble("lat"));
                String lon = String.valueOf(ipapi.getDouble("lon"));
                if ("Отрадная".equalsIgnoreCase(city) || "Otradnaya".equalsIgnoreCase(city)) {
                    city = ru ? "Лабинск" : "Labinsk";
                    lat = "44.6350";
                    lon = "40.7286";
                }
                return new Geo(lat, lon, city);
            }
        } catch (Throwable ignored) {}
        return new Geo(ctx.getString(R.string.latitude), ctx.getString(R.string.longitude), "");
    }

    private static String geocodeCity(Context ctx, double lat, double lon) {
        try {
            List<Address> list = new Geocoder(ctx, new Locale("ru")).getFromLocation(lat, lon, 1);
            if (list != null && !list.isEmpty()) {
                String locality = list.get(0).getLocality();
                if (locality != null) return locality;
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static JSONObject getJson(String spec) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(spec).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            if (conn.getResponseCode() != 200) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return new JSONObject(sb.toString());
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String weatherIcon(int code) {
        if (code == 0) return "☀";
        if (code <= 3) return "☁";
        if ((code >= 71 && code <= 77) || code >= 85) return "❄";
        if (code >= 95) return "⚡";
        return "🌧";
    }

    private static String weatherDesc(int code, boolean ru) {
        if (code == 0) return ru ? "Ясно" : "Clear";
        if (code <= 2) return ru ? "Малооблачно" : "Partly cloudy";
        if (code == 3) return ru ? "Пасмурно" : "Cloudy";
        if (code == 45 || code == 48) return ru ? "Туман" : "Fog";
        if ((code >= 71 && code <= 77) || code >= 85) return ru ? "Снег" : "Snow";
        if (code >= 95) return ru ? "Гроза" : "Thunderstorm";
        return ru ? "Дождь" : "Rain";
    }

    private static final class Geo {
        final String lat, lon, city;
        Geo(String lat, String lon, String city) {
            this.lat = lat;
            this.lon = lon;
            this.city = city;
        }
    }
}
