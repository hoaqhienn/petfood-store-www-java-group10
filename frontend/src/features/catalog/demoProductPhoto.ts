const photoByGroup: Record<string, string> = {
  DOG: "dog-kibble",
  CAT: "cat-kibble",
  DOGW: "wet-food",
  CATW: "wet-food",
  TRT: "treats",
};

export function demoProductPhoto(sku?: string) {
  const group = /^DEMO-([A-Z]+)-\d+$/.exec(sku ?? "")?.[1];
  const photo = sku === "DEMO-CAT-01" ? "wet-food" : group && photoByGroup[group];
  return photo ? `/images/demo-${photo}.jpg` : undefined;
}
