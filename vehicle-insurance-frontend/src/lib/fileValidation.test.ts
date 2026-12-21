import { describe, expect, it } from "vitest";
import { MAX_FILES_PER_UPLOAD, MAX_FILE_SIZE_BYTES, MAX_PDF_SIZE_BYTES, validateFiles } from "@/lib/fileValidation";

const file = (name: string, size = 1000) => {
  const f = new File(["x"], name);
  Object.defineProperty(f, "size", { value: size });
  return f;
};

describe("validateFiles", () => {
  it("accepts JPG, PNG, WEBP and PDF in any letter case", () => {
    const { accepted, rejectedMessages } = validateFiles([file("a.JPG"), file("b.png"), file("c.webp"), file("d.PDF"), file("e.jpeg")], 0);
    expect(accepted).toHaveLength(5);
    expect(rejectedMessages).toEqual([]);
  });

  it("rejects other types with a clear message", () => {
    const { accepted, rejectedMessages } = validateFiles([file("virus.exe"), file("notes.txt"), file("noext")], 0);
    expect(accepted).toHaveLength(0);
    expect(rejectedMessages).toHaveLength(3);
    expect(rejectedMessages[0]).toContain("virus.exe");
    expect(rejectedMessages[0]).toContain("allowed file type");
  });

  it("rejects images over 5MB but accepts exactly 5MB", () => {
    const over = validateFiles([file("big.png", MAX_FILE_SIZE_BYTES + 1)], 0);
    expect(over.accepted).toHaveLength(0);
    expect(over.rejectedMessages[0]).toContain("too large");
    expect(validateFiles([file("edge.png", MAX_FILE_SIZE_BYTES)], 0).accepted).toHaveLength(1);
  });

  it("rejects PDFs over 2MB but accepts exactly 2MB", () => {
    const over = validateFiles([file("big.pdf", MAX_PDF_SIZE_BYTES + 1)], 0);
    expect(over.accepted).toHaveLength(0);
    expect(over.rejectedMessages[0]).toMatch(/2MB/);
    expect(validateFiles([file("edge.pdf", MAX_PDF_SIZE_BYTES)], 0).accepted).toHaveLength(1);
  });

  it("stops at the per-upload limit, counting files already staged", () => {
    const many = Array.from({ length: 4 }, (_, i) => file(`p${i}.png`));
    const { accepted, rejectedMessages } = validateFiles(many, MAX_FILES_PER_UPLOAD - 2);
    expect(accepted).toHaveLength(2);
    expect(rejectedMessages).toHaveLength(2);
    expect(rejectedMessages[0]).toContain("maximum");
  });

  it("keeps good files when others in the same batch are rejected", () => {
    const { accepted, rejectedMessages } = validateFiles([file("ok.png"), file("bad.exe"), file("ok2.pdf")], 0);
    expect(accepted.map((f) => f.name)).toEqual(["ok.png", "ok2.pdf"]);
    expect(rejectedMessages).toHaveLength(1);
  });
});
