package com.wealthhub.wealthserver.market;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class HistoryControllerTest {
    @Test void preservesCloseAndOptionalVolume() {
        var json = new ObjectMapper();
        var data = HistoryController.parseBars(json.readTree("""
            [{"datetime":"2026-01-07","open":"4","high":"5","low":"2","close":"3"},
             {"datetime":"2026-01-06","open":"3","high":"5","low":"2","close":"4","volume":"123"}]
            """));
        assertEquals("2026-01-06", data.getFirst().date());
        assertEquals(data.getFirst().value(), data.getFirst().close());
        assertEquals(123, data.getFirst().volume().intValue());
        assertNull(data.getLast().volume());
        assertNull(json.readValue("{\"date\":\"2026-01-06\",\"value\":1}", HistoryController.Point.class).open());
    }
}
