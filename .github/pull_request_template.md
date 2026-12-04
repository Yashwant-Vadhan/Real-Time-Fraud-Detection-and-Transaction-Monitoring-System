## Task
- **Task ID:** `T?-???`
- **Owner:** `@...`
- **Supporting Reviewer:** `@...` (must be a supporting member listed in `docs/planning/todo.md`, author != reviewer)

## Summary
<!-- Briefly describe what changed and why. -->

## Acceptance Criteria Checklist
<!-- Copy the acceptance criteria from docs/planning/todo.md for this task and check each item. -->
- [ ] Criterion 1
- [ ] Criterion 2
- [ ] Criterion 3

## Test & Verification Evidence
<!-- Paste commands run, test counts, coverage, or screenshots/log references. -->
- [ ] Unit tests (`./mvnw -B test` / `npm test`)
- [ ] Integration / API / UI checks (`./mvnw -B verify` / manual verification)
- [ ] `python next_task.py validate --todo docs/planning/todo.md --prd docs/planning/PRD.md` (if planning docs changed)

## Risks & Rollback
<!-- Note any migration, config, or breaking risks and how to revert safely. -->

## Merge Checklist (`TECH_RULES.md §11.4`)
- [ ] Branch follows `<type>/<TASK-ID>-<slug>` (`feature/`, `fix/`, `docs/`, `chore/`)
- [ ] Commits follow `<type>(<scope>): <imperative summary <= 72 chars> [<TASK-ID>]`
- [ ] No `.env`, secrets, keys, `target/`, `node_modules/`, or IDE files committed
- [ ] Affected docs (`PRD.md`, `DESIGN.md`, `TECH_RULES.md`, `todo.md`, `README.md`) updated if applicable
- [ ] Approved by supporting reviewer (author != reviewer)
