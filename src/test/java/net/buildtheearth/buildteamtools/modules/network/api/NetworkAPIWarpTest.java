package net.buildtheearth.buildteamtools.modules.network.api;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkAPIWarpTest {
    @Test
    void readsDatabaseHighlightFlagAndLegacyResponse() {
        assertTrue(NetworkAPI.isWarpHighlighted(new JSONObject().put("IsHighlight", 1)));
        assertTrue(NetworkAPI.isWarpHighlighted(new JSONObject().put("isHighlight", true)));
        assertFalse(NetworkAPI.isWarpHighlighted(new JSONObject().put("IsHighlight", 0)));
        assertFalse(NetworkAPI.isWarpHighlighted(new JSONObject()));
    }
}
