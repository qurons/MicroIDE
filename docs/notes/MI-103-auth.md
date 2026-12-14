# MI-103 — Authentication & authorization (PoC + OIDC seam)

**Sana:** 2026-12-14 · **Status:** PARTIAL · ADR-0007 / TAD §11, ochiq masala #6

## Tanlov

- **PoC issuer: o'z HS256 JWT** (`TokenService`) — tashqi IdP talab qilmaydi, to'liq testlanadigi, offline ishlaydi.
- **Production: managed OIDC provider** (Auth0/Cognito/Keycloak/Spring Authorization Server) — `TokenService`
  verification JWKS/issuer discovery bilan almashtiriladi; `AuthPrincipal`/`TokenPair`/`AccessControl`
  kontrakti o'zgarmaydi (seam). Issuer + JWKS config orqali.
- Global `spring-boot-starter-security` **qo'shilmadi** — mavjud `@SpringBootTest`lar (unauthenticated web)
  buzilmasligi uchun; `AuthFilter` + `AccessControl` in-process, standalone MockMvc bilan testlangan.

## Nima ishlaydi (testlangan)

- Access/refresh token lifecycle: issue → verify → **refresh rotation** (eski refresh single-use) → **revoke**.
- Ownership: `AccessControl.requireOwner(principal, ownerId)` — begona user → `ForbiddenException`; ADMIN bypass.
- Endpoint protection: `AuthFilter` Bearer → principal; `/api/v1/auth/me` tokensiz → 401, valid → 200.
- Role model: USER / ADMIN.

## Qabul mezonlari

- "Unauthorized request rad etiladi" → 401 (filter + advice). ✅
- "User boshqa user project'ini o'qiy olmaydi" → `requireOwner` → 403. ✅ (testlangan; real project endpoint MI-140)
- "Refresh token revoke/rotation testlangan" → TokenServiceTest + AuthApiTest. ✅

## Qolgan (integration)

- Haqiqiy OIDC: authorization-code flow, JWKS validation, `sub` → user mapping, scopes.
- `BuildController`/`ProjectController`'ni `X-Microide-User` header'dan `AuthPrincipal`'ga (SecurityContext)
  o'tkazish; `SecurityFilterChain`ga `AuthFilter`ni ulash.
- Rate limiting / lockout, token binding, audit logging (MI-151).

## Konfiguratsiya

`microide.auth.jwt-secret` (env `MICROIDE_JWT_SECRET`, dev placeholder — prod secrets manager),
`access-ttl-seconds` (5 daq), `refresh-ttl-seconds` (14 kun).
