import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api";
import { QUERY_KEYS } from "@/constants/queryKeys";
import { toast } from "sonner";
import type { Claim } from "@/schemas/claimSchemas";
import { reportAiFailure, reportAiSuccess } from "@/lib/aiFallbackStore";

type Vars = string | { claimId: string; mode?: "local" };

const parse = (v: Vars) => (typeof v === "string" ? { claimId: v, mode: undefined } : v);

export function useRunClaimAiAssessment() {
  const queryClient = useQueryClient();

  const mutation = useMutation({
    mutationFn: async (vars: Vars): Promise<Claim> => {
      const { claimId, mode } = parse(vars);
      return apiFetch(`/claims/${claimId}/ai-assessment${mode ? `?mode=${mode}` : ""}`, {
        method: "POST",
      }) as Promise<Claim>;
    },
    onSuccess: (_data, vars) => {
      const { claimId, mode } = parse(vars);
      queryClient.invalidateQueries({ queryKey: [QUERY_KEYS.CLAIM, claimId] });
      queryClient.invalidateQueries({ queryKey: [QUERY_KEYS.CLAIMS] });
      queryClient.invalidateQueries({ queryKey: ["claimAssessment", claimId] });
      reportAiSuccess(`claim-assess:${claimId}`);
      if (mode === "local") {
        toast.warning("Assessed with local analysis (about 80% accurate). Check the result before relying on it.", { duration: 8000 });
      } else {
        toast.success("AI Claim Assessment completed!");
      }
    },
    onError: (err: Error, vars) => {
      const { claimId, mode } = parse(vars);
      toast.error(`AI Assessment failed: ${err.message}`);
      if (mode !== "local") {
        reportAiFailure(`claim-assess:${claimId}`, err.message, () => mutation.mutate({ claimId, mode: "local" }));
      }
    },
  });

  return mutation;
}
