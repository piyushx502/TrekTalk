# Spec: Tidier server

**Status:** approved by the owner on 2026-12-26. Built, tested on the PC, and on the real server since the same day. `photos.sql` was active there already.

## What this feature is for

The owner wants fewer queries on the Supabase server. Nothing in the app looks or works differently.

## What was measured on 2026-12-26

- 1,440 of 1,537 job runs a day are the job "send waiting notifications". Four hourly clean-up jobs make 96, a daily one makes 1.
- Supabase stores five small notes for each run of a job. Together with the job itself, that is about 60 of 100 queries in the list of the 15 most frequent ones.
- The function that phones call most, `squad_state`, needs about 0.13 ms on the PC. Reading each table only once makes it about 0.11 ms, with the same answer.
- Already done with the owner's yes: `cron.log_statement` is off, so the jobs write nothing to the log any more. That is a setting of the project and not part of any file here.

## What changes

1. **One clean-up an hour instead of four.** It deletes old messages, old sizes, old squad keys and old join requests, after the same times as today (15 days, and 24 hours for requests). That makes 24 runs a day instead of 96.
2. **The list of job runs stays short.** Today only the runs of the minute job are deleted after 2 days. The others would stay for ever. From now on all of them go after 2 days.
3. **`squad_state` reads each table once.** Its answer stays exactly the same.

## What stays as it is

- **The job that runs every minute.** It tries notifications again that Google did not take, also for an SOS. Running it less often would delay an SOS. Running it only while something waits could miss one, if a message is stored at the very moment the job switches itself off.
- Everything that stores, limits or sends messages, and the program `send-notifications`.
- How often phones ask. A change there needs a new version of the app and its own decision.

## When things go wrong

| Situation | What happens |
|---|---|
| `photos.sql` was not run yet | The new file stops at its first command, says so, and changes nothing |
| The file is run twice | The same: nothing is changed |
| One part of the clean-up fails | The other parts still run. The error is in the log, and the next hour tries again |
| Something in the file fails | All of it is taken back |

## How we will test it

- On the PC with all server files: the old and the new `squad_state` give the same answer for a creator, an admin, a member and a stranger, with and without a picture, old keys and requests.
- Each clean-up deletes what is too old and nothing else, also if another part fails.
- Exactly three jobs are left, and the minute job is unchanged.
- All existing server tests pass, above all those for SOS.
- Afterwards on the real server: a query that only reads, and a look at the job runs after an hour.

## Order

1. Build and test `supabase/clean-up.sql` on the PC, then a pull request.
2. The owner checks that `photos.sql` is active, and runs it if not.
3. The new file is run on the real server, only with the owner's yes, and checked.
4. The pull request is merged after that, so that the repository and the server agree.
