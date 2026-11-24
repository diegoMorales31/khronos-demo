# Khronos API

The REST API behind **Khronos**, for small venues such as bars, restaurants or event halls. It keeps the venue's staff schedule, the hours actually worked and what they cost, the day-to-day money and the stock, and checks every business rule before anything is saved.

The [web app](../khronos-demo-front) is its client.

**Live:** https://unfurling-moonrise-5750.fly.dev (Swagger UI at `/swagger-ui.html`)

## What it does

- **Scheduling**: venues split into zones, shifts for each worker, and events with the people assigned to them. It refuses mistakes before they are saved, such as overlapping shifts or assigning someone to an event their shift doesn't cover.
- **Time tracking**: workers clock in and out; owners add, correct or void entries, always with a reason that is kept in the entry's history. Night shifts count towards the day they started, in the venue's time zone.
- **Hours and cost**: reports of planned against worked hours, lateness, missed shifts and staff cost per person, from each worker's hourly rates, with CSV exports.
- **Cash and expenses**: the daily cash closing (takings by payment method, cash counted against cash expected), expenses, and a summary of sales, costs and estimated margin compared with the period before.
- **Inventory**: suppliers, products, a stock ledger that is only ever added to, physical counts, and orders to suppliers that are received into stock.
- **Notifications**: workers are told when their schedule changes, in an in-app list and as push notifications.
- **Accounts and access**: three roles, three plans, and sign-in with short-lived tokens that are renewed without asking for the password again.

## Roles and plans

| Role | What they do |
|---|---|
| `PLATFORM_ADMIN` | Creates owners and their venues, and sets each owner's plan |
| `OWNER` | Runs their own venues: zones, team, shifts, events, hours, rates and, with the plan, cash and inventory |
| `WORKER` | Sees their own schedule and hours, and clocks in and out. Never sees rates, costs, cash or inventory |

| Plan | Active workers | Includes |
|---|---|---|
| Khronos | up to 50 | Scheduling, team, time tracking and hours reports |
| Khronos Plus | up to 100 | Also cash closings, expenses and the business summary |
| Khronos Ultra | no limit | Also inventory |

## Tech stack

| | |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4 (Web MVC, Data JPA, Validation, Security, Actuator) |
| Database | PostgreSQL (Supabase in production), schema managed with Flyway |
| Auth | JWT access tokens and refresh tokens, stateless |
| Docs | springdoc OpenAPI / Swagger UI |
| Push | Web Push with VAPID |
| Build | Maven (wrapper included), Docker |
| Hosting | Fly.io |
| CI | GitHub Actions: the tests run against PostgreSQL on every push |


## Project structure

```
src/main/java/com/moga/khronosdemo
├── config/        settings and startup (first admin, OpenAPI, async, clock)
├── controllers/   REST endpoints and who may call them
├── dtos/          request and response bodies, with validation
├── entities/      JPA entities
├── exceptions/    domain errors and the global error handler
├── notifications/ in-app and push notifications
├── mappers/       entity ↔ DTO conversions
├── repositories/  Spring Data JPA repositories
├── security/      JWT, sign-in limits, access and plan checks
├── services/      business rules
└── validation/    custom constraints

src/main/resources/db/migration   Flyway migrations
```