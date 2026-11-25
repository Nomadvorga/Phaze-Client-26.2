"""Import authored metadata for modules added after the original 26.2 snapshot.

Only explicitly listed modules are updated; existing setting IDs stay stable.
Run with Python 3 and optionally the path to the 1.21.4 source project.
"""
import json
import hashlib
import os
import re
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT.parent / "Phaze Client"
MODULES = SOURCE / "src/main/java/vorga/phazeclient/implement/features/modules"
RESOURCE = ROOT / "src/main/resources/assets/phaze/gui"
NAMES = [
    "TntCountdown", "ShinyPots", "KillSounds", "LowHealthWarning", "ChunkBorders",
    "Waypoints", "GlintColorizer", "OldAnimations", "ThreeDSkins", "WaveCapes",
    "PackOrganizer", "KillStreakHud", "PackDisplayHud", "BossBarHud",
    "DirectionHud", "PaperDoll", "TabEditor", "NametagHud",
]


def read(name):
    return json.loads((RESOURCE / name).read_text(encoding="utf-8"))


def write(name, value):
    path = RESOURCE / name
    payload = (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    # A partial/truncated write can leave NUL-filled resources on this workspace.
    # Flush a sibling temporary file before replacement, then verify actual bytes.
    with tempfile.NamedTemporaryFile(dir=path.parent, prefix=path.name + ".", suffix=".tmp", delete=False) as stream:
        temporary = Path(stream.name)
        stream.write(payload)
        stream.flush()
        os.fsync(stream.fileno())
    try:
        os.replace(temporary, path)
        actual = path.read_bytes()
        if b"\0" in actual or hashlib.sha256(actual).digest() != hashlib.sha256(payload).digest():
            raise OSError(f"Catalogue read-back mismatch: {path}")
    finally:
        temporary.unlink(missing_ok=True)


def strings(text):
    return [json.loads('"' + s + '"') for s in re.findall(r'"((?:[^"\\]|\\.)*)"', text)]


def number(text):
    text = text.strip().rstrip("fFdDlL")
    if text.startswith("0x"):
        value = int(text, 16)
        return value - 2**32 if value >= 2**31 else value
    value = float(text)
    return int(value) if value.is_integer() else value


def declaration(text):
    # Anonymous setting overrides contain semicolons in their method bodies.
    depth = 0
    quoted = False
    escaped = False
    for index, char in enumerate(text):
        if quoted:
            if escaped:
                escaped = False
            elif char == "\\":
                escaped = True
            elif char == '"':
                quoted = False
        elif char == '"':
            quoted = True
        elif char == "{":
            depth += 1
        elif char == "}":
            depth -= 1
        elif char == ";" and depth == 0:
            return text[:index]
    raise ValueError("Unterminated setting declaration")


metadata = read("legacy_modules.json")
snapshot = read("legacy_settings.json")
options = read("legacy_select_options.json")
details = read("port_setting_details.json")
for name in NAMES:
    paths = list(MODULES.rglob(name + ".java"))
    if len(paths) != 1:
        raise SystemExit(f"Expected one source for {name}, got {paths}")
    source = paths[0].read_text(encoding="utf-8")
    constants = dict(re.findall(r'public\s+static\s+final\s+String\s+(\w+)\s*=\s*"([^"]*)"', source))

    def authored_strings(expression):
        # PaperDoll enumerations refer to named Java string constants.
        for constant, value in constants.items():
            expression = re.sub(r'\b' + re.escape(constant) + r'\b', json.dumps(value), expression)
        return strings(expression)

    identity = re.search(r'super\("([^"]+)",\s*"([^"]+)"', source)
    module_id, title = identity.groups()
    category = "HUD" if paths[0].parent.name == "hud" else "OTHER"
    icon = re.search(r'getIcon\(\)\s*\{\s*return\s*"([^"]+)"', source).group(1)
    description = re.search(r'getDescription\(\)\s*\{\s*return\s*"([^"]+)"', source).group(1)
    meta = dict(id=module_id, name=title, description=description, category=category, icon=icon, visible=True)
    metadata = [m for m in metadata if m["id"] != module_id] + [meta]
    data = dict(enabled=name == "PackOrganizer", key=0, settings={})
    rectangular = category == "HUD" and name != "TabEditor"
    if rectangular:
        pos = re.search(r'super\("[^"]+",\s*"[^"]+",\s*([\d.]+)[fF]?,\s*([\d.]+)[fF]?,\s*([\d.]+)[fF]?', source)
        x, y, scale = map(float, pos.groups())
        data.update(hud_x=x, hud_y=y, hud_x_ratio=x / 960, hud_y_ratio=y / 540, hud_scale=scale)
        if name not in ("BossBarHud", "PaperDoll"):
            data["settings"].update(snapshot["modules"]["fps_hud"]["settings"])
            data["settings"].pop("Reverse Order", None)
            if name == "PackDisplayHud":
                data["settings"]["Corner Rounding"] = 4
            if name == "NametagHud":
                data["settings"]["Background Opacity"] = 100
    # Capture field declarations, including fluent chains and anonymous settings.
    fields = re.split(r'\bpublic\s+final\s+(\w+Setting)\s+(\w+)\s*=\s*new\s+\w+Setting\s*\(', source)
    group = ""
    for index in range(1, len(fields), 3):
        kind, field, body = fields[index:index + 3]
        body = declaration(body)
        labels = strings(body)
        if not labels:
            continue
        label = labels[0]
        if kind == "SectionSetting":
            group = label
            continue
        if kind == "WaypointListSetting":
            continue  # The list is persisted independently by the waypoint store.
        key = label
        if module_id == "chunk_borders" and label == "Line Thickness":
            key = {"gridThickness": "Grid Line Thickness", "innerThickness": "Inner Line Thickness",
                   "outerThickness": "Outer Line Thickness"}[field]
        selected = re.findall(r'\.selected\(([^)]*)\)', body)
        assigned = re.findall(r'\.setValue\((true|false|[-\d.]+[fF]?)\)', body)
        if kind == "BooleanSetting":
            value = assigned[0] == "true" if assigned else False
        elif kind == "ValueSetting":
            value = number(assigned[-1]) if assigned else 0
        elif kind == "ColorSetting":
            match = re.search(r'\.value\((0x[\da-fA-F]+|[-\d]+)\)', body)
            value = number(match.group(1))
        elif kind == "SelectSetting":
            enum = re.search(r'\.value\(([^;]*?)\)', body, re.S)
            choices = authored_strings(enum.group(1))
            options[module_id + "|" + key] = choices
            value = authored_strings(selected[-1])[0] if selected else choices[0]
        else:
            raise SystemExit(f"Unhandled setting {name}.{field}: {kind}")
        data["settings"][key] = value
        detail = dict(kind=kind.removesuffix("Setting").upper(), label=label, section=group)
        bounds = re.search(r'\.range\(([-\d.]+[fF]?),\s*([-\d.]+[fF]?)\)', body)
        step = re.search(r'\.step\(([-\d.]+[fF]?)\)', body)
        if bounds:
            detail.update(min=number(bounds.group(1)), max=number(bounds.group(2)), step=number(step.group(1)) if step else 1)
        # Keep existing native 26.2 profiles valid when the authored Tab Editor
        # label changed. The codec can import/export both old and current labels.
        tab_aliases = {
            "Highlight Own Name On Tab": ("Highlight Own Name", "tab_hud.highlight-own-name.2"),
            "Move Self To Top": ("Show Self On Top", "tab_hud.show-self-on-top.3"),
            "Add Shadow for Name": ("Text Shadow", "tab_hud.text-shadow.0"),
            "Dynamic Ping Number": ("Dynamic Ping Color", "tab_hud.dynamic-ping-color.6"),
            "Ping Number Shadow": ("Ping Number Shadow", "tab_hud.ping-number-shadow.5"),
        }
        if module_id == "tab_hud" and key in tab_aliases:
            qualified, legacy_id = tab_aliases[key]
            detail.update(qualifiedName=qualified, legacyId=legacy_id)
            details[module_id + "|" + qualified] = detail.copy()
        details[module_id + "|" + key] = detail
    if name == "TabEditor":
        for label, rgb in re.findall(r'pingColorSetting\("([^"]+)",\s*(0x[\da-fA-F]+)\)', source):
            data["settings"][label] = number(rgb)
            details[module_id + "|" + label] = dict(kind="COLOR", label=label, section="Ping Options")
    snapshot["modules"][module_id] = data

write("legacy_modules.json", metadata)
write("legacy_settings.json", snapshot)
write("legacy_select_options.json", options)
write("port_setting_details.json", details)
print(f"Imported {len(NAMES)} modules and {len(details)} settings from {SOURCE}")
