package vn.edu.dhktpm19att.group10.petfood.account;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.dhktpm19att.group10.petfood.account.AccountDtos.UserResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.common.PageResponse;
import vn.edu.dhktpm19att.group10.petfood.config.SecurityConfig;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web layer of admin user management: role check, query parameters and error mapping. The service is mocked. */
@WebMvcTest(AdminUserController.class)
@Import(SecurityConfig.class)
class AdminUserControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean AdminUserService users;

    @Test
    void customerGets403() throws Exception {
        mvc.perform(get("/api/v1/admin/users").with(user("7").roles("CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(users);
    }

    @Test
    void listPassesFiltersAndDefaultsToTheService() throws Exception {
        var row = new UserResponse("7", "an@example.test", "An", null, "CUSTOMER", "ACTIVE", Instant.EPOCH, 0, 2);
        when(users.list(any(), eq("an"), eq("ACTIVE"), eq(null), eq(0), eq(20)))
                .thenReturn(PageResponse.of(List.of(row), 0, 20, 1));

        mvc.perform(get("/api/v1/admin/users").param("q", "an").param("status", "ACTIVE").with(user("1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].orderCount").value(2))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void nonNumericPageIsABadRequest() throws Exception {
        mvc.perform(get("/api/v1/admin/users").param("page", "abc").with(user("1").roles("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void protectedAdminRejectionIsA409() throws Exception {
        when(users.update(any(), eq("1"), any()))
                .thenThrow(new ApiException(409, "ADMIN_PROTECTED", "Không thể khóa hoặc xóa chính tài khoản đang dùng."));

        mvc.perform(patch("/api/v1/admin/users/1").with(user("1").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"LOCKED\",\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADMIN_PROTECTED"));
        verify(users).update(any(), eq("1"), any());
    }
}
