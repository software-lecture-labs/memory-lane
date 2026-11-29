package com.memorylane.backend.auth;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

/**
 * The e-mail shape rule must accept exactly what the earlier regular expression
 * {@code [^\s@]+@[^\s@]+\.[^\s@]+} accepted (Sonar java:S8786 asked to drop the backtracking regex,
 * not to change the rule). Every string up to 7 characters over the characters that matter is
 * compared: 21,845 inputs, including every placement of '@' and '.'.
 */
class EmailShapeTest {
    // The replaced pattern is kept here on purpose, as the reference; it only sees inputs of up to
    // 7 characters, so its backtracking (Sonar java:S8786) costs nothing.
    @SuppressWarnings("java:S8786")
    private static final Pattern EARLIER_RULE = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final char[] ALPHABET = {'a', '@', '.', '-'};

    @Test
    void acceptsExactlyWhatTheEarlierRegularExpressionAccepted() {
        int[] compared = {0};
        generate("", 7, input -> {
            compared[0]++;
            assertEquals(EARLIER_RULE.matcher(input).matches(), accepted(input), () -> "input: '" + input + "'");
        });
        assertEquals(21_845, compared[0]);
    }

    @Test
    void longInputsAreAnsweredQuickly() {
        // The earlier pattern backtracked over "a@" followed by many characters without a dot.
        String noDot = "a@" + "b".repeat(250);
        long start = System.nanoTime();
        for (int i = 0; i < 1_000; i++) assertThrows(AuthFailure.class, () -> AuthService.email(noDot));
        assertTrue(System.nanoTime() - start < 2_000_000_000L, "1000 checks should take well under 2 seconds");
    }

    private static boolean accepted(String input) {
        try {
            return AuthService.email(input).equals(input);
        } catch (AuthFailure refused) {
            return false;
        }
    }

    private static void generate(String prefix, int maxLength, java.util.function.Consumer<String> check) {
        check.accept(prefix);
        if (prefix.length() == maxLength) return;
        for (char c : ALPHABET) generate(prefix + c, maxLength, check);
    }
}
