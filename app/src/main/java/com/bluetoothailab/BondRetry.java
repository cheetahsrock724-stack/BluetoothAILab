package com.bluetoothailab;

/**
 * The single device the app asked Android to bond, and the rule for what happens when that bond
 * reports a result.
 *
 * <p>Plain Java so the lifecycle is unit tested: a pending retry must be consumed by the first
 * result for that address, cleared by a failed or cancelled bond, and cleared when the user
 * disconnects. Without that, bonding the same device later from system settings could trip an
 * automatic connection the user never asked for in this session.
 */
public final class BondRetry {

    private String address;

    /** Remembers that a bond was requested for this address. */
    public void request(String address) {
        this.address = address;
    }

    /** Forgets any pending request, as a disconnect or a different selection must. */
    public void clear() {
        address = null;
    }

    public boolean isPendingFor(String candidate) {
        return address != null && address.equals(candidate);
    }

    public boolean isPending() {
        return address != null;
    }

    /**
     * Applies a bond transition. True means this transition completed the bond the app asked for,
     * and it is consumed; a transition to NONE means the attempt failed or was cancelled and the
     * request is dropped. Anything for another address, or for a state still in progress, changes
     * nothing and returns false.
     */
    public boolean onBondState(String transitionAddress, int state) {
        if (!isPendingFor(transitionAddress)) {
            return false;
        }
        if (state == BondState.BONDED) {
            address = null;
            return true;
        }
        if (state == BondState.NONE) {
            address = null;
        }
        return false;
    }
}
