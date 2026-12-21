# VehicleInsure: what the site does

A college project that helps a vehicle owner **understand** their motor insurance and **prepare** a claim.

> **Important:** this site guides you. It does **not** decide anything. It never approves or rejects a claim, never moves money, and is not software for an insurance company. Every score, estimate and AI answer is a hint to help you get ready. The insurer and its surveyor make the real decisions.

It runs locally on your own computer for now (see "Running it" at the end).

---

## 🏠 Landing page (before you sign in)
- 🎯 Hero section that explains the idea, with a "Get Started" button.
- ✨ Features, "How it works", numbers, testimonials and FAQ sections.
- 🔗 Top bar with Login and Register links.

## 🔐 Account
- 📝 **Register** with name, email, phone and a password. A strength meter shows how good the password is.
- 🔑 **Log in / log out.** Pages for signed-in users are protected; you are sent to the login page if you are not signed in.
- 🚫 A suspended account cannot sign in.
- 👤 **Profile:** change your name, phone and address, and change your password (you must type the current one).

## 📊 Dashboard
- 🔢 Four numbers: total policies, open claims, next payment due, total claimed.
- ⚡ Quick buttons: New Policy, File a Claim, Track Claims.
- 🚗 Your vehicles and recent activity.
- 📌 Claims overview, your active policies and your latest notifications.

## 🛡️ Policies & Applications
- 📋 List of all your policies, with the vehicle, registration number, insurer and yearly premium.
- 🔍 Search, filter by vehicle, sort, and tabs for All / Active / Expired.
- ⏳ Shows how much cover time is left and how many claims the policy allows.
- ➡️ "Details" opens the policy page.

## ➕ Apply for a new policy (3 steps)
1. 🚙 **Vehicle details:** make, model, year, registration number, vehicle type.
2. 📅 **Policy details:** policy number, insurer, start and end date, cover type, how you pay (one-time, monthly, quarterly, half-yearly, yearly) and the first payment date.
3. 📎 **Documents & review:** attach files, then check everything before submitting.

Small helpers along the way:
- 🤖 **Auto-fill:** upload your policy PDF (or a photo of it) and the site reads it and fills the form. You can review and change every value.
- 💰 **Live premium preview:** the premium comes from the server. It shows "Enter the vehicle year" until the year is typed.
- 🪪 A live "digital policy" card updates as you type.
- 📁 Files: JPG, PNG, WEBP or PDF, up to 5 MB each, 5 at a time.
- 🔁 **If the upload fails after the policy is created,** the button becomes "Reupload Documents" (and "Skip documents"), so you do not start over.
- ⛔ A policy number that already exists is refused. The first payment date must fall inside the cover period.

## 📄 Policy details page
- 🗂️ Four views: claims on this policy, structured document terms, protection and fine print, vehicle specs and premium.
- 🤖 **Run AI Policy Extraction:** reads your uploaded document and shows policy number, insurer, holder, cover period, IDV and deductible.
- ⚠️ Points out where the document disagrees with what you typed (for example a different date).

## 📘 Terms analysis
- 🔽 Pick a policy and see a summary (policy number, deductible and more).
- ✅ Tabs for **Included coverage**, **Claim Do's** and **Claim Don'ts**.
- ℹ️ The Do's and Don'ts are general good-practice tips written into the site (take photos, inform the insurer quickly, do not repair before inspection). They are not read from your document.

## 🧾 File a claim (5 steps)
1. 🛡️ **Select policy**
2. 📝 **Accident details:** date, place, and a description of what happened
3. 📸 **Damage photos**
4. 📎 **Documents** (FIR, licence, RC and similar)
5. ✅ **Review and submit**

Small helpers:
- ✍️ The description is checked by the server: too short, random keys, only numbers or repeated words are flagged. Registration numbers, dates and times in your text are fine.
- 📆 If the date in your text differs from the date you picked, you get a warning.
- 🔁 If photo or document upload fails, the button becomes "Reupload Files" (and "Skip uploads"). The claim is already filed, so you only retry the files.

## 📍 Claim tracking
- 🗒️ All your claims with number, vehicle, place, dates and the AI estimated repair cost (or "Not assessed yet").
- 🔍 Search and tabs: All, Filed, Under Review, Approved, Closed, Rejected.
- 🔄 A status dropdown on each claim.
- 🤖 "AI Assessment" and "View Details" buttons.

## 🔎 Claim details and AI assessment
Three cards at the top: **AI Eligibility Match Score**, **AI Est. Repair Cost**, **Policy & Claim Details**. Buttons: Run AI Assessment, Download Report (PDF), status dropdown.

