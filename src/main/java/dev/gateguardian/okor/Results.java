// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collector;
import org.jspecify.annotations.Nullable;

/**
 * Collectors preserve encounter order, reject null elements and return unmodifiable lists.
 *
 * <p>Combiners run only when all inputs succeed. Otherwise {@code zip} returns the first
 * error and {@code zipOrAccumulate} returns every error in argument order.
 */
public final class Results {

    private Results() {}

    @FunctionalInterface
    public interface ThrowingSupplier<T, X extends Exception> {
        T get() throws X;
    }

    @FunctionalInterface
    public interface ThrowingRunnable<X extends Exception> {
        void run() throws X;
    }

    @FunctionalInterface
    public interface TriFunction<A, B, C, R> {
        R apply(A first, B second, C third);
    }

    /**
     * Keeps the first error and releases buffered values. The stream still processes later elements.
     * Use {@link #mapUntilError(Iterable, Function)} to stop mapping at the first error.
     */
    public static <T, E> Collector<Result<T, E>, ?, Result<List<T>, E>> toListOrFirstError() {
        return Collector.of(FirstErrorAcc<T, E>::new, FirstErrorAcc::add, FirstErrorAcc::merge, FirstErrorAcc::finish);
    }

    public static <T, E> Collector<Result<T, E>, ?, Result<List<T>, List<E>>> toListOrAllErrors() {
        return Collector.of(AllErrorsAcc<T, E>::new, AllErrorsAcc::add, AllErrorsAcc::merge, AllErrorsAcc::finish);
    }

    /** Both lists are unmodifiable snapshots in encounter order. */
    public record Partition<T, E>(List<T> values, List<E> errors) {
        public Partition {
            values = List.copyOf(values);
            errors = List.copyOf(errors);
        }
    }

    public static <T, E> Collector<Result<T, E>, ?, Partition<T, E>> toPartition() {
        return Collector.of(PartitionAcc<T, E>::new, PartitionAcc::add, PartitionAcc::merge, PartitionAcc::finish);
    }

    /** Removes one level of nesting, returning the inner result or the outer error unchanged. */
    public static <T, E> Result<T, E> flatten(Result<Result<T, E>, E> nested) {
        Objects.requireNonNull(nested, "nested must not be null");
        return nested.flatMap(Function.identity());
    }

    /**
     * Returns the first error without reading further elements, or all values in iteration order
     * as an unmodifiable list. Empty input succeeds with an empty list.
     */
    public static <T, E> Result<List<T>, E> all(Iterable<? extends Result<? extends T, ? extends E>> results) {
        return mapUntilError(results, Function.identity());
    }

    /** Maps sequentially and stops at the first error. On success the list is unmodifiable. */
    public static <A, T, E> Result<List<T>, E> mapUntilError(
            Iterable<? extends A> inputs, Function<? super A, ? extends Result<? extends T, ? extends E>> mapper) {
        Objects.requireNonNull(inputs, "inputs must not be null");
        Objects.requireNonNull(mapper, "mapper must not be null");
        var values = new ArrayList<T>();
        for (A element : inputs) {
            Objects.requireNonNull(element, "element must not be null");
            var result = Objects.requireNonNull(mapper.apply(element), "mapper returned null");
            switch (result) {
                case Result.Ok(var value) -> values.add(value);
                case Result.Err<?, ? extends E> err -> {
                    return Result.Err.propagate(err);
                }
            }
        }
        return Result.ok(List.copyOf(values));
    }

    /**
     * Captures only exceptions assignable to {@code exceptionType}. All others propagate.
     * A null return value always throws {@link NullPointerException}, even when that exception
     * type would be captured from the supplier.
     */
    public static <T, X extends Exception> Result<T, X> catching(
            Class<X> exceptionType, ThrowingSupplier<T, X> supplier) {
        Objects.requireNonNull(exceptionType, "exceptionType must not be null");
        Objects.requireNonNull(supplier, "supplier must not be null");
        T value;
        try {
            value = supplier.get();
        } catch (Exception e) {
            return capture(exceptionType, e);
        }
        return Result.ok(value);
    }

