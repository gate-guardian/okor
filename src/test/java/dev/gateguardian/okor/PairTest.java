// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import static dev.gateguardian.okor.TestAssertions.assertRejectsNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.Test;

final class PairTest {

    @Test
    void transformsComponentsAndExportsAnImmutableEntry() {
        Pair<String, Integer> pair = Pair.of("age", 30);
        assertEquals(Pair.of(30, "age"), pair.swap());
        assertEquals(Pair.of(3, 30), pair.mapFirst(String::length));
        assertEquals(Pair.of("age", "30"), pair.mapSecond(String::valueOf));

        Map.Entry<String, Integer> entry = pair.toMapEntry();
        assertEquals(Map.entry("age", 30), entry);
        assertThrows(UnsupportedOperationException.class, () -> entry.setValue(31));
    }

    @Test
    @SuppressWarnings("NullAway")
    void rejectsNullComponentsAndMappingResults() {
        assertRejectsNull(() -> Pair.of(null, 1));
        assertRejectsNull(() -> Pair.of(1, null));

        Pair<String, Integer> pair = Pair.of("a", 1);
        assertRejectsNull(() -> pair.mapFirst(null));
        assertRejectsNull(() -> pair.mapSecond(null));
        assertRejectsNull(() -> pair.mapFirst(s -> null));
        assertRejectsNull(() -> pair.mapSecond(i -> null));
    }
}
