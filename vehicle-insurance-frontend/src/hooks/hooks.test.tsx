import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { act, renderHook, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import * as api from "@/lib/api";
import { toast } from "sonner";
import { useClaimAssessment, validateDescription } from "@/hooks/useClaimAssessment";
import { useRunClaimAiAssessment } from "@/hooks/useClaimAiAssessment";
import { useExtractPolicyDocumentPreview } from "@/hooks/useAiAnalysis";
import { formatTokens } from "@/hooks/useAiUsage";
import { useAiMode } from "@/hooks/useAiMode";
import { getFallbackPrompt, dismissFallback } from "@/lib/aiFallbackStore";

vi.mock("@/lib/api", async (orig) => {
  const actual = await orig<typeof import("@/lib/api")>();
  return { ...actual, apiFetch: vi.fn() };
});
vi.mock("sonner", () => ({ toast: { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() } }));

const apiFetch = () => vi.mocked(api.apiFetch);

function wrapper() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

beforeEach(() => {
  apiFetch().mockReset();
  vi.mocked(toast.error).mockClear();
  vi.mocked(toast.warning).mockClear();
  vi.mocked(toast.success).mockClear();
  dismissFallback();
});

describe("useClaimAssessment", () => {
  it("returns the assessment from the backend", async () => {
    apiFetch().mockResolvedValue({ claimId: "c1", eligibilityMatchScore: 80 });
    const { result } = renderHook(() => useClaimAssessment("c1"), { wrapper: wrapper() });
    await waitFor(() => expect(result.current.data).toEqual({ claimId: "c1", eligibilityMatchScore: 80 }));
    expect(apiFetch()).toHaveBeenCalledWith("/claims/c1/assessment");
  });

  it("treats 'not assessed yet' as no assessment, not an error", async () => {
    apiFetch().mockRejectedValue(new Error("This claim has not been assessed yet"));
    const { result } = renderHook(() => useClaimAssessment("c1"), { wrapper: wrapper() });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data).toBeNull();
  });

  it("surfaces any other error", async () => {
    apiFetch().mockRejectedValue(new Error("Server exploded"));
    const { result } = renderHook(() => useClaimAssessment("c1"), { wrapper: wrapper() });
    await waitFor(() => expect(result.current.isError).toBe(true));
    expect(result.current.error?.message).toBe("Server exploded");
  });

  it("does not call the API without an id", () => {
    renderHook(() => useClaimAssessment(undefined), { wrapper: wrapper() });
    expect(apiFetch()).not.toHaveBeenCalled();
  });
});

describe("validateDescription", () => {
  it("posts the description and the form date to the backend checker", async () => {
    apiFetch().mockResolvedValue({ valid: true, status: "Passed", issues: [], dateAmbiguous: false });
    const r = await validateDescription("I was driving", "2026-12-05");
    expect(r.valid).toBe(true);
    const [url, options] = apiFetch().mock.calls[0];
    expect(url).toBe("/claims/validate-description");
    expect(JSON.parse((options as RequestInit).body as string)).toEqual({ description: "I was driving", accidentDate: "2026-12-05" });
  });
});

describe("useRunClaimAiAssessment", () => {
  it("calls the AI endpoint by default and the local one when asked", async () => {
    apiFetch().mockResolvedValue({});
    const { result } = renderHook(() => useRunClaimAiAssessment(), { wrapper: wrapper() });
    await act(async () => { await result.current.mutateAsync("c1"); });
    expect(apiFetch().mock.calls[0][0]).toBe("/claims/c1/ai-assessment");
    await act(async () => { await result.current.mutateAsync({ claimId: "c1", mode: "local" }); });
    expect(apiFetch().mock.calls[1][0]).toBe("/claims/c1/ai-assessment?mode=local");
    expect(toast.warning).toHaveBeenCalled();
  });

  it("shows the real reason on failure, and offers local analysis only after the second failure", async () => {
    apiFetch().mockRejectedValue(new Error("Gemini returned HTTP 503. High demand."));
    const { result } = renderHook(() => useRunClaimAiAssessment(), { wrapper: wrapper() });

    await act(async () => { await result.current.mutateAsync("c-fail").catch(() => {}); });
    expect(toast.error).toHaveBeenCalledWith("AI Assessment failed: Gemini returned HTTP 503. High demand.");
    expect(getFallbackPrompt()).toBeNull();

    await act(async () => { await result.current.mutateAsync("c-fail").catch(() => {}); });
    expect(getFallbackPrompt()?.reason).toBe("Gemini returned HTTP 503. High demand.");
  });

  it("a success clears the failure count", async () => {
    const { result } = renderHook(() => useRunClaimAiAssessment(), { wrapper: wrapper() });
    apiFetch().mockRejectedValueOnce(new Error("boom"));
    await act(async () => { await result.current.mutateAsync("c-reset").catch(() => {}); });
    apiFetch().mockResolvedValueOnce({});
    await act(async () => { await result.current.mutateAsync("c-reset"); });
    apiFetch().mockRejectedValueOnce(new Error("boom"));
    await act(async () => { await result.current.mutateAsync("c-reset").catch(() => {}); });
    expect(getFallbackPrompt()).toBeNull();
  });
});

describe("useExtractPolicyDocumentPreview", () => {
  it("uploads the file as multipart and adds the mode only for local", async () => {
    apiFetch().mockResolvedValue({});
    const { result } = renderHook(() => useExtractPolicyDocumentPreview(), { wrapper: wrapper() });
    const file = new File(["x"], "policy.pdf");
    await act(async () => { await result.current.mutateAsync({ file }); });
    let form = apiFetch().mock.calls[0][1]!.body as FormData;
    expect(form.get("file")).toBe(file);
    expect(form.get("mode")).toBeNull();
    await act(async () => { await result.current.mutateAsync({ file, mode: "local" }); });
    form = apiFetch().mock.calls[1][1]!.body as FormData;
    expect(form.get("mode")).toBe("local");
  });

  it("shows the server's reason when extraction fails", async () => {
    apiFetch().mockRejectedValue(new Error("Gemini returned HTTP 503."));
    const { result } = renderHook(() => useExtractPolicyDocumentPreview(), { wrapper: wrapper() });
    await act(async () => { await result.current.mutateAsync({ file: new File(["x"], "p.pdf") }).catch(() => {}); });
    expect(toast.error).toHaveBeenCalledWith("Gemini returned HTTP 503.");
  });
});

describe("useAiMode", () => {
  it("reads the current mode for the signed-in user", async () => {
    apiFetch().mockResolvedValue({ mode: "local" });
    const { result } = renderHook(() => useAiMode(), { wrapper: wrapper() });
    await waitFor(() => expect(result.current.data).toEqual({ mode: "local" }));
    expect(apiFetch()).toHaveBeenCalledWith("/ai/mode");
  });
});

describe("formatTokens", () => {
  it("abbreviates thousands and millions", () => {
    expect(formatTokens(950)).toBe("950");
    expect(formatTokens(1500)).toBe("1.5k");
    expect(formatTokens(842500)).toBe("842.5k");
    expect(formatTokens(1_250_000)).toBe("1.25M");
  });
});
