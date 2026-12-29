// SPDX-License-Identifier: Apache-2.0

package dev.gateguardian.okor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

final class ResultTest {

    @Test
    void predicatesOnlyTestTheMatchingBranch() {
        Result<Integer, String> ok = Result.ok(443);
        Result<Integer, String> err = Result.err("missing");
        Predicate<Number> positive = n -> n.intValue() > 0;

        assertTrue(ok.isOk(positive));
        assertFalse(ok.isOk(port -> port == 80));
        assertFalse(err.isOk(port -> fail()));
        assertTrue(err.isErr("missing"::equals));
        assertFalse(err.isErr(String::isBlank));
        assertFalse(ok.isErr(error -> fail()));
    }

    @Test
    void mapsAndRecoversOnlyTheMatchingBranch() {
        Result<Integer, String> ok = Result.ok(42);
        Result<Integer, String> err = Result.err("boom");

        assertEquals(Result.ok("42"), ok.map(String::valueOf));
        assertSame(err, err.map(v -> fail()));
        assertSame(ok, ok.mapErr(e -> fail()));
        assertEquals(Result.err(4), err.mapErr(String::length));

        assertSame(err, ok.flatMap(v -> err));
        assertSame(err, err.flatMap(v -> fail()));
        assertSame(ok, ok.flatMapErr(e -> fail()));
        assertEquals(Result.ok(4), err.flatMapErr(e -> Result.ok(e.length())));
        assertEquals(Result.err(4), err.flatMapErr(e -> Result.err(e.length())));
    }

    @Test
    void mapBothPreservesTheBranchAndSkipsTheOtherMapper() {
        Result<Integer, String> ok = Result.ok(42);
        Result<Integer, String> err = Result.err("boom");
        assertEquals(Result.ok("42"), ok.mapBoth(String::valueOf, e -> fail()));
        assertEquals(Result.err(4), err.mapBoth(v -> fail(), String::length));
    }

    @Test
    void ensureBuildsAnErrorOnlyForARejectedValue() {
        Result<Integer, String> valid = Result.ok(443);
        Result<Integer, String> invalid = Result.ok(-1);
        Result<Integer, String> failed = Result.err("missing");
        assertSame(valid, valid.ensure(n -> n > 0, n -> fail()));
        assertEquals(Result.err("invalid -1"), invalid.ensure(n -> n > 0, n -> "invalid " + n));
        assertSame(failed, failed.ensure(n -> fail(), n -> fail()));
    }

    @Test
    void inspectPreservesInstanceAndOnlyRunsMatchingBranch() {
        Result<String, String> ok = Result.ok("hello");
        Result<String, String> err = Result.err("failed");
        var seen = new ArrayList<String>();
        assertSame(ok, ok.inspect(seen::add).inspectErr(e -> fail()));
        assertSame(err, err.inspect(v -> fail()).inspectErr(seen::add));
        assertEquals(List.of("hello", "failed"), seen);
    }

    @Test
    void foldAndFallbacksOnlyRunTheMatchingCallback() {
        Result<Integer, String> ok = Result.ok(10);
        Result<Integer, String> err = Result.err("bad");

        assertEquals("ok:10", ok.fold(v -> "ok:" + v, e -> fail()));
        assertEquals("err:bad", err.fold(v -> fail(), e -> "err:" + e));
        assertEquals(10, ok.orElse(99));
        assertEquals(99, err.orElse(99));
        assertEquals(10, ok.orElseMap(e -> fail()));
        assertEquals(3, err.orElseMap(String::length));
        assertEquals(10, ok.<RuntimeException>orElseThrow(e -> fail()));
        var thrown = assertThrows(IOException.class, () -> err.orElseThrow(IOException::new));
        assertEquals("bad", thrown.getMessage());
    }

