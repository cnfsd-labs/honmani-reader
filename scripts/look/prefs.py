#!/usr/bin/env python3
"""Turns an Android preferences file into the desktop app's: prefs.py <in.xml> <out.json>"""
import json
import sys
import xml.etree.ElementTree as ET

out = {}
for e in ET.parse(sys.argv[1]).getroot():
    name = e.get("name")
    if e.tag == "string":
        out[name] = {"type": "string", "value": e.text or ""}
    elif e.tag == "set":
        out[name] = {"type": "stringSet", "value": [s.text or "" for s in e]}
    else:
        value = e.get("value")
        out[name] = {"type": e.tag, "value": value == "true" if e.tag == "boolean" else float(value) if e.tag == "float" else int(value)}
json.dump(out, open(sys.argv[2], "w"), ensure_ascii=False, indent=1)
