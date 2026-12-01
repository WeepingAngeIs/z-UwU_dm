#!/usr/bin/env bash
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = true
test "${GITHUB_REPOSITORY:-}" = WeepingAngeIs/z-UwU_dm
root=$(pwd)
printf '%s  %s\n' "$UWU_EXPECTED_JAR_SHA256" "$UWU_JAR" | sha256sum --check
mkdir -p build/chicken-deps build/voices/control
curl --retry 3 --retry-all-errors --fail --silent --show-error --location --max-time 120 \
  'https://cdn.modrinth.com/data/EltpO5cN/versions/ST5FHZnD/lootr-neoforge-1.21.1-1.11.38.125.jar' -o build/chicken-deps/lootr.jar
printf '091878598fa5cb51cd304bf9324afe46420d328b6f77a9ba38acc15e26945e9e  build/chicken-deps/lootr.jar\n' | sha256sum --check
for role in host; do
  dir="build/voices/$role"
  mkdir -p "$dir/config" "$dir/tmp" "$dir/lwjgl"
  test ! -d "$dir/saves"
  printf 'version:3955\nonboardAccessibility:false\ntutorialStep:none\nrenderDistance:3\nsimulationDistance:5\nmaxFps:35\nenableVsync:false\npauseOnLostFocus:false\nbobView:false\nentityShadows:true\n' > "$dir/options.txt"
  printf 'earlyWindowControl = false\n' > "$dir/config/fml.toml"
done
bash gradlew --no-daemon --max-workers=2 -I keeper-voice-check/client.gradle createKeeperVoiceHostLaunchScript
export LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=pulse LP_NUM_THREADS=2
pulseaudio --start --exit-idle-time=-1
pactl load-module module-null-sink sink_name=keeper rate=48000 channels=2
pactl set-default-sink keeper
pactl set-sink-volume keeper 100%
export PULSE_SINK=keeper
export ALSOFT_HRTF=false
timeout --kill-after=15s 12m xvfb-run -a -s '-screen 0 1024x768x24' bash "$root/build/moddev/runKeeperVoiceHost.sh" > build/voices/client.log 2>&1 || { tail -80 build/voices/client.log; exit 1; }
tail -45 build/voices/client.log
grep -F 'NATIVE UNDEAD KEEPER PLAYBACK COMPLETE' build/voices/client.log
python3 keeper-voice-check/check.py
