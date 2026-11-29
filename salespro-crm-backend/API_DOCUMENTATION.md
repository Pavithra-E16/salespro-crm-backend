# SalesPro CRM – REST API Endpoints

**Base URL:** `http://localhost:8080` (no context path)

**Auth:** endpoints marked *Yes* need `Authorization: Bearer <token>` (get the token from `POST /api/auth/login`). *ADMIN* means only ADMIN users may call it; SALES users get 403.
Locally, `app.security.enabled=false` in `application.properties` switches this off: no token is needed and requests run as the first active ADMIN user. The `prod` profile always requires a token.

**Response wrapper:** every response except `204` is `{ "success": true, "message": "...", "data": <response> }`. Errors use the same shape with `success: false` and an `errors` list.
`Page<X>` means `{ content: [X...], page, size, totalElements, totalPages, first, last }`. List endpoints accept `page` (0-based), `size` and `sort=field,asc|desc`.

Request/response classes are in `src/main/java/com/salespro/crm/dto/request` and `dto/response`.

## Authentication – `AuthController`

| Method | URL | Request body | Response | Auth required |
|---|---|---|---|---|
| POST | `/api/auth/login` | `LoginRequest` `{ email, password }` | `200` `LoginResponse` `{ token, tokenType, expiresIn, user: UserResponse }` | No |
| GET | `/api/auth/me` | – | `200` `UserResponse` | Yes |

## Users – `UserController`

| Method | URL | Request body | Response | Auth required |
|---|---|---|---|---|
| POST | `/api/users` | `CreateUserRequest` `{ fullName, email, password, role, active }` | `201` `UserResponse` | Yes (ADMIN) |
| GET | `/api/users?search=&role=&active=&page=&size=&sort=` | – | `200` `Page<UserResponse>` | Yes (ADMIN) |
| GET | `/api/users/{id}` | – | `200` `UserResponse` | Yes (ADMIN) |
| PUT | `/api/users/{id}` | `UpdateUserRequest` `{ fullName, email, role, password? }` | `200` `UserResponse` | Yes (ADMIN) |
| PATCH | `/api/users/{id}/status` | `UpdateUserStatusRequest` `{ active }` | `200` `UserResponse` | Yes (ADMIN) |

## Leads – `LeadController`

| Method | URL | Request body | Response | Auth required |
|---|---|---|---|---|
| POST | `/api/leads` | `CreateLeadRequest` `{ firstName, lastName, email, phone, company, source, notes, status, assignedToId }` | `201` `LeadResponse` | Yes |
| GET | `/api/leads?search=&status=&source=&assignedToId=&page=&size=&sort=` | – | `200` `Page<LeadResponse>` | Yes |
| GET | `/api/leads/{id}` | – | `200` `LeadResponse` | Yes |
| PUT | `/api/leads/{id}` | `UpdateLeadRequest` `{ firstName, lastName, email, phone, company, source, notes, assignedToId }` | `200` `LeadResponse` | Yes |
| PATCH | `/api/leads/{id}/status` | `UpdateLeadStatusRequest` `{ status }` | `200` `LeadResponse` | Yes |
| POST | `/api/leads/{id}/convert` | `ConvertLeadRequest` (optional) `{ address, city, state, country }` | `201` `CustomerResponse` | Yes |
| DELETE | `/api/leads/{id}` | – | `204` No Content | Yes (ADMIN) |

## Customers – `CustomerController`

| Method | URL | Request body | Response | Auth required |
|---|---|---|---|---|
| POST | `/api/customers` | `CreateCustomerRequest` `{ firstName, lastName, email, phone, company, address, city, state, country }` | `201` `CustomerResponse` | Yes |
| GET | `/api/customers?search=&city=&state=&country=&convertedOnly=&page=&size=&sort=` | – | `200` `Page<CustomerResponse>` | Yes |
| GET | `/api/customers/{id}` | – | `200` `CustomerResponse` | Yes |
| PUT | `/api/customers/{id}` | `UpdateCustomerRequest` (same fields as create) | `200` `CustomerResponse` | Yes |
| DELETE | `/api/customers/{id}` | – | `204` No Content | Yes (ADMIN) |
| GET | `/api/customers/{id}/opportunities?page=&size=&sort=` | – | `200` `Page<OpportunityResponse>` | Yes |
| GET | `/api/customers/{id}/activities?page=&size=&sort=` | – | `200` `Page<ActivityResponse>` | Yes |

## Opportunities – `OpportunityController`

