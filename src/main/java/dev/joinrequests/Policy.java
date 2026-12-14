package dev.joinrequests;

/** The original login decision remains authoritative. */
final class Policy {
    static boolean enabled(boolean dedicated, boolean authenticated, boolean whitelist) {
        return dedicated && authenticated && whitelist;
    }

    static boolean canRequest(boolean enabled, boolean allowed, boolean banned, String reason) {
        return enabled && !allowed && !banned && "multiplayer.disconnect.not_whitelisted".equals(reason);
    }

    static boolean canDecide(boolean operator, boolean pending, boolean allowed, boolean banned) {
        return operator && pending && !allowed && !banned;
    }

    static boolean canRemove(boolean operator, boolean member, boolean targetIsOperator) {
        return operator && member && !targetIsOperator;
    }

    private Policy() {}
}
