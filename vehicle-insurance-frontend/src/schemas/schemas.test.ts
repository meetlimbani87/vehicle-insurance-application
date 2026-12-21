import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { loginSchema, registerSchema } from "@/schemas/authSchemas";
import { createClaimSchema, updateClaimAmountSchema } from "@/schemas/claimSchemas";
import { createPolicySchema, policyStepSchema, vehicleStepSchema } from "@/schemas/policySchemas";

const issues = (r: { success: boolean; error?: { issues: { path: PropertyKey[]; message: string }[] } }) =>
  r.success ? [] : r.error!.issues.map((i) => `${String(i.path[0])}: ${i.message}`);

describe("auth schemas", () => {
  it("accepts a valid login and rejects a bad email or short password", () => {
    expect(loginSchema.safeParse({ email: "a@b.com", password: "secret1" }).success).toBe(true);
    expect(issues(loginSchema.safeParse({ email: "nope", password: "secret1" }))).toContain("email: Enter a valid email");
    expect(issues(loginSchema.safeParse({ email: "a@b.com", password: "123" }))).toContain("password: Password must be at least 6 characters");
  });

  it("registration needs matching passwords", () => {
    const base = { name: "Rahul", email: "r@x.com", phone: "9876543210", password: "secret1", confirmPassword: "secret1" };
    expect(registerSchema.safeParse(base).success).toBe(true);
    expect(issues(registerSchema.safeParse({ ...base, confirmPassword: "different" }))).toContain("confirmPassword: Passwords do not match");
  });

  it("registration rejects a short name or phone", () => {
    const r = registerSchema.safeParse({ name: "R", email: "r@x.com", phone: "123", password: "secret1", confirmPassword: "secret1" });
    expect(issues(r)).toEqual(expect.arrayContaining(["name: Name is required", "phone: Enter a valid 10-digit phone number"]));
  });
});

describe("register field limits", () => {
  const base = { name: "Rahul Mehta", email: "r@x.com", phone: "9876543210", password: "secret1", confirmPassword: "secret1" };

  it("phone must be exactly 10 digits: no letters, no 11th digit", () => {
    expect(registerSchema.safeParse(base).success).toBe(true);
    for (const phone of ["98765432101", "98765abcde", "987 654 3210", "+919876543210", "98765432"]) {
      expect(issues(registerSchema.safeParse({ ...base, phone }))).toContain("phone: Enter a valid 10-digit phone number");
    }
  });

  it("name allows letters, spaces and . ' - but not digits or symbols, and is capped at 50", () => {
    for (const name of ["Rahul Mehta", "Anne-Marie O'Neil", "J. R. Patel", "राहुल मेहता"]) {
      expect(registerSchema.safeParse({ ...base, name }).success).toBe(true);
    }
    for (const name of ["Rahul123", "R@hul", "1Rahul", "a".repeat(51)]) {
      expect(registerSchema.safeParse({ ...base, name }).success).toBe(false);
    }
  });

  it("email and password have an upper limit", () => {
    expect(registerSchema.safeParse({ ...base, email: "a".repeat(95) + "@x.com" }).success).toBe(false);
    const long = "p".repeat(73);
    expect(registerSchema.safeParse({ ...base, password: long, confirmPassword: long }).success).toBe(false);
    expect(loginSchema.safeParse({ email: "a@b.com", password: long }).success).toBe(false);
  });
});

describe("claim schemas", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-12-10T12:00:00Z"));
  });
  afterEach(() => vi.useRealTimers());

  const valid = { policyId: "p1", accidentDate: "2026-12-05", location: "Ahmedabad", description: "x".repeat(20) };

  it("accepts a valid claim", () => {
    expect(createClaimSchema.safeParse(valid).success).toBe(true);
  });

  it("rejects a future accident date", () => {
    expect(issues(createClaimSchema.safeParse({ ...valid, accidentDate: "2026-12-25" }))).toContain("accidentDate: Accident date cannot be in the future");
  });

  it("rejects a missing policy, short location and short description", () => {
    const r = createClaimSchema.safeParse({ policyId: "", accidentDate: "2026-12-05", location: "ab", description: "short" });
    expect(issues(r)).toEqual(expect.arrayContaining([
      "policyId: Select a policy",
      "location: Location is required",
      "description: Describe the incident in at least 20 characters",
    ]));
  });

  it("actual amount is coerced from text and must be positive", () => {
    expect(updateClaimAmountSchema.parse({ actualAmount: "34500" }).actualAmount).toBe(34500);
    expect(updateClaimAmountSchema.safeParse({ actualAmount: "0" }).success).toBe(false);
    expect(updateClaimAmountSchema.safeParse({ actualAmount: "-5" }).success).toBe(false);
  });
});

describe("policy schemas", () => {
  const vehicle = { vehicleMake: "Hyundai", vehicleModel: "Creta", vehicleYear: "2022", registrationNo: "GJ05AB1234", vehicleType: "suv" as const };
  const policy = {
    policyNumber: "SSG/MOT/2026/0048213", insuranceCompany: "Acme", startDate: "2026-12-01", endDate: "2027-12-01",
    coverageType: "comprehensive" as const, paymentInterval: "quarterly" as const, firstPaymentDate: "2026-12-01",
  };

  it("accepts a complete vehicle and policy", () => {
    expect(vehicleStepSchema.safeParse(vehicle).success).toBe(true);
    expect(policyStepSchema.safeParse(policy).success).toBe(true);
    expect(createPolicySchema.safeParse({ ...vehicle, ...policy }).success).toBe(true);
  });

  it("validates the vehicle year and registration format", () => {
    expect(issues(vehicleStepSchema.safeParse({ ...vehicle, vehicleYear: "22" }))).toContain("vehicleYear: Enter a valid 4-digit year");
    expect(vehicleStepSchema.safeParse({ ...vehicle, registrationNo: "GJ05@#" }).success).toBe(false);
    expect(vehicleStepSchema.safeParse({ ...vehicle, registrationNo: "AB1" }).success).toBe(false);
    expect(vehicleStepSchema.safeParse({ ...vehicle, vehicleType: "boat" }).success).toBe(false);
  });

  it("the end date must be after the start date", () => {
    expect(issues(policyStepSchema.safeParse({ ...policy, endDate: "2026-12-01" }))).toContain("endDate: End date must be after start date");
  });

  it("the first payment date must be inside the cover period", () => {
    expect(issues(policyStepSchema.safeParse({ ...policy, firstPaymentDate: "2026-11-01" }))).toContain("firstPaymentDate: First payment date must fall within the coverage period");
    expect(issues(policyStepSchema.safeParse({ ...policy, firstPaymentDate: "2028-01-01" }))).toContain("firstPaymentDate: First payment date must fall within the coverage period");
  });

  it("empty required policy fields are rejected, so extracted-but-missing values are not silently accepted", () => {
    const r = policyStepSchema.safeParse({ ...policy, policyNumber: "", insuranceCompany: "", startDate: "", endDate: "", firstPaymentDate: "" });
    expect(r.success).toBe(false);
  });

  it("rejects unknown coverage types and payment intervals", () => {
    expect(policyStepSchema.safeParse({ ...policy, coverageType: "everything" }).success).toBe(false);
    expect(policyStepSchema.safeParse({ ...policy, paymentInterval: "weekly" }).success).toBe(false);
  });
});