| Method | URL | Request body | Response | Auth required |
|---|---|---|---|---|
| POST | `/api/opportunities` | `CreateOpportunityRequest` `{ title, description, customerId, amount, expectedCloseDate, stage, assignedToId }` | `201` `OpportunityResponse` | Yes |
| GET | `/api/opportunities?search=&stage=&customerId=&assignedToId=&closeFrom=&closeTo=&openOnly=&page=&size=&sort=` | – | `200` `Page<OpportunityResponse>` | Yes |
| GET | `/api/opportunities/{id}` | – | `200` `OpportunityResponse` | Yes |
| PUT | `/api/opportunities/{id}` | `UpdateOpportunityRequest` `{ title, description, customerId, amount, expectedCloseDate, assignedToId }` | `200` `OpportunityResponse` | Yes |
| PATCH | `/api/opportunities/{id}/stage` | `UpdateOpportunityStageRequest` `{ stage }` | `200` `OpportunityResponse` | Yes |
| DELETE | `/api/opportunities/{id}` | – | `204` No Content | Yes (ADMIN) |

## Activities – `ActivityController`

| Method | URL | Request body | Response | Auth required |
|---|---|---|---|---|
| POST | `/api/activities` | `CreateActivityRequest` `{ title, description, type, dueDate, leadId, customerId, assignedToId }` | `201` `ActivityResponse` | Yes |
| GET | `/api/activities?search=&type=&status=&assignedToId=&leadId=&customerId=&dueFrom=&dueTo=&overdue=&page=&size=&sort=` | – | `200` `Page<ActivityResponse>` | Yes |
| GET | `/api/activities/upcoming?withinDays=&page=&size=` | – | `200` `Page<ActivityResponse>` | Yes |
| GET | `/api/activities/overdue?page=&size=` | – | `200` `Page<ActivityResponse>` | Yes |
| GET | `/api/activities/{id}` | – | `200` `ActivityResponse` | Yes |
| PUT | `/api/activities/{id}` | `UpdateActivityRequest` (same fields as create) | `200` `ActivityResponse` | Yes |
| PATCH | `/api/activities/{id}/complete` | – | `200` `ActivityResponse` | Yes |
| PATCH | `/api/activities/{id}/status` | `UpdateActivityStatusRequest` `{ status }` | `200` `ActivityResponse` | Yes |
| DELETE | `/api/activities/{id}` | – | `204` No Content | Yes (ADMIN) |

## Dashboard – `DashboardController`

| Method | URL | Request body | Response | Auth required |
|---|---|---|---|---|
| GET | `/api/dashboard/summary?recentLimit=5` | – | `200` `DashboardSummaryResponse` | Yes |
| GET | `/api/dashboard/sales-performance?months=12` | – | `200` `SalesPerformanceResponse` | Yes |
| GET | `/api/dashboard/leads-by-status` | – | `200` `List<LeadStatusCountResponse>` | Yes |
| GET | `/api/dashboard/opportunities-by-stage` | – | `200` `List<StageSummaryResponse>` | Yes |
| GET | `/api/dashboard/recent-activities?limit=10` | – | `200` `List<ActivityResponse>` | Yes |

## Response objects

| Class | Fields |
|---|---|
| `UserResponse` | id, fullName, email, role, active, createdAt, updatedAt |
| `LeadResponse` | id, firstName, lastName, company, email, phone, source, status, notes, assignedTo (UserSummary), convertedCustomer (CustomerSummary), createdAt, updatedAt |
| `CustomerResponse` | id, firstName, lastName, company, email, phone, address, city, state, country, convertedFromLeadId, createdAt, updatedAt |
| `OpportunityResponse` | id, title, description, amount, stage, expectedCloseDate, closedAt, customer (CustomerSummary), assignedTo (UserSummary), createdAt, updatedAt |
| `ActivityResponse` | id, title, description, type, status, dueDate, completedAt, overdue, lead (LeadSummary), customer (CustomerSummary), assignedTo (UserSummary), createdAt, updatedAt |
| `DashboardSummaryResponse` | totalLeads, totalCustomers, totalOpportunities, openOpportunities, wonOpportunities, lostOpportunities, wonRevenue, openPipelineValue, pendingFollowUps, overdueFollowUps, recentLeads, recentActivities |
| `SalesPerformanceResponse` | months, totalWonDeals, totalRevenue, points [{ year, month, label, wonDeals, revenue }] |
| `LeadStatusCountResponse` | status, count |
| `StageSummaryResponse` | stage, count, totalAmount |
| `UserSummaryResponse` | id, fullName, email, role |
| `CustomerSummaryResponse` | id, firstName, lastName, company, email |
| `LeadSummaryResponse` | id, firstName, lastName, company, status |

## Enum values

| Enum | Values |
|---|---|
| `role` | ADMIN, SALES |
| Lead `status` | NEW, CONTACTED, QUALIFIED, LOST, CONVERTED |
| Opportunity `stage` | PROSPECTING, PROPOSAL, NEGOTIATION, WON, LOST |
| Activity `type` | CALL, MEETING, EMAIL, TASK |
| Activity `status` | PENDING, COMPLETED, CANCELLED |

Dates: `LocalDate` = `"2026-12-31"`, `LocalDateTime` = `"2026-12-02T15:00:00"`.
