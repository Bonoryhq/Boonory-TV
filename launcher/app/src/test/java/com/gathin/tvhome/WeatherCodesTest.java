package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class WeatherCodesTest {
    @Test public void stormsAreNotSnow() {
        for (int code : new int[]{95, 96, 99}) {
            assertEquals("⚡", WeatherCodes.icon(code));
            assertEquals("Thunderstorm", WeatherCodes.description(code, false));
            assertEquals("Гроза", WeatherCodes.description(code, true));
        }
    }

    @Test public void snowShowersAndFog() {
        for (int code : new int[]{71, 73, 75, 77, 85, 86}) {
            assertEquals("❄", WeatherCodes.icon(code));
            assertEquals("Snow", WeatherCodes.description(code, false));
        }
        assertEquals("Fog", WeatherCodes.description(45, false));
        assertEquals("Rain", WeatherCodes.description(82, false));
    }
}
