#!/usr/bin/env bash
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = true
test "${GITHUB_REPOSITORY:-}" = WeepingAngeIs/z-UwU_dm
root=$(pwd)
printf '%s  %s\n' "$UWU_EXPECTED_JAR_SHA256" "$UWU_JAR" | sha256sum --check
mkdir -p build/chicken-deps build/keepers/control
curl --retry 3 --retry-all-errors --fail --silent --show-error --location --max-time 120 \
  'https://cdn.modrinth.com/data/EltpO5cN/versions/ST5FHZnD/lootr-neoforge-1.21.1-1.11.38.125.jar' -o build/chicken-deps/lootr.jar
printf '091878598fa5cb51cd304bf9324afe46420d328b6f77a9ba38acc15e26945e9e  build/chicken-deps/lootr.jar\n' | sha256sum --check
for role in host; do
  dir="build/keepers/$role"
  mkdir -p "$dir/config" "$dir/tmp" "$dir/lwjgl"
  test ! -d "$dir/saves"
  printf 'version:3955\nonboardAccessibility:false\ntutorialStep:none\nrenderDistance:3\nsimulationDistance:5\nmaxFps:35\nenableVsync:false\npauseOnLostFocus:false\nbobView:false\nentityShadows:false\nfov:-0.35\nclouds:false\nparticles:2\n' > "$dir/options.txt"
  printf 'earlyWindowControl = false\n' > "$dir/config/fml.toml"
done
if [[ "${KEEPER_SHADER:-}" == afterglow ]]; then
  dir=build/keepers/host
  mkdir -p "$dir/mods" "$dir/shaderpacks" build/keeper-shader
  git fetch --depth=1 origin c0a1610baa9a7859ee752080cf7da4b402345ccd
  git archive c0a1610baa9a7859ee752080cf7da4b402345ccd afterglow | tar -x -C build/keeper-shader
  python3 build/keeper-shader/afterglow/pack.py "$dir/shaderpacks"
  printf '%s  %s\n' 6a1d871c75ff62f1f70127f102f4df7cf2be1325343596d5434e9308c85dacb0 "$dir/shaderpacks/UwU Afterglow.zip" | sha256sum -c
  curl --retry 3 -fsSL 'https://cdn.modrinth.com/data/YL57xq9U/versions/KduFYu4t/iris-neoforge-1.8.14-beta.1%2Bmc1.21.1.jar' -o build/chicken-deps/iris.jar
  curl --retry 3 -fsSL 'https://cdn.modrinth.com/data/AANobbMI/versions/uMOpc5uV/sodium-neoforge-0.8.13%2Bmc1.21.1.jar' -o "$dir/mods/sodium.jar"
  printf '%s  %s\n' 60d5f8bf52f25e9986440f4a4270a6bd986d9cff994510e1108ac1547063b314 build/chicken-deps/iris.jar 575d187b15328d7bddd8a9b1bee64333c22c14735f5780ec49eac0cd5503c08d "$dir/mods/sodium.jar" | sha256sum -c
  printf 'enableShaders=true\nshaderPack=UwU Afterglow.zip\n' > "$dir/config/iris.properties"
fi
bash gradlew --no-daemon --max-workers=2 -I keeper-depth-check/client.gradle createKeeperDepthHostLaunchScript
export LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null LP_NUM_THREADS=2
timeout --kill-after=15s 18m xvfb-run -a -s '-screen 0 1024x768x24' bash "$root/build/moddev/runKeeperDepthHost.sh" > build/keepers/client.log 2>&1 || { tail -80 build/keepers/client.log; exit 1; }
tail -30 build/keepers/client.log
grep -F 'KEEPER DEPTH COMPLETE' build/keepers/client.log
grep -F 'UWU WEAPONS PACKAGED CANDIDATE PASS' build/keepers/client.log
