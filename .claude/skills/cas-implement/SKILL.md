---
name: cas-implement
description: "Implement a piece of work based on a spec or set of tickets. Use only when the user asks to implement specific work, or when /cas-deliver calls it."
---

Implement the work described by the user in the spec or tickets.

If the user passes a ticket reference, fetch it from the issue tracker and state its title before starting. If the reference is ambiguous, ask.

Call the Skill tool with "cas-tdd" where possible, at pre-agreed seams.

Run typechecking regularly, single test files regularly, and the full test suite once at the end.

Once done, call the Skill tool with "cas-code-review" to review the work, unless `/cas-deliver` called you: it runs the review itself.

Commit your work to the current branch.
