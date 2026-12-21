# Unit test list

Run everything: `mvn test` from `vehicle-insurance-backend/` (144 tests, all passing at the time of writing).
Policy numbers, vehicles and amounts inside the tests are fixtures only; none exist in production code.

## Your 12 required scenarios

| # | Scenario | Expected | Test |
|---|---|---|---|
| 1 | Valid accident description | Pass | `DescriptionAnalyzerTest.test1_validDescriptionWithRegistrationDateAndAbbreviations_passes` |
| 2 | Random keyboard spam | Fail | `DescriptionAnalyzerTest.test2_keyboardSequences_fail`, `ClaimAssessmentEngineTest.test2_keyboardSpamDescription_failsDescriptionCategory` |
| 3 | Accident before policy start | Fail eligibility | `ClaimAssessmentEngineTest.test3_accidentBeforePolicyStart_failsAndIsIneligible` |
| 4 | Accident during policy period | Pass date check | `ClaimAssessmentEngineTest.test4_accidentDuringPolicyPeriod_passesDateValidation` |
| 5 | Registration mismatch | Warning, manual check | `ClaimAssessmentEngineTest.test5_registrationMismatchInDescription_warnsAndNeedsManualVerification`, `registrationMismatchInPhoto_warns` |
| 6 | Correct vehicle photo | Vehicle and damage detected | `ClaimAssessmentEngineTest.test6_correctVehiclePhoto_detectsVehicleAndDamage_butOnlyAsAiDetected` |
| 7 | Non-vehicle photo | Fail image check | `ClaimAssessmentEngineTest.test7_nonVehiclePhoto_failsImageVerification` |
| 8 | Missing photographs | Warning, incomplete evidence | `ClaimAssessmentEngineTest.test8_missingPhotographs_isIncompleteEvidence` |
| 9 | 37,500 - 3,000 | 34,500 payable | `ClaimAssessmentEngineTest.test9_referenceRepairCalculation_is34500` |
| 10 | Expired policy | Fail eligibility | `ClaimAssessmentEngineTest.test10_expiredPolicy_accidentAfterEnd_failsEligibility` |
| 11 | Overdue instalment | Judged on the policy terms | `ClaimAssessmentEngineTest.test11_unpaidInstalmentDueBeforeAccident_needsManualReview_notAutoFail` |
| 12 | AI estimate vs garage quotation | Shown separately | `ClaimAssessmentEngineTest.test12_aiEstimateAndGarageQuotation_areKeptSeparate` |

## Every test, by class

**DescriptionAnalyzerTest (8)**: valid description with registration/date/abbreviations; registration alone is not spam; keyboard sequences fail; numbers-only and repeated text fail; normal sentences with a few digits pass; day-first, ISO and named-month dates; impossible or conflicting dates are not assumed; no date leaves the date empty.

**ClaimAssessmentEngineTest (37)**: complete claim is Eligible and the score is not an approval probability; the scenarios above; policy start and end days are inclusive; a policy that expired later but was in force on the accident date passes; third-party-only policy fails; description date vs claim date mismatch and ambiguous day/month ask for confirmation; low-confidence damage is Unclear not Verified; photos in local mode are never analysed and cannot be Eligible; depreciation applies and is flagged without zero-depreciation; non-payable parts and the IDV cap; unknown deductibles are reported; instalment due after the accident is not held against the claim; instalment paid after the accident counts as unpaid at the time; missing data never earns a full score; a critical policy failure prevents Eligible; AI cross-check (7): agreement, AI finds a problem the rules missed, AI disagrees with a failed rule (rule stands), AI agrees there is a problem, unsure and unknown areas, cost estimate that does not add up, skipped in local mode; the accident-date cross-check is not mixed up with the policy-period failure; a blocking policy failure caps the score at 44 and keeps the uncapped figure visible, and the cap never raises a weak score.

