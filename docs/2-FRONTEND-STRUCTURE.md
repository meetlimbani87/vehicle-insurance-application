# Frontend structure

The frontend lives in `vehicle-insurance-frontend/`. It is a single-page app that talks to the backend at `http://localhost:8080/api`.

## Tech
| Part | Used for |
|---|---|
| React 19 + TypeScript | UI |
| Vite 7 | dev server and build (the build is bundled into one HTML file) |
| react-router 7 (hash router) | pages. Addresses look like `/#/dashboard` |
| TanStack Query | fetching, caching and refreshing server data |
| Tailwind CSS 4 | styling |
| framer-motion | small animations |
| zod | form validation rules |
| sonner | toast pop-ups (top right) |
| jsPDF | the downloadable claim report |
| lucide-react | icons |
| Vitest + Testing Library | automated tests (`npm test`) |

## How the app starts
```
index.html
  -> src/main.tsx            mounts <App />
  -> src/App.tsx             wraps everything in:
        QueryClientProvider   (data cache, from lib/queryClient.ts)
        MotionConfig          (respects "reduce motion")
        SplashScreen          (short start-up screen)
        ErrorBoundary         (friendly crash page)
        RouterProvider        (router/AppRouter.tsx)
        LocalFallbackDialog   (the "use local analysis?" prompt)
        Toaster               (toast messages)
```

## How a page gets its data
```
Page component  ->  hook in src/hooks  ->  lib/api.ts (apiFetch)  ->  backend
      ^                  |
      +---- data, loading and error state (TanStack Query) ----+
```
- `apiFetch` adds the saved login token as `Authorization: Bearer ...`, sends JSON (or multipart for files) and throws the server's own error message when a call fails.
- Hooks hold the endpoint paths and the cache keys (`constants/queryKeys.ts`). Pages never call `fetch` directly.
- Scoring, validation of claims and money maths are done by the backend. The frontend only shows the results.

## Folder map
```
src/
  main.tsx, App.tsx, index.css
  router/        route table and the three guards
  pages/         one file per screen (public, user, admin)
  components/    reusable pieces (layout, ui kit, landing, auth, claims, ai)
  hooks/         data hooks (one per backend area)
  lib/           small helpers (api, files, pdf, breadcrumbs, utils, AI-failure store)
  schemas/       zod rules for forms
  types/         shared TypeScript shapes (claim, policy, user, ...)
  constants/     route paths and query keys
  test/          test setup, fixtures, render helper
```

## Routing (`router/`)
| File | Role |
|---|---|
| `AppRouter.tsx` | The whole route table. Public: `/`, `/login`, `/register`. Signed-in: dashboard, applications, policies, claims, claim-tracking, payments, profile, terms, notifications. Admin: `/admin/dashboard`, `/admin/claims`, `/admin/users`, `/admin/audit-logs`, `/admin/analytics`. Anything else shows the 404 page. |
| `PrivateRoute.tsx` | Sends you to login when there is no token. |
| `AdminRoute.tsx` | Only lets admin accounts into `/admin/**`. |
| `PublicOnlyRoute.tsx` | Keeps signed-in users away from login and register. |

## Pages (`pages/`)
| File | What it does |
|---|---|
| `LandingPage.tsx` | Public home page, built from the `components/landing/*` sections. |
| `auth/LoginPage.tsx`, `RegisterPage.tsx` | Sign in and sign up forms (zod rules in `schemas/authSchemas.ts`). |
| `NotFoundPage.tsx` | 404 screen. |
| `user/DashboardPage.tsx` | Summary numbers, quick actions, vehicles, activity, notifications. |
| `user/ApplicationsPage.tsx` | Policy list with search, filter, sort and status tabs. |
| `user/PolicyCreatePage.tsx` | 3-step new policy form, document auto-fill, server premium preview, upload with "Reupload" recovery. |
| `user/PolicyDetailPage.tsx` | One policy: claims, terms, vehicle info, "Run AI Policy Extraction". |
| `user/TermsAnalysisPage.tsx` | Coverage summary plus general claim Do's and Don'ts (the tip lists are written in this file). |
| `user/ClaimCreatePage.tsx` | 5-step claim wizard, server description check, upload with "Reupload" recovery. |
| `user/ClaimTrackingPage.tsx` | All claims, search and status tabs, run AI assessment. |
| `user/ClaimDetailPage.tsx` | The claim screen: header cards, assessment tab, cost tab, overview, PDF report, status dropdown. |
| `user/PaymentsPage.tsx` | Calendar, instalment tables, CSV export. The "Pay" buttons are a local demo kept in browser storage. |
| `user/NotificationsPage.tsx` | Notification list, filters, mark as read. |
| `user/ProfilePage.tsx` | Edit profile, change password, account overview. |
| `admin/AdminDashboardPage.tsx` | Admin numbers, **Analysis Mode** card, **AI usage** card, **AI settings** dialog. |
| `admin/AdminClaimsPage.tsx` | Review claims and their AI results. |
| `admin/AdminUsersPage.tsx` | User directory, details, suspend or activate. |
| `admin/AuditLogsPage.tsx` | Activity trail from the backend (filters, sort, export). |
| `admin/AnalyticsPage.tsx` | Charts and portfolio insights. |

