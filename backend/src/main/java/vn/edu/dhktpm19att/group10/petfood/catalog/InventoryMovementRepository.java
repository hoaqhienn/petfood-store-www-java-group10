package vn.edu.dhktpm19att.group10.petfood.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

/** Admin stock adjustments. Checkout and order edits write movements with SQL in the same order transaction. */
interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {}
