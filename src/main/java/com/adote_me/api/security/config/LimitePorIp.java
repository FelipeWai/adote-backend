package com.adote_me.api.security.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;

import java.time.Duration;

final class LimitePorIp {

    private final Cache<String, Bucket> limites;
    private final int capacidade;
    private final Duration intervalo;
    private final TimeMeter tempo;

    LimitePorIp(int capacidade, Duration intervalo, int maxIps, TimeMeter tempo) {
        if (capacidade < 1 || maxIps < 1 || intervalo.compareTo(Duration.ofSeconds(1)) < 0) {
            throw new IllegalArgumentException("Limites positivos e intervalo mínimo de um segundo obrigatórios");
        }
        this.capacidade = capacidade;
        this.intervalo = intervalo;
        this.tempo = tempo;
        this.limites = Caffeine.newBuilder()
                .ticker(tempo::currentTimeNanos)
                .maximumSize(maxIps)
                .expireAfterAccess(intervalo)
                .build();
    }

    long esperaEmSegundos(String ip) {
        Bucket bucket = limites.get(ip, chave -> Bucket.builder()
                .withCustomTimePrecision(tempo)
                .addLimit(limite -> limite.capacity(capacidade).refillIntervally(capacidade, intervalo))
                .build());
        var resultado = bucket.tryConsumeAndReturnRemaining(1);
        return resultado.isConsumed() ? 0 : Math.ceilDiv(resultado.getNanosToWaitForRefill(), 1_000_000_000L);
    }

    long contarEntradas() {
        limites.cleanUp();
        return limites.estimatedSize();
    }
}
