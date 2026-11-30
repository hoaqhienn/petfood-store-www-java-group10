import { useEffect, useState } from "react";
import { type ProductPage } from "../../shared/types";
import { getProducts } from "./catalogApi";

export function useProducts(query: string) {
  const [data, setData] = useState<ProductPage | null>(null);
  const [error, setError] = useState("");
  useEffect(() => {
    setError("");
    setData(null);
    const controller = new AbortController();
    let active = true;
    const timeout = window.setTimeout(() => controller.abort(), 8000);
    getProducts(query, controller.signal)
      .then((result) => {
        if (active) setData(result);
      })
      .catch((e) => {
        if (!active) return;
        setError(
          e instanceof Error && e.name !== "AbortError"
            ? e.message
            : "Kết nối quá thời gian. Hãy kiểm tra máy chủ và thử lại.",
        );
      })
      .finally(() => window.clearTimeout(timeout));
    return () => {
      active = false;
      window.clearTimeout(timeout);
      controller.abort();
    };
  }, [query]);
  return { data, error };
}
