# Forge Join Requests

[한국어 안내](README.ko.md) · [Privacy and reporting](SECURITY.md) · [Contributing](CONTRIBUTING.md)

A small Minecraft Java mod for private servers. A player attempts to join, a level 3 operator reviews the request in chat, and Minecraft's own whitelist controls entry. No separate account service, bot, or web dashboard is required.

**Release candidate 0.1.0** · Minecraft 1.20.1 · Forge 47.4.28 · Java 17

## Setup

1. Back up the server whitelist. Start with a separate test server. Install the built JAR in its `mods` folder.
2. Enable both `online-mode=true` and `white-list=true` in `server.properties`. Restart the dedicated server. The mod leaves single-player, offline servers and servers with the whitelist disabled alone.
3. Install the same mod on Forge clients for the waiting screen and localized messages. A client that responds to the login query as unsupported must reconnect after approval. Other required mods and server settings still apply.
4. Have a non-whitelisted account connect. A request is recorded only after account authentication and a whitelist-only denial. Online operators are notified and get a reminder at their next login.

For server owners: joining with an unlisted account automatically sends its profile name and UUID to the server. Tell prospective players before sharing an invitation.

## Operator workflow

Use a level 3 or higher operator or the server console. List buttons open pages. Decision buttons put a command into chat so you can review it before pressing Enter. The console list includes UUIDs.

| Command | Action |
| --- | --- |
| `/joinrequests` or `/joinrequests list [page]` | Pending accounts, eight per page |
| `/joinrequests approve <uuid>` | Add the pending account to the native whitelist |
| `/joinrequests reject <uuid>` | Decline a pending request |
| `/joinrequests members [page]` | View whitelist members |
| `/joinrequests remove <uuid>` | Revoke a non-operator's membership and disconnect them if online |

Approval resumes normal Minecraft login checks on a connected waiting client. The waiting screen lasts up to 6,000 server ticks (about five minutes at 20 TPS). A disconnect leaves the request on disk. After rejection, the next attempt consumes the rejection notice. Another attempt creates a fresh request. A rejection is not a ban.

## Build and verify

With JDK 17 installed, use `./gradlew clean build` on Linux or macOS, or `.\gradlew.bat clean build` in Windows PowerShell. The first run downloads Gradle and Forge dependencies. Find the reobfuscated mod in `build/libs/`. Do not distribute the development environment or game files.

Run `node scripts/check-public.mjs --self-test` and `node scripts/check-public.mjs --history` from a Git checkout with Node.js 22 or later. See [the test checklist](CONTRIBUTING.md) for operator and multiplayer checks. Automated policy and persistence tests do not cover a real login handshake. Verify with two separate online accounts before deploying.

## Data and limitations

The queue stores up to 256 accounts in `join-requests.json` beside the whitelist. Expired entries are removed on the next queue access after seven days. A rename updates the original UUID's display name. The mod does not send telemetry. See [SECURITY.md](SECURITY.md) for retention, recovery and log handling.

The login mixins target this exact Minecraft version. Other login mods, proxies and modified authentication pipelines require separate testing. This mod is intended for small invite-only communities.

## License

Original mod code, tests and documentation are [MIT licensed](LICENSE). The generated Gradle wrapper retains its upstream [Apache 2.0 license](https://github.com/gradle/gradle/blob/v8.8.0/LICENSE). Minecraft and Forge are separate dependencies.
