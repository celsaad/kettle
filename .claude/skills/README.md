# Project skills

Skills that load for anyone working in this repo, prefixed `cas-` so a personal skill of the
same bare name (`~/.claude/skills/deliver`) can't shadow them: Claude Code resolves a name clash
personal-over-project, so an unprefixed copy here would never run for someone who also has one.

`cas-deliver` is this repo's own. `cas-implement`, `cas-code-review`, `cas-pr`, `cas-tdd` and
`cas-codebase-design` are vendored from [mattpocock/skills](https://github.com/mattpocock/skills)
(MIT, notice below) so `cas-deliver` has everything it calls. They are kept in step with each other
here rather than with upstream: renamed, cross-references pointed at the `cas-` names,
`cas-code-review` pointed at `docs/agents/issue-tracker.md`, and `cas-implement` taught to leave
the review to `cas-deliver`. Pull an upstream change in by hand, keeping those edits.

## Licence of the vendored skills

```
MIT License

Copyright (c) 2026 Matt Pocock

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
