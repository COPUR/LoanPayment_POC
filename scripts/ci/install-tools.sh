#!/usr/bin/env bash
# Install pinned, sha256-verified free CI security/SBOM scanners on Linux CI runners.
set -euo pipefail

TOOLS_DIR="${CI_TOOLS_DIR:-$HOME/.cache/ci-scanners/bin}"
mkdir -p "$TOOLS_DIR"

if [ "$(uname -s)" != "Linux" ]; then
  echo "Non-Linux host detected ($(uname -s)); expecting scanners on PATH (brew)."
  [ -n "${GITHUB_PATH:-}" ] && echo "$TOOLS_DIR" >> "$GITHUB_PATH"
  exit 0
fi

case "$(uname -m)" in
  x86_64|amd64) ARCH="amd64" ;;
  aarch64|arm64) ARCH="arm64" ;;
  *) echo "Unsupported arch: $(uname -m)" >&2; exit 2 ;;
esac

fetch_bin() {
  local url="$1" expected_sha="$2" dest="$3" tar_member="${4:-}"
  local tmp
  tmp="$(mktemp)"
  curl -fsSL --retry 3 -o "$tmp" "$url"
  echo "$expected_sha  $tmp" | sha256sum -c - >/dev/null || {
    echo "SHA-256 mismatch for $url" >&2
    rm -f "$tmp"
    exit 2
  }
  if [ -n "$tar_member" ]; then
    tar -xzf "$tmp" -C "$TOOLS_DIR" "$tar_member"
    chmod 0755 "$TOOLS_DIR/$tar_member"
  else
    install -m 0755 "$tmp" "$dest"
  fi
  rm -f "$tmp"
}

OSV_VER="2.7.1"
GL_VER="8.30.1"
TV_VER="0.74.0"
SYFT_VER="1.32.0"

if [ ! -x "$TOOLS_DIR/osv-scanner" ]; then
  [ "$ARCH" = "amd64" ] && s="fb7dab19a8bd9bbe5c3189f09d4b7ee1820c9553a23bac202648a56efd2f6ee8" \
                        || s="983d22fbad9724514e3fcc6acc83b5fa64c5ffa6b0d9f510028f22c1b223ff81"
  fetch_bin "https://github.com/google/osv-scanner/releases/download/v${OSV_VER}/osv-scanner_linux_${ARCH}" "$s" "$TOOLS_DIR/osv-scanner"
fi

if [ ! -x "$TOOLS_DIR/gitleaks" ]; then
  [ "$ARCH" = "amd64" ] && { f="x64"; s="551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb"; } \
                        || { f="arm64"; s="e4a487ee7ccd7d3a7f7ec08657610aa3606637dab924210b3aee62570fb4b080"; }
  fetch_bin "https://github.com/gitleaks/gitleaks/releases/download/v${GL_VER}/gitleaks_${GL_VER}_linux_${f}.tar.gz" "$s" "" "gitleaks"
fi

if [ ! -x "$TOOLS_DIR/trivy" ]; then
  [ "$ARCH" = "amd64" ] && { f="64bit"; s="2ae6fe3ee734b7fdf11335663e18c75ea12dccc76062f09f164a3b0f8be4371a"; } \
                        || { f="ARM64"; s="b94ce1976bbf3c15b514b605ee88be7c6d94a29be2302847ff01cb794d47aad5"; }
  fetch_bin "https://github.com/aquasecurity/trivy/releases/download/v${TV_VER}/trivy_${TV_VER}_Linux-${f}.tar.gz" "$s" "" "trivy"
fi

if [ ! -x "$TOOLS_DIR/syft" ]; then
  [ "$ARCH" = "amd64" ] && s="d6400b579fa84dd383573b1d1ff6f081a37fc64d3ffaafdfdda95c4325f204be" \
                        || s="df16ff55d6cf99b23f5121bf463bbda7b05b5674e897aca1b5c1fb64e1929667"
  fetch_bin "https://github.com/anchore/syft/releases/download/v${SYFT_VER}/syft_${SYFT_VER}_linux_${ARCH}.tar.gz" "$s" "" "syft"
fi

[ -n "${GITHUB_PATH:-}" ] && echo "$TOOLS_DIR" >> "$GITHUB_PATH"
export PATH="$TOOLS_DIR:$PATH"
osv-scanner --version | head -1
gitleaks version
trivy --version | head -1
syft version | head -2
