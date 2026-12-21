# Build 42.23 release checklist

The candidate targets native x64 Linux and Windows Normal Launch. Steam Deck, Proton, macOS and Alternate Launch are outside this release. Dedicated servers require separate acceptance. Installing the loader does not add multiplayer support to a mod.

## Before signing

- [x] Restore Wrench.Api 0.1.1 and Java and Lua 42.23.0 from NuGet.org. Run host and Java integration suites.
- [x] Exercise preview signatures, installer extraction, update consent, same-line version comparisons, interrupted startup, rollback and damaged-cache repair in fixtures.
- [x] Apply [MPL 2.0](../LICENSE) to original loader code and include the license and source revision in both installers and the ZIP.
- [ ] Confirm rights to distribute the loader, API and bindings. Review [dependency notices](../licenses/README.md), source availability and generated-data attribution. Choose a monitored private security reporting channel.
- [x] Restrict the GitHub `publish` environment to the `main` branch and require approval by LambdaSix. Administrator bypass is disabled. The maintainer can approve their own run.
- [ ] Confirm signing key custodians and test recovery from encrypted offline backup. Pin the public key independently.
- [ ] Select a stable host version. Create a signed draft with the manual workflow. Verify the checksum signature against the trusted public key and verify all four downloads. Record artifact hashes and the commit tested.

## Clean-machine acceptance

Record the OS, game build, Steam launch mode, installer version and logs for each run. Use disposable profiles and a new save.

- [ ] On Windows x64 and native Linux x64 start without .NET, run setup from a path with spaces and check the private runtime. Repeat with system .NET 11. Launch from Steam and verify the version, Workshop support mod and a sample mod in game.
- [ ] Check Windows runtime prerequisites and restricted PowerShell. Test a non-default library, manual Steam settings, automatic backup, existing debug flags, and ZombieBuddy separately and together. Check for duplicate agents.
- [ ] Confirm offline launch, decline and accept an update, restart through Steam, simulate a failed first boot, repair from the matching installer and verify local mods survive. Check removal and relaunch without Wrench on each platform.
- [ ] Run both dedicated wrappers against real servers and verify argument forwarding and pinned versions, or label them experimental in the release notes.
- [ ] Review the player guide, compatibility and known issues. Publish the tested draft only after acceptance and verify public downloads and the live update check.
