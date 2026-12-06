package com.bluetoothailab;

import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class SessionSelfCheckTest {

    @Test public void everySessionEngineStepPasses() {
        List<SessionSelfCheck.Step> steps = SessionSelfCheck.run();
        assertTrue("the self-check should produce steps", steps.size() >= 8);
        StringBuilder failures = new StringBuilder();
        for (SessionSelfCheck.Step step : steps) {
            if (!step.passed) {
                failures.append(step.name).append(": ").append(step.detail).append('\n');
            }
        }
        assertTrue("failed steps:\n" + failures, SessionSelfCheck.allPassed(steps));
    }
}
