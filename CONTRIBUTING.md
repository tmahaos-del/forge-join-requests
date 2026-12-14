# Contributing

Use JDK 17, the included Gradle 8.8 wrapper, Node.js 22 or newer and Git. Work in an independent clone. Build and test with `./gradlew clean build`. On Windows use `.\gradlew.bat clean build`. If the Java 17 worker cannot find its main class, try an ASCII-only path for both the checkout and Gradle user home.

## Before committing

1. Keep test fixtures synthetic. Use random UUIDs and temporary directories. Never copy a server folder into this repository.
2. Review `git diff --cached` including each new file. The allowlist in `.gitignore` and the scanner should stay in sync.
3. Run `node scripts/check-public.mjs --self-test` and `node scripts/check-public.mjs --history` on a full Git checkout. Check the author email in your Git configuration. Use a GitHub no-reply address.
4. To enable the local hooks, review them first and run `git config core.hooksPath .githooks`. Configure `git config joinrequests.scanner /absolute/path/to/gitleaks` to add Gitleaks 8.30 or newer. Hooks check the staged snapshot and outgoing history. Pattern scans are a supplement to manual review.

## Manual multiplayer test checklist

Use a throwaway dedicated server, a test operator and a separate authenticated test player. Keep the test world and any logs out of commits.

- [ ] Whitelist enabled. Unlisted player connects. Operator sees one notification and a pending account. Repeat connection creates no duplicate.
- [ ] Restart the server. The pending account is still there. A non-operator cannot read pending requests or make decisions.
- [ ] Approve from chat, then repeat the decision. The player joins once through normal login checks. The repeated command is refused.
- [ ] Verify the waiting screen with matching clients, unsupported-client reconnect behavior and the five-minute timeout.
- [ ] Reject a different request. Verify the notice and reapplication flow, including disconnect during review.
- [ ] Revoke an ordinary member. Confirm disconnection and native whitelist persistence after restart. An operator remains protected.
- [ ] Confirm that existing bans, a full server and non-whitelist login failures keep their normal behavior.
- [ ] Verify Korean and English messages, pagination and readable operator buttons. Recheck with any other login mods in the intended installation.

Keep the real account test separate from automated unit tests. Do not mark it complete based on a build alone.
