// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Both values and errors must be non-null. Callbacks are checked eagerly,
 * but only the current branch invokes its callback.
 */
public sealed interface Result<T, E> permits Result.Ok, Result.Err {

    static <T, E> Result<T, E> ok(T value) {
        return new Ok<>(value);
    }

    /** Returns a shared success carrying {@link Unit#INSTANCE}. */
    static <E> Result<Unit, E> ok() {
        return Ok.SHARED_UNIT.withErrorType();
    }

    static <T, E> Result<T, E> err(E error) {
        return new Err<>(error);
    }

    default boolean isOk() {
        return this instanceof Ok<?, ?>;
    }

    /** Returns true only for a success whose value matches the predicate. */
    default boolean isOk(Predicate<? super T> predicate) {
        Objects.requireNonNull(predicate, "predicate must not be null");
        return this instanceof Ok(var value) && predicate.test(value);
    }

    default boolean isErr() {
        return this instanceof Err<?, ?>;
    }

    /** Returns true only for a failure whose error matches the predicate. */
    default boolean isErr(Predicate<? super E> predicate) {
        Objects.requireNonNull(predicate, "predicate must not be null");
        return this instanceof Err(var error) && predicate.test(error);
    }

    default <U> Result<U, E> map(Function<? super T, ? extends U> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Ok(var value) -> ok(mapper.apply(value));
            case Err<T, E> err -> Err.propagate(err);
        };
    }

    default <F> Result<T, F> mapErr(Function<? super E, ? extends F> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Ok<T, E> ok -> ok.withErrorType();
            case Err(var error) -> err(mapper.apply(error));
        };
    }

    /** Preserves the branch and invokes exactly one of the two mappers. */
    default <U, F> Result<U, F> mapBoth(Function<? super T, ? extends U> onOk, Function<? super E, ? extends F> onErr) {
        Objects.requireNonNull(onOk, "onOk must not be null");
        Objects.requireNonNull(onErr, "onErr must not be null");
        return switch (this) {
            case Ok(var value) -> ok(onOk.apply(value));
            case Err(var error) -> err(onErr.apply(error));
        };
    }

    /** Builds an error only when the predicate rejects a success value. */
    default Result<T, E> ensure(Predicate<? super T> predicate, Function<? super T, ? extends E> errorFactory) {
        Objects.requireNonNull(predicate, "predicate must not be null");
        Objects.requireNonNull(errorFactory, "errorFactory must not be null");
        if (this instanceof Ok(var value) && !predicate.test(value)) {
            return err(errorFactory.apply(value));
        }
        return this;
    }

    default <U> Result<U, E> flatMap(Function<? super T, ? extends Result<U, E>> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Ok(var value) -> Objects.requireNonNull(mapper.apply(value), "mapper returned null");
            case Err<T, E> err -> Err.propagate(err);
        };
    }

    default <F> Result<T, F> flatMapErr(Function<? super E, ? extends Result<T, F>> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Ok<T, E> ok -> ok.withErrorType();
            case Err(var error) -> Objects.requireNonNull(mapper.apply(error), "mapper returned null");
        };
    }

    default Result<T, E> inspect(Consumer<? super T> action) {
        Objects.requireNonNull(action, "action must not be null");
        if (this instanceof Ok(var value)) {
            action.accept(value);
        }
        return this;
    }

    default Result<T, E> inspectErr(Consumer<? super E> action) {
        Objects.requireNonNull(action, "action must not be null");
        if (this instanceof Err(var error)) {
            action.accept(error);
        }
        return this;
    }

    default <R> R fold(Function<? super T, ? extends R> onOk, Function<? super E, ? extends R> onErr) {
        Objects.requireNonNull(onOk, "onOk must not be null");
        Objects.requireNonNull(onErr, "onErr must not be null");
        return switch (this) {
            case Ok(var value) -> Objects.requireNonNull(onOk.apply(value), "onOk returned null");
            case Err(var error) -> Objects.requireNonNull(onErr.apply(error), "onErr returned null");
        };
    }

    default T orElse(T fallback) {
        Objects.requireNonNull(fallback, "fallback must not be null");
        return this instanceof Ok(var value) ? value : fallback;
    }

    /** Returns the success value or maps the error to a fallback value. */
    default T orElseMap(Function<? super E, ? extends T> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Ok(var value) -> value;
            case Err(var error) -> Objects.requireNonNull(mapper.apply(error), "mapper returned null");
        };
    }

    <X extends Throwable> T orElseThrow(Function<? super E, ? extends X> exceptionMapper) throws X;

    /**
     * Returns the success value or reports the failure with the supplied message.
     *
     * @throws IllegalStateException on failure, retaining a throwable error as the cause
     */
    T expect(String message);

    default Optional<T> okOptional() {
        return this instanceof Ok(var value) ? Optional.of(value) : Optional.empty();
    }

    default Optional<E> errOptional() {
        return this instanceof Err(var error) ? Optional.of(error) : Optional.empty();
    }

    /** Produces a single success value or an empty stream on failure. */
    default Stream<T> stream() {
        return this instanceof Ok(var value) ? Stream.of(value) : Stream.empty();
    }

    /** Maps {@link Ok} to {@link Either.Right} and {@link Err} to {@link Either.Left}. */
    default Either<E, T> toEither() {
        return fold(Either::right, Either::left);
    }

    record Ok<T, E>(T value) implements Result<T, E> {

        private static final Ok<Unit, ?> SHARED_UNIT = new Ok<>(Unit.INSTANCE);

        public Ok {
            Objects.requireNonNull(value, "value must not be null");
        }

        // Ok stores only T, so its error type can change without copying the value.
        @SuppressWarnings("unchecked")
        private <F> Ok<T, F> withErrorType() {
            return (Ok<T, F>) this;
        }

        @Override
        public <X extends Throwable> T orElseThrow(Function<? super E, ? extends X> exceptionMapper) {
            Objects.requireNonNull(exceptionMapper, "exceptionMapper must not be null");
            return value;
        }

        @Override
        public T expect(String message) {
            Objects.requireNonNull(message, "message must not be null");
            return value;
        }
    }

    record Err<T, E>(E error) implements Result<T, E> {
        public Err {
            Objects.requireNonNull(error, "error must not be null");
        }

        // Err stores only the error, which is already assignable to E.
        @SuppressWarnings("unchecked")
        static <T, E> Err<T, E> propagate(Err<?, ? extends E> err) {
            return (Err<T, E>) err;
        }

        @Override
        public <X extends Throwable> T orElseThrow(Function<? super E, ? extends X> exceptionMapper) throws X {
            Objects.requireNonNull(exceptionMapper, "exceptionMapper must not be null");
            throw Objects.requireNonNull(exceptionMapper.apply(error), "exceptionMapper returned null");
        }

        @Override
        public T expect(String message) {
            Objects.requireNonNull(message, "message must not be null");
            String detail = message + ": " + error;
            if (error instanceof Throwable cause) {
                throw new IllegalStateException(detail, cause);
            }
            throw new IllegalStateException(detail);
        }
    }
}
