from pathlib import Path
import hashlib
import json
import os
import shutil
import zipfile

ROOT = Path('/home/makaiqi/projects/EAT')
DELIVERABLES = ROOT / 'deliverables'
SOURCE_ZIP = DELIVERABLES / 'EAT-source.zip'
APK = DELIVERABLES / 'EAT-debug.apk'

ROOT_FILES = {
    '.gitignore',
    'AGENTS.md',
    'HANDOFF.md',
    'HANDOFF_BOOTSTRAP.md',
    'HANDOFF_INVARIANTS.md',
    'LICENSE',
    'SECURITY.md',
    'README.md',
    'settings.gradle.kts',
    'build.gradle.kts',
    'gradle.properties',
    'gradlew',
    'gradlew.bat',
    'app/build.gradle.kts',
    'app/proguard-rules.pro',
}
SOURCE_DIRS = (
    '.github',
    'app/src',
    'app/schemas',
    'backend/pb_hooks',
    'backend/pb_migrations',
    'backend/tests',
    'docs',
    'gradle',
    'scripts',
    'verification',
    'tools',
)
FORBIDDEN_PARTS = {
    '.git',
    '.toolchain',
    '.gradle',
    '.gradle-home',
    '.home',
    '.android',
    '.kotlin',
    '.tmp',
    '.verification',
    '.npm-cache',
    'node_modules',
    'build',
    '__pycache__',
    'deliverables',
    'pb_data',
    'pb_public',
    '.test-runs',
    'UI参考',
    '业务功能需求参考',
}
FORBIDDEN_SUFFIXES = {'.log', '.db', '.db-shm', '.db-wal', '.apk', '.zip', '.pyc'}


def forbidden(path: Path) -> bool:
    parts = set(path.parts)
    return bool(parts & FORBIDDEN_PARTS) or path.suffix in FORBIDDEN_SUFFIXES


def source_files():
    files = {path for name in ROOT_FILES if (path := ROOT / name).is_file()}
    for directory in SOURCE_DIRS:
        base = ROOT / directory
        if not base.is_dir():
            raise RuntimeError(f'Missing required source directory: {directory}')
        files.update(path for path in base.rglob('*') if path.is_file())
    return sorted((path for path in files if not forbidden(path.relative_to(ROOT))), key=lambda path: path.as_posix())


def write_source_zip(files):
    temp = DELIVERABLES / '.EAT-source.zip.tmp'
    with zipfile.ZipFile(temp, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for path in files:
            relative = path.relative_to(ROOT)
            info = zipfile.ZipInfo(relative.as_posix(), date_time=(2026, 12, 12, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = (0o755 if path.name in {'gradlew', 'gradlew.bat'} or path.suffix == '.sh' else 0o644) << 16
            archive.writestr(info, path.read_bytes())
    os.replace(temp, SOURCE_ZIP)


def verify_source_zip(files):
    expected = {
        'app/src/main/java/com/mashangkaifan/eat/data/AppRepository.kt',
        'app/src/main/java/com/mashangkaifan/eat/data/local/Migrations.kt',
        'app/schemas/com.mashangkaifan.eat.data.local.EatDatabase/3.json',
        'backend/pb_hooks/eat_auth.pb.js',
        'backend/pb_hooks/eat_kitchen_routes.pb.js',
        'backend/pb_migrations/1765587600_slice_c_isolation.pb.js',
        'backend/tests/test_slice_a.py',
        'docs/VALIDATION.md',
        'scripts/package_deliverables.py',
        'scripts/package-deliverables.sh',
    }
    with zipfile.ZipFile(SOURCE_ZIP) as archive:
        names = set(archive.namelist())
        missing = expected - names
        if missing:
            raise RuntimeError(f'Missing expected source entries: {sorted(missing)}')
        for name in names:
            path = Path(name)
            if forbidden(path):
                raise RuntimeError(f'Forbidden source entry: {name}')
            if name.startswith('/') or '..' in path.parts:
                raise RuntimeError(f'Unsafe source entry: {name}')
        if len(names) != len(files):
            raise RuntimeError(f'Unexpected entry count: {len(names)} != {len(files)}')
        return len(names)


def sha256(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    DELIVERABLES.mkdir(exist_ok=True)
    built_apk = ROOT / 'app/build/outputs/apk/debug/app-debug.apk'
    if not built_apk.is_file():
        raise RuntimeError('Current Debug APK is missing; build first')
    shutil.copyfile(built_apk, APK)
    files = source_files()
    write_source_zip(files)
    entries = verify_source_zip(files)
    apk_hash = sha256(APK)
    source_hash = sha256(SOURCE_ZIP)
    (DELIVERABLES / 'SHA256SUMS.txt').write_text(
        f'{apk_hash}  EAT-debug.apk\n{source_hash}  EAT-source.zip\n',
        encoding='utf-8',
    )
    print(json.dumps({
        'apk': {'path': str(APK), 'sha256': apk_hash, 'bytes': APK.stat().st_size},
        'source': {'path': str(SOURCE_ZIP), 'sha256': source_hash, 'bytes': SOURCE_ZIP.stat().st_size, 'entries': entries},
    }, ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
