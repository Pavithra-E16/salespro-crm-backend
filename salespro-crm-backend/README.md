# SalesPro CRM — Backend

Spring Boot 3.5.16 REST API on MySQL 8. 41 endpoints under `/api`, JWT auth,
two roles (ADMIN, SALES) with row-level security.

Full API reference and React integration guide:
<https://claude.ai/artifact/Sc6usik7ghLe5hCP8JYJy4>

---

## Running it

### Prerequisites

- JDK 21 (currently builds and runs on JDK 26 targeting 21)
- MySQL 8 with a `salespro_crm` database
- Maven (the wrapper `mvnw` is included)

### Required environment variables

The app will not start without these. No secret has a default — that is deliberate.

| Variable | Purpose |
| --- | --- |
| `MYSQL_PASSWORD` | Database password for the `root` user |
| `JWT_SECRET` | Base64 signing key, 256 bits minimum (512 selects HS512) |

Generate a signing key:

```powershell
[Convert]::ToBase64String((1..64 | ForEach-Object { Get-Random -Max 256 }))
```

Set them for your shell:

```powershell
[Environment]::SetEnvironmentVariable("MYSQL_PASSWORD", "<password>", "User")
[Environment]::SetEnvironmentVariable("JWT_SECRET", "<base64 key>", "User")
```

In IntelliJ, set them under **Run → Edit Configurations → Environment variables**
(a user-level variable only reaches apps started *after* it was set, so restart
the IDE if you used the commands above).

### Start

```powershell
.\mvnw spring-boot:run
```

Expect, on a database already at the current schema version:

```
Schema `salespro_crm` is up to date. No migration necessary.
Tomcat started on port 8080 (http)
Started SalesproCrmBackendApplication
```

A missing `JWT_SECRET` fails fast at startup naming the variable, rather than at
the first login attempt.

---

## Project layout

```
src/main/java/com/salespro/crm/
├── config/        security, JWT properties, CORS, request tracing, payload limit
├── controller/    7 controllers, 41 endpoints
├── dto/
│   ├── request/   inbound bodies, with Bean Validation
│   └── response/  outbound DTOs — entities are never returned directly
├── entity/        User, Lead, Customer, Opportunity, Activity
├── enums/         Role, LeadStatus, OpportunityStage, ActivityType, ActivityStatus
├── exception/     typed exceptions + GlobalExceptionHandler
├── repository/    Spring Data JPA, with @EntityGraph to avoid N+1
├── security/      JWT provider, filter, user details, login throttle
└── service/       interfaces + impl/ — all business rules live here
src/main/resources/db/migration/   Flyway V1–V4
postman/                           importable collection + environment
```

Architecture is Controller → Service → Repository. Controllers only translate
HTTP; every rule and transaction boundary is in the service layer.

---

## Database migrations

Flyway owns the schema and was **baselined** onto the pre-existing database, so
the original five tables were adopted rather than recreated.

| Version | What it does |
| --- | --- |
| V1 | Baseline. Skipped on this database; builds a fresh one from scratch |
| V2 | Missing spec columns, unique customer email, `amount > 0` check, filter indexes |
| V3 | Microsecond timestamp precision, so values survive a round trip unchanged |
| V4 | `opportunities.closed_at` for monthly revenue reporting, with backfill |

Never edit an applied migration — Flyway validates checksums. Add `V5__*.sql`.

---

## Testing

Import both files from `postman/` into Postman, select the
**SalesPro CRM - Local** environment, then run **Auth → Login as ADMIN**. Its
test script stores the JWT, so every other request authenticates itself.

Note the Auth folder ends with **Login as SALES (switches role)** — whichever
login ran last decides the role for everything after it.

Seeded accounts:

| Email | Password | Role |
| --- | --- | --- |
| `admin@salespro.com` | `Admin@12345` | ADMIN |
| `ravi.kumar@salespro.com` | `Sales@12345` | SALES |

**Change both before this is reachable from anywhere but your own machine.**

There is no JUnit suite yet — verification was done with external HTTP scripts
against a live instance. Adding `@SpringBootTest` and `@DataJpaTest` coverage is
the main outstanding task before a real deployment.

---

## Production

```
SPRING_PROFILES_ACTIVE=prod
APP_CORS_ALLOWED_ORIGINS=https://your-frontend.example.com
```

`application-prod.properties` turns off SQL logging (it writes parameter values,
including personal data, to the log), pins error responses to reveal nothing,
disables Flyway clean, and requires the CORS origins variable — there is no safe
default for CORS in production.

Serve over HTTPS: the HSTS header is configured but only takes effect over TLS.

---

## Known limitations

See the **Known limitations** section of the API guide linked above. The short
version: no refresh token (24h sessions), no token revocation list (though
deactivating a user *does* invalidate their token immediately), the login
throttle is in-memory so it needs Redis behind more than one instance, and the
1 MB body cap relies on `Content-Length`.
