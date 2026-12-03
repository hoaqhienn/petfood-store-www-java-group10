package vn.edu.dhktpm19att.group10.petfood.config;

import java.io.IOException;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, HttpSessionSecurityContextRepository contexts,
            HttpSessionCsrfTokenRepository csrf, ObjectMapper json,
            @Qualifier("requestMappingHandlerMapping") HandlerMapping routes) throws Exception {
        http.securityContext(config -> config.securityContextRepository(contexts))
                .csrf(config -> config.csrfTokenRepository(csrf))
                // Every route is implemented now, so a request without a login gets 401 as the API
                // contract says; 403 stays for a wrong role, a locked account or a missing CSRF token.
                .exceptionHandling(config -> config
                        .authenticationEntryPoint((request, response, error) -> write(json, response, 401,
                                ApiError.body("AUTH_REQUIRED", "Bạn cần đăng nhập để tiếp tục.")))
                        .accessDeniedHandler((request, response, error) -> write(json, response, 403,
                                error instanceof CsrfException
                                        ? ApiError.body("CSRF_INVALID", "Phiên làm việc đã đổi. Hãy tải lại trang rồi thử lại.")
                                        : ApiError.body("FORBIDDEN", "Bạn không có quyền thực hiện thao tác này."))))
                .logout(config -> config.logoutUrl("/api/v1/auth/logout")
                        .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));
        http.authorizeHttpRequests(auth -> auth
                // Errors forwarded to /error keep their real status (e.g. 400) instead of becoming 403.
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/info", "/actuator/health").permitAll()
                // API docs (springdoc); they return 404 when API_DOCS_ENABLED=false.
                .requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html",
                        "/swagger-ui/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/categories", "/api/v1/products", "/api/v1/products/{id}").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/cart", "/api/v1/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").anonymous()
                // Public but CSRF-protected and limited per Session by AiQuota.
                .requestMatchers(HttpMethod.POST, "/api/v1/search/semantic", "/api/v1/assistant/messages").permitAll()
                // Opt-in tracking works per Session for guests too; writes still need CSRF.
                .requestMatchers(HttpMethod.GET, "/api/v1/consent", "/api/v1/recommendations").permitAll()
                .requestMatchers(HttpMethod.PUT, "/api/v1/consent").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/events").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/me").authenticated()
                .requestMatchers("/api/v1/me/pets", "/api/v1/me/pets/**").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/checkout/preview").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/orders").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/orders/{id}/cancellation").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/orders", "/api/v1/orders/{id}").hasAnyRole("CUSTOMER", "ADMIN")
                // Controllers re-check that the admin is still ACTIVE in the database on every request.
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/cart/items").permitAll()
                .requestMatchers(HttpMethod.PATCH, "/api/v1/cart/items/{id}").permitAll()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/cart/items/{id}").permitAll()
                // A path or method no controller serves reaches Spring MVC, which answers 404 or 405 without
                // running any code. A new endpoint without its own rule above is still denied.
                .requestMatchers("/api/**").access(unmapped(routes))
                .anyRequest().denyAll());
        return http.build();
    }

    private static AuthorizationManager<RequestAuthorizationContext> unmapped(HandlerMapping routes) {
        return (authentication, context) -> new AuthorizationDecision(!mapped(routes, context.getRequest()));
    }

    /** Whether a controller method serves this method and path. */
    private static boolean mapped(HandlerMapping routes, HttpServletRequest request) {
        Object previous = request.getAttribute(ServletRequestPathUtils.PATH_ATTRIBUTE);
        ServletRequestPathUtils.parseAndCache(request);
        try {
            return routes.getHandler(request) != null;
        } catch (HttpRequestMethodNotSupportedException wrongMethod) {
            return false;
        } catch (Exception other) {
            // For example 415 on a real endpoint: keep it behind its access rule.
            return true;
        } finally {
            if (previous == null) ServletRequestPathUtils.clearParsedRequestPath(request);
            else request.setAttribute(ServletRequestPathUtils.PATH_ATTRIBUTE, previous);
        }
    }

    private static void write(ObjectMapper json, HttpServletResponse response, int status, ApiError body)
            throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getWriter(), body);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    HttpSessionSecurityContextRepository securityContexts() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    HttpSessionCsrfTokenRepository csrfTokens() {
        return new HttpSessionCsrfTokenRepository();
    }
}

