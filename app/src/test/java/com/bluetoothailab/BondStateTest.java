package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BondStateTest {

    @Test
    public void labelsDescribeEveryStateAndroidReports() {
        assertEquals("BONDED", BondState.label(BondState.BONDED));
        assertEquals("BONDING…", BondState.label(BondState.BONDING));
        assertEquals("NOT BONDED", BondState.label(BondState.NONE));
    }

    @Test
    public void anUnknownCodeIsLabelledRatherThanGuessed() {
        assertEquals("BOND UNKNOWN", BondState.label(99));
        assertEquals("BOND UNKNOWN", BondState.label(-1));
    }

    @Test
    public void onlyTheBondedStateCountsAsBonded() {
        assertTrue(BondState.isBonded(BondState.BONDED));
        assertFalse("a bond in progress is not usable yet", BondState.isBonded(BondState.BONDING));
        assertFalse(BondState.isBonded(BondState.NONE));
        assertFalse(BondState.isBonded(99));
    }
}
