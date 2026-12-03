package vn.edu.dhktpm19att.group10.petfood.pet;

import java.net.URI;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;
import vn.edu.dhktpm19att.group10.petfood.pet.PetDtos.PetResponse;

/** Pet profiles of the signed-in customer (F11). Rules live in {@link PetProfileService}. */
@Tag(name = "Hồ sơ thú cưng")
@RestController
@RequestMapping("/api/v1/me/pets")
class PetProfileController {
    private final PetProfileService pets;

    PetProfileController(PetProfileService pets) {
        this.pets = pets;
    }

    @GetMapping
    List<PetResponse> list(Authentication auth) {
        return pets.list(auth);
    }

    @GetMapping("/{id}")
    PetResponse detail(Authentication auth, @PathVariable String id) {
        return pets.detail(auth, id);
    }

    @PostMapping
    ResponseEntity<PetResponse> create(Authentication auth, @RequestBody JsonNode body) {
        var pet = pets.create(auth, body);
        return ResponseEntity.created(URI.create("/api/v1/me/pets/" + pet.id())).body(pet);
    }

    @PatchMapping("/{id}")
    PetResponse update(Authentication auth, @PathVariable String id, @RequestBody JsonNode body) {
        return pets.update(auth, id, body);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(Authentication auth, @PathVariable String id) {
        pets.delete(auth, id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed() {
        return ApiError.of(400, "INVALID_REQUEST", "Nội dung yêu cầu không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể xử lý hồ sơ thú cưng.");
    }
}
