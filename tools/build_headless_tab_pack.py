from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

root = Path(__file__).resolve().parents[1]
source = root / "resourcepacks/headless-tab-1.21.11"
output = root / "target/MineNight-Headless-Tab-1.21.11.zip"
output.parent.mkdir(parents=True, exist_ok=True)
with ZipFile(output, "w", compression=ZIP_DEFLATED) as archive:
    for path in sorted(source.rglob("*")):
        if path.is_file() and path.name != "README.md":
            archive.write(path, path.relative_to(source).as_posix())
with ZipFile(output) as archive:
    assert archive.testzip() is None
    assert "pack.mcmeta" in archive.namelist()
print(output)
