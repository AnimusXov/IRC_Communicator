package org.irccom.helper;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConverterTest {

    @Test
    void colourMapRoundTrips() {
        Map<Character, String> map = new HashMap<>();
        map.put('@', "#558B2FFF");
        map.put(' ', "#2196F3FF");
        Converter converter = new Converter();
        assertEquals(map, converter.stringToHashMap(converter.mapToString(map)));
    }
}
