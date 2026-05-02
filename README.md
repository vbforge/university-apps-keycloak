# SSO with Keycloak — Spring Boot Demo

This module demonstrates **Single Sign-On (SSO)** using [Keycloak](https://www.keycloak.org/) as the Identity Provider (IdP)
and two separate Spring Boot applications as protected clients.

---

### SCREENSHOTS

![](pictures/login-professor.png)
![](pictures/login-student.png)
![](pictures/professor1.png)
![](pictures/professor2.png)
![](pictures/professor3.png)
![](pictures/professor4.png)
![](pictures/professor5.png)
![](pictures/professor6.png)
![](pictures/professor7.png)
![](pictures/professor8.png)
![](pictures/registration-form.png)

---

## What is SSO and why does it matter?

**Single Sign-On** means a user logs in once and gains access to multiple independent applications — without
being asked to log in again for each one.

You experience SSO every day: logging into Google once lets you use Gmail, Drive, and YouTube without re-entering
your password. That is SSO in action.

In this demo:
- **Professor App** (port `8082`) — accessible only to users with the `PROFESSOR` role
- **Student App** (port `8081`) — home page accessible to both roles; `Manage Students` restricted to `PROFESSOR`
- **Keycloak** (port `8080`) — the central Identity Provider that holds user accounts and roles

Once a user logs in through Keycloak on one app, visiting the second app requires no second login.
Logging out from either app terminates the Keycloak session for both.

---

## How it works — the full flow

```
Browser → Spring App → Keycloak → Spring App → Protected Page
```

Here is what happens step by step when you open `/home` on the Professor App for the first time:

1. **Browser hits `/home`** — Spring Security sees the request is unauthenticated
2. **Redirect to Keycloak** — Spring sends the browser to Keycloak's login page at
   `http://localhost:8080/realms/university-realm/protocol/openid-connect/auth`
3. **User logs in on Keycloak** — Keycloak validates the credentials against its own user store
4. **Authorization code returned** — Keycloak redirects the browser back to
   `http://localhost:8082/login/oauth2/code/keycloak` with a short-lived code
5. **Token exchange** — Spring Boot (behind the scenes, server-to-server) sends that code to Keycloak
   and receives an **ID Token** (who you are) and an **Access Token** (what you can do)
6. **Roles extracted** — the `oidcUserService()` bean reads `realm_access.roles` from the token
   and registers them as Spring Security `GrantedAuthority` objects
7. **Session established** — Spring Security stores the authenticated user in the HTTP session
8. **User reaches `/home`** — `@PreAuthorize("hasAuthority('PROFESSOR')")` passes ✅

When the same user then opens the Student App:

1. **Browser hits `/home` on port 8081** — unauthenticated, redirected to Keycloak
2. **Keycloak checks its own session** — the user is already logged in (SSO session cookie exists)
3. **Keycloak skips the login form** and immediately issues tokens for the Student App client
4. **User lands on `/home`** without ever seeing a login page again ✅

---

## Why OAuth2 / OIDC and not form login?

The original codebase had `UserDetailsServiceImpl`, `UserService`, and `User`/`Roles` entities — a classic
Spring form-login setup where your app manages passwords in its own database.

That approach has problems at scale:
- Every app needs its own user table and password logic
- Users must maintain separate credentials per app
- No central place to revoke access or enforce MFA

**OAuth2 with OIDC** (OpenID Connect) solves this by delegating authentication entirely to Keycloak:
- Your apps store **no passwords**
- Keycloak issues a signed JWT containing the user's identity and roles
- All apps in the same realm share one login session → SSO

The `UserDetailsServiceImpl`, `UserService`, and database entities were deleted in this refactor because
they are simply not needed. Keycloak is the source of truth for identity.

---

## Key concept: the `oidcUserService()` bean

```java
@Bean
public OAuth2UserService<OidcUserRequest, OidcUser> oidcUserService() {
    OidcUserService delegate = new OidcUserService();
    return (userRequest) -> {
        OidcUser oidcUser = delegate.loadUser(userRequest);

        Map<String, Object> realmAccess = oidcUser.getClaimAsMap("realm_access");
        List<String> roles = (List<String>) realmAccess.getOrDefault("roles", List.of());

        Collection<GrantedAuthority> authorities = roles.stream()
            .map(SimpleGrantedAuthority::new)
            .collect(Collectors.toList());

        return new DefaultOidcUser(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo());
    };
}
```

Without this bean, `@PreAuthorize("hasAuthority('PROFESSOR')")` would always fail — Spring Security
would have no knowledge of your Keycloak roles. This bean is the bridge:

- Keycloak puts roles in the token under `realm_access.roles`
- This bean reads them and wraps each one as a `SimpleGrantedAuthority`
- Spring Security can then evaluate `hasAuthority(...)` checks normally

---

## Project structure

```
university-apps/
├── professor-app/                     # Port 8082
│   ├── src/main/java/com/vbforge/professor/
│   │   ├── ProfessorApplication.java
│   │   ├── controller/
│   │   │   └── ProfessorController.java
│   │   └── security/
│   │       └── SecurityConfig.java    # OAuth2 config + oidcUserService
│   └── src/main/resources/
│       ├── application.yml
│       └── templates/                 # Thymeleaf
│           ├── home.html
│           ├── manage-students.html
│           └── access-denied.html
│
├── student-app/                       # Port 8081
│   ├── src/main/java/com/vbforge/student/
│   │   ├── StudentApplication.java
│   │   ├── controller/
│   │   │   └── StudentController.java
│   │   └── security/
│   │       └── SecurityConfig.java
│   └── src/main/resources/
│       ├── application.yml
│       └── templates/
│           ├── home.html
│           ├── manage-students.html
│           └── access-denied.html
│
└── auth-service/                      # Port 8083
    ├── src/main/java/com/vbforge/auth/
    │   ├── AuthServiceApplication.java
    │   ├── config/
    │   │   ├── KeycloakAdminConfig.java   # Keycloak admin client bean
    │   │   └── SecurityConfig.java        # Permits all — internal service
    │   ├── controller/
    │   │   └── AuthController.java        # GET /register, POST /api/auth/register
    │   ├── dto/
    │   │   ├── RegisterRequest.java
    │   │   └── RegisterResponse.java
    │   ├── exception/
    │   │   ├── RegistrationException.java
    │   │   └── GlobalExceptionHandler.java
    │   ├── service/
    │   │   └── AuthService.java
    │   └── service/impl/
    │       └── AuthServiceImpl.java       # Core registration logic
    └── src/main/resources/
        ├── application.yml
        └── templates/
            └── register.html              # Registration UI page
```

---

## Endpoints

### Professor App (`http://localhost:8082`)

| Method | Path | Role required | Description |
|--------|------|--------------|-------------|
| GET | `/` | any authenticated | Redirects to `/home` |
| GET | `/home` | `PROFESSOR` | Professor dashboard |
| GET | `/manage-students` | `PROFESSOR` | Student management page |
| GET | `/access-denied` | public | Access denied page |
| GET | `/logout` | any authenticated | Logs out locally and ends Keycloak session |

### Student App (`http://localhost:8081`)

| Method | Path | Role required | Description |
|--------|------|--------------|-------------|
| GET | `/` | any authenticated | Redirects to `/home` |
| GET | `/home` | `STUDENT` or `PROFESSOR` | Student dashboard |
| GET | `/manage-students` | `PROFESSOR` only | Student management (role-restricted) |
| GET | `/access-denied` | public | Access denied page |
| GET | `/logout` | any authenticated | Logs out locally and ends Keycloak session |

### Auth Service (`http://localhost:8083`)

| Method | Path | Role required | Description |
|--------|------|--------------|-------------|
| GET | `/register` | public | Registration UI page |
| POST | `/api/auth/register` | public | JSON registration endpoint |

---

## Keycloak setup checklist

Before running the apps, verify the following in your Keycloak admin (`http://localhost:8080`):

**Realm**
- [x] `university-realm` exists

**Clients**
- [x] `professor-app` client created
  - Valid redirect URI: `http://localhost:8082/login/oauth2/code/keycloak`
  - Valid post logout redirect URI: `http://localhost:8082`
  - Web origin: `http://localhost:8082`
- [x] `student-app` client created
  - Valid redirect URI: `http://localhost:8081/login/oauth2/code/keycloak`
  - Valid post logout redirect URI: `http://localhost:8081`
  - Web origin: `http://localhost:8081`

**Realm roles**
- [x] `PROFESSOR` role created at realm level
- [x] `STUDENT` role created at realm level

**Users**
- [x] Professor user → Role mappings → Realm roles → `PROFESSOR` assigned
- [x] Student user → Role mappings → Realm roles → `STUDENT` assigned

**Token mapper (critical)**
- [x] For each client: Client scopes → `<client>-dedicated` → Add mapper → Realm Roles
  - Token Claim Name: `realm_access.roles`
  - Add to ID token: ON
  - Add to access token: ON
  - Add to userinfo: ON

> Without the Realm Roles mapper, `realm_access` will be `null` in the token and the app will throw
> a `NullPointerException` during login.

---

## How to run

```bash
# Terminal 1 — Keycloak (already running)
# http://localhost:8080

# Terminal 2 — Professor App
cd professor-app
./mvnw spring-boot:run

# Terminal 3 — Student App
cd student-app
./mvnw spring-boot:run

# Terminal 4 — Auth Service (registration)
cd auth-service
./mvnw spring-boot:run
```

Registration UI: **`http://localhost:8083/register`**

---

## Testing SSO — step by step

### Test 1 — Basic login and role enforcement (Professor App)

1. Open `http://localhost:8082/home` in a browser
2. **Expect:** Redirect to Keycloak login page
3. Log in as your professor user
4. **Expect:** Redirected to `http://localhost:8082/home` — welcome page with username visible
5. Click **Manage Students**
6. **Expect:** Page loads — professor role is present ✅

### Test 2 — Role enforcement (Student App)

1. Open `http://localhost:8081/home` (in the same browser — SSO will kick in)
2. **Expect:** No login prompt — you land directly on the home page (SSO) ✅
3. Click **Manage Students (PROFESSOR only)**
4. **Expect:** Access Denied page — or if you are logged in as a student user, try that user here ✅

### Test 3 — SSO proof

This is the key test that proves SSO is working.

1. Clear all browser cookies / use a fresh browser
2. Open `http://localhost:8082/home` — log in as professor user
3. **Without logging out**, open a new tab: `http://localhost:8081/home`
4. **Expect:** You arrive at the Student App home page with no login prompt ✅
   — one Keycloak session, two apps, zero extra logins

### Test 4 — SSO logout propagation

1. While logged into both apps, click **Logout** on either one
2. In the other tab, navigate to `/home`
3. **Expect:** Redirected to Keycloak login page — the session is gone for both apps ✅

### Test 5 — Cross-role access (bonus)

1. Log in to Student App as the professor user
2. Navigate to `/manage-students`
3. **Expect:** Page loads — the `PROFESSOR` role from Keycloak works in both apps ✅

---

---

## Auth Service — custom registration

The `auth-service` (port `8083`) is a dedicated Spring Boot application that handles user registration
without using the Keycloak UI. Student and Professor App users are created here and immediately appear
in Keycloak's `university-realm` — ready to log in via SSO.

### Why a separate service?

Separating registration from the protected apps keeps each app focused on one responsibility. The
student-app and professor-app know nothing about how users are created — they only care about validating
the JWT they receive from Keycloak. This is the standard microservice pattern for identity management.

### How registration works

```
Browser → POST /api/auth/register → AuthServiceImpl → Keycloak Admin REST API
                                                            ↓
                                                    1. Create user
                                                    2. Set password
                                                    3. Assign realm role
```

The service uses the **Keycloak Admin Client** — a Java library that wraps Keycloak's Admin REST API.
It authenticates with Keycloak using `admin-cli` credentials from the `master` realm (the admin realm),
then performs all operations against `university-realm`.

### Role-based registration rules

| Role | Email requirement | Invite code required |
|------|------------------|---------------------|
| `STUDENT` | Any valid email | No |
| `PROFESSOR` | Must end with `@university.com` | Yes (`PROF2026`) |

These rules are enforced in `AuthServiceImpl.validateRoleRules()` before any call is made to Keycloak.
If a user tries to claim `PROFESSOR` without a university email or the correct invite code, they get a
`400 Bad Request` — Keycloak is never contacted. This prevents privilege escalation.

### The three-step Keycloak Admin flow

Every registration goes through exactly three Admin API calls:

```java
// Step 1 — Create the user, get back a 201 with Location header
Response response = usersResource.create(user);
String userId = extractUserIdFromLocation(response);   // parse UUID from Location URL

// Step 2 — Set the password (separate call — Keycloak separates identity from credentials)
usersResource.get(userId).resetPassword(credential);

// Step 3 — Assign the realm role by name
RoleRepresentation role = realmResource.roles().get(roleName).toRepresentation();
realmResource.users().get(userId).roles().realmLevel().add(List.of(role));
```

The reason password is a separate call is intentional in Keycloak's design — it lets admins create
users first and set credentials later (e.g. send a "set your password" email). In this service we do
both immediately.

### Configuration

All registration rules are config-driven in `application.yml` — no hard-coded strings in Java:

```yaml
app:
  keycloak:
    server-url: http://localhost:8080
    realm: university-realm
    admin:
      client-id: admin-cli
      username: your-credentials
      password: your-credentials

registration:
  professor-email-domain: "@university.com"
  professor-invite-code: PROF2026
```

To change the invite code or allowed email domain, edit `application.yml` and restart. No code changes needed.

---

## Custom login theme

When users are redirected to Keycloak for authentication, they see the `university-theme` — a fully
custom login UI that matches the Bootstrap 4 style used across the student-app, professor-app, and
auth-service pages.

### Why NOT to host your own login form in Spring Boot

A common mistake is to build a Spring Boot login form that collects credentials and sends them directly
to Keycloak using the Resource Owner Password Credentials (ROPC) grant. **Do not do this.**

- ROPC is deprecated in OAuth 2.1 and disabled by default in newer Keycloak versions
- It bypasses all of Keycloak's security features: MFA, brute-force lockout, suspicious login detection
- It breaks SSO — each app would have its own login form with no shared session
- The user's password travels through your app server instead of going directly to Keycloak

The correct approach is a **Keycloak login theme** — FreeMarker templates that Keycloak renders
instead of its default pages. The OAuth2 redirect flow stays 100% identical, only the visual changes.

### Theme folder structure

```
keycloak-26.x/themes/university-theme/
├── theme.properties
└── login/
    ├── login.ftl                  # Custom login form — standalone HTML
    ├── template.ftl               # Base layout macro used by other pages
    ├── logout-confirm.ftl         # Auto-submits logout confirmation
    ├── info.ftl                   # Post-logout redirect page
    ├── error.ftl                  # Error page
    ├── login-update-profile.ftl   # Profile completion on first login
    └── resources/
        └── css/
            └── login.css          # Custom styles matching Bootstrap 4
```

> **Important for Keycloak 26:** The `ThemeTemplateLoader` does not inherit `.ftl` files from the
> parent theme. Every template that can be rendered during the login/logout flow must be physically
> present in your theme folder. Only messages and static resources (CSS, images) are inherited from
> `parent=keycloak`.

### What each file does

`login.ftl` is written as a complete standalone HTML file (no `#import` of `template.ftl`) because
Keycloak 26's FreeMarker loader resolves `#import` statements only within your own theme folder.
All other pages use `<#import "template.ftl" as layout>` normally since `template.ftl` is present.

`logout-confirm.ftl` auto-submits the Keycloak logout confirmation form via JavaScript — no "Are you
sure?" click required. A `<noscript>` fallback button is included for JS-disabled browsers.

`login-update-profile.ftl` is shown on first login when a user's profile is incomplete (no
`firstName`/`lastName` set at registration time). Keycloak's built-in **Verify Profile** required
action triggers this page automatically. Users fill in their name once and are never asked again.

