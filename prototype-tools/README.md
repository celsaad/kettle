PROTOTYPE (#660, #661) tooling: throwaway, on prototype branches only. Drives the `Resizable_API_37`
AVD over adb (export ANDROID_ADB_SERVER_PORT=5039 first) and builds contact sheets.

- backup.sh: tar the .dev app's files/ and no_backup/ to $OUT/dev-backup.tar
- reset.sh: force-stop, restore that tar on device, sync, and print the library's size
- runner-capture.sh <label>: run the runner's steps per variant (VARIANTS="A B C"), screenshots to $OUT/shots-661/<label>
- montage.swift: contact sheet, `swiftc -O montage.swift -o montage`, then `montage out.png <tileHeight> <cols> in.png...`
