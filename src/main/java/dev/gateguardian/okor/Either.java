// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A choice between two equally valid alternatives. Callbacks are checked eagerly.
 * Mapping one side reuses the original instance when the other side is present.
 */
public sealed interface Either<L, R> permits Either.Left, Either.Right {

    static <L, R> Either<L, R> left(L value) {
        return new Left<>(value);
    }

    static <L, R> Either<L, R> right(R value) {
        return new Right<>(value);
    }

    default boolean isLeft() {
        return this instanceof Left<?, ?>;
    }

    /** Returns true only for a left value that matches the predicate. */
    default boolean isLeft(Predicate<? super L> predicate) {
        Objects.requireNonNull(predicate, "predicate must not be null");
        return this instanceof Left(var value) && predicate.test(value);
    }

    default boolean isRight() {
        return this instanceof Right<?, ?>;
    }

    /** Returns true only for a right value that matches the predicate. */
    default boolean isRight(Predicate<? super R> predicate) {
        Objects.requireNonNull(predicate, "predicate must not be null");
        return this instanceof Right(var value) && predicate.test(value);
    }

    default <L2> Either<L2, R> mapLeft(Function<? super L, ? extends L2> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Left(var value) -> left(mapper.apply(value));
            case Right<L, R> right -> right.withLeftType();
        };
    }

    default <R2> Either<L, R2> mapRight(Function<? super R, ? extends R2> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Left<L, R> left -> left.withRightType();
            case Right(var value) -> right(mapper.apply(value));
        };
    }

    /** Preserves the branch and invokes exactly one of the two mappers. */
    default <L2, R2> Either<L2, R2> mapBoth(
            Function<? super L, ? extends L2> onLeft, Function<? super R, ? extends R2> onRight) {
        Objects.requireNonNull(onLeft, "onLeft must not be null");
        Objects.requireNonNull(onRight, "onRight must not be null");
        return switch (this) {
            case Left(var value) -> left(onLeft.apply(value));
            case Right(var value) -> right(onRight.apply(value));
        };
    }

    /** Maps a left value to either branch and passes a right value through unchanged. */
    default <L2> Either<L2, R> flatMapLeft(Function<? super L, ? extends Either<L2, R>> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Left(var value) -> Objects.requireNonNull(mapper.apply(value), "mapper returned null");
            case Right<L, R> right -> right.withLeftType();
        };
    }

    /** Maps a right value to either branch and passes a left value through unchanged. */
    default <R2> Either<L, R2> flatMapRight(Function<? super R, ? extends Either<L, R2>> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        return switch (this) {
            case Left<L, R> left -> left.withRightType();
            case Right(var value) -> Objects.requireNonNull(mapper.apply(value), "mapper returned null");
        };
    }

    /** Observes a left value if present and returns this instance. */
    default Either<L, R> inspectLeft(Consumer<? super L> action) {
        Objects.requireNonNull(action, "action must not be null");
        if (this instanceof Left(var value)) {
            action.accept(value);
        }
        return this;
    }

    /** Observes a right value if present and returns this instance. */
    default Either<L, R> inspectRight(Consumer<? super R> action) {
        Objects.requireNonNull(action, "action must not be null");
        if (this instanceof Right(var value)) {
            action.accept(value);
        }
        return this;
    }

    default Either<R, L> swap() {
        return fold(Either::right, Either::left);
    }

    default <T> T fold(Function<? super L, ? extends T> onLeft, Function<? super R, ? extends T> onRight) {
        Objects.requireNonNull(onLeft, "onLeft must not be null");
        Objects.requireNonNull(onRight, "onRight must not be null");
        return switch (this) {
            case Left(var value) -> Objects.requireNonNull(onLeft.apply(value), "onLeft returned null");
            case Right(var value) -> Objects.requireNonNull(onRight.apply(value), "onRight returned null");
        };
    }

    default Optional<L> leftOptional() {
        return this instanceof Left(var value) ? Optional.of(value) : Optional.empty();
    }

    default Optional<R> rightOptional() {
        return this instanceof Right(var value) ? Optional.of(value) : Optional.empty();
    }

    record Left<L, R>(L value) implements Either<L, R> {
        public Left {
            Objects.requireNonNull(value, "value must not be null");
        }

        // Left stores only L, so its right type can change without copying the value.
        @SuppressWarnings("unchecked")
        private <R2> Left<L, R2> withRightType() {
            return (Left<L, R2>) this;
        }
    }

    record Right<L, R>(R value) implements Either<L, R> {
        public Right {
            Objects.requireNonNull(value, "value must not be null");
        }

        // Right stores only R, so its left type can change without copying the value.
        @SuppressWarnings("unchecked")
        private <L2> Right<L2, R> withLeftType() {
            return (Right<L2, R>) this;
        }
    }
}
