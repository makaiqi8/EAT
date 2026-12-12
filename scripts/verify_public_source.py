from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
files = subprocess.check_output(["git", "ls-files"], cwd=ROOT, text=True).splitlines()
errors = []
secret_patterns = (
    rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----",
    rb"github_pat_[A-Za-z0-9_]{20,}",
    rb"gh[pousr]_[A-Za-z0-9]{20,}",
    rb"AKIA[0-9A-Z]{16}",
    rb"AIza[0-9A-Za-z_-]{35}",
)
for name in files:
    relative = Path(name)
    path = ROOT / relative
    if relative.suffix.lower() in {".jks", ".keystore", ".apk", ".zip"}:
        errors.append(f"forbidden tracked artifact: {name}")
    if any(part in {"pb_data", ".test-runs", ".verification", ".toolchain"} for part in relative.parts):
        errors.append(f"forbidden tracked runtime data: {name}")
    if path.is_file() and path.stat().st_size <= 2_000_000:
        data = path.read_bytes()
        for pattern in secret_patterns:
            if re.search(pattern, data):
                errors.append(f"possible secret: {name}")
                break
for name in files:
    if name.startswith(".github/workflows/") and name.endswith((".yml", ".yaml")):
        for number, line in enumerate((ROOT / name).read_text(encoding="utf-8").splitlines(), 1):
            if "uses:" in line and "./" not in line and not re.search(r"@[0-9a-f]{40}(?:\s|$)", line):
                errors.append(f"unpinned action: {name}:{number}")
if "/home/makaiqi" in (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8"):
    errors.append("app/build.gradle.kts contains a machine-specific absolute path")
if errors:
    raise SystemExit("\n".join(errors))
print(f"PUBLIC_SOURCE_OK files={len(files)}")
