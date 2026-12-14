package dev.joinrequests;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PolicyTest {
    @Test void onlyAuthenticatedDedicatedWhitelistServers() {
        assertTrue(Policy.enabled(true, true, true));
        assertFalse(Policy.enabled(false, true, true));
        assertFalse(Policy.enabled(true, false, true));
        assertFalse(Policy.enabled(true, true, false));
    }

    @Test void onlyWhitelistDenialCreatesAnApplication() {
        String reason = "multiplayer.disconnect.not_whitelisted";
        assertTrue(Policy.canRequest(true, false, false, reason));
        assertFalse(Policy.canRequest(false, false, false, reason));
        assertFalse(Policy.canRequest(true, true, false, reason));
        assertFalse(Policy.canRequest(true, false, true, reason));
        assertFalse(Policy.canRequest(true, false, false, "multiplayer.disconnect.server_full"));
        assertFalse(Policy.canRequest(true, false, false, null));
    }

    @Test void decisionsRequireAuthorityAndAnEligibleRequest() {
        assertTrue(Policy.canDecide(true, true, false, false));
        assertFalse(Policy.canDecide(false, true, false, false));
        assertFalse(Policy.canDecide(true, false, false, false));
        assertFalse(Policy.canDecide(true, true, true, false));
        assertFalse(Policy.canDecide(true, true, false, true));
    }

    @Test void operatorsCannotBeRemoved() {
        assertTrue(Policy.canRemove(true, true, false));
        assertFalse(Policy.canRemove(true, true, true));
        assertFalse(Policy.canRemove(true, false, false));
        assertFalse(Policy.canRemove(false, true, false));
    }
}
