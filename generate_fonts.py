#!/usr/bin/env python3
"""Refresh the picker catalog with python3 generate_fonts.py [GOOGLE_FONTS_API_KEY]."""
import json
import sys
import urllib.request
from pathlib import Path
from tempfile import NamedTemporaryFile

OUTPUT = Path(__file__).parent / "app/src/main/assets/google_fonts.json"


def catalog(raw):
    items = json.loads(raw)["items"]
    if not isinstance(items, list) or not items:
        raise ValueError("Missing fonts")
    result = []
    families = set()
    for item in items:
        family, category, subsets = item["family"], item["category"], item["subsets"]
        if not all(isinstance(field, str) and field.strip() for field in (family, category)):
            raise ValueError("Invalid font metadata")
        if family in families or not isinstance(subsets, list) or not all(
            isinstance(subset, str) for subset in subsets
        ):
            raise ValueError(f"Invalid entry for {family}")
        families.add(family)
        result.append(dict(family=family, subsets=subsets, category=category))
    return {"items": result}


def save(raw):
    data = catalog(raw)
    with NamedTemporaryFile("w", dir=OUTPUT.parent, delete=False) as tmp:
        json.dump(data, tmp, separators=(",", ":"))
    Path(tmp.name).replace(OUTPUT)
    print(f"Wrote {len(data['items'])} fonts to {OUTPUT}")


if __name__ == "__main__":
    key = sys.argv[1] if len(sys.argv) > 1 else input("API key: ").strip()
    url = f"https://www.googleapis.com/webfonts/v1/webfonts?key={key}&sort=popularity"
    with urllib.request.urlopen(url, timeout=30) as response:
        save(response.read())
