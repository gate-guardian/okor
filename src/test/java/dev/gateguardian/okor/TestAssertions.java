// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.function.Executable;

final class TestAssertions {
    private TestAssertions() {}

    static void assertRejectsNull(Executable operation) {
        assertThrows(NullPointerException.class, operation);
    }

    static void assertUnmodifiableListEquals(List<?> expected, List<?> actual) {
        assertEquals(expected, actual);
        assertThrows(UnsupportedOperationException.class, () -> actual.replaceAll(value -> value));
        assertThrows(UnsupportedOperationException.class, actual::clear);
    }
}
