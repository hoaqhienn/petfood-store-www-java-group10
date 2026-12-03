package vn.edu.dhktpm19att.group10.petfood.pet;

import java.time.Instant;
import java.time.LocalDate;

import vn.edu.dhktpm19att.group10.petfood.pet.PetRepository.Pet;

/** Response bodies of the pet module. The owner id is never part of a response. */
final class PetDtos {
    private PetDtos() {}

    record PetResponse(String id, String name, String species, LocalDate birthDate, Integer estimatedAgeMonths,
            Integer weightGrams, String preferences, Instant createdAt, long version) {
        static PetResponse from(Pet pet) {
            return new PetResponse(pet.id(), pet.name(), pet.species(), pet.birthDate(), pet.estimatedAgeMonths(),
                    pet.weightGrams(), pet.preferences(), pet.createdAt(), pet.version());
        }
    }
}
