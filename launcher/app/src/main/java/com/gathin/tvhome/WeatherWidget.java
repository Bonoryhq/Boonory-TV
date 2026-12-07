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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Fetches current weather using manual city or device/IP geolocation and Open-Meteo, with location-keyed caching. */
final class WeatherWidget {

    interface Callback {
        void onWeather(String badgeText, String widgetText);
    }

    interface CitySearchCallback {
        void onFound(String city, String lat, String lon);
    }

    private static final String PREFS = "weather_cache";
    private static final long CACHE_MS = 30 * 60 * 1000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, List<Callback>> WAITING = new HashMap<>();

    static String getManualCity(Context ctx) {
        return ctx.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("manual_city", "");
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
        ed.remove("cached_key").remove("cached_badge").remove("cached_widget").remove("cached_ts").apply();
    }

    static void searchCityAsync(String query, boolean ru, CitySearchCallback cb) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            MAIN.post(() -> cb.onFound(null, null, null));
            return;
        }
        new Thread(() -> {
            try {
                String lang = ru ? "ru" : "en";
                String spec = "https://geocoding-api.open-meteo.com/v1/search?name="
                        + URLEncoder.encode(q, "UTF-8") + "&count=1&language=" + lang;
                JSONObject json = getJson(spec);
                JSONArray results = json != null ? json.optJSONArray("results") : null;
                if (results != null && results.length() > 0) {
                    JSONObject first = results.getJSONObject(0);
                    String name = first.optString("name", q);
                    String lat = String.valueOf(first.getDouble("latitude"));
                    String lon = String.valueOf(first.getDouble("longitude"));
                    MAIN.post(() -> cb.onFound(name, lat, lon));
                    return;
                }
            } catch (Exception ignored) {}
            MAIN.post(() -> cb.onFound(null, null, null));
        }, "weather-geocode").start();
    }

    private static String currentCacheKey(SharedPreferences prefs, String locale) {
        String manualCity = prefs.getString("manual_city", "");
        String manualLat = prefs.getString("manual_lat", "");
        String manualLon = prefs.getString("manual_lon", "");
        String locPart = (!manualCity.isEmpty() && !manualLat.isEmpty() && !manualLon.isEmpty())
                ? ("manual:" + manualCity.toLowerCase(Locale.ROOT) + ":" + manualLat + "," + manualLon)
                : "auto";
        return locale + "|" + locPart;
    }

    static void fetchAsync(Context context, Callback callback) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final String locale = "ru".equalsIgnoreCase(app.getResources().getConfiguration().getLocales().get(0).getLanguage()) ? "ru" : "en";
        final String requestKey = currentCacheKey(prefs, locale);

        String cachedKey = prefs.getString("cached_key", "");
        String cachedBadge = prefs.getString("cached_badge", "");
        String cachedWidget = prefs.getString("cached_widget", "");
        long ts = prefs.getLong("cached_ts", 0L);

        if (requestKey.equals(cachedKey) && !cachedBadge.isEmpty() && !cachedWidget.isEmpty()) {
            boolean fresh = System.currentTimeMillis() - ts < CACHE_MS;
            if (fresh) {
                MAIN.post(() -> callback.onWeather(cachedBadge, cachedWidget));
                return;
            }
        }

        synchronized (WAITING) {
            List<Callback> list = WAITING.get(requestKey);
            if (list != null) {
                list.add(callback);
                return;
            }
            list = new ArrayList<>();
            list.add(callback);
            WAITING.put(requestKey, list);
        }

        new Thread(() -> {
            String badge = null, widget = null;
            try {
                boolean ru = "ru".equalsIgnoreCase(locale);
                Geo geo = resolveGeo(prefs, app, ru);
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

                // Only persist if user hasn't switched city/locale while network call was in flight
                if (requestKey.equals(currentCacheKey(prefs, locale))) {
                    prefs.edit()
                            .putString("cached_key", requestKey)
                            .putString("cached_badge", badge)
                            .putString("cached_widget", widget)
                            .putLong("cached_ts", System.currentTimeMillis())
                            .apply();
                } else {
                    badge = null;
                    widget = null;
                }
            } catch (Exception ignored) {
            } finally {
                List<Callback> listeners;
                synchronized (WAITING) {
                    listeners = WAITING.remove(requestKey);
                }
                if (badge != null && widget != null && listeners != null) {
                    final String resultBadge = badge, resultWidget = widget;
                    MAIN.post(() -> {
                        for (Callback listener : listeners) listener.onWeather(resultBadge, resultWidget);
                    });
                }
            }
        }, "weather-geo").start();
    }

    private static Geo resolveGeo(SharedPreferences prefs, Context ctx, boolean ru) {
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
        } catch (Exception ignored) {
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
