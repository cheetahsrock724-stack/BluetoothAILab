package com.bluetoothailab;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BondRetryTest {

    @Test
    public void aCompletedBondIsConsumedOnce() {
        BondRetry retry = new BondRetry();
        retry.request("AA");

        assertTrue(retry.isPendingFor("AA"));
        assertTrue("the bond the app asked for completed", retry.onBondState("AA", BondState.BONDED));
        assertFalse("a second BONDED must not connect again", retry.onBondState("AA", BondState.BONDED));
        assertFalse(retry.isPending());
    }

    @Test
    public void aFailedBondDropsTheRequest() {
        BondRetry retry = new BondRetry();
        retry.request("AA");

        assertFalse(retry.onBondState("AA", BondState.NONE));
        assertFalse("a bond cancelled by the user must not connect later", retry.isPendingFor("AA"));
        assertFalse(retry.onBondState("AA", BondState.BONDED));
    }

    @Test
    public void anInProgressBondKeepsTheRequest() {
        BondRetry retry = new BondRetry();
        retry.request("AA");

        assertFalse(retry.onBondState("AA", BondState.BONDING));
        assertTrue("still waiting for the result", retry.isPendingFor("AA"));
        assertTrue(retry.onBondState("AA", BondState.BONDED));
    }

    @Test
    public void transitionsForAnotherDeviceAreIgnored() {
        BondRetry retry = new BondRetry();
        retry.request("AA");

        assertFalse(retry.onBondState("BB", BondState.BONDED));
        assertTrue(retry.isPendingFor("AA"));
        assertFalse("nothing pending for the other device", retry.isPendingFor("BB"));
    }

    @Test
    public void clearingMeansALaterSystemBondCannotConnect() {
        BondRetry retry = new BondRetry();
        retry.request("AA");

        retry.clear();

        assertFalse(retry.isPending());
        assertFalse("a bond done later in system settings is not ours to act on",
                retry.onBondState("AA", BondState.BONDED));
    }

    @Test
    public void requestingAnotherDeviceReplacesTheFirst() {
        BondRetry retry = new BondRetry();
        retry.request("AA");
        retry.request("BB");

        assertFalse(retry.onBondState("AA", BondState.BONDED));
        assertTrue(retry.onBondState("BB", BondState.BONDED));
    }
}
