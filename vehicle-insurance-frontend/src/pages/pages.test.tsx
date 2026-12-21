import { beforeEach, describe, expect, it, vi } from "vitest";
import { screen } from "@testing-library/react";
import { renderWithProviders } from "@/test/render";

const mutation = { mutate: vi.fn(), mutateAsync: vi.fn(), isPending: false };

const profileState = vi.hoisted(() => ({
  data: { id: "u1", name: "Rahul Mehta", email: "rahul@example.com", phone: "9876543210", address: "Ahmedabad", role: "user" },
  isLoading: false,
}));
const emptyList = vi.hoisted(() => ({ data: [] as unknown[] }));

vi.mock("@/hooks/useProfile", () => ({
  useProfile: () => profileState,
  useUpdateProfile: () => mutation,
  useChangePassword: () => mutation,
}));
vi.mock("@/hooks/usePolicies", () => ({ usePolicies: () => emptyList }));
vi.mock("@/hooks/useClaims", () => ({ useClaims: () => emptyList }));

const auditState = { data: undefined as unknown, isLoading: false };
vi.mock("@/hooks/useAuditLogs", () => ({ useAuditLogs: () => auditState }));

describe("ProfilePage", () => {
  it("shows the personal details and the password section, and no notification preferences", async () => {
    const { default: ProfilePage } = await import("@/pages/user/ProfilePage");
    renderWithProviders(<ProfilePage />);
    expect(screen.getByDisplayValue("Rahul Mehta")).toBeInTheDocument();
    expect(screen.getByText("Personal Information")).toBeInTheDocument();
    expect(screen.getAllByText(/Change Password/i).length).toBeGreaterThan(0);
    expect(screen.queryByText(/Notification Preferences/i)).not.toBeInTheDocument();
    expect(screen.queryByText("Email Updates")).not.toBeInTheDocument();
    expect(screen.queryByText("SMS Alerts")).not.toBeInTheDocument();
    expect(screen.queryByRole("switch")).not.toBeInTheDocument();
  });
});

describe("AuditLogsPage", () => {
  beforeEach(() => {
    localStorage.setItem("vehicleinsure_audit_logs", JSON.stringify([
      { id: "fake-1", timestamp: "2026-01-01T00:00:00Z", userId: "x", userName: "Invented Person", action: "CREATE", entity: "Claim", entityId: "zzz", ip: "1.1.1.1" },
    ]));
  });

  it("shows only the audit entries the backend returned", async () => {
    auditState.data = [
      { id: "a1", timestamp: "2026-12-05T10:00:00Z", userId: "u1", userName: "System Admin", action: "APPROVE", entity: "Claim", entityId: "c1", ip: "10.0.0.1" },
      { id: "a2", timestamp: "2026-12-05T11:00:00Z", userId: "u2", userName: "Rahul Mehta", action: "CREATE", entity: "Policy", entityId: "p1", ip: "10.0.0.2" },
    ];
    const { default: AuditLogsPage } = await import("@/pages/admin/AuditLogsPage");
    renderWithProviders(<AuditLogsPage />);
    expect(screen.getAllByText("System Admin").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Rahul Mehta").length).toBeGreaterThan(0);
    expect(screen.queryByText("Invented Person")).not.toBeInTheDocument();
  });

  it("shows nothing invented when the backend has no entries", async () => {
    auditState.data = [];
    const { default: AuditLogsPage } = await import("@/pages/admin/AuditLogsPage");
    renderWithProviders(<AuditLogsPage />);
    expect(screen.queryByText("Invented Person")).not.toBeInTheDocument();
    expect(screen.queryByText("System Admin")).not.toBeInTheDocument();
  });
});