    @Test
    void projectsSuccessAndFailureToOptionalStreamAndEither() {
        Result<Integer, String> ok = Result.ok(10);
        Result<Integer, String> err = Result.err("bad");
        assertEquals(Optional.of(10), ok.okOptional());
        assertEquals(Optional.empty(), ok.errOptional());
        assertEquals(Optional.empty(), err.okOptional());
        assertEquals(Optional.of("bad"), err.errOptional());
        assertEquals(List.of(10), ok.stream().toList());
        assertEquals(List.of(), err.stream().toList());
        assertEquals(Either.right(10), ok.toEither());
        assertEquals(Either.left("bad"), err.toEither());
    }

    @Test
    void expectFormatsRegularAndThrowableErrors() {
        Result<Integer, String> textErr = Result.err("missing");
        IllegalStateException plain = assertThrows(IllegalStateException.class, () -> textErr.expect("load"));
        assertEquals("load: missing", plain.getMessage());
        assertNull(plain.getCause());

        IOException cause = new IOException("disk full");
        Result<Integer, IOException> exErr = Result.err(cause);
        IllegalStateException wrapped = assertThrows(IllegalStateException.class, () -> exErr.expect("write"));
        assertEquals("write: " + cause, wrapped.getMessage());
        assertSame(cause, wrapped.getCause());
    }

    @Test
    @SuppressWarnings("NullAway")
    void rejectsNullArgumentsEvenOnTheSkippedBranch() {
        Result<String, String> ok = Result.ok("v");
        Result<String, String> err = Result.err("e");
        assertThrows(NullPointerException.class, () -> err.isOk(null));
        assertThrows(NullPointerException.class, () -> ok.isErr(null));
        assertThrows(NullPointerException.class, () -> err.map(null));
        assertThrows(NullPointerException.class, () -> ok.mapErr(null));
        assertThrows(NullPointerException.class, () -> err.mapBoth(null, e -> e));
        assertThrows(NullPointerException.class, () -> ok.mapBoth(v -> v, null));
        assertThrows(NullPointerException.class, () -> err.ensure(null, v -> v));
        assertThrows(NullPointerException.class, () -> ok.ensure(v -> true, null));
        assertThrows(NullPointerException.class, () -> err.flatMap(null));
        assertThrows(NullPointerException.class, () -> ok.flatMapErr(null));
        assertThrows(NullPointerException.class, () -> err.inspect(null));
        assertThrows(NullPointerException.class, () -> ok.inspectErr(null));
        assertThrows(NullPointerException.class, () -> err.fold(null, e -> e));
        assertThrows(NullPointerException.class, () -> ok.fold(v -> v, null));
        assertThrows(NullPointerException.class, () -> ok.orElse(null));
        assertThrows(NullPointerException.class, () -> ok.orElseMap(null));
        assertThrows(NullPointerException.class, () -> ok.orElseThrow(null));
        assertThrows(NullPointerException.class, () -> ok.expect(null));
    }

    @Test
    @SuppressWarnings("NullAway")
    void rejectsNullPayloadsAndCallbackResults() {
        assertThrows(NullPointerException.class, () -> Result.ok(null));
        assertThrows(NullPointerException.class, () -> Result.err(null));
        Result<String, String> ok = Result.ok("v");
        Result<String, String> err = Result.err("e");
        assertThrows(NullPointerException.class, () -> ok.ensure(v -> false, v -> null));
        assertThrows(NullPointerException.class, () -> ok.mapBoth(v -> null, e -> e));
        assertThrows(NullPointerException.class, () -> err.mapBoth(v -> v, e -> null));
        assertThrows(NullPointerException.class, () -> ok.flatMap(v -> null));
        assertThrows(NullPointerException.class, () -> err.flatMapErr(e -> null));
        assertThrows(NullPointerException.class, () -> ok.fold(v -> null, e -> e));
        assertThrows(NullPointerException.class, () -> err.fold(v -> v, e -> null));
        assertThrows(NullPointerException.class, () -> err.orElseMap(e -> null));
    }
}
