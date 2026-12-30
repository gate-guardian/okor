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

    @Test
    void predicatesOnlyTestTheMatchingBranch() {
        Either<String, Integer> left = Either.left("text");
        Either<String, Integer> right = Either.right(42);
        Predicate<CharSequence> empty = CharSequence::isEmpty;

        assertTrue(left.isLeft());
        assertFalse(left.isRight());
        assertTrue(right.isRight());
        assertFalse(right.isLeft());
        assertTrue(left.isLeft("text"::equals));
        assertFalse(left.isLeft(empty));
        assertFalse(right.isLeft(text -> fail()));
        assertTrue(right.isRight(n -> n == 42));
        assertFalse(right.isRight(n -> n < 0));
        assertFalse(left.isRight(n -> fail()));
    }

    @Test
    void symmetricLeftAndRightOperations() {
        Either<Integer, String> left = Either.left(3);
        Either<Integer, String> right = Either.right("abc");

        assertEquals(Either.left(6), left.mapLeft(i -> i * 2));
        assertSame(left, left.mapRight(s -> fail()));
        assertSame(right, right.mapLeft(i -> fail()));
        assertEquals(Either.right(3), right.mapRight(String::length));

        assertEquals(Either.right(3), left.swap());
        assertEquals(Either.left("abc"), right.swap());

        assertEquals("L:3", left.fold(i -> "L:" + i, s -> fail()));
        assertEquals("R:abc", right.fold(i -> fail(), s -> "R:" + s));

        assertEquals(Optional.of(3), left.leftOptional());
        assertEquals(Optional.empty(), left.rightOptional());
        assertEquals(Optional.empty(), right.leftOptional());
        assertEquals(Optional.of("abc"), right.rightOptional());
    }

    @Test
    void mapBothPreservesTheBranchAndInfersBothTargetTypes() {
        Either<String, String> text = Either.left("  inline  ");
        Either<String, String> file = Either.right("config.txt");

        Either<CharSequence, Path> inline = text.mapBoth(String::strip, Path::of);
        Either<CharSequence, Path> external = file.mapBoth(String::strip, Path::of);
        assertEquals(Either.left("inline"), inline);
        assertEquals(Either.right(Path.of("config.txt")), external);
        assertEquals(Either.left(6), inline.mapBoth(CharSequence::length, p -> fail()));
        assertEquals(Either.right("config.txt"), external.mapBoth(s -> fail(), Path::toString));
    }

    @Test
    void flatMapsCanKeepOrSwitchBranchesAndReuseSkippedInstances() {
        Either<String, Integer> left = Either.left("abc");
        Either<String, Integer> right = Either.right(42);

        assertEquals(Either.left(3), left.flatMapLeft(s -> Either.left(s.length())));
        assertEquals(Either.right("42"), right.flatMapRight(n -> Either.right(n.toString())));
        assertSame(right, left.flatMapLeft(s -> right));
        assertSame(left, right.flatMapRight(n -> left));
        assertSame(right, right.flatMapLeft(s -> fail()));
        assertSame(left, left.flatMapRight(n -> fail()));
    }

    @Test
    void flatMapsAcceptFunctionsReturningConcreteBranches() {
        Either<String, Integer> left = Either.left("abc");
        Either<String, Integer> right = Either.right(42);
        Function<CharSequence, Either.Right<Long, Integer>> length = s -> new Either.Right<>(s.length());
        Function<Number, Either.Left<String, Long>> format = n -> new Either.Left<>(n.toString());

        Either<Long, Integer> size = left.flatMapLeft(length);
        Either<String, Long> text = right.flatMapRight(format);
        assertEquals(Either.right(3), size);
        assertEquals(Either.left("42"), text);
    }

    @Test
    void inspectPreservesIdentityAndObservesOnlyTheMatchingValueOnce() {
        Either<String, Integer> left = Either.left("abc");
        Either<String, Integer> right = Either.right(42);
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

        Either<String, String> left = Either.left("l");
        Either<String, String> right = Either.right("r");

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
        Either<String, String> left = Either.left("l");
        Either<String, String> right = Either.right("r");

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
