// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import static dev.gateguardian.okor.TestAssertions.assertRejectsNull;
import static dev.gateguardian.okor.TestAssertions.assertUnmodifiableListEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

final class ResultsTest {

    @Test
    void flattenReturnsTheInnerResultOrTheOuterErrorUnchanged() {
        Result<Integer, String> ok = Result.ok(443);
        Result<Integer, String> innerError = Result.err("invalid port");
        Result<Result<Integer, String>, String> outerError = Result.err("missing config");

        assertSame(ok, Results.flatten(Result.ok(ok)));
        assertSame(innerError, Results.flatten(Result.ok(innerError)));
        assertSame(outerError, Results.flatten(outerError));
    }

    @Test
    void allCollectsAnUnmodifiableSnapshotInIterationOrder() {
        var inputs = new ArrayList<Result<Integer, String>>();
        assertEquals(Result.ok(List.of()), Results.all(inputs));

        inputs.add(Result.ok(2));
        inputs.add(Result.ok(1));
        inputs.add(Result.ok(2));
        Result<List<Number>, CharSequence> result = Results.all(inputs);
        inputs.clear();

        assertUnmodifiableListEquals(List.of(2, 1, 2), result.expect("all succeeded"));
    }

    @Test
    void allReturnsTheFirstErrorWithoutReadingFurther() {
        Result<Integer, String> first = Result.err("first");
        Result<Integer, String> last = Result.err("last");
        var iterator =
                List.<Result<Integer, String>>of(Result.ok(1), first, last).iterator();
        Iterable<Result<Integer, String>> inputs = () -> iterator;

        assertSame(first, Results.all(inputs));
        assertSame(last, iterator.next());
    }

    @Test
    @SuppressWarnings("NullAway")
    void traversalRejectsNullInputsAndResults() {
        assertRejectsNull(() -> Results.all(null));
        assertRejectsNull(() -> Results.all(Arrays.asList(Result.ok(1), null)));
        assertRejectsNull(() -> Results.mapUntilError(List.of(), null));
        assertRejectsNull(() -> Results.mapUntilError(List.of(1), n -> null));
    }

    @Test
    void mapUntilErrorStopsAtTheFirstFailure() {
        var visited = new ArrayList<Integer>();
        Result<Integer, String> failure = Result.err("invalid port");
        var result = Results.mapUntilError(List.of(80, -1, 443), port -> {
            visited.add(port);
            return port > 0 ? Result.ok(port) : failure;
        });

        assertSame(failure, result);
        assertEquals(List.of(80, -1), visited);
    }

    @Test
    void mapUntilErrorReturnsMappedValuesInOrder() {
        var values = Results.mapUntilError(List.of("80", "443"), s -> Result.ok(Integer.parseInt(s)))
                .expect("valid ports");
        assertUnmodifiableListEquals(List.of(80, 443), values);
    }

    @Test
    void collectorsTreatEmptyInputAsSuccess() {
        List<Result<Integer, String>> empty = List.of();
        assertEquals(Result.ok(List.of()), empty.stream().collect(Results.toListOrFirstError()));
        assertEquals(Result.ok(List.of()), empty.stream().collect(Results.toListOrAllErrors()));
        assertEquals(
                new Results.Partition<>(List.of(), List.of()), empty.stream().collect(Results.toPartition()));
    }

    @Test
    void parallelCollectorsPreserveEncounterOrder() {
        var numbers = IntStream.range(0, 5_000).boxed().toList();
        var successes = numbers.stream().map(Result::<Integer, String>ok).toList();
        assertUnmodifiableListEquals(
                numbers,
                successes.parallelStream().collect(Results.toListOrFirstError()).expect("all succeeded"));
        assertUnmodifiableListEquals(
                numbers,
                successes.parallelStream().collect(Results.toListOrAllErrors()).expect("all succeeded"));

        var mixed = new ArrayList<>(successes);
        Result<Integer, String> first = Result.err("first");
        mixed.add(100, first);
        mixed.add(4_000, Result.err("last"));
        assertSame(first, mixed.parallelStream().collect(Results.toListOrFirstError()));
        var errors = mixed.parallelStream()
                .collect(Results.toListOrAllErrors())
                .errOptional()
                .orElseThrow();
        assertUnmodifiableListEquals(List.of("first", "last"), errors);
        assertEquals(
                new Results.Partition<>(numbers, errors), mixed.parallelStream().collect(Results.toPartition()));
    }

    @Test
    void partitionTakesUnmodifiableSnapshots() {
        var values = new ArrayList<>(List.of(1));
        var errors = new ArrayList<>(List.of("bad"));
        var partition = new Results.Partition<>(values, errors);
        values.clear();
        errors.clear();

        assertUnmodifiableListEquals(List.of(1), partition.values());
        assertUnmodifiableListEquals(List.of("bad"), partition.errors());
    }

    @Test
    void collectorsRejectNullEvenAfterAnError() {
        List<Result<Integer, String>> inputs = Arrays.asList(Result.ok(1), Result.err("first"), null);
        assertRejectsNull(() -> inputs.stream().collect(Results.toListOrFirstError()));
        assertRejectsNull(() -> inputs.stream().collect(Results.toListOrAllErrors()));
        assertRejectsNull(() -> inputs.stream().collect(Results.toPartition()));
    }

    @Test
    void catchingOnlyCapturesTheSelectedExceptionTypeAndItsSubtypes() {
        assertEquals(Result.ok(42), Results.catching(IOException.class, () -> 42));
        var missing = new FileNotFoundException();
        var failed = Results.catching(IOException.class, () -> {
            throw missing;
        });
        assertSame(missing, failed.errOptional().orElseThrow());
    }

