#!/usr/bin/env python3
"""session-handoff · Kimi 新旧会话交接的确定性装载/校验脚本。

两种用法：
  python3 scripts/handoff.py [--root 项目根] [--pretty]   # load（默认）：装载 HANDOFF.md 成承接上下文 JSON
  python3 scripts/handoff.py --check [--root 项目根]      # check：结构校验，RESULT: ALL PASS / FAIL

设计边界：
  - 只做客观可判定的事（定位/时效/结构/首条摘要）；「下一步选哪个、风险是否真存在」等判断留给模型。
  - 项目根定位：`--root` 指定 > git 仓库根 > 当前目录；交接文件固定为项目根唯一 HANDOFF.md。
  - 结构校验内置（四段契约），不依赖任何外部校验器。
  - 只读，不写任何文件。stdlib only，Python ≥ 3.10。

降级阶梯（degrade 是标记不是错误）：
  fatal          --root 指定但目录不存在，无法定位项目
  no_handoff     项目根有、但 HANDOFF.md 尚不存在
  structure_fail 结构校验已跑、判 FAIL（交接文档可能漂移）
  unverified     某项本应执行的校验没跑成（如 git 不可用）——「未核验」≠「判失败」
  stale          交接日期早于最新 commit（未覆盖最近提交）
  ok             一切正常

退出码：load 0=装载成功（含降级）/ 1=致命；check 0=PASS / 1=FAIL 或无文件。
"""
from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
from datetime import datetime
from pathlib import Path

HANDOFF_NAME = "HANDOFF.md"
INVARIANTS_NAME = "HANDOFF_INVARIANTS.md"  # 可选：项目不变量/红线清单，存在则装载时指路
BOOTSTRAP_NAME = "HANDOFF_BOOTSTRAP.md"    # 可选：新会话治理必读清单（一行一路径，# 注释）
H1_TITLE = "# 会话交接文档（HANDOFF）"
REQUIRED_SECTIONS = ["当前进展", "下一步", "验证缺口", "下次会话开始需补读"]

NUM_PREFIX = re.compile(r"^[一二三四五六七八九十]+、\s*|^\d+[.、]\s*")
REG_DATE = re.compile(r"(\d{4}-\d{2}-\d{2})")
REG_SEPARATOR = re.compile(r"^\s*\|[\s\-:|]+\|\s*$")  # 表格分隔行 |---|---|
REG_LIST_ITEM = re.compile(r"^\s*(?:[-*+]|\d+[.、])\s+\S")

# 降级严重度阶梯（headline 取最高者，notes 全量累积）：越靠后越严重。
_SEVERITY = {"ok": 0, "stale": 1, "unverified": 2, "structure_fail": 3, "no_handoff": 4, "fatal": 5}


def _worse(cur: str, cand: str) -> str:
    return cand if _SEVERITY[cand] > _SEVERITY[cur] else cur


def _strip_header(h: str) -> str:
    """剥括号注记与编号前缀，按主题词匹配节：接受 `## 一、当前进展` / `## 1. 当前进展` / `## 当前进展`。"""
    h = re.sub(r"（.*?）|\(.*?\)", "", h).strip()
    return NUM_PREFIX.sub("", h).strip()


def find_root(cli_root: str | None) -> Path | None:
    """项目根：--root 指定 > git 仓库根 > 向上找 .git > 当前目录。--root 无效返回 None（fatal）。"""
    if cli_root:
        p = Path(cli_root).resolve()
        return p if p.is_dir() else None
    try:
        r = subprocess.run(
            ["git", "rev-parse", "--show-toplevel"],
            capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=10,
        )
        if r.returncode == 0 and r.stdout.strip():
            return Path(r.stdout.strip())
    except Exception:
        pass
    for p in [Path.cwd(), *Path.cwd().parents]:
        if (p / ".git").exists():
            return p
    return Path.cwd()


