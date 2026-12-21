// Photos are shrunk by the server after upload, so they may be bigger than a PDF (kept as is, or its text only).
export const MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024;
export const MAX_PDF_SIZE_BYTES = 2 * 1024 * 1024;
export const MAX_FILES_PER_UPLOAD = 5;
const ALLOWED_EXTENSIONS = [".jpg", ".jpeg", ".png", ".webp", ".pdf"];

export interface FileValidationResult {
  accepted: File[];
  rejectedMessages: string[];
}

export function validateFiles(newFiles: File[], alreadyStagedCount: number): FileValidationResult {
  const accepted: File[] = [];
  const rejectedMessages: string[] = [];
  let count = alreadyStagedCount;

  for (const file of newFiles) {
    const extension = "." + (file.name.split(".").pop() ?? "").toLowerCase();
    if (!ALLOWED_EXTENSIONS.includes(extension)) {
      rejectedMessages.push(`"${file.name}" isn't an allowed file type (JPG, PNG, WEBP, PDF only)`);
      continue;
    }
    if (extension === ".pdf" && file.size > MAX_PDF_SIZE_BYTES) {
      rejectedMessages.push(`"${file.name}" is too large (max 2MB per PDF)`);
      continue;
    }
    if (file.size > MAX_FILE_SIZE_BYTES) {
      rejectedMessages.push(`"${file.name}" is too large (max 5MB per image)`);
      continue;
    }
    if (count >= MAX_FILES_PER_UPLOAD) {
      rejectedMessages.push(`"${file.name}" was skipped — maximum ${MAX_FILES_PER_UPLOAD} files per upload`);
      continue;
    }
    accepted.push(file);
    count += 1;
  }

  return { accepted, rejectedMessages };
}
