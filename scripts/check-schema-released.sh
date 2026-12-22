#!/usr/bin/env bash
# Release gate: the database version of this bundle must be frozen in app/schemas/released.txt,
# because whoever installs the bundle keeps their data in it.
set -euo pipefail
cd "$(dirname "$0")/.."
schema="$(ls app/schemas/app.honmani.reader.data.HonmaniDatabase/*.json | sort -V | tail -1)"
version="$(basename "$schema" .json)"
hash="$(jq -r .database.identityHash "$schema")"
if ! grep -qx "$version $hash" app/schemas/released.txt; then
    echo "::error::Database version $version ($hash) is not in app/schemas/released.txt: add the line \"$version $hash\" and commit it, then release."
    exit 1
fi
echo "Database version $version is frozen."
