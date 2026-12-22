# SPDX-License-Identifier: GPL-2.0-or-later
"""Check all upstream messages, context, plurals, format arguments and Android resources."""
import ast
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def messages(path):
    result = {}
    for block in re.split(r'\n\s*\n', path.read_text(encoding="utf-8").strip()):
        fields = {}
        for line in block.splitlines():
            if line.startswith('#'):
                continue
            if line.startswith('"'):
                fields[field] += ast.literal_eval(line)
            else:
                field, value = line.split(' ', 1)
                assert field not in fields, (path, line)
                fields[field] = ast.literal_eval(value)
        if not fields.get("msgid"):
            continue
        key = (fields.get("msgctxt"), fields["msgid"])
        assert key not in result, key
        result[key] = fields
    return result


def formats(s):
    return re.findall(r"%[-+ #0]*[0-9]*(?:\.[0-9]+)?[hl]*[dicsufxX]", s.replace("%%", ""))


base = Path(sys.argv[1]) if len(sys.argv)>1 else None
reference = messages(base/"flycast.pot" if base else Path("upstream/resources/i18n/flycast.pot"))
ru = messages(Path("native/ru.po"))
assert reference.keys() <= ru.keys(), reference.keys()-ru.keys()
for key, entry in ru.items():
    plural = entry.get("msgid_plural")
    if key in reference:
        assert reference[key].get("msgid_plural") == plural, key
    for i in range(3 if plural else 1):
        translated = entry[f"msgstr[{i}]" if plural else "msgstr"]
        original = plural if i else key[1]
        assert translated.strip() and formats(original)==formats(translated), (original, translated)


def resources(path):
    items = ET.parse(path).findall("string")
    keys = {item.attrib["name"] for item in items if item.text}
    assert len(items) == len(keys)
    return keys


english = base/"strings.xml" if base else Path("upstream/shell/android-studio/flycast/src/main/res/values/strings.xml")
android = resources(Path("native/strings-ru.xml"))
assert android == resources(english)
print(f"PASS: {len(ru)} Russian messages cover {len(reference)} upstream messages and {len(android)} Android strings")
