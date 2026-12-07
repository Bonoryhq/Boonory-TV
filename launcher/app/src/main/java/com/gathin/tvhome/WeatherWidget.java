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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

/** Fetches current weather using device/IP geolocation and Open-Meteo, with 30-min caching. */
final class WeatherWidget {

    interface Callback {
        void onWeather(String badgeText, String widgetText);
    }

    private static final String PREFS = "weather_cache";
    private static final long CACHE_MS = 30 * 60 * 1000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, List<Callback>> WAITING = new HashMap<>();

    static void fetchAsync(Context context, Callback callback) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String locale = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        String cachedBadge = prefs.getString("badge_" + locale, "");
        String cachedWidget = prefs.getString("widget_" + locale, "");
        long ts = prefs.getLong("ts_" + locale, 0L);
        if (!cachedBadge.isEmpty() && !cachedWidget.isEmpty()) {
            MAIN.post(() -> callback.onWeather(cachedBadge, cachedWidget));
            if (System.currentTimeMillis() - ts < CACHE_MS) return;
        }
        synchronized (WAITING) {
            List<Callback> listeners = WAITING.get(locale);
            if (listeners != null) {
                listeners.add(callback);
                return;
            }
            listeners = new ArrayList<>();
            listeners.add(callback);
            WAITING.put(locale, listeners);
        }
        new Thread(() -> {
            String badge = null, widget = null;
            try {
                boolean ru = "ru".equalsIgnoreCase(locale);
                Geo geo = resolveGeo(app, ru);
                if (geo == null) return;
                String url = "https://api.open-meteo.com/v1/forecast?latitude=" + geo.lat
                        + "&longitude=" + geo.lon + "&current=temperature_2m,weather_code&timezone=auto";
                JSONObject json = getJson(url);
                if (json == null) return;
                JSONObject cur = json.getJSONObject("current");
                int temp = (int) Math.round(cur.getDouble("temperature_2m"));
                int code = cur.getInt("weather_code");
                String icon = WeatherCodes.icon(code);
                String desc = WeatherCodes.description(code, ru);
                String sign = temp > 0 ? "+" : "";
                String city = geo.city.isEmpty() ? "" : geo.city;
                badge = sign + temp + "°C " + icon + (city.isEmpty() ? "" : " " + city.toUpperCase(Locale.ROOT));
                widget = icon + "  " + sign + temp + "°C" + (city.isEmpty() ? " · " + desc : " · " + city + " · " + desc);
                prefs.edit()
                        .putString("badge_" + locale, badge)
                        .putString("widget_" + locale, widget)
                        .putLong("ts_" + locale, System.currentTimeMillis())
                        .apply();
            } catch (Exception ignored) {
            } finally {
                List<Callback> listeners;
                synchronized (WAITING) {
                    listeners = WAITING.remove(locale);
                }
                if (badge != null && widget != null) {
                    final String resultBadge = badge, resultWidget = widget;
                    MAIN.post(() -> {
                        for (Callback listener : listeners) listener.onWeather(resultBadge, resultWidget);
                    });
                }
            }
        }, "weather-geo").start();
    }

    static void setManualLocation(Context ctx, String city, String lat, String lon) {
        SharedPreferences.Editor ed = ctx.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (city == null || city.trim().isEmpty()) {
            ed.remove("manual_city").remove("manual_lat").remove("manual_lon");
        } else {
            ed.putString("manual_city", city.trim())
              .putString("manual_lat", lat)
              .putString("manual_lon", lon);
        }
        ed.remove("ts_ru").remove("ts_en").apply();
    }

    private static Geo resolveGeo(Context ctx, boolean ru) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String manualCity = prefs.getString("manual_city", "");
        String manualLat = prefs.getString("manual_lat", "");
        String manualLon = prefs.getString("manual_lon", "");
        if (!manualCity.isEmpty() && !manualLat.isEmpty() && !manualLon.isEmpty()) {
            return new Geo(manualLat, manualLon, manualCity);
        }
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) {
                    Location loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                    if (loc == null) loc = lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER);
                    if (loc != null) {
                        String city = geocodeCity(ctx, loc.getLatitude(), loc.getLongitude(), ru);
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
                return new Geo(lat, lon, city);
            }
        } catch (Exception ignored) {}
        // Never show weather from an unrelated default city when location is unavailable.
        return null;
    }

    private static String geocodeCity(Context ctx, double lat, double lon, boolean ru) {
        try {
            List<Address> list = new Geocoder(ctx, ru ? new Locale("ru") : Locale.ENGLISH).getFromLocation(lat, lon, 1);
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

    private static final class Geo {
        final String lat, lon, city;
        Geo(String lat, String lon, String city) {
            this.lat = lat;
            this.lon = lon;
            this.city = city;
        }
    }
}
