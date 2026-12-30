// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import static java.util.Objects.requireNonNull;

import java.util.Map;
import java.util.function.Function;

public record Pair<A, B>(A first, B second) {

    public Pair {
        requireNonNull(first, "first must not be null");
        requireNonNull(second, "second must not be null");
    }

    public static <A, B> Pair<A, B> of(A first, B second) {
        return new Pair<>(first, second);
    }

    public Pair<B, A> swap() {
        return new Pair<>(second, first);
    }

    public <C> Pair<C, B> mapFirst(Function<? super A, ? extends C> mapper) {
        return new Pair<>(mapper.apply(first), second);
    }

    public <C> Pair<A, C> mapSecond(Function<? super B, ? extends C> mapper) {
        return new Pair<>(first, mapper.apply(second));
    }

    /** The returned entry is immutable. */
    public Map.Entry<A, B> toMapEntry() {
        return Map.entry(first, second);
    }
}
