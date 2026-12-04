#!/usr/bin/env python3
"""next_task.py - deterministic next-task selector for docs/planning/todo.md (Python 3.9+, stdlib only).

todo.md is the single source of truth. Every task is one ```task fenced block and member availability is one
```availability block. This script only edits those blocks, and only when you run a mutating command.

COMMANDS (run from anywhere; --todo / --prd default to the folder this script lives in)
  next [--member CODE] [--allow-parallel]   recommend ONE task (exit 0) or explain what blocks progress (exit 3)
  show ID                                   full details of one task
  list [--status S] [--owner CODE] [--phase N] [--priority P]
  start ID [--allow-parallel]               NOT_STARTED -> IN_PROGRESS (checks deps, availability, duplicates)
  done ID --evidence "text" --confirm       IN_PROGRESS -> COMPLETED (needs evidence AND explicit --confirm)
  block ID --reason "text" / unblock ID     mark / clear an explicit BLOCKED status
  reopen ID --reason "text"                 COMPLETED -> IN_PROGRESS (clears evidence)
  availability [CODE AVAILABLE|UNAVAILABLE] show or set member availability
  reassign ID --to CODE --reason "text"     take over a task (old owner becomes supporter)
  workload                                  estimated effort per member
  requirements [--unsatisfied]              PRD requirement IDs and whether their tasks are all COMPLETED
  validate                                  structure, dependencies, status consistency, PRD coverage
  selftest                                  run the built-in test cases

SELECTION RULE (deterministic): a task is eligible when it is NOT_STARTED, every dependency is COMPLETED, its
primary owner is AVAILABLE and (unless --allow-parallel) the owner has no IN_PROGRESS task. Eligible tasks are
ordered by priority (P0 < P1 < P2), then by number of downstream tasks (more first), then by task ID.
Nothing is ever marked COMPLETED automatically. EXIT CODES: 0 ok, 1 data/validation error, 2 refused, 3 no task.
"""
from __future__ import annotations

import argparse
import contextlib
import io
import os
import re
import sys
import tempfile
import unittest
from collections import defaultdict
from dataclasses import dataclass, field
from datetime import date
from pathlib import Path

HERE = Path(__file__).resolve().parent
STATUSES = ("NOT_STARTED", "IN_PROGRESS", "BLOCKED", "COMPLETED")
RANK = {"P0": 0, "P1": 1, "P2": 2}
REQUIRED = ("id", "title", "owner", "support", "priority", "status", "depends", "requires", "est",
            "description", "acceptance", "deliverables")
OPTIONAL = ("evidence", "completed", "note")
LIST_KEYS = ("acceptance", "deliverables")
SCALAR_ORDER = ("status", "evidence", "completed", "note")
ID_RE = re.compile(r"^T(\d)-(\d{3})$")
REQ_ID = r"(?:(?:FR|NFR|DR|OPT)-[A-Z]+-\d{2}|DOC-\d{2})"
FENCE_RE = re.compile(r"^```(task|availability)[ \t]*\n(.*?)^```[ \t]*$", re.M | re.S)
KEY_RE = re.compile(r"^([a-z_]+):[ \t]*(.*)$")
AV_RE = re.compile(r"^([A-Z]{2,4}):\s*(AVAILABLE|UNAVAILABLE)\s*\|\s*(.+?)\s*$")
MIN_EVIDENCE = 15


class DataError(Exception):
    def __init__(self, problems):
        super().__init__("\n".join(problems))
        self.problems = list(problems)


class Refuse(Exception):
    """A command was understood but is not allowed in the current state."""


@dataclass
class Task:
    id: str
    title: str
    owner: str
    support: list
    priority: str
    status: str
    depends: list
    requires: list
    est: int
    description: str
    acceptance: list
    deliverables: list
    evidence: str = ""
    completed: str = ""
    note: str = ""

    @property
    def order(self):
        m = ID_RE.match(self.id)
        return int(m.group(1)), int(m.group(2))


@dataclass
class Plan:
    tasks: dict = field(default_factory=dict)
    avail: dict = field(default_factory=dict)
    names: dict = field(default_factory=dict)

    def get(self, tid):
        tid = tid.upper()
        if tid not in self.tasks:
            raise Refuse(f"unknown task id {tid}")
        return self.tasks[tid]

    def who(self, code):
        return f"{code} ({self.names.get(code, '?')})"

    def unmet(self, t):
        return [d for d in t.depends if self.tasks[d].status != "COMPLETED"]

    def in_progress(self, code):
        return [t for t in self.tasks.values() if t.owner == code and t.status == "IN_PROGRESS"]

    def member(self, code):
        code = (code or "").upper()
        if code not in self.avail:
            raise Refuse(f"unknown member '{code}'; known: {', '.join(self.avail)}")
        return code