**ClaimCalculatorTest (8)**: zero depreciation with deductibles; depreciation by material; metal depreciation by vehicle age (unknown age not guessed); unconfirmed zero depreciation flagged; non-payable components excluded; payable never below zero or above IDV; missing deductibles reported incomplete; surveyor-approved basis is not preliminary.

**OpenAiHttpClientTest (10)**: not configured fails with no network call; OpenAI-style request (bearer key, JSON mode, real token logging); Gemini key goes to Google with its default model; 503 is retried then succeeds; persistent 503 gives up after three attempts; 401 is not retried and the provider's key fragment is never echoed; a key inside an error body is scrubbed from the message and log; Claude native request (headers, system prompt, JSON extracted from the reply); Claude image data URI becomes a base64 source block; empty reply is an error but tokens are still logged.

**AiKeyConfigServiceTest (8)**: not configured by default; chosen provider and model are used; missing model falls back to the cheapest default of that provider; provider detected from key prefix; masked key reveals no characters; a failed key can be rolled back; removing the key also disables a config-file key; unknown provider rejected.

**FileEncryptionTest (10)**: round trip; ciphertext hides the plaintext and differs every time; tampered file rejected; wrong key cannot decrypt; legacy plain file returned as-is; no key means nothing is stored in plaintext; bad keys fail at startup; uploaded file is encrypted on disk and served decrypted; path traversal and missing files blocked; migrator encrypts existing files once.

**DocumentTextExtractorEncryptionTest (1)**: reads an encrypted stored document and still reads old plain ones.

**ClaimAiAssessmentServiceTest (6)**: API mode saves the engine result on the claim; existing garage quotation and surveyor amount are not overwritten; local mode never calls the AI; AI failure saves nothing; forbidden user; claim not found.

**AiPolicyAnalysisServiceTest (5)**: analysis stored with conflicts detected; forbidden for another user; bad request when no document; latest analysis returned; provider failure fails safely.

**AiFeedbackServiceTest (6)**: no change with too little feedback; capped at ten points under heavy contrary feedback; "Ineligible" never adjusted; agreement leaves the score alone; prompt context needs enough history; at most three examples with an instruction to judge on evidence.

**LocalModeTest (5)**: defaults to API and users can ask for local per request; admin local mode forces local; mode saved and validated; local policy reader reads known formats and always warns about accuracy; empty text gives an empty result with a warning.

**ClaimServiceImplTest (13)**: filing a claim (active policy, vehicle snapshot, timeline, notification); inactive policy, future date and another user's policy are refused; another user's claim cannot be seen; garage quotation stored beside the AI estimate with a timeline note and a cost recalculation; garage quotation refused on someone else's claim; surveyor-approved cost is admin only even for the owner and is stored separately; a status change records feedback, a timeline entry and a notification; a stranger cannot change status; actual amount only after approval and only once; closing needs an approved claim with the settled amount.

**OpenAiDamageVisionClientTest (10)**: an encrypted photo is decrypted and sent as an image; old unencrypted photos still work; vehicle findings and component-level damage parsed; non-vehicle reply; missing fields stay unknown; no photos or unreadable photos make no AI call; at most three photos sent; unreadable reply and provider failure are errors.

**AiUsageServiceTest (6)**: totals, remaining budget, success rate, latency and calls left from the logged calls; grouping by feature; nothing invented when there are no calls; remaining never below zero; provider rate-limit snapshot; long error messages truncated.

**LocalPolicyExtractorTest (7)**: values stop at the end of their line; slashes kept in policy numbers; dates, money and the two deductibles read separately; the generic deductible ignores compulsory/voluntary ones; add-ons; a value on the next line is not mistaken for the value; every result carries the accuracy warning.

**PremiumCalculatorServiceTest (4)**: base rate times coverage factor; age surcharge after five years; the estimate endpoint returns the same figure charged at creation; bad input rejected.

## Frontend tests (Vitest + Testing Library, 98 tests)

Run from `vehicle-insurance-frontend/`: `npm test`.

