#!/usr/bin/env bash
# Stops the background processes started by scripts/start-dev.sh.
set -uo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="$ROOT_DIR/.dev-run"

# shellcheck source=scripts/dev-process.sh
source "$ROOT_DIR/scripts/dev-process.sh"

stop_one() {
  local name="$1" pid_file="$2" command="$3"

  if [[ ! -f "$pid_file" ]]; then
    echo "==> $name: not running (no pid file)"
    return
  fi

  if ! is_running "$pid_file" "$command"; then
    echo "==> $name: not running (stale pid file)"
    rm -f "$pid_file"
    return
  fi

  local pid
  pid="$(cat "$pid_file")"

  echo "==> Stopping $name (pid $pid)..."
  # start-dev.sh backgrounds each process in its own process group (via `set -m`), so signaling
  # the negative pid reaches the whole group -- e.g. sbt's underlying java process, or vite's.
  kill -- "-$pid" 2>/dev/null || kill "$pid" 2>/dev/null || true

  for _ in 1 2 3 4 5; do
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
  done

  if kill -0 "$pid" 2>/dev/null; then
    echo "==> $name didn't stop in time, killing (-9)"
    kill -9 -- "-$pid" 2>/dev/null || kill -9 "$pid" 2>/dev/null || true
  fi

  rm -f "$pid_file"
}

stop_one "sbt (~fastLinkJS)" "$RUN_DIR/sbt.pid" "$SBT_COMMAND"
stop_one "npm run dev (vite)" "$RUN_DIR/vite.pid" "$VITE_COMMAND"

echo "==> Dev environment stopped."
