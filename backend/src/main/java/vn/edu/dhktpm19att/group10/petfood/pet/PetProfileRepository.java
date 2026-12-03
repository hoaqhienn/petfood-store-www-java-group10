package vn.edu.dhktpm19att.group10.petfood.pet;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Pet profiles. Every lookup is scoped by owner, so another owner's pet is never found. */
interface PetProfileRepository extends JpaRepository<PetProfile, Long> {
    List<PetProfile> findByOwnerIdOrderById(long ownerId);

    Optional<PetProfile> findByIdAndOwnerId(long id, long ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PetProfile p WHERE p.id = :id AND p.owner.id = :ownerId")
    Optional<PetProfile> lockByIdAndOwnerId(long id, long ownerId);

    long countByOwnerId(long ownerId);

    @Modifying
    @Query("DELETE FROM PetProfile p WHERE p.id = :id AND p.owner.id = :ownerId")
    int deleteByIdAndOwnerId(long id, long ownerId);
}