# ----------------------------------------------------------------------------- parsing
def split_csv(v):
    return [] if v.strip() in ("", "-") else [x.strip() for x in v.split(",") if x.strip()]


def parse_block(body, line0, problems):
    fields, cur = {}, None
    for n, raw in enumerate(body.splitlines(), line0 + 1):
        s = raw.strip()
        if not s:
            continue
        if s.startswith("- ") and cur in LIST_KEYS:
            fields[cur].append(s[2:].strip())
            continue
        m = KEY_RE.match(raw)
        if not m:
            problems.append(f"line {n}: cannot parse '{raw[:60]}'")
            continue
        k, v = m.group(1), m.group(2).strip()
        if k not in REQUIRED + OPTIONAL:
            problems.append(f"line {n}: unknown field '{k}'")
            cur = None
        elif k in fields:
            problems.append(f"line {n}: duplicate field '{k}'")
            cur = None
        else:
            fields[k] = [] if k in LIST_KEYS else v
            cur = k if k in LIST_KEYS else None
    return fields


def build_task(f, line, problems):
    tid = f.get("id", "?")
    where = f"task {tid} (line {line})"
    miss = [k for k in REQUIRED if k not in f]
    if miss:
        problems.append(f"{where}: missing field(s) {', '.join(miss)}")
        return None
    bad = len(problems)
    if not ID_RE.match(tid):
        problems.append(f"{where}: id must look like T3-004")
    if f["priority"] not in RANK:
        problems.append(f"{where}: priority must be P0, P1 or P2")
    if f["status"] not in STATUSES:
        problems.append(f"{where}: status must be one of {', '.join(STATUSES)}")
    if not f["est"].isdigit() or int(f["est"]) <= 0:
        problems.append(f"{where}: est must be a positive integer (minutes)")
    for k in ("title", "description", "owner"):
        if not f[k]:
            problems.append(f"{where}: {k} is empty")
    for k in LIST_KEYS:
        if not f[k]:
            problems.append(f"{where}: {k} needs at least one '- item'")
    if len(problems) > bad:
        return None
    return Task(tid, f["title"], f["owner"], split_csv(f["support"]), f["priority"], f["status"],
                split_csv(f["depends"]), split_csv(f["requires"]), int(f["est"]), f["description"],
                f["acceptance"], f["deliverables"], f.get("evidence", ""), f.get("completed", ""),
                f.get("note", ""))


def find_cycle(tasks):
    state = {}

    def visit(i, path):
        state[i] = 1
        for d in tasks[i].depends:
            if d not in tasks:
                continue
            if state.get(d) == 1:
                return path + [i, d]
            if d not in state:
                r = visit(d, path + [i])
                if r:
                    return r
        state[i] = 2
        return None

    for i in tasks:
        if i not in state:
            r = visit(i, [])
            if r:
                return r
    return None


def parse(text):
    plan, problems, seen_av = Plan(), [], False
    for m in FENCE_RE.finditer(text):
        kind, body = m.group(1), m.group(2)
        line = text.count("\n", 0, m.start()) + 1
        if kind == "availability":
            seen_av = True
            for raw in body.splitlines():
                if not raw.strip() or raw.strip().startswith("#"):
                    continue
                a = AV_RE.match(raw.strip())
                if not a:
                    problems.append(f"availability: cannot parse '{raw.strip()}' (CODE: STATE | Full Name)")
                else:
                    plan.avail[a.group(1)], plan.names[a.group(1)] = a.group(2), a.group(3)
            continue
        t = build_task(parse_block(body, line, problems), line, problems)
        if t:
            if t.id in plan.tasks:
                problems.append(f"duplicate task id {t.id} (line {line})")
            plan.tasks[t.id] = t
    if not seen_av or not plan.avail:
        problems.append("no ```availability block with members found")
    if not plan.tasks:
        problems.append("no ```task blocks found")
    for t in plan.tasks.values():
        if t.owner not in plan.avail:
            problems.append(f"{t.id}: owner '{t.owner}' is not a known member")
        for s in t.support:
            if s not in plan.avail:
                problems.append(f"{t.id}: supporter '{s}' is not a known member")
        for d in t.depends:
            if d == t.id:
                problems.append(f"{t.id}: depends on itself")
            elif d not in plan.tasks:
                problems.append(f"{t.id}: unknown dependency {d}")
        for r in t.requires:
            if not re.fullmatch(REQ_ID, r):
                problems.append(f"{t.id}: malformed requirement id '{r}'")
    if not problems:
        cyc = find_cycle(plan.tasks)
        if cyc:
            problems.append("dependency cycle: " + " -> ".join(cyc))
    plan.tasks = dict(sorted(plan.tasks.items(), key=lambda kv: kv[1].order if ID_RE.match(kv[0]) else (9, 0)))
    return plan, problems


