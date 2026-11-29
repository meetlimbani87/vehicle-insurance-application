import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api";

export interface AiUsage {
  configured: boolean;
  provider: string;
  model: string;
  monthlyTokenBudget: number;
  tokensUsedThisMonth: number;
  tokensRemaining: number;
  percentUsed: number;
  promptTokensThisMonth: number;
  completionTokensThisMonth: number;
  requestsThisMonth: number;
  failedRequestsThisMonth: number;
  avgTokensPerRequest: number;
  successRate: number | null;
  avgLatencyMs: number | null;
  estimatedCallsLeft: number | null;
  quotaRenews: string;
  byFeature: { feature: string; calls: number; tokens: number }[];
  rateLimit: {
    limitRequests: number | null;
    remainingRequests: number | null;
    limitTokens: number | null;
    remainingTokens: number | null;
    resetRequests: string | null;
    resetTokens: string | null;
    capturedAt: string;
  } | null;
  recentCalls: {
    at: string;
    feature: string;
    model: string;
    totalTokens: number;
    success: boolean;
    error: string | null;
    durationMs: number | null;
  }[];
}

export function useAiUsage() {
  return useQuery({
    queryKey: ["aiUsage"],
    queryFn: () => apiFetch("/admin/settings/ai-usage") as Promise<AiUsage>,
    refetchInterval: 10_000,
    refetchOnWindowFocus: true,
  });
}

export const formatTokens = (n: number) =>
  n >= 1_000_000 ? `${(n / 1_000_000).toFixed(2)}M` : n >= 1_000 ? `${(n / 1_000).toFixed(1)}k` : String(n);