    /** Uses the exception policy of {@link #catching(Class, ThrowingSupplier)}. */
    public static <X extends Exception> Result<Unit, X> runCatching(
            Class<X> exceptionType, ThrowingRunnable<X> action) {
        Objects.requireNonNull(exceptionType, "exceptionType must not be null");
        Objects.requireNonNull(action, "action must not be null");
        try {
            action.run();
        } catch (Exception e) {
            return capture(exceptionType, e);
        }
        return Result.ok();
    }

    public static <A, B, R, E> Result<R, E> zip(
            Result<A, ? extends E> first,
            Result<B, ? extends E> second,
            BiFunction<? super A, ? super B, ? extends R> combiner) {
        Objects.requireNonNull(first, "first must not be null");
        Objects.requireNonNull(second, "second must not be null");
        Objects.requireNonNull(combiner, "combiner must not be null");
        if (first instanceof Result.Err<A, ? extends E> err) {
            return Result.Err.propagate(err);
        }
        if (second instanceof Result.Err<B, ? extends E> err) {
            return Result.Err.propagate(err);
        }
        A a = ((Result.Ok<A, ?>) first).value();
        B b = ((Result.Ok<B, ?>) second).value();
        return Result.ok(combiner.apply(a, b));
    }

    public static <A, B, C, R, E> Result<R, E> zip(
            Result<A, ? extends E> first,
            Result<B, ? extends E> second,
            Result<C, ? extends E> third,
            TriFunction<? super A, ? super B, ? super C, ? extends R> combiner) {
        Objects.requireNonNull(first, "first must not be null");
        Objects.requireNonNull(second, "second must not be null");
        Objects.requireNonNull(third, "third must not be null");
        Objects.requireNonNull(combiner, "combiner must not be null");
        if (first instanceof Result.Err<A, ? extends E> err) {
            return Result.Err.propagate(err);
        }
        if (second instanceof Result.Err<B, ? extends E> err) {
            return Result.Err.propagate(err);
        }
        if (third instanceof Result.Err<C, ? extends E> err) {
            return Result.Err.propagate(err);
        }
        A a = ((Result.Ok<A, ?>) first).value();
        B b = ((Result.Ok<B, ?>) second).value();
        C c = ((Result.Ok<C, ?>) third).value();
        return Result.ok(combiner.apply(a, b, c));
    }

    public static <A, B, R, E> Result<R, List<E>> zipOrAccumulate(
            Result<A, ? extends E> first,
            Result<B, ? extends E> second,
            BiFunction<? super A, ? super B, ? extends R> combiner) {
        Objects.requireNonNull(first, "first must not be null");
        Objects.requireNonNull(second, "second must not be null");
        Objects.requireNonNull(combiner, "combiner must not be null");
        if (first instanceof Result.Ok(var a) && second instanceof Result.Ok(var b)) {
            return Result.ok(combiner.apply(a, b));
        }
        return accumulatedErrors(first, second);
    }

    public static <A, B, C, R, E> Result<R, List<E>> zipOrAccumulate(
            Result<A, ? extends E> first,
            Result<B, ? extends E> second,
            Result<C, ? extends E> third,
            TriFunction<? super A, ? super B, ? super C, ? extends R> combiner) {
        Objects.requireNonNull(first, "first must not be null");
        Objects.requireNonNull(second, "second must not be null");
        Objects.requireNonNull(third, "third must not be null");
        Objects.requireNonNull(combiner, "combiner must not be null");
        if (first instanceof Result.Ok(var a)
                && second instanceof Result.Ok(var b)
                && third instanceof Result.Ok(var c)) {
            return Result.ok(combiner.apply(a, b, c));
        }
        return accumulatedErrors(first, second, third);
    }

    @SafeVarargs
    private static <R, E> Result<R, List<E>> accumulatedErrors(Result<?, ? extends E>... results) {
        var errors = new ArrayList<E>(results.length);
        for (var result : results) {
            if (result instanceof Result.Err(var error)) {
                errors.add(error);
            }
        }
        return Result.err(List.copyOf(errors));
    }

