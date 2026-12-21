// Input limits for the sign-in forms. Typing AND pasting are filtered, so a wrong character
// or an 11th digit never appears in the box.

export const PHONE_LENGTH = 10;
export const NAME_MAX = 50;
export const EMAIL_MAX = 100;
export const PASSWORD_MAX = 72; // bcrypt ignores everything after 72 bytes

/** Keeps digits only and at most 10 of them. */
export function sanitizePhone(value: string): string {
  return value.replace(/\D/g, "").slice(0, PHONE_LENGTH);
}

/** Letters (any language), spaces, dot, apostrophe and hyphen; at most 50 characters. */
export function sanitizeName(value: string): string {
  return value.replace(/[^\p{L}\p{M}\s.'-]/gu, "").replace(/\s{2,}/g, " ").slice(0, NAME_MAX);
}

/** No spaces in an email; at most 100 characters. */
export function sanitizeEmail(value: string): string {
  return value.replace(/\s/g, "").slice(0, EMAIL_MAX);
}
