import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { act, renderHook, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import * as api from "@/lib/api";
import { useCreatePolicy } from "@/hooks/usePolicies";

vi.mock("@/lib/api", async (orig) => {
  const actual = await orig<typeof import("@/lib/api")>();
  return { ...actual, apiFetch: vi.fn() };
});
vi.mock("sonner", () => ({ toast: { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() } }));

beforeEach(() => {
  vi.mocked(api.apiFetch).mockReset();
  localStorage.setItem("user", JSON.stringify({ id: "u1", name: "Rahul", email: "r@x.com", role: "user", phone: "9876543210" }));
});

describe("useCreatePolicy", () => {
  it("refreshes the payment schedule and notifications, which the server creates together with the policy", async () => {
    vi.mocked(api.apiFetch).mockResolvedValue({ id: "p1" } as never);
    const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
    const spy = vi.spyOn(client, "invalidateQueries");
    const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;

    const { result } = renderHook(() => useCreatePolicy(), { wrapper });
    await act(async () => {
      await result.current.mutateAsync({} as never);
    });
    await waitFor(() => expect(spy).toHaveBeenCalled());

    const keys = spy.mock.calls.map((c) => (c[0] as { queryKey: string[] }).queryKey[0]);
    expect(keys).toEqual(expect.arrayContaining(["policies", "payments", "notifications"]));
  });
});
