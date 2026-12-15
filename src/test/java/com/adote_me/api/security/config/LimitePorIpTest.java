package com.adote_me.api.security.config;

import io.github.bucket4j.TimeMeter;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LimitePorIpTest {

    private final TimeMeter tempo = mock(TimeMeter.class);
    private final LimitePorIp limite = new LimitePorIp(2, Duration.ofSeconds(60), 3, tempo);

    @Test
    void roundsUpAndRefillsAtBoundaryEvenWithBlockedAttempts() {
        assertThat(limite.esperaEmSegundos("a")).isZero();
        assertThat(limite.esperaEmSegundos("a")).isZero();
        assertThat(limite.esperaEmSegundos("a")).isEqualTo(60);
        when(tempo.currentTimeNanos()).thenReturn(59_999_999_999L);
        assertThat(limite.esperaEmSegundos("a")).isOne();
        when(tempo.currentTimeNanos()).thenReturn(60_000_000_000L);
        assertThat(limite.esperaEmSegundos("a")).isZero();
    }

    @Test
    void boundsAndExpiresIdleEntries() {
        IntStream.range(0, 100).forEach(i -> limite.esperaEmSegundos("ip" + i));
        assertThat(limite.contarEntradas()).isBetween(1L, 3L);
        when(tempo.currentTimeNanos()).thenReturn(120_000_000_000L);
        assertThat(limite.contarEntradas()).isZero();
    }

    @Test
    void sharesOneBucketUnderContention() {
        assertThat(IntStream.range(0, 100).parallel()
                .filter(i -> limite.esperaEmSegundos("a") == 0).count()).isEqualTo(2);
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new LimitePorIp(1, Duration.ZERO, 1, tempo))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