def read(path):
    p = Path(path)
    if not p.is_file():
        raise DataError([f"file not found: {p}"])
    return p.read_text(encoding="utf-8")


def load(path):
    plan, problems = parse(read(path))
    if problems:
        raise DataError(problems)
    return plan


# ----------------------------------------------------------------------------- editing
def _put(lines, key, val):
    idx = next((i for i, l in enumerate(lines) if l.startswith(key + ":")), None)
    if val is None:
        if idx is not None:
            del lines[idx]
    elif idx is not None:
        lines[idx] = f"{key}: {val}"
    else:
        prev = SCALAR_ORDER[:SCALAR_ORDER.index(key)] if key in SCALAR_ORDER else ("status",)
        anchor = max((i for i, l in enumerate(lines) for k in prev if l.startswith(k + ":")),
                     default=len(lines) - 1)
        lines.insert(anchor + 1, f"{key}: {val}")


def rewrite_task(text, tid, changes):
    hit = []

    def repl(m):
        if m.group(1) != "task" or not any(l.strip() == f"id: {tid}" for l in m.group(2).splitlines()):
            return m.group(0)
        lines = m.group(2).splitlines()
        for k, v in changes.items():
            _put(lines, k, None if v is None else " ".join(str(v).split()))
        hit.append(1)
        return "```task\n" + "\n".join(lines) + "\n```"

    out = FENCE_RE.sub(repl, text)
    if not hit:
        raise DataError([f"task block {tid} not found"])
    return out


def rewrite_availability(text, code, state):
    hit = []

    def repl(m):
        if m.group(1) != "availability":
            return m.group(0)
        lines = m.group(2).splitlines()
        for i, l in enumerate(lines):
            a = AV_RE.match(l.strip())
            if a and a.group(1) == code:
                lines[i] = f"{code}: {state} | {a.group(3)}"
                hit.append(1)
        return "```availability\n" + "\n".join(lines) + "\n```"

    out = FENCE_RE.sub(repl, text)
    if not hit:
        raise DataError([f"member {code} not found in availability block"])
    return out


def save(path, new_text):
    plan, problems = parse(new_text)
    if problems:
        raise DataError(["refusing to write; result would be invalid:"] + problems)
    p = Path(path)
    fd, tmp = tempfile.mkstemp(dir=p.parent, prefix=".todo-", suffix=".tmp")
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as fh:
            fh.write(new_text)
        os.replace(tmp, p)
    finally:
        if os.path.exists(tmp):
            os.remove(tmp)
    return plan


def mutate(path, tid, changes):
    return save(path, rewrite_task(read(path), tid, changes))


# ----------------------------------------------------------------------------- selection
def downstream_counts(tasks):
    rev = defaultdict(list)
    for t in tasks.values():
        for d in t.depends:
            rev[d].append(t.id)
    out = {}
    for i in tasks:
        seen, stack = set(), [i]
        while stack:
            for c in rev[stack.pop()]:
                if c not in seen:
                    seen.add(c)
                    stack.append(c)
        out[i] = len(seen)
    return out


def eligible(plan, member=None, allow_parallel=False):
    weight = downstream_counts(plan.tasks)
    busy = {t.owner for t in plan.tasks.values() if t.status == "IN_PROGRESS"}
    c = [t for t in plan.tasks.values()
         if t.status == "NOT_STARTED" and (not member or t.owner == member) and not plan.unmet(t)
         and plan.avail[t.owner] == "AVAILABLE" and (allow_parallel or t.owner not in busy)]
    c.sort(key=lambda t: (RANK[t.priority], -weight[t.id], t.order))
    return c, weight


def req_progress(plan, t):
    out = []
    for r in t.requires:
        cov = [x for x in plan.tasks.values() if r in x.requires]
        out.append(f"{r} ({sum(x.status == 'COMPLETED' for x in cov)}/{len(cov)} covering tasks done)")
    return ", ".join(out) or "-"