- `lib/utils.test.ts` (7): class merging; policy time-remaining labels (expired, no end date, days, months, years).
- `lib/fileValidation.test.ts` (5): allowed types in any case, rejected types, 5MB limit, per-upload cap counting staged files, good files kept when others are rejected.
- `lib/api.test.ts` (11): upload URL building; JSON parsing; bearer token; no JSON header for FormData; 204; server error message; non-JSON error; network failure; multi-file upload.
- `lib/aiFallbackStore.test.ts` (7): local analysis offered only on the 2nd failure in a row; per-task counting; success resets; accept runs once; dismiss; subscriptions.
- `lib/breadcrumbs.test.ts` (5): static labels, Payments label, policy and claim trails, unknown paths, root fallback.
- `schemas/schemas.test.ts` (13): login, registration, claim (future date, short text, amount coercion), vehicle and policy rules (year, registration, dates, first payment inside cover period, empty required fields).
- `hooks/hooks.test.tsx` (12): assessment loading and the "not assessed yet" case; description validation request; AI vs local assessment calls; real failure reason shown; fallback offered only after the 2nd failure; success clears the count; policy extraction upload and local mode; AI mode; token formatting.
- `components/claims/AssessmentViews.test.tsx` (19): score label and disclaimer, dd/MM/yyyy dates, categories and weights, found vs policy values, blocking failures, manual review, local-mode banner, AI-detected / unclear / human-verified damage, admin-only verification and API call, missing documents and next steps, the three cost records kept separate, no made-up figure when empty, calculation breakdown, garage quotation save, admin-only surveyor cost.
- `components/ai/LocalFallbackDialog.test.tsx` (7): hidden until two failures; shows the real reason; 80% accuracy warning; button disabled until the tick; retry runs once; "Not now"; tick forgotten on reopen.
- `components/ui/ui.test.tsx` (9): Checkbox, Dialog, Select, Badge, ErrorBoundary.
- `pages/pages.test.tsx` (3): profile page has no notification preferences; audit log page shows only backend entries and ignores browser-stored or invented ones.

Browser pass (real Chrome against the running app, signed-in customer account): landing, dashboard, policies list, new policy form, file-a-claim, claim tracking, claim detail (assessment and cost tabs), payments, notifications, profile. No console errors. Admin pages were not exercised in the browser (they need an admin sign-in).

## Checked by hand against the running system (not unit tests)

- **Security smoke test** (live backend): without a token every `/claims`, `/admin`, `/ai` and `/policies` call returns 401; a normal user gets 403 on all `/admin/**` calls, on another user's claim, assessment, garage quotation, status change and AI assessment, and on the surveyor-approved and damage-verification endpoints; the admin API key endpoint only ever returns a fixed mask.
- **Fresh database**: a clean build against an empty database applied 18 migrations, ended at v23, passed Hibernate `validate`, and the seeded admin could sign in. The existing database also starts cleanly (the removed empty migrations are ignored by Flyway).
- **Live AI**: an API-mode assessment through Gemini read the decrypted photo and returned cross-checks.

## Not covered yet (recommended next)

- **Controllers through Spring Security in an automated test** (`@WebMvcTest` or an integration test with a database): the security results above are only verified by hand.
- **Repositories** (Testcontainers/Postgres): queries such as the claim, usage-log and feedback lookups.
- **Local OCR** (`LocalOcrService`): needs Tesseract installed, so it is an integration test.
- **Policy service and payment schedule logic**, and the notification, audit-log and admin dashboard services.
- **Frontend flows still untested**: the Reupload buttons on the policy and claim forms (they need a multi-step form driven end to end), the admin dashboard (AI key dialog, analysis mode card), and login/register.
- **Known risk, not a test gap**: a claim's owner can change that claim's status (including Approved) through `PATCH /claims/{id}/status`. The service only checks "owner or admin". It is deliberately not asserted in a test until you decide the rule.
