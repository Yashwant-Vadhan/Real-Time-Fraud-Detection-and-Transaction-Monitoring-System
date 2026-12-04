# GitHub Repository & Git Workflow (`T0-011`)

This repository follows the Git & PR conventions in [TECH_RULES.md §11](../planning/TECH_RULES.md).

## 1. Branch Naming
Create short-lived branches from `main`:
- `feature/<TASK-ID>-<slug>`
- `fix/<TASK-ID>-<slug>`
- `docs/<TASK-ID>-<slug>`
- `chore/<TASK-ID>-<slug>`

## 2. Commit Message Format (Conventional Commits)
```text
<type>(<scope>): <imperative summary <= 72 chars> [<TASK-ID>]
```
Allowed types: `feat`, `fix`, `test`, `docs`, `refactor`, `chore`, `ci`, `build`.

## 3. Pull Request & Review Policy
- **One task = one branch = one pull request** (phase gates excepted).
- Use [.github/pull_request_template.md](../../.github/pull_request_template.md).
- Every PR requires:
  1. CI green (once pipeline is active).
  2. Review approval from a supporting member listed in `docs/planning/todo.md` (**author != reviewer**).
  3. No unresolved comments, no committed secrets, and updated docs where applicable.
- **Squash-merge** into `main` using the Conventional Commit title.

## 4. `main` Branch Protection Note (`CD-014`)
- Repository: `https://github.com/Yashwant-Vadhan/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System`
- During initial Phase 0 setup on a personal GitHub Free repository, `main` allows bootstrap pushes for Phase 0 setup; once all 4 collaborators (`YV`, `SK`, `YW`, `VK`) have accepted repository access and pushed/merged their onboarding PRs, enable GitHub branch protection ruleset on `main` (require PR + 1 review) or enforce via team rule (`CD-014`).
