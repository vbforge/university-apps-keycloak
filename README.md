# SSO with Keycloak — Spring Boot Demo

This module demonstrates **Single Sign-On (SSO)** using [Keycloak](https://www.keycloak.org/) as the Identity Provider (IdP)
and two separate Spring Boot applications as protected clients.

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
└── student-app/                       # Port 8081
    ├── src/main/java/com/vbforge/student/
    │   ├── StudentApplication.java
    │   ├── controller/
    │   │   └── StudentController.java
    │   └── security/
    │       └── SecurityConfig.java
    └── src/main/resources/
        ├── application.yml
        └── templates/
            ├── home.html
            ├── manage-students.html
            └── access-denied.html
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

---

## Keycloak setup checklist

Before running the apps, verify the following in your Keycloak admin (`http://localhost:8080`):

**Realm**
- [x] `university-realm` exists

**Clients**
- [x] `professor-app` client created
  - Valid redirect URI: `http://localhost:8082/login/oauth2/code/keycloak`
  - Web origin: `http://localhost:8082`
- [x] `student-app` client created
  - Valid redirect URI: `http://localhost:8081/login/oauth2/code/keycloak`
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
```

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

---

