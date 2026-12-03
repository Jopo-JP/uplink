import { describe, expect, it } from "vitest";
import en from "./locales/en.json";

function keys(value: unknown, prefix = ""): string[] {
  if (typeof value !== "object" || value === null) return [prefix];
  return Object.entries(value).flatMap(([key, child]) => keys(child, prefix ? `${prefix}.${key}` : key));
}

describe("English strings", () => {
  it("has no empty strings", () => {
    for (const key of keys(en)) {
      const text = key
        .split(".")
        .reduce<unknown>((node, part) => (node as Record<string, unknown>)[part], en);
      expect(text, key).toBeTypeOf("string");
      expect((text as string).trim(), key).not.toBe("");
    }
  });
});