def git(args: list[str], root: Path) -> str:
    """跑 git 子命令，返回 stdout 去尾；任何失败返回空串（不抛，交给上层降级标记）。"""
    try:
        r = subprocess.run(
            ["git", "-C", str(root), *args],
            capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=10,
        )
        return r.stdout.strip() if r.returncode == 0 else ""
    except Exception:
        return ""


def parse_handoff_date(path: Path) -> str | None:
    """取全文前 30 行内第一个 YYYY-MM-DD；失败回退文件 mtime。"""
    try:
        for ln in path.read_text(encoding="utf-8").splitlines()[:30]:
            m = REG_DATE.search(ln)
            if m:
                return m.group(1)
    except Exception:
        pass
    return datetime.fromtimestamp(path.stat().st_mtime).strftime("%Y-%m-%d")


def _section_start(lines: list[str], subject: str) -> int | None:
    return next(
        (i for i, ln in enumerate(lines)
         if (m := re.match(r"^\s*##\s+(.+?)\s*$", ln)) and _strip_header(m.group(1)).startswith(subject)),
        None,
    )


def _section_lines(lines: list[str], subject: str) -> list[str] | None:
    start = _section_start(lines, subject)
    if start is None:
        return None
    body: list[str] = []
    for i in range(start + 1, len(lines)):
        if re.match(r"^\s*##\s", lines[i]):  # 下一个 H2，本节边界
            break
        body.append(lines[i])
    return body


def check_structure(path: Path) -> list[str]:
    """内置四段契约校验（替代原体系的外部 check_docs.py）。返回错误列表，空表即 PASS。"""
    errors: list[str] = []
    text = path.read_text(encoding="utf-8")
    lines = text.splitlines()

    h1 = next((ln.strip() for ln in lines if ln.strip().startswith("#")), None)
    if h1 != H1_TITLE:
        errors.append(f"H1 标题缺失或不符：应为 '{H1_TITLE}'（实际 {h1!r}）")

    if not any(REG_DATE.search(ln) for ln in lines[:30]):
        errors.append("前 30 行内缺少 YYYY-MM-DD 日期（时效比对需要，如 '（截至 2026-09-24）'）")

    headers = [
        _strip_header(m.group(1))
        for ln in lines
        if (m := re.match(r"^\s*##\s+(.+?)\s*$", ln))
    ]
    idx: list[int] = []
    for subj in REQUIRED_SECTIONS:
        k = next((i for i, h in enumerate(headers) if h.startswith(subj)), None)
        if k is None:
            errors.append(f"缺少必需节：'## …{subj}'")
        else:
            idx.append(k)
    if len(idx) == len(REQUIRED_SECTIONS) and idx != sorted(idx):
        errors.append("四段顺序不符，应为：当前进展 → 下一步 → 验证缺口 → 下次会话开始需补读")

    body = _section_lines(lines, "验证缺口")
    if body is not None and not any(REG_LIST_ITEM.match(ln) for ln in body):
        errors.append("§验证缺口 必须至少含一条列项（诚实声明区，禁止“应该没问题”）")

    body = _section_lines(lines, "下次会话开始需补读")
    if body is not None and not any(REG_LIST_ITEM.match(ln) for ln in body):
        errors.append("§下次会话开始需补读 必须至少列出一条待读文件/资料")

    return errors


def _strip_cell(s: str) -> str:
    """把表格行缩成可读摘要：主取第一个有内容的单元格。"""
    cells = [c.strip() for c in s.strip().strip("|").split("|")]
    nonempty = [c for c in cells if c and c not in ("—", "-", "…")]
    return (nonempty[0] if nonempty else s.strip()).rstrip("·：:").strip()[:180]


def _is_table_header(lines: list[str], i: int) -> bool:
    """第 i 行是 `|` 行且其后首个非空行是分隔行 → 表头行（跳过）。"""
    if not lines[i].lstrip().startswith("|"):
        return False
    nxt = next((j for j in range(i + 1, len(lines)) if lines[j].strip()), None)
    return nxt is not None and bool(REG_SEPARATOR.match(lines[nxt]))


