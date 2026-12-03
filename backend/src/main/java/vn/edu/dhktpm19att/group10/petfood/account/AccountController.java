package vn.edu.dhktpm19att.group10.petfood.account;

import java.net.URI;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import vn.edu.dhktpm19att.group10.petfood.account.AccountDtos.AccountResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** Sign-up, sign-in and the current user. Owns the HTTP Session; rules live in {@link AccountService}. */
@Tag(name = "Tài khoản")
@RestController
@RequestMapping("/api/v1")
class AccountController {
    private static final Map<String, String> FIELD_MESSAGES = Map.of(
            "displayName", "Tên hiển thị phải có từ 1 đến 120 ký tự.",
            "email", "Email không hợp lệ.",
            "password", "Mật khẩu phải có từ 8 đến 64 ký tự.");

    private final AccountService accounts;
    private final SecurityContextRepository contexts;
    private final CsrfTokenRepository csrf;

    AccountController(AccountService accounts, SecurityContextRepository contexts, CsrfTokenRepository csrf) {
        this.accounts = accounts;
        this.contexts = contexts;
        this.csrf = csrf;
    }

    @PostMapping("/auth/register")
    ResponseEntity<?> register(@Valid @RequestBody Registration request) {
        var account = accounts.register(request.email(), request.displayName(), request.password());
        // The new account is the caller's own profile, served at /me once signed in.
        return ResponseEntity.created(URI.create("/api/v1/me"))
                .body(Map.of("user", account, "emailStatus", "PENDING"));
    }

    @PostMapping("/auth/login")
    AccountResponse login(@Valid @RequestBody Credentials request, HttpServletRequest http, HttpServletResponse response) {
        var account = accounts.authenticate(request.email(), request.password());
        // Keep the guest cart, then rotate the Session id and CSRF token against fixation.
        var session = http.getSession();
        if (session.getAttribute("petfood.cartKey") == null) {
            session.setAttribute("petfood.cartKey", session.getId());
        }
        http.changeSessionId();
        csrf.saveToken(null, http, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                account.id(), null, List.of(new SimpleGrantedAuthority("ROLE_" + account.role()))));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, http, response);
        return account;
    }

    @GetMapping("/me")
    AccountResponse me(Authentication authentication) {
        return accounts.current(authentication);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalidInput(MethodArgumentNotValidException error) {
        // One entry per field, in a fixed message so a password value is never echoed back.
        var fields = error.getFieldErrors().stream().map(f -> f.getField().equals("emailValid") ? "email" : f.getField())
                .distinct().sorted()
                .map(f -> Map.of("field", f, "message", FIELD_MESSAGES.getOrDefault(f, "Giá trị không hợp lệ.")))
                .toList();
        return ApiError.of(422, "INVALID_INPUT", "Thông tin tài khoản không hợp lệ.", fields);
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Dịch vụ tài khoản tạm thời chưa khả dụng.");
    }

    record Registration(@NotBlank @Size(max = 120) String displayName,
            @NotBlank @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 64) String password) {
        @AssertTrue
        public boolean isEmailValid() {
            return email != null && AccountService.normalize(email).matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
        }
    }

    record Credentials(@NotBlank @Size(max = 254) String email,
            @NotBlank @Size(max = 64) String password) {}
}
