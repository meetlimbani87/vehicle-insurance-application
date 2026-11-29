import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cn, formatPolicyTimeRemaining } from "@/lib/utils";

describe("cn", () => {
  it("joins classes and drops falsy values", () => {
    expect(cn("a", false && "b", undefined, "c")).toBe("a c");
  });

  it("lets the later Tailwind class win a conflict", () => {
    expect(cn("p-2", "p-4")).toBe("p-4");
  });
});

describe("formatPolicyTimeRemaining", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-06-01T00:00:00Z"));
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("treats Expired and Cancelled status as expired whatever the date", () => {
    for (const status of ["Expired", "Cancelled"]) {
      const r = formatPolicyTimeRemaining("2030-01-01", status);
      expect(r.isExpired).toBe(true);
      expect(r.label).toBe("Expired");
      expect(r.badgeVariant).toBe("destructive");
    }
  });

  it("shows Active when there is no end date", () => {
    const r = formatPolicyTimeRemaining(undefined, "Active");
    expect(r.label).toBe("Active");
    expect(r.isExpired).toBe(false);
  });

  it("is expired once the end date has passed", () => {
    expect(formatPolicyTimeRemaining("2026-05-31", "Active").isExpired).toBe(true);
  });

  it("counts days, months and years left", () => {
    expect(formatPolicyTimeRemaining("2026-06-02", "Active").label).toBe("1 Day Left");
    expect(formatPolicyTimeRemaining("2026-06-11", "Active").label).toBe("10 Days Left");
    expect(formatPolicyTimeRemaining("2026-09-01", "Active").label).toMatch(/Months? Left/);
    expect(formatPolicyTimeRemaining("2027-07-01", "Active").label).toBe("1 Year Left");
    expect(formatPolicyTimeRemaining("2029-07-01", "Active").label).toBe("3 Years Left");
  });

  it("uses the success colour for a live policy", () => {
    const r = formatPolicyTimeRemaining("2027-07-01", "Active");
    expect(r.badgeVariant).toBe("success");
    expect(r.colorClass).toContain("emerald");
  });
});
