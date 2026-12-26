#!/usr/bin/env python3
"""Changes the copied data before the pictures: LOOK_SET="ui_animations=false accent=PINK", LOOK_DEVICE likewise, LOOK_SQL="update ..."."""
import json
import os
import sqlite3
import sys

data = sys.argv[1]
for variable, name in (("LOOK_SET", "settings"), ("LOOK_DEVICE", "device")):
    path = f"{data}/{name}.json"
    settings = json.load(open(path))
    for pair in os.environ.get(variable, "").split():
        key, value = pair.split("=", 1)
        if value in ("true", "false"):
            settings[key] = {"type": "boolean", "value": value == "true"}
        elif value.lstrip("-").isdigit():
            settings[key] = {"type": "int", "value": int(value)}
        else:
            settings[key] = {"type": "string", "value": value}
    json.dump(settings, open(path, "w"), ensure_ascii=False)
if sql := os.environ.get("LOOK_SQL"):
    db = sqlite3.connect(f"{data}/honmani.db")
    db.executescript(sql)
    db.commit()
