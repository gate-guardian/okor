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

    static <T> void assertUnmodifiableListEquals(List<?> expected, List<T> actual) {
        assertEquals(expected, actual);
        if (!actual.isEmpty()) {
            T first = actual.getFirst();
            assertThrows(UnsupportedOperationException.class, () -> actual.add(first));
            assertThrows(UnsupportedOperationException.class, () -> actual.set(0, first));
        }
        assertThrows(UnsupportedOperationException.class, actual::clear);
    }
}
