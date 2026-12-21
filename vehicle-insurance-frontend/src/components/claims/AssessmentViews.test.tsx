import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, screen, waitFor } from "@testing-library/react";
import { AssessmentApprovalView, AssessmentFinancialView } from "@/components/claims/AssessmentViews";
import { makeAssessment } from "@/test/fixtures";
import { renderWithProviders } from "@/test/render";
import * as api from "@/lib/api";

vi.mock("@/lib/api", async (orig) => {
  const actual = await orig<typeof import("@/lib/api")>();
  return { ...actual, apiFetch: vi.fn().mockResolvedValue({}) };
});

const apiFetch = () => vi.mocked(api.apiFetch);

beforeEach(() => {
  apiFetch().mockResolvedValue({});
});

describe("AssessmentApprovalView", () => {
  const render = (a = makeAssessment(), isAdmin = false) =>
    renderWithProviders(<AssessmentApprovalView a={a} claimId="c1" isAdmin={isAdmin} accidentDate="2026-12-05" />);

  it("shows the result, the renamed score, and that it is not an approval probability", () => {
    render();
    expect(screen.getByText("Eligible")).toBeInTheDocument();
    expect(screen.getByText("AI Eligibility Match Score")).toBeInTheDocument();
    expect(screen.getByText("88 / 100")).toBeInTheDocument();
    expect(screen.getByText(/not the probability that the claim will be approved/)).toBeInTheDocument();
    expect(screen.queryByText(/Approval Chance/i)).not.toBeInTheDocument();
  });

  it("shows policy dates and the accident date as dd/MM/yyyy", () => {
    render();
    expect(screen.getByText("01/12/2026")).toBeInTheDocument();
    expect(screen.getByText("01/12/2027")).toBeInTheDocument();
    expect(screen.getByText("05/12/2026")).toBeInTheDocument();
  });

  it("lists the four categories with their weights", () => {
    render();
    for (const label of ["Incident Description (40% weight)", "Damage Photo Scan (30% weight)", "Policy & Claims Cap (20% weight)", "Premium Payment Logs (10% weight)"]) {
      expect(screen.getByText(label)).toBeInTheDocument();
    }
  });

  it("explains a failed or warned check with the found value beside the policy value", () => {
    render();
    fireEvent.click(screen.getByText(/Policy & Claims Cap/));
    expect(screen.getByText("Registration in description")).toBeInTheDocument();
    expect(screen.getByText("GJ05AB9999")).toBeInTheDocument();
    expect(screen.getByText("GJ05AB1234")).toBeInTheDocument();
    expect(screen.getAllByText("Warning").length).toBeGreaterThan(0);
  });

  it("explains a capped score instead of showing a high score next to Ineligible", () => {
    render(makeAssessment({ eligibility: "Ineligible", eligibilityMatchScore: 44, uncappedMatchScore: 90, criticalFailures: ["The policy had not started."] }));
    expect(screen.getByText("44 / 100")).toBeInTheDocument();
    expect(screen.getByText(/matched 90 \/ 100, but the score is limited to 44/)).toBeInTheDocument();
  });

  it("shows no cap note when the score was not capped", () => {
    render();
    expect(screen.queryByText(/is limited to/)).not.toBeInTheDocument();
  });

  it("shows blocking failures in their own box", () => {
    render(makeAssessment({ eligibility: "Ineligible", criticalFailures: ["The policy had not started: cover begins on 01/12/2026 but the accident date is 12/11/2026."] }));
    expect(screen.getByText("Blocking failures")).toBeInTheDocument();
    expect(screen.getByText(/The policy had not started/)).toBeInTheDocument();
    expect(screen.getByText("Ineligible")).toBeInTheDocument();
  });

  it("flags manual review", () => {
    render(makeAssessment({ requiresManualReview: true }));
    expect(screen.getByText("Manual review required")).toBeInTheDocument();
  });

  it("warns when local analysis was used", () => {
    render(makeAssessment({ mode: "local" }));
    expect(screen.getByText(/Local analysis was used \(about 80% accurate\)/)).toBeInTheDocument();
  });

  it("separates AI-detected, unclear and human-verified damage, with component confidence", () => {
    render();
    expect(screen.getByText("AI detected")).toBeInTheDocument();
    expect(screen.getByText("Unclear")).toBeInTheDocument();
    expect(screen.getByText("Human verified")).toBeInTheDocument();
    expect(screen.getByText("Component confidence: 92%")).toBeInTheDocument();
    expect(screen.getByText(/not proof that the accident happened/)).toBeInTheDocument();
  });

  it("only admins can mark damage as verified, and it calls the API", async () => {
    const { unmount } = render();
    expect(screen.queryByText("Mark verified")).not.toBeInTheDocument();
    unmount();

    render(makeAssessment(), true);
    const buttons = screen.getAllByText("Mark verified");
    expect(buttons).toHaveLength(2);
    fireEvent.click(buttons[0]);
    await waitFor(() => expect(apiFetch()).toHaveBeenCalled());
    const [url, options] = apiFetch().mock.calls[0];
    expect(url).toBe("/claims/c1/assessment/damage-items/0/verification");
    expect(JSON.parse((options as RequestInit).body as string)).toEqual({ status: "HUMAN_VERIFIED" });
  });

  it("shows missing documents, next steps and the surveyor questions", () => {
    render();
    expect(screen.getByText("Missing documents")).toBeInTheDocument();
    expect(screen.getByText(/Supporting documents/)).toBeInTheDocument();
    expect(screen.getByText("Recommended next steps")).toBeInTheDocument();
    expect(screen.getByText(/What was the speed at impact/)).toBeInTheDocument();
  });

  it("says plainly when no damage was detected", () => {
    render(makeAssessment({ damageItems: [] }));
    expect(screen.getByText("No damage was detected in photographs.")).toBeInTheDocument();
  });

  it("says photos were not analysed when they were not", () => {
    render(makeAssessment({ photos: { photoCount: 1, analysed: false, note: "Photographs are not analysed in local mode." }, damageItems: [] }));
    expect(screen.getByText(/Photos were not analysed/)).toBeInTheDocument();
  });
});

