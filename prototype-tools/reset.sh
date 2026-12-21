#!/usr/bin/env bash
set -eu
OUT=${OUT:?set OUT to a scratch directory}; A=~/Library/Android/sdk/platform-tools/adb; P=com.casco.kettle.dev
$A shell am force-stop $P
$A push -q "$OUT/dev-backup.tar" /data/local/tmp/dev-backup.tar
$A shell "run-as $P sh -c 'cd /data/data/$P && rm -rf files/exercise-tracker no_backup/runner && tar -xf /data/local/tmp/dev-backup.tar && sync'"
sleep 2
$A shell run-as $P wc -c files/exercise-tracker/exercises.yaml
$A shell run-as $P ls files/exercise-tracker/sessions no_backup/runner
