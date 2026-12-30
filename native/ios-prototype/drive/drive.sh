#!/bin/bash
# PROTOTYPE for #763. Builds the drive and runs it for A and B at once, two tests to a simulator.
cd "$(dirname "$0")/.."
(cd drive && xcodegen -q && xcodebuild build-for-testing -project Drive.xcodeproj -scheme Drive -destination 'generic/platform=iOS Simulator' -derivedDataPath ../build/dd -quiet 2>&1 | grep -E "error:")
r=$(ls build/dd/Build/Products/*.xctestrun | head -1)
one() {
  xcrun simctl boot "$2" 2>/dev/null; xcrun simctl bootstatus "$2" >/dev/null; xcrun simctl install "$2" build/KettleProto.app
  xcodebuild test-without-building -xctestrun "$r" -destination "platform=iOS Simulator,name=$2" -only-testing:"Drive/$1/$3" -only-testing:"Drive/$1/$4" >"build/$1$3.log" 2>&1
  grep -E "^DRIVE|error:" "build/$1$3.log" | awk '!x[$0]++' >"build/$1$3.out"
}
rm -f build/*.out build/*.log
if [ "${1:-}" = flick ]; then
  one Flick "iPhone 17" testOff testOff & one Flick "iPhone 18 Pro" testOn testOn & wait; cat build/*.out; exit
fi
if [ "${1:-}" = theme ]; then one Theme "iPhone 17" testDark testDark; cat build/*.out; exit; fi
if [ "${1:-}" = rest ]; then
  one A "iPhone 17" testRest testRest & one B "iPhone 18 Pro" testRest testRest & wait; cat build/*.out; exit
fi
if [ "${1:-}" = run ]; then
  one A "iPhone 17" testRunner testRunner & one B "iPhone 18 Pro" testRunner testRunner &
  one A "iPhone 17e" testSwipe testSwipe & sleep 1
  xcrun simctl io "iPhone 17e" recordVideo --codec h264 --force build/swipe.mp4 2>/dev/null & rec=$!
  sleep 40; kill -INT $rec; wait; cat build/*.out; exit
fi
one A "iPhone 17" testSheet testUnsaved & one A "iPhone 17e" testSwipe testRunner &
one B "iPhone 18 Pro" testSheet testUnsaved & one B "iPhone Air" testSwipe testRunner & wait
cat build/*.out
