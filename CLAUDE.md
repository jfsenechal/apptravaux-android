# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Android client (`be.marche.travaux`, Kotlin + Jetpack Compose) for the tasks of the municipal works department. Workers type the code shared by the whole team, tap their name in the list of workers, see their tasks and send feedback (real day and duration). Planners sign in with a username and password and also create, edit and delete tasks. Users with an intervention role (also signed in with a password) read the interventions of the admin panel, with its filters, and, except lecteurs, create, edit and delete them. Validation decisions and archiving stay in the panel.

The backend is the Laravel project in `/var/www/apptravaux-laravel`. **Its `API.md` is the contract**: read it before changing anything in `data/remote/`. When it is not precise enough, the controllers, form requests and policies are in `app/Http/*/Api/` and `app/Policies/TaskPolicy.php` there.

## Commands

`java` may not be on the path of the wrapper: prefix with `JAVA_HOME=/opt/android-studio/jbr` if needed.

```bash
./gradlew assembleDebug
./gradlew installDebug
./gradlew testDebugUnitTest
./gradlew testDebugUnitTest --tests "be.marche.travaux.data.TaskApiTest"
./gradlew testDebugUnitTest --tests "be.marche.travaux.data.TaskApiTest.loginFailures"
./gradlew lintDebug
./gradlew assembleRelease      # minified by R8, unsigned
```

The API URLs come from `local.properties` (not committed); `-P<name>=<url>` overrides them for one build:

- `travaux.api.url.debug`: defaults to `http://10.0.2.2:8000/api/v1/` (the development machine seen from the emulator).
- `travaux.api.url.release`: no default. `checkReleaseApiUrl` fails the release build unless it is HTTPS and ends with `/`.

For a phone connected by USB with the debug URL on `127.0.0.1:8000`, run this each time it is reconnected:

```bash
~/Android/Sdk/platform-tools/adb reverse tcp:8000 tcp:8000
```

Test accounts for the local and production servers are in `data/api.txt` (git-ignored). Only read on production: do not create, edit, delete or send feedback there.

**Try the release build on a device after changing dependencies or R8 settings.** It can crash when debug works: the `packageScope` option of the project template (partial optimization) crashed at startup and was removed. To install it locally, sign the APK with the debug keystore.

## Architecture

Single activity, Hilt, Retrofit with kotlinx.serialization. The layering follows the sibling project `../Gstock`, but there is no database: the app is online, and repositories and view models only cache in memory.

**Session.** `SessionManager` holds the `AuthState` flow and persists the token and account in private preferences, excluded from backups. `AuthInterceptor` sees it through the `TokenSource` interface (which lets the tests replace it), adds the token and, on a 401, signs out. `TravauxApp` switches between the login and the signed-in navigation from that state, so screens never handle a 401. The signed-in navigation is keyed by the token, so a new account never inherits the screens of the previous one.

**Errors.** Repository calls go through `safeApiCall`, which returns `ApiResult` with a typed `ApiFailure`. Screens turn it into text with `ApiFailure.text()`. Decide from the status and the keys of `errors`, never from the message. General server messages may be in English, so only these are shown as received: `code`, `employee_id` and `username` at login, and `period` (overlap) in the task form.

**Worker login.** `AuthRepository` keeps the team code in memory only (never on disk, as API.md asks) once the server accepted it. "Changer d'ouvrier" in the Compte tab calls `switchWorker()`, which revokes the token but keeps the code, so the login screen opens directly on the names. "Se déconnecter" forgets it. If Android stopped the app, the code must be typed again. The personal PIN (`POST /login/pin`) is kept aside on the server and not used by the app.

**Refreshing.** There is no event bus. `MainScreen` and `TaskScreen` reload in `LifecycleResumeEffect`, which is how lists get up to date after coming back from a feedback or a form. `TaskRepository.known(id)` shows a task already received while it is read again. `FeedbackViewModel` and `TaskFormViewModel` always read the task first, because someone else may have changed it.

**Navigation.** Typed routes are in `TravauxApp.kt`. The tabs are state inside `MainScreen`, not destinations, and their view models are created there so that the badge of the "À compléter" tab is always up to date. Which tabs show depends on the account: the task tabs need `account.canSeeTasks` (a user with only an intervention role gets 403 on `/tasks`), the Interventions tab `account.canViewInterventions`.

**Interventions.** Without any filter, `GET /interventions` applies the defaults of the panel's main list; sending any filter turns them all off. So `InterventionFilters` null means the main list, and `toQuery()` always sends `keyword`, even empty. `InterventionFilters.mainList()` writes those defaults out so that the filter screen starts from what the main list shows: keep it in step with `Intervention::defaultListFilters()` on the server. The "Nouvelle intervention" button follows `account.canCreateInterventions`, edit and delete follow `can_update` and `can_delete` of each intervention. `SaveIntervention` has no default values, for the same reason as `SaveEntry`. Creating sends emails to real people, even from the local server (its mailer is the city's SMTP): do not create interventions to try the app without asking. The emails are queued: `MAIL_MAILER=log` in the server's `.env` only applies once `composer run dev` (its `queue:listen`) is restarted.

**Follow-ups and documents.** They are the "Suivis" and "Pièces jointes" tabs of `InterventionScreen`, with `FollowUpsViewModel` and `DocumentsViewModel` (scoped to the same route) and their own repositories. Adding both follows `account.canCreateInterventions`; edit and delete follow each item's `can_update` and `can_delete`. Adding a follow-up also emails the administrators and rédacteurs: same caution as for interventions. Files are read from the documented path, never from `file_url`, which carries the server's `APP_URL` (`http://localhost` locally). `DocumentFiles` reads the chosen files (checked against the server's types and 7 MB first; `PhotoShrinker` makes photos smaller and turns HEIC into JPEG), gives the camera app a photo file and writes downloads to the cache, shared through the `FileProvider` (`res/xml/file_paths.xml`); a downloaded document is opened in another app.

## Conventions

- **View models of screens with text fields expose `var uiState by mutableStateOf(...)`, not a `StateFlow`.** With a flow, the value comes back to the field too late and fast typing is scrambled. The read-only screens (week, report, task) use `StateFlow`.
- `SaveEntry` must not have default values: an update replaces the whole task, and kotlinx.serialization omits fields equal to their default, which would clear them on the server.
- Show or hide actions from `entry.can` and `account.canManageTasks`; do not repeat the server's rules.
- Do not add HTTP logging: requests carry the team code, the password and the token.
- The interface is only in French, in `res/values/strings.xml` (no `values-fr`). Dates are formatted with `Locale.FRENCH` in `core/Formats.kt`.
- Colors: pink (`primary`) as in the admin panel, amber (`tertiary`) for feedback that is expected or needs attention, green (`LocalDoneColors`) for feedback already sent. Dynamic color is deliberately not used.
- The light/dark choice (`ThemePreferences`) is applied by Android through `setApplicationNightMode`, so composables only use `isSystemInDarkTheme()`.
- Dependencies are declared in `gradle/libs.versions.toml`.
