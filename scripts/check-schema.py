#!/usr/bin/env python3
"""Compara las columnas del último esquema exportado por Room con Documentation/sql/DDL.sql.

Uso: python3 scripts/check-schema.py
Sale con código 1 si alguna tabla de Room no coincide con el DDL documentado (ADR-002).
"""
import glob
import json
import os
import sqlite3
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
schemas = glob.glob(os.path.join(ROOT, "android/app/schemas/com.regtime.data.db.AppDatabase/*.json"))
if not schemas:
    sys.exit("No hay esquemas exportados; compila la app primero.")
latest = max(schemas, key=lambda p: int(os.path.basename(p).split(".")[0]))

entities = json.load(open(latest))["database"]["entities"]
ddl = sqlite3.connect(":memory:")
ddl.executescript(open(os.path.join(ROOT, "Documentation/sql/DDL.sql")).read())

errors = 0
for entity in entities:
    table = entity["tableName"]
    room_cols = {f["columnName"] for f in entity["fields"]}
    ddl_cols = {row[1] for row in ddl.execute(f"PRAGMA table_info({table})")}
    if not ddl_cols:
        print(f"{table}: no existe en el DDL")
        errors += 1
    elif room_cols != ddl_cols:
        print(f"{table}: solo Room {sorted(room_cols - ddl_cols)} · solo DDL {sorted(ddl_cols - room_cols)}")
        errors += 1

print(f"{os.path.basename(latest)}: {len(entities)} tablas, {errors} con diferencias")
sys.exit(1 if errors else 0)