describe("AssessmentFinancialView", () => {
  const render = (a = makeAssessment(), isAdmin = false) =>
    renderWithProviders(<AssessmentFinancialView a={a} claimId="c1" isAdmin={isAdmin} canEditQuotation />);

  it("shows the AI estimate, garage quotation and surveyor cost as separate records", () => {
    render();
    expect(screen.getByText("A. AI estimated repair cost")).toBeInTheDocument();
    expect(screen.getByText("B. Garage repair quotation")).toBeInTheDocument();
    expect(screen.getByText("C. Final surveyor-approved cost")).toBeInTheDocument();
    expect(screen.getByText("₹37,500")).toBeInTheDocument();
    expect(screen.getAllByText("₹31,000").length).toBeGreaterThan(0);
    expect(screen.getByText("Not yet approved by a surveyor.")).toBeInTheDocument();
    expect(screen.getByText(/17% higher/)).toBeInTheDocument();
  });

  it("never shows a made-up figure when there is no estimate", () => {
    render(makeAssessment({ costs: { differences: [], aiEstimate: null }, costComponents: [], calculations: [] }));
    expect(screen.getAllByText("Not available").length).toBeGreaterThan(0);
    expect(screen.queryByText("₹18,500")).not.toBeInTheDocument();
    expect(screen.getByText(/No repair cost is available/)).toBeInTheDocument();
  });

  it("shows the calculation breakdown and marks it preliminary", () => {
    render();
    expect(screen.getByText("₹34,500")).toBeInTheDocument();
    expect(screen.getAllByText("Preliminary estimate").length).toBe(2);
    expect(screen.getByText(/Zero-depreciation add-on is included/)).toBeInTheDocument();
    expect(screen.getAllByText(/not a settlement/).length).toBeGreaterThan(0);
  });

  it("shows how each AI estimate was made and flags non-payable parts", () => {
    render();
    expect(screen.getByText("Typical market price")).toBeInTheDocument();
    expect(screen.getByText("Not payable")).toBeInTheDocument();
    expect(screen.getByText(/Pre-existing damage/)).toBeInTheDocument();
  });

  it("saves a garage quotation with its note and does not touch the AI estimate", async () => {
    render();
    const save = screen.getByRole("button", { name: "Save quotation" });
    expect(save).toBeDisabled();
    fireEvent.change(screen.getByPlaceholderText("Quotation amount"), { target: { value: "29000" } });
    fireEvent.change(screen.getByPlaceholderText("Garage name / note (optional)"), { target: { value: "Quick Fix Garage" } });
    expect(save).toBeEnabled();
    fireEvent.click(save);
    await waitFor(() => expect(apiFetch()).toHaveBeenCalled());
    const [url, options] = apiFetch().mock.calls[0];
    expect(url).toBe("/claims/c1/garage-quotation");
    expect((options as RequestInit).method).toBe("PATCH");
    expect(JSON.parse((options as RequestInit).body as string)).toEqual({ amount: 29000, note: "Quick Fix Garage" });
  });

  it("only admins can enter the surveyor-approved cost", async () => {
    const { unmount } = render();
    expect(screen.queryByPlaceholderText("Approved amount")).not.toBeInTheDocument();
    unmount();

    render(makeAssessment(), true);
    fireEvent.change(screen.getByPlaceholderText("Approved amount"), { target: { value: "33000" } });
    fireEvent.click(screen.getByRole("button", { name: "Save approved cost" }));
    await waitFor(() => expect(apiFetch()).toHaveBeenCalled());
    expect(apiFetch().mock.calls[0][0]).toBe("/claims/c1/surveyor-approved-amount");
  });

  it("notes when zero-depreciation cover could not be confirmed", () => {
    render(makeAssessment({ policy: { ...makeAssessment().policy, zeroDepreciation: null } }));
    expect(screen.getByText(/Zero-depreciation cover is not confirmed/)).toBeInTheDocument();
  });
});