### Portal context on the login page

The login page uses `client.clientId` from the FreeMarker model to detect which portal triggered
the login redirect and shows a colour-coded badge:

```
🎓 Student Portal          👨‍🏫 Professor Portal
[ Signing in to: 🎓 Student Portal ]   (blue badge)
[ Signing in to: 👨‍🏫 Professor Portal ] (green badge)
```

After a failed login attempt, a hint appears suggesting the other portal in case the user has the
right credentials but hit the wrong app:

```
💡 Have a professor account? Try the 👨‍🏫 Professor Portal instead.
```

### Register link on the login page

When **User Registration** is enabled in the realm (`Realm Settings → Login → User registration: ON`),
a "Don't have an account? Register here" link appears at the bottom of the login form. This link
points directly to `http://localhost:8083/register` (the auth-service), not to Keycloak's built-in
registration UI.

### Deploy steps

1. Copy the `university-theme` folder into `keycloak-26.x/themes/`
2. Keycloak Admin → `university-realm` → Realm Settings → Themes → Login Theme → `university-theme`
3. Save and restart Keycloak

---

## OIDC RP-Initiated Logout

Both Spring Boot apps use **OIDC RP-Initiated Logout** via Spring Security's
`OidcClientInitiatedLogoutSuccessHandler`. This is the correct approach for Keycloak 18 and later.

