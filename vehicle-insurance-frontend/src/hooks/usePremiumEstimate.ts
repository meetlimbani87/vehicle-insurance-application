import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api";

export function usePremiumEstimate(vehicleType: string, coverageType: string, vehicleYear: string) {
  const validYear = /^\d{4}$/.test(vehicleYear);
  return useQuery({
    queryKey: ["premiumEstimate", vehicleType, coverageType, vehicleYear],
    queryFn: async () => {
      const params = new URLSearchParams({ vehicleType, coverageType, vehicleYear });
      const res = (await apiFetch(`/policies/premium-estimate?${params.toString()}`)) as { premium: number };
      return res.premium;
    },
    enabled: validYear,
    staleTime: 60_000,
    retry: false,
  });
}

export function installmentsFor(interval: string): number {
  switch (interval) {
    case "monthly":
      return 12;
    case "quarterly":
      return 4;
    case "half-yearly":
      return 2;
    default:
      return 1;
  }
}