**Assessment view**
- 🎯 **AI Eligibility Match Score (0 to 100):** how closely your evidence matches the policy requirements. It is **not** a chance of approval.
- 🧮 Four parts with fixed weights: Incident Description 40%, Damage Photos 30%, Policy & Claims Cap 20%, Premium Payments 10%.
- 🔽 Each part opens into checks. Every check shows a status (Verified, Passed, Warning, Failed, Requires Manual Review, Pending), a plain-words reason, what was found and what the policy says.
- 🛑 **Blocking failures:** for example, the accident date is before the policy started or after it ended. The result then cannot be "Eligible", and the score is capped (the original evidence score is still shown).
- 📅 **Policy validity box:** cover start, cover end and your accident date, shown as dd/mm/yyyy.
- 🚘 **Photos and detected damage:** what the AI saw, how sure it is for each part, and a label: *AI detected*, *Unclear* or *Human verified*. Photos are never treated as proof that the accident happened or of who was at fault.
- 📂 Missing documents and recommended next steps.
- 🎤 Surveyor Q&A prep: likely questions and how to answer honestly.
- 🔍 **AI cross-check:** the AI re-checks the description, accident date, policy period, vehicle identity, payments and cost estimate on its own. If it disagrees with the rules, you see a note and a person should look.

**Repair cost view**
- 💵 Three separate amounts: **A.** AI estimate, **B.** garage quotation (you can enter it), **C.** surveyor-approved cost (entered by an admin). None replaces another, and the differences are shown.
- 🧮 "How the payable amount is worked out": repair cost minus parts that are not covered, minus depreciation, minus deductibles, never above the IDV. It is always labelled a **preliminary estimate**.
- 🧾 How each AI estimate was made (material, range, reason).
- 💳 Record the actual settled amount once a claim is approved.

## 🤖 When the AI is busy or fails
- 📢 You see the real reason (for example "Gemini returned HTTP 503").
- ⏱️ Temporary errors are retried automatically a couple of times.
- 🧰 After **two failures in a row** you are offered **local analysis**. You must read the warning and tick "I understand". Local analysis uses fixed rules, is only about **80% accurate**, does not look at damage photos, and everything must be checked by you.

## 💳 Payments & Billing
- 📅 A calendar of due dates and a summary: total scheduled, paid, pending.
- 🧾 Instalments grouped by policy, with amount, due date, status and receipt number.
- 🟢 "Pay" buttons are a **demonstration**: they mark an instalment as paid on this device only. No money moves and the server is not told.
- 📤 Export the list as a CSV file.

## 🔔 Notifications
- 📨 Messages for policy created, claim filed, claim status change, payment received and payment reminders (due within 7 days, or overdue).
- ✔️ Mark one or all as read; filter by type.

## 🧑‍💼 Admin area (for the project owner or a tester)
- 📈 **Admin dashboard:** key numbers, plus:
  - 🔀 **Analysis mode:** choose *API (AI)* or *Local* for the whole site.
  - 🔋 **AI usage:** tokens used this month, budget, requests, failures, and the provider's live limit when it reports one.
  - 🗝️ **AI settings:** choose Gemini, OpenAI or Claude, pick a model, paste the key. The key is tested first, kept only in the server's memory and never shown again.
- 🗃️ **Manage claims:** review claims and their AI assessments and change a claim's status. On a claim's details page, an admin can also mark detected damage as human-verified and enter the surveyor-approved cost.
- 👥 **Manage users:** view accounts and suspend or reactivate them.
- 🕵️ **Audit logs:** who did what, when, from which IP, with filters and CSV export.
- 📊 **Analytics:** resolution rate, monthly claim counts, status mix, portfolio insights and AI call success rate.

## 📱 Around the pages
- 🧭 Sidebar (can be collapsed), a top bar with the notification bell, and breadcrumbs.
- 🖼️ Uploaded photos and documents are stored **encrypted** on the server.
- 🧩 If a page crashes you see a friendly error page instead of a blank screen.

---

## What the site does **not** do
- ❌ It does not approve, reject or pay claims.
- ❌ It does not talk to a real insurance company.
- ❌ Its payments are a demo.
- ❌ Its premium formula and repair estimates are learning-project approximations, not real prices.
- ❌ AI can be wrong. Always check the policy document and ask the insurer.

## Running it (locally)
1. Start PostgreSQL and create the database named in `application.yml`.
2. Backend, from `vehicle-insurance-backend`: `mvn spring-boot:run "-Dspring-boot.run.profiles=local"`.
3. Frontend, from `vehicle-insurance-frontend`: `npm install` then `npm run dev`.
4. Open `http://localhost:5173` and register an account.
5. For the AI features, an admin adds an API key in the admin dashboard. Without a key the site works but AI features show a clear "not configured" message (or you can use Local mode).
