package vn.edu.dhktpm19att.group10.petfood.pet;

import java.time.Instant;
import java.time.LocalDate;

/** Response bodies of the pet module. The owner id is never part of a response. */
final class PetDtos {
    private PetDtos() {}

    record PetResponse(String id, String name, String species, LocalDate birthDate, Integer estimatedAgeMonths,
            Integer weightGrams, String preferences, Instant createdAt, long version) {
        static PetResponse from(PetProfile pet) {
            return new PetResponse(pet.getId().toString(), pet.getName(), pet.getSpecies(), pet.getBirthDate(),
                    pet.getEstimatedAgeMonths(), pet.getWeightGrams(), pet.getPreferences(), pet.getCreatedAt(),
                    pet.getVersion());
        }
    }
}
