#!/usr/bin/env bash
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = true
test "${GITHUB_REPOSITORY:-}" = WeepingAngeIs/z-UwU_dm
root=$(pwd)
printf '%s  %s\n' "$UWU_EXPECTED_JAR_SHA256" "$UWU_JAR" | sha256sum --check
mkdir -p build/chicken-deps build/toast-room/control
curl --retry 3 --retry-all-errors --fail --silent --show-error --location --max-time 120 \
  'https://cdn.modrinth.com/data/EltpO5cN/versions/ST5FHZnD/lootr-neoforge-1.21.1-1.11.38.125.jar' -o build/chicken-deps/lootr.jar
printf '091878598fa5cb51cd304bf9324afe46420d328b6f77a9ba38acc15e26945e9e  build/chicken-deps/lootr.jar\n' | sha256sum --check
for role in host; do
  dir="build/toast-room/$role"
  mkdir -p "$dir/config" "$dir/tmp" "$dir/lwjgl"
  test ! -d "$dir/saves"
  printf 'version:3955\nonboardAccessibility:false\ntutorialStep:none\nrenderDistance:3\nsimulationDistance:5\nmaxFps:35\nenableVsync:false\npauseOnLostFocus:false\nbobView:false\nentityShadows:true\n' > "$dir/options.txt"
  printf 'earlyWindowControl = false\n' > "$dir/config/fml.toml"
done
for spec in '6751/464/ToastControl-1.21.1-9.0.1.jar' '8463/693/Placebo-1.21.1-9.9.2.jar'; do
  curl --retry 3 -fsSL "https://mediafilez.forgecdn.net/files/$spec" -o "build/chicken-deps/${spec##*/}"
done
printf '%s  %s\n' f80bc1be4375faaac73971e6d51cc1500935f7144fa33108ee4f2fdbd8f70f66 build/chicken-deps/ToastControl-1.21.1-9.0.1.jar 1a844a5b081813b1edb82656329e54d38389ed470f6a6516a5887f5303d7daad build/chicken-deps/Placebo-1.21.1-9.9.2.jar | sha256sum -c
cp breakfast-client-check/toastcontrol.toml build/toast-room/host/config/toastcontrol-client.toml
if [[ "$BREAKFAST_POPUPS" == visible ]]; then sed -i 's/advancements = true/advancements = false/' build/toast-room/host/config/toastcontrol-client.toml; fi
echo 'guiScale:2' >> build/toast-room/host/options.txt
bash gradlew --no-daemon --max-workers=2 -I breakfast-client-check/client.gradle createBreakfastGuiHostLaunchScript
export LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null LP_NUM_THREADS=2
timeout --kill-after=15s 15m xvfb-run -a -s '-screen 0 1024x768x24' bash "$root/build/moddev/runBreakfastGuiHost.sh" > build/toast-room/client.log 2>&1 || { tail -60 build/toast-room/client.log; exit 1; }
tail -36 build/toast-room/client.log
grep -F 'BREAKFAST HUD COMPLETE' build/toast-room/client.log
