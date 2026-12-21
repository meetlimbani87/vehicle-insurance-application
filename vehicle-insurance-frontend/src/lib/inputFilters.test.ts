import { describe, expect, it } from "vitest";
import { sanitizeEmail, sanitizeName, sanitizePhone } from "@/lib/inputFilters";

describe("sanitizePhone", () => {
  it("drops letters and symbols", () => {
    expect(sanitizePhone("98a7-6 5(4)3.2x10")).toBe("9876543210");
    expect(sanitizePhone("abc")).toBe("");
  });
  it("never lets more than 10 digits in, even when pasted", () => {
    expect(sanitizePhone("98765432101234")).toBe("9876543210");
    expect(sanitizePhone("+91 98765 43210")).toBe("9198765432");
  });
});

describe("sanitizeName", () => {
  it("removes digits and symbols but keeps letters, spaces and . ' -", () => {
    expect(sanitizeName("Rahul123 Me@hta")).toBe("Rahul Mehta");
    expect(sanitizeName("Anne-Marie O'Neil Jr.")).toBe("Anne-Marie O'Neil Jr.");
    expect(sanitizeName("राहुल मेहता")).toBe("राहुल मेहता");
  });
  it("collapses repeated spaces and caps the length at 50", () => {
    expect(sanitizeName("Rahul     Mehta")).toBe("Rahul Mehta");
    expect(sanitizeName("a".repeat(80))).toHaveLength(50);
  });
});

describe("sanitizeEmail", () => {
  it("removes spaces and caps at 100", () => {
    expect(sanitizeEmail(" a b@x .com ")).toBe("ab@x.com");
    expect(sanitizeEmail("a".repeat(150))).toHaveLength(100);
  });
});