def show(plan, t, heading=None):
    deps = ", ".join(f"{d} ({plan.tasks[d].status})" for d in t.depends) or "none"
    sup = ", ".join(plan.who(s) for s in t.support) or "none"
    if heading:
        print(heading)
    print(f"Task        : {t.id} - {t.title}")
    print(f"Owner       : {plan.who(t.owner)} [{plan.avail[t.owner]}]   Supporting: {sup}")
    print(f"Priority    : {t.priority}   Est: {t.est} min   Status: {t.status}")
    print(f"Depends on  : {deps}")
    print(f"Requirements: {req_progress(plan, t)}")
    print(f"Description : {t.description}")
    print("Acceptance criteria:")
    for i, a in enumerate(t.acceptance, 1):
        print(f"  {i}. {a}")
    print("Expected deliverables:")
    for d in t.deliverables:
        print(f"  - {d}")
    if t.note:
        print(f"Note        : {t.note}")
    if t.evidence:
        print(f"Evidence    : {t.evidence} (completed {t.completed or '?'})")


def explain_blockers(plan, member=None):
    pending = [t for t in plan.tasks.values() if t.status != "COMPLETED" and (not member or t.owner == member)]
    if not pending:
        print("Nothing left: every task" + (f" owned by {member}" if member else "") + " is COMPLETED.")
        return
    print("No task is eligible right now. Tasks whose dependencies are met, and why they are not recommended:")
    ready = [t for t in pending if not plan.unmet(t)]
    for t in sorted(ready, key=lambda t: (RANK[t.priority], t.order))[:15]:
        if t.status == "BLOCKED":
            why = "status BLOCKED" + (f" ({t.note})" if t.note else "")
        elif t.status == "IN_PROGRESS":
            why = "already IN_PROGRESS - finish it, then run 'done'"
        elif plan.avail[t.owner] != "AVAILABLE":
            why = f"owner {t.owner} is UNAVAILABLE (set available or 'reassign')"
        else:
            why = f"owner {t.owner} already has IN_PROGRESS work ({', '.join(x.id for x in plan.in_progress(t.owner))})"
        print(f"  {t.id} [{t.priority}] {t.title} - {why}")
    waiting = [t for t in pending if plan.unmet(t)]
    if waiting:
        print(f"{len(waiting)} further task(s) wait on unfinished dependencies, e.g.:")
        for t in sorted(waiting, key=lambda t: (RANK[t.priority], t.order))[:5]:
            print(f"  {t.id} waits for " + ", ".join(f"{d} ({plan.tasks[d].status}, {plan.tasks[d].owner})"
                                                      for d in plan.unmet(t)))


# ----------------------------------------------------------------------------- commands
def cmd_next(a, plan):
    member = plan.member(a.member) if a.member else None
    if member and plan.avail[member] != "AVAILABLE":
        print(f"ACTION: NONE\n{plan.who(member)} is UNAVAILABLE; set availability or reassign their tasks.")
        return 3
    resume = [t for t in plan.tasks.values() if t.status == "IN_PROGRESS" and plan.avail[t.owner] == "AVAILABLE"
              and (not member or t.owner == member)]
    resume.sort(key=lambda t: (RANK[t.priority], t.order))
    if member and resume and not a.allow_parallel:
        show(plan, resume[0], "ACTION: RESUME\nYou already have a task IN_PROGRESS; finish it before starting another.")
        print(f"When every criterion is met: next_task.py done {resume[0].id} --evidence \"...\" --confirm")
        return 0
    cands, weight = eligible(plan, member, a.allow_parallel)
    if cands:
        t = cands[0]
        lower = sum(RANK[c.priority] > RANK[t.priority] for c in cands)
        why = (f"{t.priority} is the highest priority among {len(cands)} eligible task(s)"
               + (f" ({lower} lower-priority task(s) skipped)" if lower else "")
               + f"; all {len(t.depends)} dependencies are COMPLETED; owner {t.owner} is AVAILABLE with no task "
                 f"IN_PROGRESS; finishing it unblocks {weight[t.id]} downstream task(s). "
                 "Ties are broken by downstream count, then task ID.")
        show(plan, t, "ACTION: START")
        print(f"Why selected: {why}")
        print(f"Next step   : next_task.py start {t.id}")
        return 0
    if not member and resume:
        show(plan, resume[0], "ACTION: RESUME\nNo new task is eligible; this task is already IN_PROGRESS.")
        return 0
    print("ACTION: NONE")
    explain_blockers(plan, member)
    return 3


def cmd_show(a, plan):
    show(plan, plan.get(a.id))
    return 0


def cmd_list(a, plan):
    n = 0
    for t in plan.tasks.values():
        if (a.status and t.status != a.status) or (a.owner and t.owner != a.owner.upper()):
            continue
        if (a.phase is not None and t.order[0] != a.phase) or (a.priority and t.priority != a.priority):
            continue
        print(f"{t.id} {t.priority} {t.status:<11} {t.owner} {t.title}")
        n += 1
    print(f"{n} task(s)")
    return 0


