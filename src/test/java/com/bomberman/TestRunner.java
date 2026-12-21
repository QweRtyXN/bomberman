package com.bomberman;

import java.util.Objects;

/**
 * Lightweight zero-dependency test runner so tests run cleanly on both Windows and macOS
 * with only a standard JDK (no Maven/Gradle required).
 */
public final class TestRunner {
    private static int assertions = 0;

    public static void assertTrue(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError("Assertion failed: " + message);
        }
    }

    public static void assertNotNull(Object obj, String message) {
        assertions++;
        if (obj == null) {
            throw new AssertionError("Expected non-null: " + message);
        }
    }

    public static void assertEquals(Object expected, Object actual, String message) {
        assertions++;
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + " — expected <" + expected + "> but got <" + actual + ">");
        }
    }

    public static void main(String[] args) throws Exception {
        long startAll = System.currentTimeMillis();
        System.out.println("=== Running Bomberman Automated Test Suite ===");

        runSuite("ProtocolTest (BMBP framing, Big-Endian, MTU, codecs)", ProtocolTest::runAll);
        runSuite("GameEngineTest (physics, bombs, cross blast, chain reaction, draw)", GameEngineTest::runAll);
        runSuite("StorageCryptoTest (PBKDF2, AES-256-GCM SQLite, Top-Scores, Achievements)", StorageCryptoTest::runAll);
        runSuite("NetworkIntegrationTest (Live TCP+UDP, Broadcast, Multi-Room 1v1, Spectator, Chat)", NetworkIntegrationTest::runAll);
        runSuite("SharedModelsTest (binary boundaries, enums)", SharedModelsTest::runAll);
        runSuite("MapGeneratorTest (50 seeds invariants)", MapGeneratorTest::runAll);
        runSuite("ServiceUnitTest (AuthService, AchievementService)", ServiceUnitTest::runAll);

        long totalMs = System.currentTimeMillis() - startAll;
        System.out.println("=== ALL SUITES PASSED (" + assertions + " assertions, " + totalMs + " ms) ===");

    }

    @FunctionalInterface
    private interface Suite {
        void run() throws Exception;
    }

    private static void runSuite(String name, Suite suite) throws Exception {
        int before = assertions;
        long t0 = System.currentTimeMillis();
        System.out.print("  [RUN ] " + name + " ... ");
        suite.run();
        long dt = System.currentTimeMillis() - t0;
        System.out.println("OK (" + (assertions - before) + " checks, " + dt + " ms)");
    }
}
