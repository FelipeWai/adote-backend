package com.adote_me.api.security.config;

import io.github.bucket4j.TimeMeter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

@Configuration
@Import(CorsConfig.class)
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new Argon2PasswordEncoder(
                16,
                32,
                1,
                19 * 1024,
                2
        );
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            UrlBasedCorsConfigurationSource corsSource,
            JsonMapper mapper,
            @Value("${adote.limites.max-ips}") int maxIps,
            @Value("${adote.limites.ativacao}") int ativacao,
            @Value("${adote.limites.intervalo-ativacao}") Duration intervaloAtivacao,
            @Value("${adote.limites.reenvio}") int reenvio,
            @Value("${adote.limites.intervalo-reenvio}") Duration intervaloReenvio,
            @Value("${springdoc.api-docs.enabled:false}") boolean apiDocsEnabled,
            @Value("${springdoc.swagger-ui.enabled:false}") boolean swaggerUiEnabled
    ) throws Exception {
        var filtro = new FiltroLimiteAtivacao(
                new LimitePorIp(ativacao, intervaloAtivacao, maxIps, TimeMeter.SYSTEM_NANOTIME),
                new LimitePorIp(reenvio, intervaloReenvio, maxIps, TimeMeter.SYSTEM_NANOTIME),
                mapper);
        http
                .cors(cors -> cors.configurationSource(corsSource))
                .addFilterBefore(filtro, BasicAuthenticationFilter.class)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(auth -> {
                    auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers(HttpMethod.POST, "/ongs").permitAll()
                            .requestMatchers(FiltroLimiteAtivacao.ATIVAR, FiltroLimiteAtivacao.REENVIAR).permitAll();
                    if (apiDocsEnabled) {
                        auth.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs.yaml").permitAll();
                        if (swaggerUiEnabled) {
                            auth.requestMatchers(HttpMethod.GET,
                                    "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/swagger-config").permitAll();
                        }
                    }
                    auth.anyRequest().authenticated();
                })
                .httpBasic(Customizer.withDefaults());

        return http.build();
    }
}
