import { useState } from "react";
import type { Product } from "../shared/types";
import { demoProductPhoto } from "../features/catalog/demoProductPhoto";
import "./ProductImage.css";

export function ProductImage({ product }: { product: Product }) {
  const [failed, setFailed] = useState<string[]>([]);
  const illustration = demoProductPhoto(product.sku);
  const apiPhoto = product.imageUrl && !failed.includes(product.imageUrl)
    ? product.imageUrl
    : undefined;
  const photo = apiPhoto || (illustration && !failed.includes(illustration) ? illustration : undefined);
  if (photo)
    return (
      <img
        className="product-photo"
        src={photo}
        alt={apiPhoto ? product.name : `Ảnh minh họa: ${product.name}`}
        loading="lazy"
        onError={() => setFailed((previous) => [...previous, photo])}
      />
    );
  return <div className="image-placeholder">Chưa có ảnh sản phẩm</div>;
}
