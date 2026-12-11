#!/usr/bin/env bash
set -euo pipefail

memory_limit=3221225472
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
if (( $(memory_available) < 4194304 )) || memory_stalled; then
    printf 'Continuity needs 4 GiB of available VM memory and low memory pressure to start a job.\n' >&2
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
    --property=MemoryHigh=2304M --property="MemoryMax=$memory_limit" --property="MemorySwapMax=$swap_limit" \
    --property=OOMPolicy=kill --property=CPUQuota=150% --property=TimeoutStopSec=10s \
    --setenv="ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}" \
    --setenv="ANDROID_AVD_HOME=$avd_home" \
    --setenv="GRADLE_USER_HOME=${GRADLE_USER_HOME:-$HOME/.gradle}" \
    --setenv="JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}" \
    bash "$script" --in-service "$@"
