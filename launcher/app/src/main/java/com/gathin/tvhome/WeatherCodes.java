package com.gathin.tvhome;

/** Open-Meteo WMO weather codes, independent of Android for unit testing. */
final class WeatherCodes {
    private static boolean snow(int code) {
        return code == 71 || code == 73 || code == 75 || code == 77 || code == 85 || code == 86;
    }

    static String icon(int code) {
        if (code == 0) return "☀";
        if (code >= 1 && code <= 3) return "☁";
        if (code == 45 || code == 48) return "≋";
        if (code == 95 || code == 96 || code == 99) return "⚡";
        if (snow(code)) return "❄";
        return "🌧";
    }

    static String description(int code, boolean ru) {
        if (code == 0) return ru ? "Ясно" : "Clear";
        if (code >= 1 && code <= 2) return ru ? "Малооблачно" : "Partly cloudy";
        if (code == 3) return ru ? "Пасмурно" : "Cloudy";
        if (code == 45 || code == 48) return ru ? "Туман" : "Fog";
        if (code == 95 || code == 96 || code == 99) return ru ? "Гроза" : "Thunderstorm";
        if (snow(code)) return ru ? "Снег" : "Snow";
        return ru ? "Дождь" : "Rain";
    }
}
