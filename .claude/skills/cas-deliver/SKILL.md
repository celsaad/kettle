---
name: cas-deliver
description: "Take a decided ticket to a merge-ready PR: build it, open the PR, and loop two reviewer agents until both approve. Use only when the user asks for it: by typing /cas-deliver, or by asking in words to deliver tickets (\"go through these with /cas-deliver\"). Never start it on your own initiative."
---

Take the ticket the user names from decided to **merge-ready**: built, in a PR, rebased on the current default branch, approved by both reviewer agents, and green in CI, all on the same head commit. The run is **unattended** from the go to the report: every question that comes up mid-run is collected and asked in the report, never mid-loop. The user merges, unless they have said in this conversation that you may: then merge the way the repo allows (for example `gh pr merge --auto --squash`, never `--admin`), and only once the PR is merge-ready.

The ticket arrives decided. If it still holds an open decision (a grilling ticket not yet resolved, a fork the body leaves to someone), stop before building and say which, rather than deciding it inside the build.

## 1. Build

Call the Skill tool with `cas-implement`, passing the ticket and telling it that `/cas-deliver` runs the review, so it skips its own `cas-code-review`. Follow the repo's `AGENTS.md` feature checklist around it: branch first, prove each new test goes red against the bug it pins, run every gate the checklist names, and drive the running app where it asks for a device check.

Keep an **evidence** list as you go, for the PR body: each gate's command and result, and each regression test's red run with the bug reintroduced. A gate or device check that cannot run (no emulator, a missing toolchain) goes on the list as **unchecked**, with the reason.

**Done when** every gate the checklist names passes on the committed work or sits on the evidence list as unchecked.

## 2. Open the PR

Push the branch and open the PR, its body written with the `cas-pr` skill. Its Evidence section is the evidence list, unchecked items included.

**Done when** the PR exists and its URL is in hand.

## 3. Review loop

Before spawning, pin what the reviewers need so none of them has to ask: the **fixed point** (`git merge-base origin/<default> HEAD`, as a SHA) and the ticket's full text, fetched.

Spawn the reviewers in the background, in one message. Each brief names the PR, the branch, the fixed point, the ticket text and its lens, and asks for findings as `file:line`, a failure scenario and a severity (**important**: a defect, a broken house rule or a missed point of the ticket; **nit**: anything else), ending in an explicit _approve_ or _not yet_. A reviewer that lacks something reports it as a finding rather than asking. Reviewers skip the slow full build; CI runs it.

- **Standards and spec**: runs the `cas-code-review` skill with the fixed point and the ticket passed in: the repo's house rules, and whether every point of the ticket's decision is implemented.
- **Correctness**: briefed directly, not through `cas-code-review`, whose two axes leave correctness out: the behaviour under the diff, edge, error and empty branches, and whether each changed test goes red against the bug it pins. It may run targeted tests (one module or class) to check that.
- **Security**, a third reviewer, only when the diff touches an attack surface: parsing of files from outside the app, the manifest or permissions, dependencies, storage paths, or CI workflows and secrets. It runs the `security-review` skill against the fixed point.

Then read `AGENTS.md` for paths it marks high-risk or gated (a format change and its mirrors, a module it says to verify on a device, a translation test). Each one the diff touches adds its check to the correctness brief by name.

When all have reported, a **round** is: each finding gets one disposition:

- **fix** it;
- **defer** it: it goes on the PR body's _Deferred_ list, and into the report;
- **answer** it, with the reason it stands.

Only an important finding blocks approval. Fix nits in the same commit when cheap, otherwise defer them.

Push the fixes as one commit, then message each reviewer (the same agent, so its context carries over) with that commit and every disposition, and ask it to review that commit and confirm each answered finding still stands answered.

**Done when** every reviewer _approves_ the latest commit with no open important finding. If a third round still disagrees, stop and put the disagreement to the user.

## 4. Rebase and CI

Two PRs can each be green on their own base and break the default branch together, so the approved commit is rebased before it counts:

1. `git fetch origin`, then rebase onto `origin/<default>`. If that brought in new commits, push with `--force-with-lease`. A conflict whose resolution changed code is a new commit for review: send it to the reviewers as a round.
2. Watch CI on the head commit (`gh pr checks --watch`). A failure is an important finding: fix it, and send the fix to the reviewers as a round.
3. If the default branch moved again before CI finished, go back to 1.

Stop and report the state, rather than looping, when the same failure survives two fix attempts, or CI fails in a way the diff cannot explain (a flaky job, an outage).

**Done when** the head commit is rebased on the current default branch, approved by every reviewer, and green in CI.

## 5. Report

Tell the user once:

- the PR link, and that it is merge-ready on its head commit;
- what the reviewers raised, and what changed for it;
- every **answered** finding, with its reason, since those are the places the reviewers were overruled;
- what was **deferred**: if the repo has an open follow-ups issue (`gh issue view N --json state`), file them there with the PR that found them; otherwise list them and propose where they go;
- every **unchecked** gate or device check, and why it could not run;
- any question collected during the run.

If they let you merge, queue the merge as above once the PR is merge-ready, and say so in the report.

Given several tickets, deliver them one at a time in dependency order: each starts from the default branch its blocker merged into, never stacked on an unmerged branch.