### How it works

```
User clicks Logout
  → Spring invalidates the local HTTP session
  → OidcClientInitiatedLogoutSuccessHandler reads end_session_endpoint
    from Keycloak's OpenID discovery document automatically
  → Sends id_token_hint + post_logout_redirect_uri to Keycloak
  → Keycloak validates the token and ends the SSO session for ALL apps
  → Browser redirects to post_logout_redirect_uri (http://localhost:808X)
  → Spring sees unauthenticated request → redirects to /home → login page ✅
```

### Why not the legacy logout URL

The old pattern used a hardcoded logout URL with a `redirect_uri` query parameter:

```
http://localhost:8080/realms/university-realm/protocol/openid-connect/logout
    ?redirect_uri=http://localhost:8082
```

Keycloak 18+ requires an `id_token_hint` parameter for automatic redirect on this endpoint.
Without it, Keycloak shows an intermediate confirmation page and then lands on the Keycloak
account console instead of your app.

### Implementation in SecurityConfig

```java
private final ClientRegistrationRepository clientRegistrationRepository;

public SecurityConfig(ClientRegistrationRepository clientRegistrationRepository) {
    this.clientRegistrationRepository = clientRegistrationRepository;
}

@Bean
public OidcClientInitiatedLogoutSuccessHandler oidcLogoutSuccessHandler() {
    OidcClientInitiatedLogoutSuccessHandler handler =
        new OidcClientInitiatedLogoutSuccessHandler(clientRegistrationRepository);
    handler.setPostLogoutRedirectUri("http://localhost:8082"); // or 8081 for student-app
    return handler;
}
```

`ClientRegistrationRepository` is auto-created by Spring Boot from `application.yml`. Injecting it
into `SecurityConfig` via constructor gives the logout handler everything it needs to build the
correct end-session URL at runtime — including the `id_token_hint` from the current user's session.

### Required Keycloak Admin configuration

Each client must whitelist the `post_logout_redirect_uri`:

```
Keycloak Admin → university-realm → Clients
  → professor-app → Settings → Valid post logout redirect URIs → http://localhost:8082
  → student-app   → Settings → Valid post logout redirect URIs → http://localhost:8081
```

Without this, Keycloak rejects the redirect with an "invalid redirect URI" error.

---

## Dependencies (`pom.xml`)

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-oauth2-client</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-thymeleaf</artifactId>
</dependency>
<dependency>
    <groupId>org.thymeleaf.extras</groupId>
    <artifactId>thymeleaf-extras-springsecurity6</artifactId>
</dependency>
```

Auth Service additionally requires:

```xml
<dependency>
    <groupId>org.keycloak</groupId>
    <artifactId>keycloak-admin-client</artifactId>
    <version>26.2.5</version>  <!-- must match your Keycloak server version -->
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
</dependency>
```

---

### This repo created for education and understanding Keycloak basic flow with some custom settings

---

