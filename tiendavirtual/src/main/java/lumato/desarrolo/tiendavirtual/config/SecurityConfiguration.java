package lumato.desarrolo.tiendavirtual.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Autowired
    private CustomAccessFilter customAccessFilter;

    // El filtro corre solo dentro de la cadena de seguridad. Sin esto Spring Boot lo registra además por
    // afuera: ahí no hay CORS ni se limpia la sesión del hilo al terminar
    @Bean
    public FilterRegistrationBean<CustomAccessFilter> filtroSoloEnLaCadenaDeSeguridad(CustomAccessFilter filtro) {
        FilterRegistrationBean<CustomAccessFilter> registro = new FilterRegistrationBean<>(filtro);
        registro.setEnabled(false);
        return registro;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Cabeceras de seguridad estrictas (HSTS, X-Content-Type-Options, FrameOptions, ReferrerPolicy)
                .headers(headers -> headers
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31536000)
                        )
                        .frameOptions(frame -> frame.deny())
                        .xssProtection(Customizer.withDefaults())
                        .contentTypeOptions(Customizer.withDefaults())
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                )
                .authorizeHttpRequests(request -> {
                    // 1. RUTAS 100% PÚBLICAS (No requieren token)
                    request.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/api/health","/share/**")
                            .permitAll();
                    request.requestMatchers("/api/register", "/api/auth/login", "/api/auth/recuperar-password",
                            "/api/auth/reset-password", "/api/negocios/publico/**").permitAll();
                    request.requestMatchers(HttpMethod.POST, "/api/pagos/notificacion").permitAll(); // Avisos de Mercado Pago

                    // 2. E-COMMERCE PÚBLICO (Cualquiera puede VER el catálogo sin ver costos ni proveedores)
                    request.requestMatchers(HttpMethod.GET, "/api/productos/publico/**").permitAll();
                    request.requestMatchers(HttpMethod.GET, "/api/categorias/publico/**").permitAll();
                    request.requestMatchers(HttpMethod.GET, "/api/banner/publico/**").permitAll();

                    // 3. CLIENTES / USUARIOS LOGUEADOS
                    request.requestMatchers("/api/user/me/**").authenticated();
                    request.requestMatchers(HttpMethod.POST, "/api/pedidos").authenticated(); // Crear pedido
                    request.requestMatchers(HttpMethod.GET, "/api/pedidos/mis-pedidos").authenticated(); // Historial propio

                    // 4. CAJA Y MOSTRADOR (Solo empleados autorizados)
                    request.requestMatchers("/api/caja/**").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.GET, "/api/buscar").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers("/api/stock/**").hasAnyAuthority("ADMIN", "CAJERO");

                    // 5. GESTIÓN DE PEDIDOS DESDE EL PANEL
                    request.requestMatchers(HttpMethod.GET, "/api/pedidos/notificaciones").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.GET, "/api/pedidos/recientes").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.GET, "/api/pedidos").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.GET, "/api/pedidos/{id}").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.PUT, "/api/pedidos/{id}/**").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.POST, "/api/pedidos/{id}/**").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.DELETE, "/api/pedidos/{id}/**").hasAuthority("ADMIN");

                    // 6. ADMINISTRACIÓN TOTAL (Exclusivo dueño / ADMIN)
                    request.requestMatchers("/api/estadisticas/**").hasAuthority("ADMIN");
                    request.requestMatchers("/api/proveedores/**").hasAuthority("ADMIN");
                    request.requestMatchers("/api/picking/**").hasAuthority("ADMIN"); // Muestra y cambia costos

                    // Productos internos (con datos de costo, PPP, etc.)
                    request.requestMatchers(HttpMethod.GET, "/api/productos/**").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.POST, "/api/productos/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.PUT, "/api/productos/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.DELETE, "/api/productos/**").hasAuthority("ADMIN");

                    // Categorías internas
                    request.requestMatchers(HttpMethod.GET, "/api/categorias/**").hasAnyAuthority("ADMIN", "CAJERO");
                    request.requestMatchers(HttpMethod.POST, "/api/categorias/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.PUT, "/api/categorias/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.DELETE, "/api/categorias/**").hasAuthority("ADMIN");

                    // Banners
                    request.requestMatchers(HttpMethod.GET, "/api/banner/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.POST, "/api/banner/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.PUT, "/api/banner/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.DELETE, "/api/banner/**").hasAuthority("ADMIN");

                    // Gestión de usuarios y roles
                    request.requestMatchers(HttpMethod.POST, "/api/user/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.GET, "/api/user/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.PUT, "/api/user/**").hasAuthority("ADMIN");
                    request.requestMatchers(HttpMethod.DELETE, "/api/user/**").hasAuthority("ADMIN");

                    // 7. CUALQUIER OTRA RUTA NO ESPECIFICADA QUEDA BLOQUEADA
                    request.anyRequest().authenticated();
                });

        // Agregamos tu filtro personalizado antes del de autenticación de Spring
        http.addFilterBefore(customAccessFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // Orígenes permitidos restringidos: localhost en desarrollo y dominios oficiales en producción
        configuration.setAllowedOriginPatterns(List.of(
                "http://localhost:5173",
                "http://localhost:3000",
                "http://*.localhost:5173",
                "http://*.localhost:3000",
                "https://lumatosystem.com.ar",
                "https://*.lumatosystem.com.ar"
        ));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L); // Cache de preflight por 1 hora

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
