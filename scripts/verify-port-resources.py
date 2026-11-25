"""Fail fast on damaged sources, invalid catalog entries and missing runtime assets."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1]
resources = root / "src/main/resources"
errors = []
for directory in [root / "src/main/java/vorga/phazeclient/gui26", root / "src/portSmoke", root / "scripts"]:
    for path in directory.rglob("*"):
        if path.is_file() and path.suffix in {".java", ".py", ".json"}:
            if b"\0" in path.read_bytes():
                errors.append(f"NUL bytes in {path.relative_to(root)}")
for path in resources.rglob("*.json"):
    if "pulsecosmetics" in path.parts:
        continue  # Imported author models may contain comments; their loader handles them.
    try:
        json.loads(path.read_text(encoding="utf-8-sig"))
    except (ValueError, UnicodeError) as error:
        errors.append(f"Invalid JSON {path.relative_to(root)}: {error}")

try:
    gui = resources / "assets/phaze/gui"
    catalog = json.loads((gui / "legacy_modules.json").read_text(encoding="utf-8"))
    settings = json.loads((gui / "legacy_settings.json").read_text(encoding="utf-8"))["modules"]
    atlas_ids = {icon["id"] for icon in json.loads((resources / "assets/phaze/msdf/ui_icons.json").read_text(encoding="utf-8"))["icons"]}
    ids = set()
    for module in catalog:
        module_id = module["id"]
        if module_id in ids:
            errors.append(f"Duplicate module {module_id}")
        ids.add(module_id)
        if module_id not in settings:
            errors.append(f"No settings document for {module_id}")
        icon = resources / "assets/phaze/textures/modules" / module["icon"]
        if module.get("visible") and not icon.is_file() and "phaze:textures/modules/" + module["icon"] not in atlas_ids:
            errors.append(f"Missing icon for {module_id}: {icon.name}")
    sounds = json.loads((resources / "assets/phaze/sounds.json").read_text(encoding="utf-8"))
    for event, definition in sounds.items():
        for sound in definition.get("sounds", []):
            if isinstance(sound, dict):
                if sound.get("type") == "event":
                    continue
                sound = sound["name"]
            namespace, name = sound.split(":", 1) if ":" in sound else ("phaze", sound)
            if not (resources / "assets" / namespace / "sounds" / (name + ".ogg")).is_file():
                errors.append(f"Missing sound asset {event}: {sound}")
    mixins = json.loads((resources / "phazeclient.mixins.json").read_text(encoding="utf-8"))
    for name in mixins["client"]:
        name = name.split("$", 1)[0].replace(".", "/")
        if not (root / "src/main/java/vorga/phazeclient/gui26/mixin" / (name + ".java")).is_file():
            errors.append(f"Missing mixin source {name}")
except (ValueError, KeyError, OSError) as error:
    errors.append(str(error))

if errors:
    raise SystemExit("\n".join(errors))
print(f"PASS: source integrity, resource JSON, {len(ids)} catalog modules, icons, sounds and mixin registration")
