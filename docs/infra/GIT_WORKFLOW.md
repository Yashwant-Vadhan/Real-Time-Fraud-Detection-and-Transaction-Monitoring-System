# GitHub Repository & Git Workflow (`T0-011`)

- **Repository:** `https://github.com/Yashwant-Vadhan/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System`
- **Branching Decision (`CD-014`):** All four team members (`YV`, `SK`, `YW`, `VK`) work directly on the `main` branch (`git pull --rebase` before `git push`). SonarQube Community Build also targets `main` only (`CD-008`).

## 1. Commit Message Format (Conventional Commits)
Every task is committed and pushed separately to keep history clean:
```text
<type>(<scope>): <imperative summary <= 72 chars> [<TASK-ID>]
```
Allowed types: `feat`, `fix`, `test`, `docs`, `refactor`, `chore`, `ci`, `build`.

## 2. Pre-Push Checklist
- Run `git pull --rebase` before `git push`.
- Never commit `.env`, secrets, keys, `target/`, `node_modules/`, or IDE files.
- If planning docs (`PRD.md`, `DESIGN.md`, `TECH_RULES.md`, `todo.md`) changed, run:
  ```powershell
  python next_task.py validate --todo docs/planning/todo.md --prd docs/planning/PRD.md
  ```
- [.github/pull_request_template.md](../../.github/pull_request_template.md) is kept in the repository for any optional PRs.
