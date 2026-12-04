# Working on Interlude Music as an AI agent

Interlude Music is a third-party YouTube Music client for Android, written in Kotlin and based on Metrolist. It follows Material 3 design guidelines.

## Project rules

1. Pull the latest `main` before starting work.
2. Commit messages follow `type(scope): short description`, for example `feat(ui): add dark mode support`. The scope is optional.
3. Make string edits only in `app/src/main/res/values/metrolist_strings.xml` (English). Don't edit `strings.xml` or other languages.
4. Follow Kotlin and Android best practices.
5. Don't change the database schema unless absolutely necessary.
6. Keep changes small and targeted. Preserve the existing structure and naming.

## AI-only rules

1. Don't edit README or other Markdown files, including this one, without approval.
2. Never commit, push or merge. Deliver changes as patch files for `git apply`; the maintainer commits them.
3. Never rewrite history, force push or delete branches.
4. Comment only complex or non-obvious code.
5. Consider performance, battery use and maintainability.
6. Ask when requirements are unclear.
7. Don't bump the app version.

## Building and testing

1. From the repo root, run:

   ```bash
   ./gradlew :app:assembleFossDebug
   ```

2. Fix any build errors and build again.
3. Test the APK at `app/build/outputs/apk/universalFoss/debug/app-universal-foss-debug.apk` on a device or emulator. If you couldn't build or test, say so.
