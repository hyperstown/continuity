#!/usr/bin/env bash
set -euo pipefail

# Builds get a 3 GiB budget and 1.5 CPUs. CONTINUITY_JOB_PROFILE=emulator gives Android emulators, which
# draw the screen in software, 7 GiB (throttled above 5 GiB) and 3 CPUs, and needs 8 GiB free to start. The
# Android 15 Google APIs image needs about 4.6 GiB, so a 4 GiB soft limit throttled it into ANRs; a higher soft
# limit lets the emulator's disk image cache grow until the whole VM stalls on reclaim. The desktop guard below
# applies to both.
case ${CONTINUITY_JOB_PROFILE:-build} in
    build) memory_limit=3221225472 memory_high=2304M start_needed=4194304 cpu_quota=150% ;;
    emulator) memory_limit=7516192768 memory_high=5120M start_needed=8388608 cpu_quota=300% ;;
    *) printf 'Unknown CONTINUITY_JOB_PROFILE %s (use build or emulator).\n' "$CONTINUITY_JOB_PROFILE" >&2; exit 2 ;;
esac
swap_limit=268435456

memory_available() {
    awk '/^MemAvailable:/ { print $2 }' /proc/meminfo
}

memory_stalled() {
    awk '/^full / { split($2, value, "="); exit !(value[2] >= 8) }' /proc/pressure/memory
}

watch_desktop() {
    local job_pid=$1 consecutive=0
    while kill -0 "$job_pid" 2>/dev/null; do
        if (( $(memory_available) < 1572864 )) || memory_stalled; then
            (( consecutive += 1 ))
            if (( consecutive >= 3 )); then
                printf 'Stopping the Continuity job because the VM is under memory pressure.\n' >&2
                kill -TERM "$$"
                return
            fi
        else
            consecutive=0
        fi
        sleep 2
    done
}

if [[ ${1:-} == --in-service ]]; then
    shift
    cgroup=$(sed -n 's/^0:://p' /proc/self/cgroup)
    limits=/sys/fs/cgroup$cgroup
    if [[ ${cgroup##*/} != continuity-heavy-work.service ||
        ! -r $limits/memory.max || ! -r $limits/memory.swap.max ||
        $(<"$limits/memory.max") != "$memory_limit" ||
        $(<"$limits/memory.swap.max") != "$swap_limit" ]]; then
        printf 'The Continuity service does not have the required memory and swap limits.\n' >&2
        exit 75
    fi
    trap 'exit 75' TERM
    "$@" &
    job_pid=$!
    watch_desktop "$job_pid" &
    monitor_pid=$!
    trap 'kill "$monitor_pid" 2>/dev/null || true' EXIT
    wait "$job_pid"
    exit
fi

if (( $# == 0 )); then
    printf 'Usage: %s COMMAND [ARGUMENT ...]\n' "$0" >&2
    exit 2
fi
if (( $(memory_available) < start_needed )) || memory_stalled; then
    printf 'Continuity needs %d GiB of available VM memory and low memory pressure to start a job.\n' $(( start_needed / 1048576 )) >&2
    exit 75
fi

script=$(realpath -- "$0")
project=$(dirname -- "$(dirname -- "$script")")
avd_home=$(realpath -m -- "${ANDROID_AVD_HOME:-$HOME/.android/avd}")
avd_parent=$avd_home
while [[ ! -e $avd_parent ]]; do
    avd_parent=$(dirname -- "$avd_parent")
done
case $(stat -f -c %T -- "$avd_parent") in
    tmpfs|ramfs)
        printf 'Emulator storage must be on disk. Set ANDROID_AVD_HOME to a disk-backed directory.\n' >&2
        exit 75
        ;;
esac
exec systemd-run --user --wait --pipe --collect --expand-environment=no \
    --unit=continuity-heavy-work \
    --working-directory="$project" \
    --property="MemoryHigh=$memory_high" --property="MemoryMax=$memory_limit" --property="MemorySwapMax=$swap_limit" \
    --property=OOMPolicy=kill --property="CPUQuota=$cpu_quota" --property=TimeoutStopSec=10s \
    --setenv="CONTINUITY_JOB_PROFILE=${CONTINUITY_JOB_PROFILE:-build}" \
    --setenv="ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}" \
    --setenv="ANDROID_AVD_HOME=$avd_home" \
    --setenv="GRADLE_USER_HOME=${GRADLE_USER_HOME:-$HOME/.gradle}" \
    --setenv="JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}" \
    bash "$script" --in-service "$@"
