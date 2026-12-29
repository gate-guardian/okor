// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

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

        var values = result.expect("all succeeded");
        assertEquals(List.of(2, 1, 2), values);
        assertThrows(UnsupportedOperationException.class, () -> values.add(3));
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
        assertThrows(NullPointerException.class, () -> Results.all(null));
        assertThrows(NullPointerException.class, () -> Results.all(Arrays.asList(Result.ok(1), null)));
        assertThrows(NullPointerException.class, () -> Results.mapUntilError(List.of(1), n -> null));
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
        assertEquals(List.of(80, 443), values);
        assertThrows(UnsupportedOperationException.class, () -> values.add(8080));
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
        var values =
                successes.parallelStream().collect(Results.toListOrFirstError()).expect("all succeeded");
        assertEquals(numbers, values);
        assertThrows(UnsupportedOperationException.class, () -> values.add(1));
        assertEquals(Result.ok(numbers), successes.parallelStream().collect(Results.toListOrAllErrors()));

        var mixed = new ArrayList<>(successes);
        Result<Integer, String> first = Result.err("first");
        mixed.add(100, first);
        mixed.add(4_000, Result.err("last"));
        assertSame(first, mixed.parallelStream().collect(Results.toListOrFirstError()));
        var errors = mixed.parallelStream()
                .collect(Results.toListOrAllErrors())
                .errOptional()
                .orElseThrow();
        assertEquals(List.of("first", "last"), errors);
        assertThrows(UnsupportedOperationException.class, () -> errors.add("extra"));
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

        assertEquals(List.of(1), partition.values());
        assertEquals(List.of("bad"), partition.errors());
        assertThrows(
                UnsupportedOperationException.class, () -> partition.values().clear());
        assertThrows(
                UnsupportedOperationException.class, () -> partition.errors().clear());
    }

    @Test
    void collectorsRejectNullEvenAfterAnError() {
        List<Result<Integer, String>> inputs = Arrays.asList(Result.ok(1), Result.err("first"), null);
        assertThrows(NullPointerException.class, () -> inputs.stream().collect(Results.toListOrFirstError()));
        assertThrows(NullPointerException.class, () -> inputs.stream().collect(Results.toListOrAllErrors()));
        assertThrows(NullPointerException.class, () -> inputs.stream().collect(Results.toPartition()));
    }

    @Test
    void catchingOnlyCapturesTheSelectedExceptionTypeAndItsSubtypes() {
        assertEquals(Result.ok(42), Results.catching(IOException.class, () -> 42));
        var missing = new FileNotFoundException();
        var failed = Results.catching(IOException.class, () -> {
            throw missing;
        });
        assertSame(missing, failed.errOptional().orElseThrow());

        var bug = new IllegalStateException();
        assertSame(
                bug,
                assertThrows(
                        IllegalStateException.class,
                        () -> Results.catching(IOException.class, () -> {
                            throw bug;
                        })));
    }

    @Test
    @SuppressWarnings("NullAway")
    void catchingRejectsNullOutsideTheExceptionHandler() {
        assertThrows(NullPointerException.class, () -> Results.catching(Exception.class, () -> null));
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
        assertSame(
                fatal,
                assertThrows(
                        AssertionError.class,
                        () -> Results.runCatching(Exception.class, () -> {
                            throw fatal;
                        })));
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
        assertEquals(List.of("first", "last"), errors);
        assertThrows(UnsupportedOperationException.class, () -> errors.clear());
        assertEquals(Result.err(List.of("last")), Results.zipOrAccumulate(ok, last, (a, b) -> fail()));
        assertEquals(Result.err(errors), Results.zipOrAccumulate(first, ok, last, (a, b, c) -> fail()));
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
        assertThrows(NullPointerException.class, () -> Results.flatten(null));
        assertThrows(NullPointerException.class, () -> Results.fromEither(null));
        assertThrows(NullPointerException.class, () -> Results.fromNullable(null, () -> null));
        assertThrows(NullPointerException.class, () -> Results.fromOptional(Optional.of("hi"), null));
    }
}
