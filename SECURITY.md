# Privacy and security

This project targets authenticated Forge dedicated servers. Keep the whitelist enabled and grant operator level 3 only to trusted administrators. Test in a separate environment before installation. Do not install two mods that intercept the same login step without testing compatibility.

## Data boundary

- The queue stores a player's UUID, current profile name, submission or rejection time and rejection state in `join-requests.json` beside the whitelist. Pending records expire seven days after submission, rejections seven days after rejection. Cleanup runs the next time the queue is accessed. Deleting the mod does not erase this file.
- The mod does not add IP addresses to the queue or call an external service. Minecraft itself authenticates users, maintains its own whitelist, and may record account details, commands and network addresses in logs. Administrators and their chat logs may see identifiers.
- Restrict read access to the server folder and backups. Keep all runtime data outside source control. Never attach real lists, connection logs, screenshots of chat, tokens or server addresses to a public report.
- To erase the queue, stop the server, take a restricted backup if required, then remove its queue file. Review the native whitelist, logs and backups separately. Removing a queue entry does not revoke membership.

## Failure handling

The queue is saved via a temporary file and an atomic move on the same volume. Use a file system that supports atomic replacement. A corrupt queue must be reviewed offline. The native whitelist and the queue are separate files. A storage failure can leave one updated and the other unchanged. Stop admissions, compare both against a known good backup and verify access before resuming.

## Reporting

Use private vulnerability reporting on GitHub when available. If unavailable, ask for a private contact channel without sharing sensitive details. Include the mod and Forge versions, a minimal synthetic example and the expected behavior. Do not include live player or server data.