def cmd_start(a, plan):
    t = plan.get(a.id)
    if t.status != "NOT_STARTED":
        raise Refuse(f"{t.id} is {t.status}; only NOT_STARTED tasks can be started")
    if plan.unmet(t):
        raise Refuse(f"{t.id} has incomplete dependencies: " + ", ".join(plan.unmet(t)))
    if plan.avail[t.owner] != "AVAILABLE":
        raise Refuse(f"owner {t.owner} is UNAVAILABLE; set availability or use 'reassign'")
    busy = plan.in_progress(t.owner)
    if busy and not a.allow_parallel:
        raise Refuse(f"{t.owner} already has {busy[0].id} IN_PROGRESS (use --allow-parallel to override)")
    mutate(a.todo, t.id, {"status": "IN_PROGRESS"})
    print(f"{t.id} is now IN_PROGRESS (owner {t.owner}).")
    return 0


def cmd_done(a, plan):
    t = plan.get(a.id)
    if t.status != "IN_PROGRESS":
        raise Refuse(f"{t.id} is {t.status}; run 'start {t.id}' first (only IN_PROGRESS tasks can be completed)")
    if plan.unmet(t):
        raise Refuse(f"{t.id} has incomplete dependencies: " + ", ".join(plan.unmet(t)))
    ev = " ".join((a.evidence or "").split())
    if len(ev) < MIN_EVIDENCE or not a.confirm:
        print(f"NOT COMPLETED: {t.id} stays {t.status}. Acceptance criteria to verify one by one:")
        for i, c in enumerate(t.acceptance, 1):
            print(f"  {i}. {c}")
        print(f"Re-run with --evidence \"<what you ran/checked, >= {MIN_EVIDENCE} chars>\" and --confirm "
              "once every criterion is met.")
        return 2
    mutate(a.todo, t.id, {"status": "COMPLETED", "evidence": ev, "completed": date.today().isoformat(), "note": None})
    plan = load(a.todo)
    now = [x.id for x in eligible(plan, None, True)[0] if t.id in x.depends]
    print(f"{t.id} COMPLETED. Newly unblocked: {', '.join(now) or 'none'}")
    return 0


def cmd_block(a, plan):
    t = plan.get(a.id)
    if t.status in ("COMPLETED", "BLOCKED"):
        raise Refuse(f"{t.id} is {t.status}")
    if not (a.reason or "").strip():
        raise Refuse("--reason is required")
    mutate(a.todo, t.id, {"status": "BLOCKED", "note": a.reason})
    print(f"{t.id} is now BLOCKED: {a.reason}")
    return 0


def cmd_unblock(a, plan):
    t = plan.get(a.id)
    if t.status != "BLOCKED":
        raise Refuse(f"{t.id} is {t.status}, not BLOCKED")
    mutate(a.todo, t.id, {"status": "NOT_STARTED", "note": None})
    print(f"{t.id} is NOT_STARTED again.")
    return 0


def cmd_reopen(a, plan):
    t = plan.get(a.id)
    if t.status != "COMPLETED":
        raise Refuse(f"{t.id} is {t.status}, not COMPLETED")
    if not (a.reason or "").strip():
        raise Refuse("--reason is required")
    mutate(a.todo, t.id, {"status": "IN_PROGRESS", "evidence": None, "completed": None, "note": f"reopened: {a.reason}"})
    deps = [x.id for x in plan.tasks.values() if t.id in x.depends and x.status in ("IN_PROGRESS", "COMPLETED")]
    print(f"{t.id} reopened (IN_PROGRESS)." + (f" WARNING: dependents already started/done: {', '.join(deps)}" if deps else ""))
    return 0


def cmd_availability(a, plan):
    if a.code:
        code = plan.member(a.code)
        state = (a.state or "").upper()
        if state not in ("AVAILABLE", "UNAVAILABLE"):
            raise Refuse("state must be AVAILABLE or UNAVAILABLE")
        save(a.todo, rewrite_availability(read(a.todo), code, state))
        plan = load(a.todo)
    for c in plan.avail:
        stuck = [t.id for t in plan.in_progress(c)] if plan.avail[c] == "UNAVAILABLE" else []
        print(f"{c}  {plan.avail[c]:<11} {plan.names[c]}" + (f"  (IN_PROGRESS: {', '.join(stuck)} - consider reassign)" if stuck else ""))
    return 0


