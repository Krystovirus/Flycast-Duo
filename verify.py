# SPDX-License-Identifier: GPL-2.0-or-later
import sys, zipfile, re
with zipfile.ZipFile(sys.argv[1]) as apk:
    if apk.testzip(): raise SystemExit("Corrupt APK")
    for name, calls in (("flycast",["live","card","commit","action","status","arm","matchState","ping","quickChat"]),("duovmu",["boot","step","dump","end"])):
        elf=apk.read(f"lib/arm64-v8a/lib{name}.so")
        if elf[:5]!=b"\x7fELF\2" or elf[18:20]!=b"\xb7\0": raise SystemExit("Wrong ABI")
        for call in calls:
            sym=f"Java_com_flycast_emulator_Duo_{call}".encode()
            if sym+b'\0' not in elf: raise SystemExit("Missing "+str(sym))
    lib=apk.read("lib/arm64-v8a/libflycast.so")
    for term in ('msgid "UI Language"', 'Язык интерфейса', 'Устройства Dreamcast'):
        if term.encode() not in lib: raise SystemExit("Russian resource missing: "+term)
    dex=b"".join(apk.read(n) for n in apk.namelist() if re.fullmatch(r"classes\d*\.dex",n))
    for k in (b"panelLanguage",b"guideLanguage",b"com/flycast/emulator/Duo;",b"android/app/Presentation;",b"duovmu",b"com/flycast/emulator/Card;"):
        if k not in dex: raise SystemExit("Missing "+str(k))
    print("PASS: ARM64 Flycast and libEVMU, VMU JNI, Android display and card logic")
