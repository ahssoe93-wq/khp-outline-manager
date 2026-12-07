#!/usr/bin/env bash
# KHP Outline Manager — one-command Outline Server install for a fresh Ubuntu VPS.
#
# What it does:
#   1. Installs Docker if it is missing.
#   2. Asks for a domain (e.g. sg.example.com). The domain MUST already point
#      at this server in DNS (an A record to this server's public IP) — the
#      script verifies that before installing.
#   3. Installs the official Outline Server with that domain as the hostname,
#      so issued key links use the domain instead of the raw IP.
#   4. Prints the Management API URL (using the DOMAIN, not the IP) + access
#      key, ready to paste into KHP Outline Manager.
#
# Usage (on a FRESH Ubuntu 22.04/24.04 VPS, as root or with sudo):
#   curl -sS https://raw.githubusercontent.com/ahssoe93-wq/khp-outline-manager/main/scripts/install-outline-server.sh | sudo bash
#   — or download it first, read it, then run:  sudo bash install-outline-server.sh
#   — or skip the prompt:  curl -sS <url> | DOMAIN=sg.example.com sudo -E bash
#
# The Management API URL printed at the end is a full admin credential.
# It is printed ONCE for you to paste into the app. Do not post it anywhere.
#
# This script never touches any existing server. It only runs the official
# Outline installer (github.com/Jigsaw-Code/outline-server).
set -euo pipefail

API_PORT="${API_PORT:-8443}"
KEYS_PORT="${KEYS_PORT:-8388}"

need_root() {
    if [ "$(id -u)" -ne 0 ]; then
        echo "Please run as root (sudo bash install-outline-server.sh)." >&2
        exit 1
    fi
}

public_ip() {
    # The server's own public IP, for the DNS check below.
    curl -4 -fsS --max-time 15 https://ifconfig.me || curl -4 -fsS --max-time 15 https://api.ipify.org
}

domain_resolves_to_me() {
    # Prints the first A record for $1 (empty when the domain does not resolve).
    getent ahostsv4 "$1" 2>/dev/null | awk '{print $1; exit}'
}

install_docker() {
    if command -v docker >/dev/null 2>&1; then
        echo "Docker is already installed: $(docker --version)"
        return
    fi
    echo "Installing Docker..."
    apt-get update -y
    apt-get install -y ca-certificates curl gnupg
    install -m 0755 -d /etc/apt/keyrings
    curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
    chmod a+r /etc/apt/keyrings/docker.asc
    # shellcheck disable=SC1091
    . /etc/os-release
    echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] \
https://download.docker.com/linux/ubuntu ${VERSION_CODENAME} stable" \
        > /etc/apt/sources.list.d/docker.list
    apt-get update -y
    apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
    systemctl enable --now docker
    echo "Docker installed: $(docker --version)"
}

main() {
    need_root
    echo "=== KHP Outline Manager — Outline Server installer ==="
    echo

    # The domain can come from the DOMAIN env var (skip the prompt), or be
    # typed at a prompt. When the script is piped in (curl ... | bash),
    # stdin is the pipe (already EOF), so the prompt MUST read from the
    # terminal (/dev/tty) — otherwise `read` gets EOF and the script dies.
    if [ -n "${DOMAIN:-}" ]; then
        echo "Using domain from environment: $DOMAIN"
    elif [ -t 0 ]; then
        read -rp "Domain for this server (e.g. sg.example.com): " DOMAIN
    elif [ -r /dev/tty ]; then
        read -rp "Domain for this server (e.g. sg.example.com): " DOMAIN < /dev/tty
    else
        echo "No terminal available to ask for the domain." >&2
        echo "Run with DOMAIN set, e.g.:" >&2
        echo "  curl -sS <url> | DOMAIN=sg.example.com sudo -E bash" >&2
        echo "or download the script first and run: sudo bash install-outline-server.sh" >&2
        exit 1
    fi
    DOMAIN="$(echo "$DOMAIN" | tr -d '[:space:]' | tr '[:upper:]' '[:lower:]')"
    if [ -z "$DOMAIN" ]; then
        echo "No domain given. Aborting." >&2
        exit 1
    fi
    case "$DOMAIN" in
        *://*|*/*|*:*) echo "Enter a plain domain only (no http://, no path, no port)." >&2; exit 1 ;;
    esac

    echo "Checking DNS: $DOMAIN must resolve to this server..."
    MY_IP="$(public_ip)"
    RESOLVED="$(domain_resolves_to_me "$DOMAIN" || true)"
    if [ -z "$RESOLVED" ]; then
        echo "ERROR: $DOMAIN does not resolve yet." >&2
        echo "Create an A record for $DOMAIN pointing at this server ($MY_IP)," >&2
        echo "wait for DNS to propagate, then run this script again." >&2
        exit 1
    fi
    if [ "$RESOLVED" != "$MY_IP" ]; then
        echo "ERROR: $DOMAIN resolves to $RESOLVED, but this server is $MY_IP." >&2
        echo "Fix the A record (or run the script on the server $RESOLVED points at)." >&2
        exit 1
    fi
    echo "DNS OK: $DOMAIN -> $MY_IP"
    echo

    install_docker

    echo "Installing the official Outline Server (hostname: $DOMAIN)..."
    # The official installer prints one JSON line:
    #   {"apiUrl": "https://IP:PORT/SECRET", "certSha256": "..."}
    # --hostname makes issued key links use the domain; --api-port fixes the
    # management port so it stays the same across reinstalls.
    INSTALL_OUTPUT="$(bash -c "$(curl -fsSL https://raw.githubusercontent.com/Jigsaw-Code/outline-server/master/src/server_manager/install_scripts/install_server.sh)" \
        -- --hostname="$DOMAIN" --api-port="$API_PORT" --keys-port="$KEYS_PORT" 2>&1 | tee /dev/stderr)"
    API_JSON="$(echo "$INSTALL_OUTPUT" | grep -o '{.*"apiUrl".*}' | tail -n 1)"
    if [ -z "$API_JSON" ]; then
        echo "ERROR: the installer did not print its JSON output. See the log above." >&2
        exit 1
    fi

    # Rewrite the printed API URL to use the domain instead of the IP.
    API_URL="$(echo "$API_JSON" | python3 -c 'import json,sys; print(json.load(sys.stdin)["apiUrl"])')"
    API_URL_DOMAIN="$(echo "$API_URL" | sed -E "s#^(https://)[^:/]+#\1$DOMAIN#")"
    CERT_SHA="$(echo "$API_JSON" | python3 -c 'import json,sys; print(json.load(sys.stdin).get("certSha256",""))')"

    echo
    echo "=== DONE — paste this into KHP Outline Manager ==="
    echo
    echo "Management API URL (paste the whole line):"
    echo "$API_URL_DOMAIN"
    echo
    if [ -n "$CERT_SHA" ]; then
        echo "Or paste this installer JSON instead (the app pins the certificate):"
        echo "{\"apiUrl\": \"$API_URL_DOMAIN\", \"certSha256\": \"$CERT_SHA\"}"
        echo
    fi
    echo "Keys port: $KEYS_PORT   Management port: $API_PORT"
    echo "Keep this URL private — anyone with it has full control of the server."
    echo "If you reinstall later, the API URL changes: add the server again in the app."
}

main "$@"
