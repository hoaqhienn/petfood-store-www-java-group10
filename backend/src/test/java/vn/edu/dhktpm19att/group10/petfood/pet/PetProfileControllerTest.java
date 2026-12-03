package vn.edu.dhktpm19att.group10.petfood.pet;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.config.SecurityConfig;
import vn.edu.dhktpm19att.group10.petfood.pet.PetDtos.PetResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web layer of pet profiles: routes, security, status codes and error bodies. The service is mocked. */
@WebMvcTest(PetProfileController.class)
@Import(SecurityConfig.class)
class PetProfileControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean PetProfileService pets;

    private static PetResponse mup() {
        return new PetResponse("3", "Mướp", "CAT", null, 12, 4000, null, null, 0);
    }

    @Test
    void guestGets401AndTheServiceIsNotCalled() throws Exception {
        mvc.perform(get("/api/v1/me/pets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        verifyNoInteractions(pets);
    }

    @Test
    void listReturnsThePetsOfTheSignedInUser() throws Exception {
        when(pets.list(argThat(auth -> "7".equals(auth.getName())))).thenReturn(List.of(mup()));

        mvc.perform(get("/api/v1/me/pets").with(user("7").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("3"))
                .andExpect(jsonPath("$[0].ownerId").doesNotExist());
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        when(pets.create(any(), any())).thenReturn(mup());

        mvc.perform(post("/api/v1/me/pets").with(user("7").roles("CUSTOMER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Mướp\",\"species\":\"CAT\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/me/pets/3"))
                .andExpect(jsonPath("$.name").value("Mướp"));
    }

    @Test
    void writeWithoutCsrfIsRejected() throws Exception {
        mvc.perform(post("/api/v1/me/pets").with(user("7").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        verify(pets, never()).create(any(), any());
    }

    @Test
    void malformedJsonAndWrongContentTypeAreRejected() throws Exception {
        mvc.perform(post("/api/v1/me/pets").with(user("7").roles("CUSTOMER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(post("/api/v1/me/pets").with(user("7").roles("CUSTOMER")).with(csrf())
                        .contentType(MediaType.TEXT_PLAIN).content("Mướp"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void serviceRejectionsBecomeTheStandardErrorBody() throws Exception {
        doThrow(new ApiException(404, "PET_NOT_FOUND", "Không tìm thấy hồ sơ thú cưng."))
                .when(pets).delete(any(), eq("99"));

        mvc.perform(delete("/api/v1/me/pets/99").with(user("7").roles("CUSTOMER")).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PET_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Không tìm thấy hồ sơ thú cưng."));
    }

    @Test
    void deleteReturns204AndDatabaseOutageReturns503() throws Exception {
        mvc.perform(delete("/api/v1/me/pets/3").with(user("7").roles("CUSTOMER")).with(csrf()))
                .andExpect(status().isNoContent());

        when(pets.detail(any(), eq("3"))).thenThrow(new DataAccessResourceFailureException("down"));
        mvc.perform(get("/api/v1/me/pets/3").with(user("7").roles("CUSTOMER")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));
    }
}
