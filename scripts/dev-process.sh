# Sourced by start-dev.sh and stop-dev.sh: which processes they manage, and how to tell one is still running.

# What each process's command line contains. The pid alone isn't enough: a pid file outlives a crash or a reboot, and
# the system may since have given that pid to an unrelated program.
SBT_COMMAND="fastLinkJS"
VITE_COMMAND="npm run dev"

# is_running PID_FILE COMMAND
is_running() {
  local pid
  [[ -f "$1" ]] && pid="$(cat "$1")" && [[ -n "$pid" ]] &&
    [[ "$(ps -ww -o command= -p "$pid" 2>/dev/null)" == *"$2"* ]]
}
