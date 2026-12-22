# Spec: Trek readiness and release preparation

**Status:** approved by the owner on 2026-12-22.

## What this phase is for

Make sure the finished app holds up on a real trek, and prepare everything for a release. It adds almost nothing new to see.

## What the user sees

- **Trek check** on the Trek tab before the first trek: battery setting, precise location, notifications and battery level, each with a button that opens the right Android setting.
- A **Privacy** page that says in plain language what is stored, where and for how long.

## What Claude does

1. **Six-person test:** two simulated phones plus four more send positions and talk through the real Supabase project for a few minutes. The message count is compared with the free plan's limits.
2. **Endurance test on the PC:** a simulated 6-hour trek with signal that comes and goes, checked for lost points, lost messages and growing memory use.
3. **Storage limits on Supabase**, so that nobody can fill the database: at most 60 stored messages an hour from each member. An SOS is never blocked by voice messages, because it has its own allowance.
4. **Whole-app review:** encryption, database rules, SOS and permissions are read again from start to end, and everything found is fixed.
5. **Release build:** the smaller, optimised version is built and checked, and unencrypted traffic is confirmed to be blocked.
6. **Texts:** privacy policy, a short user guide and the answers for Google Play's forms.

## What only the owner can do

- Run one more block of database commands.
- The real trek: 3 hours or more with both phones, following a checklist. Before that, a locked-screen test of 2 hours.
- Create and keep the signing key and its password. Claude gives the exact steps and never sees the password.
- For Google Play: an account (a one-time fee), and the final decision to publish.
- An independent expert should review the encryption, database rules and SOS before strangers rely on them. Claude's own review does not replace that.

## Finished when

All automatic tests pass, the owner's checklist passes on both phones, and a trek of 3 hours or more loses no track and no message without saying so.

## Not in this phase

The watch app and off-grid radio. Both need hardware that is not here yet.