def cmd_reassign(a, plan):
    t = plan.get(a.id)
    new = plan.member(a.to)
    if t.status == "COMPLETED":
        raise Refuse(f"{t.id} is COMPLETED")
    if new == t.owner:
        raise Refuse(f"{new} already owns {t.id}")
    if plan.avail[new] != "AVAILABLE":
        raise Refuse(f"{new} is UNAVAILABLE")
    if not (a.reason or "").strip():
        raise Refuse("--reason is required")
    sup = list(dict.fromkeys([s for s in t.support if s != new] + [t.owner]))
    note = f"reassigned {t.owner}->{new}: {a.reason}"
    mutate(a.todo, t.id, {"owner": new, "support": ", ".join(sup), "note": (t.note + "; " if t.note else "") + note})
    print(f"{t.id} owner is now {new}; {t.owner} is a supporter.")
    return 0


def cmd_workload(a, plan):
    total = sum(t.est for t in plan.tasks.values()) or 1
    print(f"{'Member':<26}{'Tasks':>6}{'Est min':>9}{'Share':>7}{'Done':>7}{'P0':>7}{'P1':>7}{'P2':>7}{'Supports':>9}")
    for c in plan.avail:
        own = [t for t in plan.tasks.values() if t.owner == c]
        by = lambda p: sum(t.est for t in own if t.priority == p)
        done = sum(t.est for t in own if t.status == "COMPLETED")
        sup = sum(c in t.support for t in plan.tasks.values())
        est = sum(t.est for t in own)
        print(f"{plan.who(c):<26}{len(own):>6}{est:>9}{est * 100 / total:>6.1f}%{done:>7}{by('P0'):>7}{by('P1'):>7}{by('P2'):>7}{sup:>9}")
    print(f"{'TOTAL':<26}{len(plan.tasks):>6}{total:>9}  (minutes of focused effort; relative sizing, not a schedule)")
    return 0


def parse_prd(text):
    reqs = {}
    for line in text.splitlines():
        cells = [c.strip() for c in line.split("|")]
        if len(cells) > 4 and re.fullmatch(REQ_ID, cells[1]) and re.fullmatch(r"P[0-2]", cells[-2]):
            reqs[cells[1]] = cells[-2]
    return reqs


def cmd_requirements(a, plan):
    reqs = parse_prd(read(a.prd))
    shown = 0
    for r, pri in reqs.items():
        cov = [t for t in plan.tasks.values() if r in t.requires]
        done = sum(t.status == "COMPLETED" for t in cov)
        state = "NO-TASK" if not cov else "SATISFIED" if done == len(cov) else "OPEN"
        if a.unsatisfied and state == "SATISFIED":
            continue
        print(f"{r:<12}{pri}  {state:<9}{done}/{len(cov)}  {', '.join(t.id for t in cov)}")
        shown += 1
    print(f"{shown} requirement(s) listed of {len(reqs)}")
    return 0


def cmd_validate(a, plan):
    errs, warns = [], []
    reqs = parse_prd(read(a.prd))
    if not reqs:
        errs.append(f"no requirement IDs found in {a.prd}")
    cover = defaultdict(list)
    for t in plan.tasks.values():
        for r in t.requires:
            cover[r].append(t)
            if reqs and r not in reqs:
                errs.append(f"{t.id}: requires unknown PRD id {r}")
        if not t.support or t.owner in t.support:
            errs.append(f"{t.id}: needs at least one supporter other than the owner")
        for d in t.depends:
            if RANK[plan.tasks[d].priority] > RANK[t.priority]:
                errs.append(f"{t.id} ({t.priority}) depends on lower-priority {d} ({plan.tasks[d].priority})")
        if t.status in ("IN_PROGRESS", "COMPLETED") and plan.unmet(t):
            errs.append(f"{t.id} is {t.status} but dependencies are incomplete: {', '.join(plan.unmet(t))}")
        if t.status == "COMPLETED" and len(t.evidence) < MIN_EVIDENCE:
            errs.append(f"{t.id} is COMPLETED without evidence")
        if t.status == "BLOCKED" and not t.note:
            warns.append(f"{t.id} is BLOCKED without a note")
    for r, pri in reqs.items():
        if not cover[r]:
            errs.append(f"requirement {r} ({pri}) has no task")
        elif not any(RANK[t.priority] <= RANK[pri] for t in cover[r]):
            errs.append(f"requirement {r} ({pri}) is only covered by lower-priority tasks")
    for c in plan.avail:
        if len(plan.in_progress(c)) > 1:
            warns.append(f"{c} has {len(plan.in_progress(c))} tasks IN_PROGRESS")
    for w in warns:
        print("WARN :", w)
    for e in errs:
        print("ERROR:", e)
    print(f"{len(plan.tasks)} tasks, {len(reqs)} requirements, {len(errs)} error(s), {len(warns)} warning(s)")
    return 1 if errs else 0


