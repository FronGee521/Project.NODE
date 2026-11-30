#!/usr/bin/env python3
"""Fast, offline validation for the PROJECT NODE Android source tree."""
from __future__ import annotations

import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ANDROID = "http://schemas.android.com/apk/res/android"


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"FAIL: {message}")
    print(f"PASS: {message}")


def main() -> None:
    required_files = [
        "settings.gradle.kts",
        "build.gradle.kts",
        "app/build.gradle.kts",
        "app/src/main/AndroidManifest.xml",
        "app/src/main/assets/quests.json",
        "app/src/main/java/com/projectnode/app/NodeModels.kt",
        "app/src/main/java/com/projectnode/app/NodeRepository.kt",
        "app/src/main/java/com/projectnode/app/NodeViewModel.kt",
        "app/src/main/java/com/projectnode/app/NodeScreens.kt",
        "app/src/main/java/com/projectnode/app/MainActivity.kt",
        "app/src/main/java/com/projectnode/app/NodeReminderWorker.kt",
        "app/src/main/java/com/projectnode/app/NodeReminderScheduler.kt",
        "app/src/main/res/drawable-nodpi/node_logo.png",
    ]
    for relative in required_files:
        require((ROOT / relative).is_file(), f"required file: {relative}")

    xml_files = sorted(ROOT.rglob("*.xml"))
    for path in xml_files:
        ET.parse(path)
    require(bool(xml_files), f"XML resources parse ({len(xml_files)} files)")

    manifest = ET.parse(ROOT / "app/src/main/AndroidManifest.xml").getroot()
    app = manifest.find("application")
    require(app is not None, "manifest contains application")
    require(app.attrib.get(f"{{{ANDROID}}}icon") == "@drawable/node_logo", "launcher uses supplied NODE logo")
    activity = app.find("activity")
    require(activity is not None and activity.attrib.get(f"{{{ANDROID}}}exported") == "true", "launcher activity is exported")

    catalog = json.loads((ROOT / "app/src/main/assets/quests.json").read_text(encoding="utf-8"))
    quests = catalog.get("quests", [])
    require(len(quests) >= 3, "quest catalog contains at least three entries")
    ids = [quest["id"] for quest in quests]
    require(len(ids) == len(set(ids)), "quest IDs are unique")
    valid_types = {"console", "credits", "feed", "clean", "antivirus", "terminal_open", "flip", "shake"}
    for quest in quests:
        require(quest["type"] in valid_types, f"quest type valid: {quest['id']}")
        require(int(quest["target"]) > 0 and int(quest["reward"]) >= 0, f"quest values valid: {quest['id']}")

    view_model = (ROOT / "app/src/main/java/com/projectnode/app/NodeViewModel.kt").read_text(encoding="utf-8")
    for command in ("/help", "/stat", "/feed", "/clean", "/flip", "/code", "/ping", "/lag", "/bsod"):
        require(command in view_model, f"terminal command present: {command}")
    require("onAppBackground()" in view_model and "onAppForeground()" in view_model, "foreground/offline lifecycle hooks present")
    require("streakFreezeTokens" in view_model and "NodeReminderScheduler.update" in view_model, "streak protection and reminders present")
    print("\nPROJECT NODE static verification completed.")


if __name__ == "__main__":
    main()
