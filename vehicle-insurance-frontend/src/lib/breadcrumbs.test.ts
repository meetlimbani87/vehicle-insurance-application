import { describe, expect, it } from "vitest";
import { getBreadcrumbs } from "@/lib/breadcrumbs";
import { ROUTES } from "@/constants/routes";

describe("getBreadcrumbs", () => {
  it("labels the known static pages", () => {
    expect(getBreadcrumbs(ROUTES.DASHBOARD)).toEqual([{ label: "Dashboard" }]);
    expect(getBreadcrumbs(ROUTES.CLAIM_CREATE)).toEqual([{ label: "File a Claim" }]);
    expect(getBreadcrumbs(ROUTES.ADMIN_AUDIT)).toEqual([{ label: "Audit Logs" }]);
    expect(getBreadcrumbs(ROUTES.PROFILE)).toEqual([{ label: "Profile" }]);
  });

  it("labels the payments page as Payments", () => {
    expect(getBreadcrumbs(ROUTES.PAYMENTS)).toEqual([{ label: "Payments" }]);
  });

  it("builds a trail for policy and claim detail pages", () => {
    expect(getBreadcrumbs("/policies/abc")).toEqual([{ label: "Applications", to: ROUTES.APPLICATIONS }, { label: "Policy Details" }]);
    expect(getBreadcrumbs("/claims/abc")).toEqual([{ label: "Claim Tracking", to: ROUTES.CLAIM_TRACKING }, { label: "Claim Details" }]);
  });

  it("turns an unknown path into a readable title", () => {
    expect(getBreadcrumbs("/some/other-page_here")).toEqual([{ label: "Other Page Here" }]);
  });

  it("falls back to the role's home label for the root", () => {
    expect(getBreadcrumbs("/", true)).toEqual([{ label: "Admin" }]);
    expect(getBreadcrumbs("/", false)).toEqual([{ label: "Dashboard" }]);
  });
});