def first_item(text: str, subject: str) -> str | None:
    """取某节第一条正文（位置效应首条），用于置顶摘要。感知表格与 ### 子标题。"""
    lines = text.splitlines()
    start = _section_start(lines, subject)
    if start is None:
        return None
    for i in range(start + 1, len(lines)):
        if re.match(r"^\s*##\s", lines[i]):
            break
        s = lines[i].strip()
        if not s or len(s) <= 1:
            continue
        if s.startswith(">") or re.match(r"^\s*###\s", s) or REG_SEPARATOR.match(s):
            continue
        if s.lstrip().startswith("|"):
            if _is_table_header(lines, i):
                continue
            return _strip_cell(s)
        return re.sub(r"^\s*(?:[-*+]|\d+(?:[.、]))\s*", "", s).strip()[:180]
    return None


def collect_bootstrap(root: Path) -> dict:
    """治理层必读清单（约定文件，全部可选）：
    - AGENTS.md（项目规则，新会话必读）
    - HANDOFF_INVARIANTS.md（项目不变量/红线）
    - HANDOFF_BOOTSTRAP.md（新会话治理必读文档列表：一行一相对路径，支持 # 注释与列表写法）
    只检测存在性并列出路径；读取与遵守是模型侧职责（见 SKILL.md Resume 模式「治理层加载」）。
    """
    required: list[dict] = []
    boot = root / BOOTSTRAP_NAME
    if boot.is_file():
        for ln in boot.read_text(encoding="utf-8").splitlines():
            s = ln.strip()
            if not s or s.startswith("#"):
                continue
            s = re.sub(r"^[-*+]\s*", "", s).strip().strip("`")  # 容忍列表/反引号写法
            s = s.split(" #", 1)[0].strip()  # 容忍行尾注释（路径中不得含 " #"）
            if s:
                required.append({"path": s, "exists": (root / s).is_file()})
    return {
        "agents_md": (root / "AGENTS.md").is_file(),
        "invariants": (root / INVARIANTS_NAME).is_file(),
        "bootstrap_file": boot.is_file(),
        "required_reading": required,
        "missing": [r["path"] for r in required if not r["exists"]],
    }


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description=f"装载/校验项目根唯一 {HANDOFF_NAME}")
    ap.add_argument("--check", action="store_true", help="结构校验模式：RESULT: ALL PASS / FAIL")
    ap.add_argument("--root", default=None, help="项目根（默认：git 仓库根，回退当前目录）")
    ap.add_argument("--pretty", action="store_true", help="JSON 加缩进便于人读")
    args = ap.parse_args(argv)

    root = find_root(args.root)
    if root is None:
        out = {"degraded": "fatal", "note": f"--root 指定的目录不存在：{args.root}"}
        print(json.dumps(out, ensure_ascii=False, indent=2 if args.pretty else None))
        return 1

    handoff = root / HANDOFF_NAME

    # ---- check 模式：结构校验，写交接的准出门禁 ----
    if args.check:
        if not handoff.is_file():
            print(f"[FAIL] {HANDOFF_NAME} 不存在于 {root}")
            print("RESULT: FAIL (1 项)")
            return 1
        errors = check_structure(handoff)
        for e in errors:
            print(f"[FAIL] {e}")
        if errors:
            print(f"RESULT: FAIL ({len(errors)} 项)")
            return 1
        print("RESULT: ALL PASS")
        return 0

    # ---- load 模式：装载承接上下文 ----
    if not handoff.is_file():
        print(json.dumps({
            "degraded": "no_handoff",
            "note": f"项目根 {root} 无 {HANDOFF_NAME}，属首次或尚未有里程碑交接",
            "fallback": "直接读项目文档与源码现场核验；别假装有交接",
        }, ensure_ascii=False, indent=2 if args.pretty else None))
        return 0

    # 时效对比：HANDOFF 日期 vs 最新 commit 日期（先校验、后信任）。git 不可用 → 未核验。
    handoff_date = parse_handoff_date(handoff)
    head = git(["log", "-1", "--format=%cd", "--date=short"], root)
    git_checked = bool(head)
    stale_days: int | None = None
    stale = False
    if git_checked and handoff_date:
        try:
            stale_days = (datetime.strptime(head, "%Y-%m-%d") - datetime.strptime(handoff_date, "%Y-%m-%d")).days
            stale = stale_days > 0
        except ValueError:
            stale_days = None

    # 结构预检（内置契约）
    errors = check_structure(handoff)
    structure = {"pass": not errors, "errors": errors}

    # 可选不变量清单：存在则指路，由模型读入并复述（脚本不做关键词判读）
    inv = root / INVARIANTS_NAME
    invariants = {"present": inv.is_file(), "path": INVARIANTS_NAME if inv.is_file() else None}

    # 治理层必读清单（AGENTS.md + 不变量 + HANDOFF_BOOTSTRAP.md），新会话开工前必须加载
    bootstrap = collect_bootstrap(root)

    handoff_text = handoff.read_text(encoding="utf-8")
    resume = {
        "status": first_item(handoff_text, "当前进展") or "(§一 无文本)",
        "next_step": first_item(handoff_text, "下一步") or "(§二 无文本 / 无下一步项)",
        "gap": first_item(handoff_text, "验证缺口") or "(§三 无文本)",
    }

    degrade = "ok"
    degrade_notes: list[str] = []
    if errors:
        degrade = _worse(degrade, "structure_fail")
        degrade_notes.append("结构校验 FAIL → HANDOFF.md 可能漂移，读时逐项与 git/源码核实")
    if not git_checked:
        degrade = _worse(degrade, "unverified")
        degrade_notes.append("git 不可用/非 git 仓库 → 时效未比对，以 HANDOFF 日期 + 现场核验为准")
    elif stale:
        degrade = _worse(degrade, "stale")
        degrade_notes.append(f"HANDOFF 日期 {handoff_date} 早于最新 commit {head}（{stale_days} 天）→ 交接未覆盖最近提交，先 git log 核对")
    if git(["status", "--porcelain"], root):
        degrade_notes.append("工作区有未提交改动 → 交接可能与磁盘实况有出入，留意 git status")
    if bootstrap["missing"]:
        degrade_notes.append(f"治理必读清单 {len(bootstrap['missing'])} 个文件缺失：{bootstrap['missing']} → 开工前须向用户确认（清单漂移或文件被移动）")

    data = {
        "root": str(root),
        "handoff": {"path": HANDOFF_NAME, "date": handoff_date},
        "git": {
            "head": git(["rev-parse", "--short", "HEAD"], root) or None,
            "branch": git(["branch", "--show-current"], root) or None,
            "last_commit_date": head or None,
            "checked": git_checked,
        },
        "freshness": {"checked": git_checked, "stale": stale, "stale_days": stale_days},
        "structure_check": structure,
        "invariants": invariants,
        "bootstrap": bootstrap,  # 治理层必读：AGENTS.md + 不变量 + HANDOFF_BOOTSTRAP.md 清单
        "degraded": degrade,
        "degrade_notes": degrade_notes,
        "resume_snapshot": resume,  # 置顶摘要（位置效应）：先给做到哪/下一步/缺口
        "step": "先完成治理层加载（读 AGENTS.md + bootstrap.required_reading 全部文件，新会话必须遵守完整工程治理体系）；"
                "再读回确认：向用户复述三点（做到哪 / 下一步第一件事 / 最大风险缺口）后再开工；"
                "degrade≠ok 时先按 degrade_notes 对照 git/源码核验；"
                "invariants.present 时先读入并复述项目不变量",
    }
    print(json.dumps(data, ensure_ascii=False, indent=2 if args.pretty else None))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
