package vn.edu.dhktpm19att.group10.petfood.pet;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccountRepository;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.pet.PetDtos.PetResponse;
import vn.edu.dhktpm19att.group10.petfood.pet.PetProfile.Values;

/**
 * Pet profiles owned by the signed-in customer (F11, BR21, UC18). The owner always comes from the Session,
 * never from the body; another owner's pet is reported as 404.
 */
@Service
class PetProfileService {
    private static final ZoneId STORE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<String> SPECIES = Set.of("DOG", "CAT");
    private static final Set<String> FIELDS = Set.of("name", "species", "birthDate", "estimatedAgeMonths",
            "weightGrams", "preferences", "version");
    private static final int MAX_PETS = 20;
    private static final String LOCKED = "Tài khoản không thể quản lý hồ sơ thú cưng.";

    private final AccountAccess access;
    private final PetProfileRepository pets;
    private final UserAccountRepository users;

    PetProfileService(AccountAccess access, PetProfileRepository pets, UserAccountRepository users) {
        this.access = access;
        this.pets = pets;
        this.users = users;
    }

    // Reads check the account is still ACTIVE; writes also lock the account row (read-only transactions cannot).

    @Transactional(readOnly = true)
    public List<PetResponse> list(Authentication auth) {
        return pets.findByOwnerIdOrderById(access.requireActiveBuyer(auth, LOCKED)).stream().map(PetResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PetResponse detail(Authentication auth, String id) {
        return find(access.requireActiveBuyer(auth, LOCKED), petId(id));
    }

    @Transactional
    public PetResponse create(Authentication auth, JsonNode body) {
        long owner = access.lockActiveBuyer(auth, LOCKED);
        whitelist(body);
        if (body.has("version")) throw invalid("Không gửi version khi tạo mới.");
        var values = values(body, null);
        // The owner row is locked FOR UPDATE, so concurrent creates cannot pass the limit together.
        if (pets.countByOwnerId(owner) >= MAX_PETS) {
            throw new ApiException(422, "PET_LIMIT", "Mỗi tài khoản lưu tối đa " + MAX_PETS + " thú cưng.");
        }
        // Flush so the response carries the generated id and created_at.
        return PetResponse.from(pets.saveAndFlush(new PetProfile(users.getReferenceById(owner), values)));
    }

    @Transactional
    public PetResponse update(Authentication auth, String id, JsonNode body) {
        long owner = access.lockActiveBuyer(auth, LOCKED);
        long petId = petId(id);
        whitelist(body);
        JsonNode version = body.get("version");
        if (version == null || !version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) {
            throw invalid("Thiếu version hợp lệ.");
        }
        var pet = pets.lockByIdAndOwnerId(petId, owner).orElseThrow(PetProfileService::missing);
        if (pet.getVersion() != version.longValue()) {
            throw new ApiException(409, "VERSION_CONFLICT", "Hồ sơ đã thay đổi. Hãy tải lại.");
        }
        pet.apply(values(body, pet.values()));
        // Flush so @Version is incremented before the response is built.
        return PetResponse.from(pets.saveAndFlush(pet));
    }

    @Transactional
    public void delete(Authentication auth, String id) {
        long owner = access.lockActiveBuyer(auth, LOCKED);
        if (pets.deleteByIdAndOwnerId(petId(id), owner) == 0) throw missing();
    }

    /** Builds the stored values, keeping the current ones for fields a PATCH does not send. */
    private static Values values(JsonNode body, Values current) {
        boolean create = current == null;
        String name = current == null ? null : current.name();
        if (create || body.has("name")) {
            JsonNode value = body.get("name");
            if (value == null || !value.isTextual() || value.asText().isBlank() || value.asText().strip().length() > 60) {
                throw invalid("Tên thú cưng phải có từ 1 đến 60 ký tự.");
            }
            name = value.asText().strip();
        }
        String species = current == null ? null : current.species();
        if (create || body.has("species")) {
            JsonNode value = body.get("species");
            if (value == null || !value.isTextual() || !SPECIES.contains(value.asText())) {
                throw invalid("Loài phải là DOG hoặc CAT.");
            }
            species = value.asText();
        }
        LocalDate birthDate = current == null ? null : current.birthDate();
        if (body.has("birthDate")) {
            JsonNode value = body.get("birthDate");
            if (value.isNull()) {
                birthDate = null;
            } else {
                try {
                    birthDate = LocalDate.parse(value.asText());
                } catch (DateTimeParseException exception) {
                    throw invalid("Ngày sinh phải có dạng YYYY-MM-DD.");
                }
                if (!value.isTextual() || birthDate.isAfter(LocalDate.now(STORE_ZONE))
                        || birthDate.isBefore(LocalDate.of(1990, 1, 1))) {
                    throw invalid("Ngày sinh không hợp lệ.");
                }
            }
        }
        Integer age = current == null ? null : current.estimatedAgeMonths();
        if (body.has("estimatedAgeMonths")) age = optionalInt(body.get("estimatedAgeMonths"), 0, 360, "Tuổi ước lượng");
        Integer weight = current == null ? null : current.weightGrams();
        if (body.has("weightGrams")) weight = optionalInt(body.get("weightGrams"), 1, 200_000, "Cân nặng");
        String preferences = current == null ? null : current.preferences();
        if (body.has("preferences")) {
            JsonNode value = body.get("preferences");
            if (value.isNull() || (value.isTextual() && value.asText().isBlank())) {
                preferences = null;
            } else if (value.isTextual() && value.asText().strip().length() <= 500) {
                preferences = value.asText().strip();
            } else {
                throw invalid("Sở thích tối đa 500 ký tự.");
            }
        }
        return new Values(name, species, birthDate, age, weight, preferences);
    }

    private static Integer optionalInt(JsonNode value, int min, int max, String label) {
        if (value.isNull()) return null;
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < min || value.intValue() > max) {
            throw invalid(label + " phải là số nguyên từ " + min + " đến " + max + ".");
        }
        return value.intValue();
    }

    private static void whitelist(JsonNode body) {
        if (body == null || !body.isObject()) throw invalid("Nội dung phải là object JSON.");
        var names = body.fieldNames();
        while (names.hasNext()) {
            String field = names.next();
            // ownerId or id in the body never decides ownership; the owner always comes from the Session.
            if (!FIELDS.contains(field)) throw invalid("Không được gửi trường " + field + ".");
        }
    }

    private PetResponse find(long owner, long id) {
        return pets.findByIdAndOwnerId(id, owner).map(PetResponse::from).orElseThrow(PetProfileService::missing);
    }

    private static long petId(String id) {
        if (!id.matches("[1-9][0-9]{0,17}")) throw missing();
        return Long.parseLong(id);
    }

    private static ApiException missing() {
        return new ApiException(404, "PET_NOT_FOUND", "Không tìm thấy hồ sơ thú cưng.");
    }

    private static ApiException invalid(String message) {
        return new ApiException(422, "INVALID_INPUT", message);
    }
}
