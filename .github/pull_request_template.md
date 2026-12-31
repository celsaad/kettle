<!-- For runner changes (native/android/.../shell/runner: the screens, RunnerService, cues, alerts): run
     scripts/session-check.sh on the Medium_Phone_API_37.0 AVD, then tick what it can't check.
     Delete this list for anything else. -->

### Runner changes: checked by hand

- [ ] `scripts/session-check.sh` passes on the AVD
- [ ] `scripts/ios-session-check.sh` passes in the simulator, for the shared runner or the iPhone's host
- [ ] A real Recents swipe mid-session leaves it running, and reopening reattaches
- [ ] Tapping the shade notification reattaches to the running session
- [ ] Music playing in another app keeps playing under a cue, without a pause, by ear
- [ ] A real call on a phone: no cue plays over it
- [ ] A long session (30 min or more) on a phone, screen off, survives the OEM's background killer
- [ ] A for time from the lock screen: "Round N done" counts, the last one holds the time, and the
      held card's Done logs it and its Undo races on
- [ ] An AMRAP's or a for time's load stepped in pounds and logged: History shows the same load back,
      without drift
- [ ] A loaded distance's set card Done tapped from the lock screen logs the set and starts the rest
- [ ] A loaded distance's "Next set's load" stepped in pounds on the rest screen and logged: History
      shows the same load back, without drift
- [ ] The Hybrid Race pack's race simulation run end to end
