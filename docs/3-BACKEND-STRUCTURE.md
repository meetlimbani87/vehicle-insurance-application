# Backend structure

The backend lives in `vehicle-insurance-backend/`. It is a Spring Boot 3 / Java 17 REST API on `http://localhost:8080/api`, using PostgreSQL, with the schema managed by Flyway.

## Tech
| Part | Used for |
|---|---|
| Spring Boot 3 (Web, Data JPA, Security, Validation, Scheduling) | the API |
| PostgreSQL + Flyway | data and migrations (`src/main/resources/db/migration`, V1 to V23) |
| JWT (HS signed) | login tokens, valid 24 hours |
| BCrypt | password hashing |
| Apache PDFBox | reading text from PDF documents |
| AES-256-GCM (Java crypto) | encrypting uploaded files at rest |
| AI providers: Gemini, OpenAI, Claude | policy reading, claim assessment, photo reading (through one shared client) |
| Tesseract (optional, external) | local OCR for photos and scanned PDFs in Local mode |
| JUnit 5, Mockito | automated tests (`mvn test`) |

## Folder map
```
src/main/java/com/insurance/vehicle/
  VehicleInsuranceApplication.java     start-up class
  common/
    constants, enums                   shared constants; UserRole, PolicyStatus, AuditAction
    exception/                         custom errors + GlobalExceptionHandler (turns errors into JSON)
    response/ErrorResponse             the JSON shape of every error
    storage/                           file encryption, saving uploads, serving uploads, encrypt-old-files at startup
  config/                              CORS, async, scheduler, demo data seeder
  security/                            JWT, login filter, access rules
  modules/                             one folder per feature (each with controller, service, repository, entity, dto, mapper)
    auth  user  policy  claim  payment  notification  audit  admin  analytics  ai
src/main/resources/
  application.yml, application-local.yml (git-ignored secrets)
  db/migration/                        Flyway SQL files
database/DATABASE SCHEME.md            table-by-table schema description
archive/                               old rule-based AI code kept for reference (not compiled)
```

## The layers inside every module
```
Controller   receives the HTTP call, checks the input, finds who is calling
   |
Service      the rules: ownership checks, business logic, audit log, notifications
   |
Repository   database access (Spring Data JPA)   <->  Entity (a table row as a Java object)
   |
Mapper       turns an Entity into a DTO (the JSON the frontend receives)
```
- **DTO**: the request and response shapes. Entities are never sent to the browser directly.
- **Service interface + `Impl`**: each service has an interface and one implementation.

## What happens on every request
```
Browser  -> CORS check (config/CorsConfig)
         -> JwtAuthenticationFilter  reads "Authorization: Bearer ...", checks the token,
                                     loads the user from the database (role and suspended
                                     status come from the database, not the token)
         -> SecurityConfig rules     /auth/** open; /admin/** admin only; everything else needs login
         -> Controller -> Service -> Repository -> database
         -> Mapper -> JSON response
         (any error -> GlobalExceptionHandler -> ErrorResponse JSON with a clear message)
```

## Modules
| Module | Controller endpoints | What it owns |
|---|---|---|
| `auth` | `POST /auth/register`, `/auth/login` | creates accounts (always role USER), checks password, issues the JWT |
| `user` | `GET/PATCH /users/me`, `PATCH /users/me/password` | own profile and password change |
| `policy` | `GET/POST /policies`, `GET /policies/{id}`, `POST /policies/{id}/documents`, `GET /policies/premium-estimate` | creating policies (vehicle found or created, premium calculated, payment schedule created, audit and notification written) |
| `claim` | `/claims` (list, create, one, timeline, status, actual amount, close, notes, photos, documents, AI assessment) plus `/claims/{id}/assessment`, `/garage-quotation`, `/surveyor-approved-amount`, damage verification, `/claims/validate-description` | the claim lifecycle and the three separate cost values |
| `payment` | `GET /payments` | instalment schedule; an hourly scheduler sends "due soon / overdue" reminders |
| `notification` | `GET /notifications`, mark read, read all | in-app messages created by the other services |
| `audit` | `GET /admin/audit-logs` | the "who did what" trail |
| `admin` | `/admin/dashboard/summary`, `/admin/users`, `/admin/settings/ai-key`, `/admin/settings/ai-mode`, `/admin/settings/ai-usage` | admin numbers, suspending users, AI settings |
| `analytics` | `GET /admin/analytics/summary` | admin charts data |
| `ai` | `POST/GET /policies/{id}/ai-analysis`, `POST /policies/extract-preview`, `GET /ai/mode` | the AI features (below) |

### Other top-level pieces
| Piece | Role |
|---|---|
| `security/SecurityConfig` | the access rules and password encoder |
| `security/JwtTokenProvider` | creates and checks tokens |
| `common/storage/FileEncryptionService` | encrypts and decrypts files (key from `app.upload.encryption-key`) |
| `common/storage/LocalFileStorageService` | validates (type, 5 MB, count), encrypts and saves uploads |
| `common/storage/UploadController` | `GET /uploads/**`: decrypts a stored file and sends it back |
| `common/storage/UploadEncryptionMigrator` | at startup, encrypts any older plain files once |
| `config/DataSeeder` | creates a demo customer with policies in non-production profiles |