Files that exist but are **not wired into the router**: `user/PaymentSchedulePage.tsx`, `user/PaymentLogsPage.tsx` and `user/ClaimReportsPage.tsx` (the payment paths all open `PaymentsPage`, and there is no reports route).

## Components (`components/`)
| Folder / file | Contents |
|---|---|
| `layout/MainLayout.tsx` | Sidebar, top bar, breadcrumb area and the page outlet (a normal and an admin variant). |
| `layout/TopBar.tsx`, `PageHeader.tsx` | Top bar with the notification bell; the title and description block used by every page. |
| `claims/AssessmentViews.tsx` | The assessment screen (`AssessmentApprovalView`) and the cost screen (`AssessmentFinancialView`): categories, expandable checks, damage items, cost records, calculation tables. |
| `ai/LocalFallbackDialog.tsx` | The "AI failed twice, use local analysis?" prompt with the 80% accuracy warning and the "I understand" tick. |
| `auth/` | `AuthVisualPanel`, `PasswordStrengthMeter`, `SocialLoginButtons` used by login and register. |
| `landing/` | Navbar, Hero, Features, HowItWorks, Stats, Testimonials, FAQ, CTA, Footer, animated counter. |
| `ui/` | Small design-system pieces: button, card, input, textarea, select, checkbox, switch, tabs, dialog, dropdown menu, tooltip, badge, alert, progress, skeleton, separator, breadcrumb, empty-state, date picker, terms modal, animated icon. |
| `ErrorBoundary.tsx`, `RouteErrorPage.tsx` | Friendly screens for crashes and route errors. |

## Hooks (`hooks/`)
| Hook file | Talks to |
|---|---|
| `useAuth.ts` | login, register, logout, current user (saved in browser storage) |
| `usePolicies.ts` | list, one policy, create, upload documents |
| `useClaims.ts` | list, one claim, timeline, create, upload photos and documents, notes, status, actual amount, close |
| `useClaimAiAssessment.ts` | run the AI or local assessment, count failures, refresh the assessment |
| `useClaimAssessment.ts` | read the saved assessment, save garage quotation, surveyor cost, damage verification, description check |
| `useAiAnalysis.ts` | policy document extraction (preview and saved) |
| `usePremiumEstimate.ts` | premium preview from the server |
| `usePayments.ts`, `useNotifications.ts`, `useProfile.ts` | payments, notifications, profile |
| `useAdminDashboard.ts`, `useAdminUsers.ts`, `useAuditLogs.ts`, `useAnalytics.ts` | admin data |
| `useAiKeyConfig.ts`, `useAiMode.ts`, `useAiUsage.ts` | AI provider settings, API/Local mode, usage numbers (refreshes every 10 seconds) |
| `useAiLearning.ts` | an old browser-only experiment. Nothing uses it. |

## Lib, schemas, types, constants
| File | Purpose |
|---|---|
| `lib/api.ts` | `apiFetch`, `apiUpload`, `resolveUploadUrl` (the one place that calls the backend) |
| `lib/aiFallbackStore.ts` | counts AI failures per task and opens the local-analysis prompt on the second one |
| `lib/fileValidation.ts` | allowed file types, 5 MB size, 5-file limit (checked before upload) |
| `lib/pdfUtils.ts` | builds the claim report PDF in the browser |
| `lib/breadcrumbs.ts`, `lib/utils.ts` | page trail labels; class merging and "time left on policy" text |
| `lib/queryClient.ts` | shared TanStack Query settings |
| `schemas/authSchemas.ts`, `claimSchemas.ts`, `policySchemas.ts` | form rules (lengths, dates, enums) |
| `types/*.ts` | shared shapes: claim, policy, user, payment, notification, audit log |
| `constants/routes.ts`, `queryKeys.ts` | page paths and cache keys |

## Browser storage used
- `token` and `user`: the signed-in session. The route guards read these; the real access checks are done by the backend on every request.
- `vehicleinsure_marked_paid_payments_<userId>`: which demo instalments you marked as paid.
- `vehicleinsure_audit_logs`: small entries written by the demo "Pay" buttons. The Audit Logs page no longer reads them.
- The AI key is never held in the frontend.

## Tests
`npm test` runs 100 tests: helpers, API calls, schemas, hooks, the assessment screens, the local-analysis dialog, UI parts and two pages. Test files sit next to the code (`*.test.ts(x)`); shared setup is in `src/test/`.
