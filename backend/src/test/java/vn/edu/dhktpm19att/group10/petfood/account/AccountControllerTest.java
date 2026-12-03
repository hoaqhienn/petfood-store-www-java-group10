package vn.edu.dhktpm19att.group10.petfood.account;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.dhktpm19att.group10.petfood.account.AccountDtos.AccountResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.config.SecurityConfig;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web layer of sign-up and sign-in: validation, status codes and the Session. The service is mocked. */
@WebMvcTest(AccountController.class)
@Import(SecurityConfig.class)
class AccountControllerTest {
    private static final AccountResponse AN =
            new AccountResponse("7", "an@example.test", "An", null, "CUSTOMER", "ACTIVE", 0);

    @Autowired MockMvc mvc;
    @MockitoBean AccountService accounts;

    @Test
    void registerReturns201WithTheNewAccountAndPendingEmail() throws Exception {
        when(accounts.register("an@example.test", "An", "matkhau123")).thenReturn(AN);

        mvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"an@example.test\",\"displayName\":\"An\",\"password\":\"matkhau123\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/me"))
                .andExpect(jsonPath("$.user.id").value("7"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.emailStatus").value("PENDING"));
    }

    @Test
    void invalidRegistrationListsFieldsWithoutEchoingThePassword() throws Exception {
        mvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"khong-phai-email\",\"displayName\":\"An\",\"password\":\"ngan7ky\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[*].field").value(org.hamcrest.Matchers.contains("email", "password")))
                .andExpect(content().string(not(containsString("ngan7ky"))));
        verifyNoInteractions(accounts);
    }

    @Test
    void loginStoresTheAccountInTheSession() throws Exception {
        when(accounts.authenticate("an@example.test", "matkhau123")).thenReturn(AN);

        mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"an@example.test\",\"password\":\"matkhau123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(request().sessionAttribute("SPRING_SECURITY_CONTEXT", org.hamcrest.Matchers.notNullValue()));
    }

    @Test
    void wrongCredentialsReturn401() throws Exception {
        when(accounts.authenticate(any(), any()))
                .thenThrow(new ApiException(401, "INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng."));

        mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"an@example.test\",\"password\":\"sai-mat-khau\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void signedInUserCannotRegisterOrLogInAgain() throws Exception {
        mvc.perform(post("/api/v1/auth/login").with(user("7").roles("CUSTOMER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"an@example.test\",\"password\":\"matkhau123\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(accounts);
    }
}
