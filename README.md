# GovAssist Desktop

A Java desktop version of GovAssist: check which government schemes a person
qualifies for, with the exact official rule quoted for every answer, and ask
questions about any scheme.

**Stack:** Java 17+, JavaFX 21 (incl. JavaFX Charts), PostgreSQL on Supabase
via JDBC (HikariCP pool), Groq API for the chat, Maven. Architecture: MVC +
DAO + Service layer. No Spring, no web technologies.

## What it does

| Page | What you can do |
|---|---|
| **Sign in / Create account** | Email and password. Each account sees only its own people and answers. |
| **Dashboard** | Headline numbers, verdicts for the current person (pie chart), rules met per scheme (stacked bars), official rules per scheme (bars), the schemes they qualify for, and the household. |
| **Schemes** | Search and browse 9 schemes: the questions that decide each one, and every official clause with its verbatim quote, page and source link. |
| **Check eligibility** | Answer Yes / No / Don't know. Results appear as a board (Eligible, Needs answers, Not eligible) with a card per scheme; click a card for the exact rules behind it. Save answers per person. |
| **Ask** | A chatbot over all 9 schemes. It answers only from the official clauses and shows the rules it used; if they do not cover the question it says so instead of guessing. |
| **Phone call** | GovAssist calls the current person (English or Hindi) and asks the questions they haven't answered yet. After the call, the transcript is fetched, each answer is matched to its question and read without AI (Hindi number words included), and clear answers are saved. "Don't know" is not saved. |
| **Family** | Add household heads and family members; double-click someone to make them the current person. |

"Don't know" is never treated as "no": an unanswered question keeps the
verdict at *Needs more answers* unless another rule already rules the person out.
The chatbot never decides eligibility; the rule engine does.

## Run it

1. Install a JDK (17 or newer) and Maven.
2. **Database.** With nothing set, the app uses a local database file in
   `~/.govassist` (no setup; data stays on this computer). To use
   **Supabase Postgres** instead, in the Supabase dashboard open
   *Connect*, choose the **Session pooler** connection, and build a JDBC URL
   from it (the direct connection needs IPv6, which many networks lack):

   ```powershell
   $env:GOVASSIST_DB_URL = "jdbc:postgresql://aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require&prepareThreshold=0"
   $env:GOVASSIST_DB_USER = "postgres.<project-ref>"
   $env:GOVASSIST_DB_PASSWORD = "<your database password>"
   ```

   On first start the app creates a `govassist_desktop` schema with its own
   tables (`app_user`, `profile`, `profile_answer`). It never touches the web
   app's tables, and the schema is not exposed through Supabase's REST API.
   `prepareThreshold=0` lets the same URL work with the transaction pooler
   (port 6543) too. Free Supabase projects pause after a week without use;
   restore the project from the dashboard if the app cannot connect.

3. **Chat (optional).** Set your Groq key; without it the Ask page explains
   how to turn the chat on. `GROQ_MODEL` is optional (default `openai/gpt-oss-120b`).

   ```powershell
   $env:GROQ_API_KEY = "<your Groq key>"
   ```

4. **Phone calls.** By default the app uses the calling backend of the deployed
   GovAssist web API (`https://govassist-api-ronit-khannas-projects.vercel.app`,
   override with `GOVASSIST_API_URL`). On the Phone call page, enter the phone
   number and password of your GovAssist **website** account: the app signs in
   (`POST /auth/login`), requests the call (`POST /account/callback`) and reads
   the result from `GET /account/dashboard`. The website holds the Bland key,
   writes the script, answers scheme questions mid-call, reads the verdict out
   and parses the answers; the desktop app validates those answers and saves
   them for the current person. The website calls the number on that account.

   To call Bland directly instead (no website), set `BLAND_API_KEY`;
   `BLAND_VOICE` and `BLAND_MAX_MINUTES` (default 4) are optional. In that mode
   the agent cannot read the verdict out, because a desktop app has no public
   address for Bland to call back. Either way the page checks a call in
   progress every 20 seconds.

5. Start the app:

   ```powershell
   mvn javafx:run
   ```

In IntelliJ IDEA or VS Code, open the folder as a Maven project and run
`in.govassist.Launcher` with the same environment variables in the run configuration.

Keys and passwords only ever come from environment variables; none are stored in the repo.

## Layout

```
in.govassist
  model/       records: Scheme, Clause, Condition, AttributeSpec, EvalResult, Profile, User, ChatReply
  engine/      Expr (rule language, three-valued logic), RuleEngine
  dao/         SchemeDao <- JsonSchemeDao (bundled rules)
               ProfileDao <- JdbcProfileDao, UserDao <- JdbcUserDao (Postgres)
               LlmClient <- GroqLlmClient (Groq chat API over java.net.http)
  service/     EligibilityService, ProfileService (validation, per-account scope),
               AuthService (PBKDF2 passwords), ChatService (grounded answers)
  controller/  one controller per page, MainController (shell), AuthController
  view/        JavaFX pages built in code (no FXML), styled by app.css
```

## Security notes

- Passwords: salted PBKDF2-HMAC-SHA256, 210,000 iterations; a wrong email and a wrong password give the same message and take the same time.
- Every profile query is filtered by the signed-in account's id, and answers are only read or written after an ownership check.
- The app connects to the database directly, so anyone holding the database credentials can read every account's data. That is fine for one person or a class project, not for distributing the app to the public: that would need a server in front of the database.

## Where the rules come from

`src/main/resources/schemes/*` and `attributes.json` are the build output of
the GovAssist corpus repo (rules, verbatim clauses, plain-language questions).
They are copied, not re-derived: `python tools/sync_data.py <path-to-govassist>`.
The same script writes `src/test/resources/parity.json`, the verdicts the
original Python engine gives for 720 generated profiles.

## Tests

```powershell
mvn test
```

- `ExprTest`: the rule language, including unknown-vs-false and rejection of anything but `profile.<attr>` and literals.
- `ParityTest`: the Java engine must match the Python engine on all 720 cases.
- `ProfileServiceTest`: validation, transactions, family rules, cascading delete and account isolation.
- `AuthServiceTest`: sign-up, sign-in, salted hashes, identical errors for wrong email and wrong password.
- `SpokenAnswerTest`: the Java port of the web app's answer parser (Hindi number words, hedges, questions).
- `CallServiceTest`: phone numbers, the call script, one call at a time, and a real Hindi call transcript turned into saved answers (with a fake Bland client: no call is placed).
- `ChatServiceTest`: uncited or invented-clause answers become "not found". `-Dchat.live=true` adds one real Groq call.
- `UiSnapshotTest`: optional, renders every page to PNG (`mvn test -Dtest=UiSnapshotTest -Dui.snapshot=target/ui`).

Database tests run on H2 in PostgreSQL mode, so no server is needed.

## Limits

- The rules are quoted from official documents but a person has not reviewed all of them yet; the sidebar says so. Where the source states no rule, none is included.
- The app's screens are English only; phone calls can be in Hindi.
- Phone calls have not been placed from the desktop app yet: they are tested with a recorded transcript and a fake client.
- Database calls other than sign-in run on the UI thread; on a slow connection the window can pause briefly.
- Not yet run against a live Supabase database: the SQL is tested on H2 in PostgreSQL mode.