# ----------------------------------------------------------------------------- self-test
def _block(i, owner="AA", pri="P0", status="NOT_STARTED", deps="-", req="FR-X-01", extra=""):
    return (f"```task\nid: {i}\ntitle: Title {i}\nowner: {owner}\nsupport: BB\npriority: {pri}\nstatus: {status}\n"
            f"{extra}depends: {deps}\nrequires: {req}\nest: 60\ndescription: Do {i}\nacceptance:\n  - works\n"
            f"deliverables:\n  - file\n```\n")


def _doc(*blocks, bb="AVAILABLE"):
    return f"# t\n```availability\nAA: AVAILABLE | Alice A\nBB: {bb} | Bob B\n```\n" + "\n".join(blocks)


class SelfTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.todo = str(Path(self.dir.name) / "todo.md")
        self.prd = str(Path(self.dir.name) / "PRD.md")
        Path(self.prd).write_text("| FR-X-01 | a | P0 |\n| FR-X-02 | b | P1 |\n", encoding="utf-8")

    def tearDown(self):
        self.dir.cleanup()

    def put(self, text):
        Path(self.todo).write_text(text, encoding="utf-8")

    def run_cli(self, *argv):
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            rc = main(list(argv) + ["--todo", self.todo, "--prd", self.prd])
        return rc, out.getvalue() + err.getvalue()

    def test_p0_beats_p1_and_order(self):
        self.put(_doc(_block("T0-001", pri="P1"), _block("T0-002", pri="P0")))
        rc, out = self.run_cli("next")
        self.assertEqual(rc, 0)
        self.assertIn("T0-002", out.splitlines()[1])

    def test_incomplete_dependency_never_recommended(self):
        self.put(_doc(_block("T0-001", owner="BB", status="IN_PROGRESS"), _block("T0-002", deps="T0-001")))
        rc, out = self.run_cli("next", "--member", "AA")
        self.assertEqual(rc, 3)
        self.assertIn("waits for T0-001", out)
        self.assertEqual(self.run_cli("start", "T0-002")[0], 2)

    def test_unavailable_owner_skipped_then_available(self):
        self.put(_doc(_block("T0-001", owner="BB"), bb="UNAVAILABLE"))
        rc, out = self.run_cli("next")
        self.assertEqual(rc, 3)
        self.assertIn("UNAVAILABLE", out)
        self.run_cli("availability", "BB", "AVAILABLE")
        self.assertIn("T0-001", self.run_cli("next")[1])

    def test_done_needs_confirm_evidence_and_in_progress(self):
        self.put(_doc(_block("T0-001")))
        self.assertEqual(self.run_cli("done", "T0-001", "--evidence", "ran all the checks ok", "--confirm")[0], 2)
        self.run_cli("start", "T0-001")
        before = Path(self.todo).read_text()
        self.assertEqual(self.run_cli("done", "T0-001")[0], 2)
        self.assertEqual(self.run_cli("done", "T0-001", "--evidence", "short", "--confirm")[0], 2)
        self.assertEqual(self.run_cli("done", "T0-001", "--evidence", "ran all the checks ok")[0], 2)
        self.assertEqual(Path(self.todo).read_text(), before)
        self.assertEqual(self.run_cli("done", "T0-001", "--evidence", "ran all the checks ok", "--confirm")[0], 0)
        self.assertEqual(load(self.todo).tasks["T0-001"].status, "COMPLETED")
        self.assertIn("ACTION: NONE", self.run_cli("next")[1])

    def test_no_duplicate_assignment(self):
        self.put(_doc(_block("T0-001"), _block("T0-002")))
        self.run_cli("start", "T0-001")
        self.assertEqual(self.run_cli("start", "T0-001")[0], 2)
        self.assertEqual(self.run_cli("start", "T0-002")[0], 2)
        rc, out = self.run_cli("next", "--member", "AA")
        self.assertIn("ACTION: RESUME", out)

    def test_malformed_data_detected(self):
        cases = {
            "duplicate": _doc(_block("T0-001"), _block("T0-001")),
            "unknown dependency": _doc(_block("T0-001", deps="T9-999")),
            "cycle": _doc(_block("T0-001", deps="T0-002"), _block("T0-002", deps="T0-001")),
            "status must be": _doc(_block("T0-001", status="DONE")),
            "not a known member": _doc(_block("T0-001", owner="ZZ")),
            "missing field": _doc("```task\nid: T0-001\ntitle: x\n```\n"),
        }
        for needle, text in cases.items():
            with self.subTest(needle):
                self.put(text)
                rc, out = self.run_cli("next")
                self.assertEqual(rc, 1)
                self.assertIn(needle, out)
        with contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(main(["next", "--todo", str(Path(self.dir.name) / "nope.md")]), 1)

    def test_validate_requirement_coverage(self):
        self.put(_doc(_block("T0-001")))
        rc, out = self.run_cli("validate")
        self.assertEqual(rc, 1)
        self.assertIn("FR-X-02", out)
        self.put(_doc(_block("T0-001", req="FR-X-01, FR-X-02")))
        self.assertEqual(self.run_cli("validate")[0], 0)

    def test_reassign_blocks_and_minimal_diff(self):
        self.put(_doc(_block("T0-001", owner="BB", extra="")))
        before = Path(self.todo).read_text().splitlines()
        self.run_cli("reassign", "T0-001", "--to", "AA", "--reason", "BB away")
        t = load(self.todo).tasks["T0-001"]
        self.assertEqual((t.owner, t.support), ("AA", ["BB"]))
        self.run_cli("block", "T0-001", "--reason", "waiting")
        self.assertEqual(self.run_cli("next")[0], 3)
        self.run_cli("unblock", "T0-001")
        self.assertEqual(load(self.todo).tasks["T0-001"].status, "NOT_STARTED")
        changed = [l for l in Path(self.todo).read_text().splitlines() if l not in before]
        self.assertTrue(all(l.startswith(("owner:", "support:", "note:")) for l in changed), changed)

    def test_deterministic(self):
        self.put(_doc(*[_block(f"T0-{i:03d}", owner="AA" if i % 2 else "BB") for i in range(1, 9)]))
        self.assertEqual(self.run_cli("next"), self.run_cli("next"))


