#!/usr/bin/env bash
# Fonts stay available offline. Each family is bundled alongside its original OFL.
set -euo pipefail
cd "$1"
src=https://raw.githubusercontent.com/google/fonts/d50d12f162efc7bde4ce60f64b03949c56c9f317/ofl
mkdir -p app/src/main/res/font app/src/main/assets/licenses
copy_font() {
    curl -fgsSL --retry 3 --connect-timeout 20 --max-time 120 "$src/$1" -o "$2"
    test "$(git hash-object "$2")" = "$3"
}
copy_font 'literata/Literata%5Bopsz%2Cwght%5D.ttf' app/src/main/res/font/literata.ttf 0a81b4984a4a4eb101e0ddc28babc85bb137efef
copy_font 'literata/OFL.txt' app/src/main/assets/licenses/literata.txt 9d3b4e3b1e9068fbda799f57833ff831d05cc271
copy_font 'ptserif/OFL.txt' app/src/main/assets/licenses/ptserif.txt e9f47cb8b582b7277c90c706f1a688348554a2c3
copy_font 'ptserif/PT_Serif-Web-Regular.ttf' app/src/main/res/font/ptserif.ttf 5310691a999658437d6db608b9447d606598753e
copy_font 'ptsans/OFL.txt' app/src/main/assets/licenses/ptsans.txt 7b7cfbee39c52f036f5d8655431c6e4928c2df5c
copy_font 'ptsans/PT_Sans-Web-Regular.ttf' app/src/main/res/font/ptsans.ttf 83a21b724c47127a95e725b5c6bdfa30fcc1a7be
copy_font 'lora/Lora%5Bwght%5D.ttf' app/src/main/res/font/lora.ttf ee1914c3746140523de2940d267ec2215bd85d5b
copy_font 'lora/OFL.txt' app/src/main/assets/licenses/lora.txt d0ce7fe062e60eaa92c4af3ee1bebe81c5141b4e
copy_font 'badscript/BadScript-Regular.ttf' app/src/main/res/font/badscript.ttf 6a2aabeb4b5f7b2d6885fb8b39241c310e383528
copy_font 'badscript/OFL.txt' app/src/main/assets/licenses/badscript.txt 743f23da9797990a1ea749f1a48db5f1214f7321
copy_font 'playfairdisplay/OFL.txt' app/src/main/assets/licenses/playfairdisplay.txt 13153890847ba9bde8a852596d1515261156e474
copy_font 'playfairdisplay/PlayfairDisplay%5Bwght%5D.ttf' app/src/main/res/font/playfairdisplay.ttf 7a09eb71f10622fd083134ac9ed46f59b21bee18
copy_font 'oswald/OFL.txt' app/src/main/assets/licenses/oswald.txt 4d4e319b6114be0174e6de5d8090408f78dc65b8
copy_font 'oswald/Oswald%5Bwght%5D.ttf' app/src/main/res/font/oswald.ttf d1a3b9cb1325bf20b3a06ef9849d21c411212a3b
copy_font 'ruslandisplay/OFL.txt' app/src/main/assets/licenses/ruslandisplay.txt 73e4f76ad1d679689d812dbbfbc053103e4427a3
copy_font 'ruslandisplay/RuslanDisplay-Regular.ttf' app/src/main/res/font/ruslandisplay.ttf ab8bbc2c7a25b0717ceb4787347d8655fb3d9ece