    /** Reverses {@link Result#toEither()} by mapping Left to Err and Right to Ok. */
    public static <T, E> Result<T, E> fromEither(Either<? extends E, ? extends T> either) {
        Objects.requireNonNull(either, "either must not be null");
        return either.fold(Result::err, Result::ok);
    }

    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    public static <T, E> Result<T, E> fromOptional(
            Optional<? extends T> optional, Supplier<? extends E> errorSupplier) {
        return fromNullable(optional.orElse(null), errorSupplier);
    }

    @SuppressWarnings("exports")
    public static <T, E> Result<T, E> fromNullable(@Nullable T value, Supplier<? extends E> errorSupplier) {
        Objects.requireNonNull(errorSupplier, "errorSupplier must not be null");
        return value != null ? Result.ok(value) : Result.err(errorSupplier.get());
    }

    private static <T, X extends Exception> Result<T, X> capture(Class<X> type, Exception e) {
        if (type.isInstance(e)) {
            return Result.err(type.cast(e));
        }
        throw Results.sneakyThrow(e);
    }

    @SuppressWarnings("unchecked")
    private static <X extends Throwable> RuntimeException sneakyThrow(Throwable throwable) throws X {
        throw (X) throwable;
    }

    private static final class FirstErrorAcc<T, E> {
        private List<T> values = new ArrayList<>();
        private Result.@Nullable Err<T, E> firstError;

        void add(Result<T, E> result) {
            Objects.requireNonNull(result, "result must not be null");
            if (firstError != null) {
                return;
            }
            switch (result) {
                case Result.Ok<T, E> ok -> values.add(ok.value());
                case Result.Err<T, E> err -> {
                    firstError = err;
                    values = List.of();
                }
            }
        }

        FirstErrorAcc<T, E> merge(FirstErrorAcc<T, E> other) {
            if (this.firstError != null) {
                return this;
            }
            if (other.firstError != null) {
                return other;
            }
            values.addAll(other.values);
            return this;
        }

        Result<List<T>, E> finish() {
            if (firstError != null) {
                return Result.Err.propagate(firstError);
            }
            return Result.ok(List.copyOf(values));
        }
    }

    private static final class AllErrorsAcc<T, E> {
        private List<T> values = new ArrayList<>();
        private @Nullable ArrayList<E> errors;

        void add(Result<T, E> result) {
            Objects.requireNonNull(result, "result must not be null");
            switch (result) {
                case Result.Ok(var value) -> {
                    if (errors == null) {
                        values.add(value);
                    }
                }
                case Result.Err(var error) -> {
                    if (errors == null) {
                        errors = new ArrayList<>();
                        values = List.of();
                    }
                    errors.add(error);
                }
            }
        }

        AllErrorsAcc<T, E> merge(AllErrorsAcc<T, E> other) {
            if (errors != null) {
                if (other.errors != null) {
                    errors.addAll(other.errors);
                }
                return this;
            }
            if (other.errors != null) {
                return other;
            }
            values.addAll(other.values);
            return this;
        }

        Result<List<T>, List<E>> finish() {
            if (errors != null) {
                return Result.err(List.copyOf(errors));
            }
            return Result.ok(List.copyOf(values));
        }
    }

    private static final class PartitionAcc<T, E> {
        private final ArrayList<T> values = new ArrayList<>();
        private final ArrayList<E> errors = new ArrayList<>();

        void add(Result<T, E> result) {
            Objects.requireNonNull(result, "result must not be null");
            switch (result) {
                case Result.Ok(var value) -> values.add(value);
                case Result.Err(var error) -> errors.add(error);
            }
        }

        PartitionAcc<T, E> merge(PartitionAcc<T, E> other) {
            this.values.addAll(other.values);
            this.errors.addAll(other.errors);
            return this;
        }

        Partition<T, E> finish() {
            return new Partition<>(values, errors);
        }
    }
}