    @Test
    void bothCatchingMethodsPropagateUnmatchedExceptionsUnchanged() {
        var bug = new IllegalStateException();
        Results.ThrowingSupplier<Integer, IOException> supplier = () -> {
            throw bug;
        };
        assertSame(bug, assertThrows(IllegalStateException.class, () -> Results.catching(IOException.class, supplier)));
        assertSame(
                bug,
                assertThrows(IllegalStateException.class, () -> Results.runCatching(IOException.class, supplier::get)));
    }

    @Test
    @SuppressWarnings("NullAway")
    void catchingRejectsNullOutsideTheExceptionHandler() {
        assertRejectsNull(() -> Results.catching(Exception.class, () -> null));
        assertRejectsNull(() -> Results.catching(Exception.class, null));
        assertRejectsNull(() -> Results.runCatching(Exception.class, null));
    }

    @Test
    void runCatchingReturnsUnitOrTheSelectedException() {
        var written = new StringBuilder();
        var done = Results.runCatching(IOException.class, () -> written.append("ok"));
        assertSame(Result.ok(), done);
        assertSame(Unit.INSTANCE, done.expect("write"));
        assertEquals("ok", written.toString());

        var failure = new IOException();
        var failed = Results.runCatching(IOException.class, () -> {
            throw failure;
        });
        assertSame(failure, failed.errOptional().orElseThrow());
        var fatal = new AssertionError();
        Results.ThrowingRunnable<Exception> action = () -> {
            throw fatal;
        };
        assertSame(fatal, assertThrows(AssertionError.class, () -> Results.runCatching(Exception.class, action)));
    }

    @Test
    void zipCombinesSuccessfulValuesInArgumentOrder() {
        Result<String, String> a = Result.ok("a");
        Result<String, String> b = Result.ok("b");
        Result<String, String> c = Result.ok("c");
        assertEquals(Result.ok("ab"), Results.zip(a, b, String::concat));
        assertEquals(Result.ok("abc"), Results.zip(a, b, c, (x, y, z) -> x + y + z));
        assertEquals(Result.ok("ab"), Results.zipOrAccumulate(a, b, String::concat));
        assertEquals(Result.ok("abc"), Results.zipOrAccumulate(a, b, c, (x, y, z) -> x + y + z));
    }

    @Test
    void zipSkipsTheCombinerAndKeepsTheFirstOrAllErrorsInOrder() {
        Result<Integer, String> ok = Result.ok(1);
        Result<Integer, String> first = Result.err("first");
        Result<Integer, String> last = Result.err("last");
        assertSame(first, Results.zip(first, last, (a, b) -> fail()));
        assertSame(last, Results.zip(ok, last, (a, b) -> fail()));
        assertSame(first, Results.zip(ok, first, last, (a, b, c) -> fail()));
        assertSame(last, Results.zip(ok, ok, last, (a, b, c) -> fail()));

        var errors = Results.zipOrAccumulate(first, last, (a, b) -> fail())
                .errOptional()
                .orElseThrow();
        assertUnmodifiableListEquals(List.of("first", "last"), errors);
        assertEquals(Result.err(List.of("last")), Results.zipOrAccumulate(ok, last, (a, b) -> fail()));
        assertEquals(Result.err(errors), Results.zipOrAccumulate(first, ok, last, (a, b, c) -> fail()));
    }

    @Test
    @SuppressWarnings("NullAway")
    void zipValidatesSkippedArgumentsAndRejectsNullResults() {
        Result<Integer, String> ok = Result.ok(1);
        Result<Integer, String> err = Result.err("first");

        assertRejectsNull(() -> Results.zip(err, ok, null));
        assertRejectsNull(() -> Results.zip(err, ok, ok, null));
        assertRejectsNull(() -> Results.zipOrAccumulate(err, ok, null));
        assertRejectsNull(() -> Results.zipOrAccumulate(err, ok, ok, null));
        assertRejectsNull(() -> Results.zip(err, null, (a, b) -> fail()));
        assertRejectsNull(() -> Results.zipOrAccumulate(err, ok, null, (a, b, c) -> fail()));
        assertRejectsNull(() -> Results.zip(ok, ok, (a, b) -> null));
        assertRejectsNull(() -> Results.zipOrAccumulate(ok, ok, ok, (a, b, c) -> null));
    }

    @Test
    void fromEitherMapsLeftToErrorAndRightToSuccess() {
        Either<String, Integer> left = Either.left("invalid");
        Either<String, Integer> right = Either.right(42);

        Result<Number, CharSequence> error = Results.fromEither(left);
        Result<Number, CharSequence> value = Results.fromEither(right);
        assertEquals(Result.err("invalid"), error);
        assertEquals(Result.ok(42), value);
        assertEquals(left, error.toEither());
        assertEquals(right, value.toEither());
    }

    @Test
    void conversionsOnlyBuildErrorsForMissingValues() {
        assertEquals(Result.ok("hi"), Results.fromOptional(Optional.of("hi"), () -> fail()));
        assertEquals(Result.err("err"), Results.fromOptional(Optional.empty(), () -> "err"));
        assertEquals(Result.ok("hi"), Results.fromNullable("hi", () -> fail()));
        assertEquals(Result.err("err"), Results.fromNullable(null, () -> "err"));
    }

    @Test
    @SuppressWarnings("NullAway")
    void conversionsRejectNullArgumentsAndErrors() {
        assertRejectsNull(() -> Results.flatten(null));
        assertRejectsNull(() -> Results.fromEither(null));
        assertRejectsNull(() -> Results.fromNullable(null, () -> null));
        assertRejectsNull(() -> Results.fromOptional(Optional.of("hi"), null));
    }
}
