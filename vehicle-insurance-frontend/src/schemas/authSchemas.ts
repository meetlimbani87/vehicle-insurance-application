import { z } from "zod";
import { EMAIL_MAX, NAME_MAX, PASSWORD_MAX, PHONE_LENGTH } from "@/lib/inputFilters";

export const loginSchema = z.object({
  email: z.string().trim().email("Enter a valid email").max(EMAIL_MAX, `Email can be at most ${EMAIL_MAX} characters`),
  password: z.string().min(6, "Password must be at least 6 characters").max(PASSWORD_MAX, `Password can be at most ${PASSWORD_MAX} characters`),
});

export type LoginInput = z.infer<typeof loginSchema>;

export const registerSchema = z
  .object({
    name: z
      .string()
      .trim()
      .min(2, "Name is required")
      .max(NAME_MAX, `Name can be at most ${NAME_MAX} characters`)
      .regex(/^[\p{L}][\p{L}\p{M}\s.'-]*$/u, "Name can only contain letters, spaces, . ' and -"),
    email: z.string().trim().email("Enter a valid email").max(EMAIL_MAX, `Email can be at most ${EMAIL_MAX} characters`),
    phone: z.string().regex(new RegExp(`^\\d{${PHONE_LENGTH}}$`), "Enter a valid 10-digit phone number"),
    password: z.string().min(6, "Password must be at least 6 characters").max(PASSWORD_MAX, `Password can be at most ${PASSWORD_MAX} characters`),
    confirmPassword: z.string(),
  })
  .refine((d) => d.password === d.confirmPassword, {
    message: "Passwords do not match",
    path: ["confirmPassword"],
  });

export type RegisterInput = z.infer<typeof registerSchema>;
