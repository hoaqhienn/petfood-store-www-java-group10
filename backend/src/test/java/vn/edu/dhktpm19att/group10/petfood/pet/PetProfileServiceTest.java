package vn.edu.dhktpm19att.group10.petfood.pet;

import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccount;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccountRepository;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests of the pet profile rules (BR21), with access checks and repositories mocked. */
class PetProfileServiceTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long OWNER = 7;

    AccountAccess access = mock(AccountAccess.class);
    PetProfileRepository pets = mock(PetProfileRepository.class);
    UserAccountRepository users = mock(UserAccountRepository.class);
    PetProfileService service;
    Authentication auth = new TestingAuthenticationToken("7", null, "ROLE_CUSTOMER");

    @BeforeEach
    void setUp() {
        service = new PetProfileService(access, pets, users);
        when(access.lockActiveBuyer(eq(auth), anyString())).thenReturn(OWNER);
        when(access.requireActiveBuyer(eq(auth), anyString())).thenReturn(OWNER);
    }

    private static JsonNode body(String json) throws Exception {
        return JSON.readTree(json);
    }

    private static PetProfile pet(long id, long version) {
        var pet = new PetProfile(mock(UserAccount.class),
                new PetProfile.Values("Mướp", "CAT", null, 12, 4000, null));
        ReflectionTestUtils.setField(pet, "id", id);
        ReflectionTestUtils.setField(pet, "version", version);
        return pet;
    }

    private static void assertRejected(Runnable call, int status, String code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(status);
            assertThat(e.code()).isEqualTo(code);
        });
    }

    @Test
    void createStoresTrimmedValuesForTheSessionOwner() throws Exception {
        when(pets.saveAndFlush(any())).thenAnswer(call -> {
            PetProfile saved = call.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 3L);
            return saved;
        });

        var created = service.create(auth, body("""
                {"name": "  Mướp ", "species": "CAT", "weightGrams": 4000, "preferences": " cá hồi "}"""));

        assertThat(created.id()).isEqualTo("3");
        assertThat(created.name()).isEqualTo("Mướp");
        assertThat(created.preferences()).isEqualTo("cá hồi");
        verify(users).getReferenceById(OWNER);
    }

    @Test
    void ownerCannotBeChosenInTheBody() {
        assertRejected(() -> service.create(auth, JSON.createObjectNode().put("name", "Mướp").put("species", "CAT")
                .put("ownerId", 99)), 422, "INVALID_INPUT");
        verify(pets, never()).saveAndFlush(any());
    }

    @Test
    void createValidatesSpeciesNameAndRanges() {
        assertRejected(() -> service.create(auth, JSON.createObjectNode().put("name", "Mướp").put("species", "BIRD")),
                422, "INVALID_INPUT");
        assertRejected(() -> service.create(auth, JSON.createObjectNode().put("name", " ").put("species", "DOG")),
                422, "INVALID_INPUT");
        assertRejected(() -> service.create(auth, JSON.createObjectNode().put("name", "Vàng").put("species", "DOG")
                .put("estimatedAgeMonths", 361)), 422, "INVALID_INPUT");
        assertRejected(() -> service.create(auth, JSON.createObjectNode().put("name", "Vàng").put("species", "DOG")
                .put("birthDate", "2099-01-01")), 422, "INVALID_INPUT");
    }

    @Test
    void anAccountKeepsAtMostTwentyPets() {
        when(pets.countByOwnerId(OWNER)).thenReturn(20L);

        assertRejected(() -> service.create(auth, JSON.createObjectNode().put("name", "Mướp").put("species", "CAT")),
                422, "PET_LIMIT");
    }

    @Test
    void updateKeepsFieldsThatAreNotSent() throws Exception {
        when(pets.lockByIdAndOwnerId(5, OWNER)).thenReturn(Optional.of(pet(5, 2)));
        when(pets.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        var updated = service.update(auth, "5", body("{\"weightGrams\": 4500, \"version\": 2}"));

        assertThat(updated.weightGrams()).isEqualTo(4500);
        assertThat(updated.name()).isEqualTo("Mướp");
        assertThat(updated.estimatedAgeMonths()).isEqualTo(12);
    }

    @Test
    void updateWithStaleVersionIsAConflict() throws Exception {
        when(pets.lockByIdAndOwnerId(5, OWNER)).thenReturn(Optional.of(pet(5, 3)));

        assertRejected(() -> service.update(auth, "5", JSON.createObjectNode().put("name", "Mi").put("version", 2)),
                409, "VERSION_CONFLICT");
        verify(pets, never()).saveAndFlush(any());
    }

    @Test
    void anotherOwnersPetOrABadIdIsNotFound() {
        when(pets.findByIdAndOwnerId(5, OWNER)).thenReturn(Optional.empty());

        assertRejected(() -> service.detail(auth, "5"), 404, "PET_NOT_FOUND");
        assertRejected(() -> service.detail(auth, "abc"), 404, "PET_NOT_FOUND");
        assertRejected(() -> service.delete(auth, "5"), 404, "PET_NOT_FOUND");
    }
}
