#!/usr/bin/env python3
"""Hand-roll the Fabric mod jar from build26/classes + src/main/resources.

Usage: python3 tools/build-jar.py [output.jar]
Default output: build26/humanpvp-<version>.jar (version from gradle.properties).
"""
import json
import pathlib
import re
import struct
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent

props = (ROOT / "gradle.properties").read_text()
version = re.search(r"^mod_version=(.+)$", props, re.M).group(1).strip()
out = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build26" / f"humanpvp-{version}.jar"

classes = sorted((ROOT / "build26" / "classes").rglob("*.class"))
assert classes, "no class files - run: node tools/compile.mjs"
for c in classes:
    d = c.read_bytes()
    assert d[:4] == b"\xca\xfe\xba\xbe", f"bad magic: {c}"
majes = {struct.unpack_from(">H", c.read_bytes(), 6)[0] for c in classes}

# fabric.mod.json with ${version} substituted (gradle processResources equivalent)
fm_text = (ROOT / "src/main/resources/fabric.mod.json").read_text().replace("${version}", version)
json.loads(fm_text)

def wrap(line: str):
    out_lines = []
    while len(line.encode()) > 71:
        out_lines.append(line[:71])
        line = " " + line[71:]
    out_lines.append(line)
    return out_lines

manifest_lines = []
for l in ["Manifest-Version: 1.0", f"Created-By: tools/build-jar.py (version {version})"]:
    manifest_lines.extend(wrap(l))

with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("META-INF/MANIFEST.MF", "\n".join(manifest_lines) + "\n\n")
    z.writestr("fabric.mod.json", fm_text)
    z.write(ROOT / "src/main/resources/humanpvp.mixins.json", "humanpvp.mixins.json")
    z.write(ROOT / "src/main/resources/assets/humanpvp/lang/en_us.json",
            "assets/humanpvp/lang/en_us.json")
    for c in classes:
        z.write(c, str(c.relative_to(ROOT / "build26" / "classes")))

# verify
with zipfile.ZipFile(out) as z:
    assert z.testzip() is None
    names = z.namelist()
    assert "fabric.mod.json" in names and "humanpvp.mixins.json" in names
    mc = z.read("com/idcmcpvp/humanpvp/mixin/MinecraftClientMixin.class")
    # @Mixin must live in RuntimeInvisibleAnnotations (Retention.CLASS), @Inject visible
    assert b"RuntimeInvisibleAnnotations" in mc, "@Mixin attribute missing"
    assert b"RuntimeVisibleAnnotations" in mc, "@Inject attribute missing"
    assert b"startAttack" in mc and b"startUseItem" in mc

print(f"wrote {out} ({out.stat().st_size} bytes, {len(names)} entries, class majors {majes})")
