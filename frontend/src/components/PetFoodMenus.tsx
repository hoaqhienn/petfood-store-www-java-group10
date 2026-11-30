import { useEffect, useState } from "react";
import { getCategories, type Category } from "../features/catalog/catalogApi";
import { shopLink } from "../shared/types";
import "./PetFoodMenus.css";

const treats = ["Bánh thưởng", "demo-treats", "Bánh thưởng & đồ ăn vặt"];
const menus = [
  {
    species: "DOG",
    pet: "chó",
    groups: [
      ["Hạt cho chó", "demo-dog-food", "Thức ăn cho chó"],
      treats,
      ["Pate và thức ăn ướt", "demo-dog-wet", "Pate & thức ăn ướt cho chó"],
    ],
  },
  {
    species: "CAT",
    pet: "mèo",
    groups: [
      ["Hạt cho mèo", "demo-cat-food", "Thức ăn cho mèo"],
      treats,
      ["Pate và súp", "demo-cat-wet", "Pate & súp cho mèo"],
    ],
  },
];

export function PetFoodMenus() {
  const [categories, setCategories] = useState<Category[]>([]);
  const [error, setError] = useState(false);
  useEffect(() => {
    const controller = new AbortController();
    getCategories(controller.signal)
      .then(setCategories)
      .catch(() => {
        if (!controller.signal.aborted) setError(true);
      });
    return () => controller.abort();
  }, []);

  return menus.map(({ species, pet, groups }) => (
    <details
      key={species}
      name="pet-food-menus"
      className="pet-food-menu"
      onKeyDown={(event) => {
        if (event.key === "Escape") {
          event.currentTarget.open = false;
          event.currentTarget.querySelector("summary")?.focus();
        }
      }}
    >
      <summary>
        Thức ăn cho {pet} <span aria-hidden="true">⌄</span>
      </summary>
      <div className="pet-food-submenu">
        <a href={shopLink("/products", { species })}>
          Tất cả thức ăn cho {pet}
        </a>
        {groups.map(([label, slug, name]) => {
          const category = categories.find(
            (item) => item.slug === slug || item.name === name,
          );
          return (
            category && (
              <a
                key={slug}
                href={shopLink("/products", {
                  species,
                  categoryId: category.id,
                })}
              >
                {label}
              </a>
            )
          );
        })}
        {error && <span>Không tải được danh mục con.</span>}
      </div>
    </details>
  ));
}
