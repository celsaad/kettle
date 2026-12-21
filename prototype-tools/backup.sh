#!/usr/bin/env bash
set -eu
OUT=${OUT:?set OUT to a scratch directory}; A=~/Library/Android/sdk/platform-tools/adb; P=com.casco.kettle.dev
$A exec-out run-as $P tar -cf - files no_backup > "$OUT/dev-backup.tar"
tar -tvf "$OUT/dev-backup.tar"
