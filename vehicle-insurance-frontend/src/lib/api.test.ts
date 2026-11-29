import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { apiFetch, apiUpload, resolveUploadUrl } from "@/lib/api";

const BASE = "http://localhost:8080/api";

function respond(status: number, body?: unknown) {
  return Promise.resolve({
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error("no body")) : Promise.resolve(body)),
  } as Response);
}

describe("resolveUploadUrl", () => {
  it("prefixes the API base for relative upload paths", () => {
    expect(resolveUploadUrl("/uploads/claims/a.png")).toBe(`${BASE}/uploads/claims/a.png`);
  });

  it("leaves absolute URLs alone and returns empty for empty input", () => {
    expect(resolveUploadUrl("https://cdn.example.com/a.png")).toBe("https://cdn.example.com/a.png");
    expect(resolveUploadUrl("")).toBe("");
  });
});

describe("apiFetch", () => {
  let fetchMock: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    fetchMock = vi.fn();
    vi.stubGlobal("fetch", fetchMock);
    vi.spyOn(console, "warn").mockImplementation(() => {});
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("returns parsed JSON on success and calls the API base URL", async () => {
    fetchMock.mockReturnValue(respond(200, { ok: true }));
    await expect(apiFetch("/things")).resolves.toEqual({ ok: true });
    expect(fetchMock.mock.calls[0][0]).toBe(`${BASE}/things`);
  });

  it("sends the saved token as a bearer header and JSON content type", async () => {
    localStorage.setItem("token", "abc.def.ghi");
    fetchMock.mockReturnValue(respond(200, {}));
    await apiFetch("/x");
    const headers = fetchMock.mock.calls[0][1].headers;
    expect(headers.Authorization).toBe("Bearer abc.def.ghi");
    expect(headers["Content-Type"]).toBe("application/json");
  });

  it("sends no Authorization header when logged out", async () => {
    fetchMock.mockReturnValue(respond(200, {}));
    await apiFetch("/x");
    expect(fetchMock.mock.calls[0][1].headers.Authorization).toBeUndefined();
  });

  it("does not force a JSON content type for FormData uploads", async () => {
    fetchMock.mockReturnValue(respond(200, {}));
    await apiFetch("/upload", { method: "POST", body: new FormData() });
    expect(fetchMock.mock.calls[0][1].headers["Content-Type"]).toBeUndefined();
  });

  it("returns null for 204 No Content", async () => {
    fetchMock.mockReturnValue(respond(204));
    await expect(apiFetch("/x", { method: "DELETE" })).resolves.toBeNull();
  });

  it("throws the server's own message on an error response", async () => {
    fetchMock.mockReturnValue(respond(503, { message: "Gemini returned HTTP 503." }));
    await expect(apiFetch("/x")).rejects.toThrow("Gemini returned HTTP 503.");
  });

  it("falls back to a status message when the error body is not JSON", async () => {
    fetchMock.mockReturnValue(respond(500));
    await expect(apiFetch("/x")).rejects.toThrow("Request failed with status 500");
  });

  it("rethrows network failures", async () => {
    fetchMock.mockRejectedValue(new Error("Failed to fetch"));
    await expect(apiFetch("/x")).rejects.toThrow("Failed to fetch");
  });
});

describe("apiUpload", () => {
  it("posts every file under the 'files' field", async () => {
    const fetchMock = vi.fn().mockReturnValue(respond(200, {}));
    vi.stubGlobal("fetch", fetchMock);
    await apiUpload("/claims/1/photos", [new File(["a"], "a.png"), new File(["b"], "b.png")]);
    const body = fetchMock.mock.calls[0][1].body as FormData;
    expect(body.getAll("files")).toHaveLength(2);
    expect(fetchMock.mock.calls[0][1].method).toBe("POST");
    vi.unstubAllGlobals();
  });
});
