import { beforeEach, describe, expect, it, vi } from "vitest";

type Store = typeof import("@/lib/aiFallbackStore");

describe("aiFallbackStore", () => {
  let s: Store;

  beforeEach(async () => {
    vi.resetModules();
    s = await import("@/lib/aiFallbackStore");
  });

  it("offers local analysis only on the second failure in a row", () => {
    s.reportAiFailure("policy-extract", "overloaded", vi.fn());
    expect(s.getFallbackPrompt()).toBeNull();
    s.reportAiFailure("policy-extract", "overloaded again", vi.fn());
    expect(s.getFallbackPrompt()?.reason).toBe("overloaded again");
    expect(s.FAILURES_BEFORE_OFFER).toBe(2);
  });

  it("counts each task separately", () => {
    s.reportAiFailure("policy-extract", "a", vi.fn());
    s.reportAiFailure("claim-assess:1", "b", vi.fn());
    expect(s.getFallbackPrompt()).toBeNull();
  });

  it("a success resets the count", () => {
    s.reportAiFailure("k", "a", vi.fn());
    s.reportAiSuccess("k");
    s.reportAiFailure("k", "b", vi.fn());
    expect(s.getFallbackPrompt()).toBeNull();
  });

  it("accepting runs the local retry once, closes the prompt and resets the count", () => {
    const run = vi.fn();
    s.reportAiFailure("k", "a", run);
    s.reportAiFailure("k", "b", run);
    s.acceptLocalFallback();
    expect(run).toHaveBeenCalledTimes(1);
    expect(s.getFallbackPrompt()).toBeNull();
    s.reportAiFailure("k", "c", vi.fn());
    expect(s.getFallbackPrompt()).toBeNull();
  });

  it("dismissing closes the prompt without running anything", () => {
    const run = vi.fn();
    s.reportAiFailure("k", "a", run);
    s.reportAiFailure("k", "b", run);
    s.dismissFallback();
    expect(run).not.toHaveBeenCalled();
    expect(s.getFallbackPrompt()).toBeNull();
  });

  it("notifies subscribers and stops after unsubscribe", () => {
    const listener = vi.fn();
    const off = s.subscribeFallback(listener);
    s.reportAiFailure("k", "a", vi.fn());
    s.reportAiFailure("k", "b", vi.fn());
    expect(listener).toHaveBeenCalledTimes(1);
    off();
    s.dismissFallback();
    expect(listener).toHaveBeenCalledTimes(1);
  });

  it("accepting with no prompt open does nothing", () => {
    expect(() => s.acceptLocalFallback()).not.toThrow();
  });
});
