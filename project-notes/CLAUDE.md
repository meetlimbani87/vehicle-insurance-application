# CLAUDE.md

Vehicle insurance app: Spring Boot 3 / Java 17 backend (`vehicle-insurance-backend/`, PostgreSQL + Flyway) and a Vite + React frontend (`vehicle-insurance-frontend/`).

## Run

- Backend (from `vehicle-insurance-backend/`): `mvn spring-boot:run "-Dspring-boot.run.profiles=local"` → `http://localhost:8080/api`
- Frontend (from `vehicle-insurance-frontend/`): `npm run dev`
- `application-local.yml` is git-ignored and holds local secrets (e.g. the OpenAI key). Never commit it.
- Schema is owned by Flyway (`src/main/resources/db/migration/V*.sql`). Never edit an applied migration; add a new `V<n>` file. Human-readable schema: `vehicle-insurance-backend/database/DATABASE SCHEME.md`.

## How the claim / AI flow works

1. **Policy upload + AI analysis.** The user uploads a policy document. The backend extracts its text and sends it to OpenAI (`OpenAiPolicyExtractorClient`). The structured result is saved in `policy_ai_analyses`, and differences from what the user typed are stored as conflicts.
2. **File a claim.** The user files a claim (description, photos, documents) against an active policy.
3. **AI assessment.** The backend sends the claim, the policy and the saved policy terms to OpenAI (`OpenAiClaimAssessmentClient`), plus up to 3 damage photos in a separate vision call (`OpenAiDamageVisionClient`). The AI returns damage points, estimated costs, photo findings, surveyor questions and a description review. `ClaimAssessmentEngine` turns those findings into the checks and the AI Eligibility Match Score with fixed rules (see "Claim assessment" below); the AI's own eligibility verdict is not used.
4. **Admin decision = manual last resort.** The admin approving/rejecting a claim is NOT a normal step. It is only used when the AI fails or the user wants the result checked manually. Do not change this flow or make admin review mandatory.
5. After approval, the settled amount is recorded and the case is closed.

### Uploaded files are encrypted at rest

- Every uploaded photo and document is stored as AES-256-GCM ciphertext (`FileEncryptionService`, header `VIENC1`, random IV per file). `GET /api/uploads/**` decrypts on the way out; the AI readers decrypt before use.
- The key is `app.upload.encryption-key` (32 random bytes, base64). Locally it lives in the git-ignored `application-local.yml`; in other environments set `UPLOAD_ENCRYPTION_KEY`. Without a key uploads are refused (nothing is ever stored in plaintext).
- **Back the key up.** Losing it makes every stored upload unrecoverable.
- At startup, `UploadEncryptionMigrator` encrypts any older plaintext files once (round-trip verified before each file is replaced).
- Comments are intentionally not used in source files, and migrations that were empty have been removed (Flyway ignores them via `ignore-migration-patterns: "*:missing"`).

### AI rules

- All AI calls go through `OpenAiHttpClient` using the key/model from `AiKeyConfigService` (set on the admin dashboard or in config). There are **no fallbacks and no hard-coded sample answers**: if the AI is unavailable the call fails with `AiProviderException` (HTTP 503; a policy analysis is saved as FAILED with the reason).
- The old rule-based / sample-data code is archived (not compiled) in `vehicle-insurance-backend/archive/ai-rule-based-fallback/`.
- Every call is logged in `ai_usage_logs` (real token counts and OpenAI rate-limit headers). The admin dashboard reads it from `GET /api/admin/settings/ai-usage`. OpenAI has no balance API, so the monthly quota is a configurable budget (`ai.monthly-token-budget`); usage against it is measured.

### Claim assessment (scoring is backend-only)

- `ClaimAssessmentEngine` (pure, unit-tested) builds the whole assessment: checks, the 40/30/20/10 category scores, policy validity, damage items, the three repair-cost values and the payable calculation. It is saved in `claim_assessments` and read by the dashboard through `GET /claims/{id}/assessment`. The frontend shows it and never scores anything.
- The score is the **AI Eligibility Match Score**: how closely the evidence matches the policy. It is not the probability of approval. A critical policy failure (accident outside the cover period, inactive policy, third-party-only policy) can never be Eligible.
- Repair costs stay separate: AI estimate (`claims.estimated_amount`), garage quotation, surveyor-approved cost. The payable amount is a preliminary calculation, never a settlement.
- In API mode the AI also re-checks every area independently (description, accident date, policy period, vehicle identity, payments, cost estimate) from the raw data. Each answer becomes an "AI cross-check" in that area. The rules stay authoritative: if the AI sees a problem the rules missed it forces manual review; if the AI disagrees with a failed rule the rule stands and a warning is shown.
- Photos are judged by the AI vision call in API mode. In local mode photos are not analysed and cannot produce an Eligible result.
- Test policies/amounts in the unit tests are fixtures only; none are in production code.

### Feedback from admin decisions (damped on purpose)

Admin decisions are saved in `ai_feedback` (one row per claim) next to what the AI said, and they influence later assessments only weakly (`AiFeedbackService`). Many decisions must never be able to reverse the AI's judgment:

- Only the newest 50 decisions count, and nothing is used until there are 10.
- The prompt gets summary stats plus at most 3 recent disagreements, labelled weak background, with an instruction to judge each claim on its own evidence.
- Feedback now only shapes the AI prompt. The match score is calculated by fixed, transparent rules and is no longer nudged by feedback (`AiFeedbackService.calibrate` is kept but unused). "Ineligible" is never adjusted, and the AI's eligibility verdict is never changed by code.
- The `useAiLearning.ts` "learning" panel in the frontend is a localStorage simulation that does not talk to the backend or the AI. Treat it as not real.

## Conventions

- Admin routes live under `/admin/**` (secured by `SecurityConfig`).
- Keep the user's secrets and personal data out of commits and external requests.