def cmd_selftest(a, plan):
    res = unittest.TextTestRunner(verbosity=1, stream=sys.stdout).run(unittest.defaultTestLoader.loadTestsFromTestCase(SelfTest))
    return 0 if res.wasSuccessful() else 1


# ----------------------------------------------------------------------------- CLI
def build_parser():
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--todo", default=str(HERE / "todo.md"), help="path to todo.md")
    common.add_argument("--prd", default=str(HERE / "PRD.md"), help="path to PRD.md")
    p = argparse.ArgumentParser(prog="next_task.py", description="Deterministic task selector for todo.md")
    sub = p.add_subparsers(dest="cmd", required=True)

    def add(name, fn, **kw):
        s = sub.add_parser(name, parents=[common], **kw)
        s.set_defaults(fn=fn)
        return s

    s = add("next", cmd_next, help="recommend the next task")
    s.add_argument("--member")
    s.add_argument("--allow-parallel", action="store_true")
    add("show", cmd_show, help="show a task").add_argument("id")
    s = add("list", cmd_list, help="list tasks")
    s.add_argument("--status", choices=STATUSES)
    s.add_argument("--owner")
    s.add_argument("--phase", type=int)
    s.add_argument("--priority", choices=list(RANK))
    s = add("start", cmd_start, help="mark IN_PROGRESS")
    s.add_argument("id")
    s.add_argument("--allow-parallel", action="store_true")
    s = add("done", cmd_done, help="mark COMPLETED (evidence + --confirm)")
    s.add_argument("id")
    s.add_argument("--evidence")
    s.add_argument("--confirm", action="store_true")
    s = add("block", cmd_block, help="mark BLOCKED")
    s.add_argument("id")
    s.add_argument("--reason")
    add("unblock", cmd_unblock, help="clear BLOCKED").add_argument("id")
    s = add("reopen", cmd_reopen, help="reopen a COMPLETED task")
    s.add_argument("id")
    s.add_argument("--reason")
    s = add("availability", cmd_availability, help="show/set member availability")
    s.add_argument("code", nargs="?")
    s.add_argument("state", nargs="?")
    s = add("reassign", cmd_reassign, help="change primary owner")
    s.add_argument("id")
    s.add_argument("--to", required=True)
    s.add_argument("--reason")
    add("workload", cmd_workload, help="effort per member")
    add("requirements", cmd_requirements, help="requirement satisfaction").add_argument("--unsatisfied", action="store_true")
    add("validate", cmd_validate, help="validate todo.md against PRD.md")
    add("selftest", cmd_selftest, help="run built-in tests")
    return p


def main(argv=None):
    args = build_parser().parse_args(argv)
    try:
        if args.cmd == "selftest":
            return cmd_selftest(args, None)
        return args.fn(args, load(args.todo))
    except DataError as e:
        for line in e.problems:
            print("ERROR:", line, file=sys.stderr)
        return 1
    except Refuse as e:
        print(f"REFUSED: {e}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