## The AI module (`modules/ai`)
```
service/
  OpenAiHttpClient          the ONLY class that calls an AI provider (OpenAI, Gemini or Claude):
                            builds the request, retries temporary errors, logs tokens, hides the key
  AiKeyConfigService        which provider, model and key are active (key kept in memory only)
  AiModeService             API or Local mode (saved in app_settings)
  AiUsageService            token and request numbers for the admin dashboard
  OpenAiPolicyExtractorClient   reads a policy document into structured fields
  OpenAiClaimAssessmentClient   claim review: damage items, cost estimates, cross-checks, surveyor questions
  OpenAiDamageVisionClient      reads damage photos (decrypts them first)
  Local*  (LocalPolicyExtractor, LocalClaimAssessor, LocalVisionHeuristics, LocalOcrService)
                            the rule-based Local mode
  DocumentTextExtractor     PDF/text/image to text (decrypting stored files)
  AiPolicyAnalysisServiceImpl / ClaimAiAssessmentServiceImpl   the two workflows
  ClaimAssessmentService    gathers data for the engine and saves the result
  AiFeedbackService         remembers admin decisions and gives the AI a small, capped hint
assessment/
  ClaimAssessmentEngine     builds the checks, the 40/30/20/10 score and the costs (pure logic)
  DescriptionAnalyzer       checks the accident description and reads date, time, place, registration
  ClaimCalculator           payable amount: costs, exclusions, depreciation, deductibles, IDV cap
  ClaimAssessment           the result object that is saved as JSON and shown by the frontend
```

## Main flows

### Register and sign in
`AuthController` -> `AuthServiceImpl` -> `UserRepository` (BCrypt check) -> `JwtTokenProvider` token -> returned to the browser, which sends it on every later call.

### Create a policy
```
PolicyController.create
  -> PolicyServiceImpl.createPolicy
       check duplicate policy number and dates
       find or create the Vehicle
       PremiumCalculatorService.calculate (server decides the premium)
       save Policy
       AuditLogService.record
       PaymentServiceImpl.generatePaymentSchedule (instalments; the first is recorded as paid)
       NotificationService.notify
  -> PolicyMapper -> response
```

### Upload a photo or document
`ClaimController` / `PolicyController` -> service (ownership check) -> `LocalFileStorageService` (type, size, count) -> `FileEncryptionService.encrypt` -> file written under `uploads/` -> URL saved on the claim/policy. Viewing goes through `UploadController`, which decrypts.

### Read a policy document with AI
```
POST /policies/{id}/ai-analysis  (or extract-preview for an unsaved file)
  -> AiPolicyAnalysisServiceImpl
       DocumentTextExtractor  (PDFBox text; Local mode may use OCR)
       API mode: OpenAiPolicyExtractorClient -> OpenAiHttpClient -> provider
       Local mode: LocalPolicyExtractor
       compare with the stored policy -> conflicts
       save PolicyAiAnalysis (status, extracted fields, provider used)
```

### Assess a claim
```
POST /claims/{id}/ai-assessment[?mode=local]
  -> ClaimAiAssessmentServiceImpl
       API mode:  OpenAiClaimAssessmentClient (+ OpenAiDamageVisionClient if there are photos)
       Local mode: LocalClaimAssessor
  -> ClaimAssessmentService  gathers claim, policy, saved policy terms, payments, cost entries
  -> ClaimAssessmentEngine
       DescriptionAnalyzer   description checks and date reading
       checks for policy dates, status, coverage, vehicle identity, payments, photos
       AI cross-checks compared with the rules
       ClaimCalculator       preliminary payable amounts
       score and result; blocking policy failures cap the score and block "Eligible"
  -> saved in claim_assessments (JSON) and summarized on the claim
GET /claims/{id}/assessment  returns the saved result for the frontend
```

### Costs and decisions
- Garage quotation: owner or admin, stored next to the AI estimate.
- Surveyor-approved cost and damage verification: admin only.
- Status change: recorded in the claim timeline, written to the audit log, sent as a notification, and (when an AI result exists) saved as feedback for the AI hint.

### AI settings
`AdminSettingsController` -> `AiKeyConfigService` (key held in memory, checked with one tiny test call, rolled back if it fails, never returned). `AdminAiModeController` -> `AiModeService`. `AdminAiUsageController` -> `AiUsageService` (reads the `ai_usage_logs` table).

### Notifications and reminders
Services call `NotificationService.notify(...)` after policy creation, payments, claim filing and status changes. `PaymentReminderScheduler` runs every hour and notifies for instalments due within 7 days or overdue (once per instalment).

## Database
Tables are described in `database/DATABASE SCHEME.md`: users, vehicles, policies, claims (with damage points, notes, photos, documents, timeline), payment schedules, notifications, audit logs, AI analyses, AI usage logs, AI feedback, claim assessments and app settings.

## Notes for this local college setup
- Secrets live in `application-local.yml` (git-ignored): database password, JWT secret, upload encryption key and an optional AI key.
- The seeded demo and admin accounts and the default JWT secret are for local use only.
- Run the tests with `mvn test` (144 tests).
