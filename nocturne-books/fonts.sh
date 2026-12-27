#!/usr/bin/env bash
# Fonts stay available offline. Each family is bundled alongside its original OFL.
set -euo pipefail
cd "$1"
src=https://raw.githubusercontent.com/google/fonts/d50d12f162efc7bde4ce60f64b03949c56c9f317/ofl
mkdir -p app/src/main/res/font app/src/main/assets/licenses
copy_font() {
    local alt=https://cdn.jsdelivr.net/gh/google/fonts@d50d12f162efc7bde4ce60f64b03949c56c9f317/ofl
    echo "Preparing $1"
    local folder="$HOME/.cache/nocturne-fonts"
    mkdir -p "$folder"
    if [[ -f "$folder/$3" ]] && [[ "$(git hash-object "$folder/$3")" == "$3" ]]; then
        cp "$folder/$3" "$2"
        return 0
    fi
    for url in "$src/$1" "$alt/$1" "https://api.github.com/repos/google/fonts/git/blobs/$3"; do
        if curl -fgsSL --retry 2 --connect-timeout 15 --max-time 60 -H 'Accept: application/vnd.github.raw+json' "$url" -o "$2" && [ "$(git hash-object "$2")" = "$3" ]; then
            cp "$2" "$folder/$3"
            return 0
        fi
    done
    echo "Could not verify $1" >&2
    return 1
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
copy_font 'ebgaramond/EBGaramond-Italic%5Bwght%5D.ttf' app/src/main/res/font/ebgaramond_italic.ttf f9ad996001c8ee72fd43b4b8e67c8924b7f615b1
copy_font 'ebgaramond/EBGaramond%5Bwght%5D.ttf' app/src/main/res/font/ebgaramond.ttf 52d34b86ec20977f222ce37e8158e6b3002c0a31
copy_font 'ebgaramond/OFL.txt' app/src/main/assets/licenses/ebgaramond.txt c1ec5e1818415eab6f8fca95a230af477d64eb61
copy_font 'oldstandardtt/OFL.txt' app/src/main/assets/licenses/oldstandardtt.txt 618d209cf110925dabf2c533df818e701fa068da
copy_font 'oldstandardtt/OldStandard-Italic.ttf' app/src/main/res/font/oldstandardtt_italic.ttf c6bd25f9dd03e5a6ecce32b66f5ad0d62f06c729
copy_font 'oldstandardtt/OldStandard-Regular.ttf' app/src/main/res/font/oldstandardtt.ttf 655abd750736123c26a11c69fa2ad711a5ac22d7
copy_font 'forum/Forum-Regular.ttf' app/src/main/res/font/forum.ttf 961dffbbcc699392519a525e13df9a652ae33f1a
copy_font 'forum/OFL.txt' app/src/main/assets/licenses/forum.txt 468795ec6381e10ac31b6bb7e62d361344e8c701
copy_font 'prata/OFL.txt' app/src/main/assets/licenses/prata.txt 08d5c60ccb7ace797ec571aaf3da45da9e9259f3
copy_font 'prata/Prata-Regular.ttf' app/src/main/res/font/prata.ttf 6c0e862cdb2c2409546fb2c42a709319db43f538
copy_font 'cormorantgaramond/CormorantGaramond-Italic%5Bwght%5D.ttf' app/src/main/res/font/cormorantgaramond_italic.ttf 0d914e7663b7a1429d06ec60a5c5bb026031a2ef
copy_font 'cormorantgaramond/CormorantGaramond%5Bwght%5D.ttf' app/src/main/res/font/cormorantgaramond.ttf d992a83ce525c330fad3a19087746bcb2dc038ee
copy_font 'cormorantgaramond/OFL.txt' app/src/main/assets/licenses/cormorantgaramond.txt 507d70f4565352dbfcf2dfc9b42eb092b57c0be8
copy_font 'librebaskerville/LibreBaskerville-Italic%5Bwght%5D.ttf' app/src/main/res/font/librebaskerville_italic.ttf 22a7e0fa0ed2724dd8b592f3f8c0de85f3d3fda1
copy_font 'librebaskerville/LibreBaskerville%5Bwght%5D.ttf' app/src/main/res/font/librebaskerville.ttf eae4eba83203138da3a3a7603b598b7ebc5a5238
copy_font 'librebaskerville/OFL.txt' app/src/main/assets/licenses/librebaskerville.txt 92b1e6ca1cfa6f9dfe4ec67468596606fc334c4f
copy_font 'alegreya/Alegreya-Italic%5Bwght%5D.ttf' app/src/main/res/font/alegreya_italic.ttf 890f8f127bf3ea38676272dc589df02fd3072397
copy_font 'alegreya/Alegreya%5Bwght%5D.ttf' app/src/main/res/font/alegreya.ttf af2b22024311daaa15ec4ab879bd67f790abb9f1
copy_font 'alegreya/OFL.txt' app/src/main/assets/licenses/alegreya.txt 1a25b6d8a7f84147962200321d2ffa75b960b9af
