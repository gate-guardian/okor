// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import static dev.gateguardian.okor.TestAssertions.assertRejectsNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

final class EitherTest {

    private final Either<String, Integer> left = Either.left("abc");
    private final Either<String, Integer> right = Either.right(42);

    @Test
    void predicatesOnlyTestTheMatchingBranch() {
        Predicate<CharSequence> empty = CharSequence::isEmpty;

        assertTrue(left.isLeft());
        assertFalse(left.isRight());
        assertTrue(right.isRight());
        assertFalse(right.isLeft());
        assertTrue(left.isLeft("abc"::equals));
        assertFalse(left.isLeft(empty));
        assertFalse(right.isLeft(text -> fail()));
        assertTrue(right.isRight(n -> n == 42));
        assertFalse(right.isRight(n -> n < 0));
        assertFalse(left.isRight(n -> fail()));
    }

    @Test
    void symmetricLeftAndRightOperations() {
        assertEquals(Either.left(3), left.mapLeft(String::length));
        assertSame(left, left.mapRight(n -> fail()));
        assertSame(right, right.mapLeft(s -> fail()));
        assertEquals(Either.right(84), right.mapRight(n -> n * 2));

        assertEquals(Either.right("abc"), left.swap());
        assertEquals(Either.left(42), right.swap());

        assertEquals("L:abc", left.fold(s -> "L:" + s, n -> fail()));
        assertEquals("R:42", right.fold(s -> fail(), n -> "R:" + n));

        assertEquals(Optional.of("abc"), left.leftOptional());
        assertEquals(Optional.empty(), left.rightOptional());
        assertEquals(Optional.empty(), right.leftOptional());
        assertEquals(Optional.of(42), right.rightOptional());
    }

    @Test
    void mapBothPreservesTheBranchAndInfersBothTargetTypes() {
        Either<String, String> text = Either.left("  inline  ");
        Either<String, String> file = Either.right("config.txt");

        Either<CharSequence, Path> inline = text.mapBoth(String::strip, path -> fail());
        Either<CharSequence, Path> external = file.mapBoth(s -> fail(), Path::of);
        assertEquals(Either.left("inline"), inline);
        assertEquals(Either.right(Path.of("config.txt")), external);
    }

    @Test
    void flatMapsCanKeepOrSwitchBranchesAndReuseSkippedInstances() {
        Function<CharSequence, Either.Left<Boolean, Integer>> empty = s -> new Either.Left<>(s.isEmpty());
        Function<Number, Either.Right<String, Long>> widen = n -> new Either.Right<>(n.longValue());

        assertEquals(Either.left(false), left.flatMapLeft(empty));
        assertEquals(Either.right(42L), right.flatMapRight(widen));
        assertSame(right, left.flatMapLeft(s -> right));
        assertSame(left, right.flatMapRight(n -> left));
        assertSame(right, right.flatMapLeft(s -> fail()));
        assertSame(left, left.flatMapRight(n -> fail()));
    }

    @Test
    void inspectPreservesIdentityAndObservesOnlyTheMatchingValueOnce() {
        var seen = new ArrayList<Object>();

        assertSame(left, left.inspectLeft(seen::add).inspectRight(n -> fail()));
        assertSame(right, right.inspectLeft(s -> fail()).inspectRight(seen::add));
        assertEquals(List.of("abc", 42), seen);
    }

    @Test
    @SuppressWarnings("NullAway")
    void rejectsNullValuesAndSkippedCallbacks() {
        assertRejectsNull(() -> Either.left(null));
        assertRejectsNull(() -> Either.right(null));

        assertRejectsNull(() -> right.isLeft(null));
        assertRejectsNull(() -> left.isRight(null));
        assertRejectsNull(() -> right.mapLeft(null));
        assertRejectsNull(() -> left.mapRight(null));
        assertRejectsNull(() -> right.mapBoth(null, r -> fail()));
        assertRejectsNull(() -> left.mapBoth(l -> fail(), null));
        assertRejectsNull(() -> right.flatMapLeft(null));
        assertRejectsNull(() -> left.flatMapRight(null));
        assertRejectsNull(() -> right.inspectLeft(null));
        assertRejectsNull(() -> left.inspectRight(null));
        assertRejectsNull(() -> right.fold(null, r -> r));
        assertRejectsNull(() -> left.fold(l -> l, null));
    }

    @Test
    @SuppressWarnings("NullAway")
    void rejectsNullCallbackResults() {
        assertRejectsNull(() -> left.mapLeft(l -> null));
        assertRejectsNull(() -> right.mapRight(r -> null));
        assertRejectsNull(() -> left.mapBoth(l -> null, r -> r));
        assertRejectsNull(() -> right.mapBoth(l -> l, r -> null));
        assertRejectsNull(() -> left.flatMapLeft(l -> null));
        assertRejectsNull(() -> right.flatMapRight(r -> null));
        assertRejectsNull(() -> left.fold(l -> null, r -> r));
        assertRejectsNull(() -> right.fold(l -> l, r -> null));
    }
}
