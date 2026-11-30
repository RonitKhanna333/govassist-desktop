# GovAssist Desktop

A Java desktop version of GovAssist: check which government schemes a person
qualifies for, with the exact official rule quoted for every answer.

**Stack:** Java 17+, JavaFX 21 (incl. JavaFX Charts), MySQL, JDBC, Maven.
Architecture: MVC + DAO + Service layer. No Spring, no web technologies.

## What it does

| Tab | What you can do |
|---|---|
| **Schemes** | Browse 9 schemes: who qualifies, and every official clause with its verbatim quote, page and source link. |
| **Check eligibility** | Answer Yes / No / Don't know to the questions. Each scheme gets a verdict (Eligible, Not eligible, Needs more answers) with the clauses behind it, plus a pie chart of verdicts and a stacked bar chart of rules met, not met and unanswered. Pick a saved person to load and save their answers. |
| **Family** | Add household heads and family members (stored in MySQL); deleting a head removes their family and answers. |

"Don't know" is never treated as "no": an unanswered question keeps the
verdict at *Needs more answers* unless another rule already rules the person out.

## Run it

1. Install a JDK (17 or newer) and Maven, and start MySQL.
2. Set the connection (defaults: `localhost:3306`, user `root`, empty password;
   the `govassist` database and its two tables are created on first start):

   ```powershell
   $env:GOVASSIST_DB_URL = "jdbc:mysql://localhost:3306/govassist?createDatabaseIfNotExist=true&characterEncoding=UTF-8"
   $env:GOVASSIST_DB_USER = "root"
   $env:GOVASSIST_DB_PASSWORD = "your-password"
   ```

3. Start the app:

   ```powershell
   mvn javafx:run
   ```

In IntelliJ IDEA or VS Code, open the folder as a Maven project and run
`in.govassist.Launcher` (set the three environment variables in the run
configuration). `sql/` is not needed: the schema is `src/main/resources/schema.sql`.

## Layout

```
in.govassist
  model/       records: Scheme, Clause, Condition, AttributeSpec, EvalResult, Profile ...
  engine/      Expr (rule language, three-valued logic), RuleEngine
  dao/         SchemeDao <- JsonSchemeDao (bundled rules); ProfileDao <- JdbcProfileDao (MySQL)
  service/     EligibilityService, ProfileService (validation)
  controller/  one controller per screen + MainController
  view/        JavaFX screens (built in code, no FXML)
```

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
- `ParityTest`: the Java engine must match the Python engine on all 720 cases (verdict, unanswered questions, cited and failed clauses).
- `ProfileServiceTest`: validation, transactions, family rules and cascading delete, using **H2 in MySQL mode** so no server is needed.
- `UiSnapshotTest`: optional, renders each screen to PNG (`mvn test -Dtest=UiSnapshotTest -Dui.snapshot=target/ui`).

## Limits

- The rules are quoted from official documents but a person has not reviewed all of them yet; the footer says so. Where the source document states no rule, none is included (for example PM-KISAN's pensioner and NRI exclusions).
- English only. Not included from the web version: phone calls, Hindi chat and the AI question box.
- Database calls run on the UI thread, which is fine for a local MySQL but would freeze the window on a slow remote one.
- Tested against H2 in MySQL mode; I have not run the app against a real MySQL server.
