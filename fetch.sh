#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-2.0-or-later
set -euo pipefail
case "$1" in
  evmu) repo=gyrovorbis/libevmu; dest=native/evmu; pin=evmu.txt ;;
  fly) repo=flyinghead/flycast; dest=upstream; pin=flycast.txt ;;
  *) exit 2 ;;
esac
url="https://github.com/$repo.git"
rev=$(cat "$pin")
[[ $rev =~ ^[0-9a-f]{40}$ ]]
mkdir "$dest"
git -C "$dest" init -q
git -C "$dest" remote add origin "$url"
if [[ $1 == fly && ${MASTER:-false} == true ]]; then
    new=$(git ls-remote --exit-code "$url" refs/heads/master | cut -f1)
    [[ $new =~ ^[0-9a-f]{40}$ ]]
    git -C "$dest" fetch --no-tags --filter=blob:none --depth=4096 origin "$new"
    git -C "$dest" merge-base --is-ancestor "$rev" "$new"
    rev=$new
    echo "$rev" > "$pin"
    echo "master-${rev:0:10}" > version.txt
else
    git -C "$dest" fetch --depth 1 --no-tags origin "$rev"
fi
git -C "$dest" checkout --detach "$rev"
test "$(git -C "$dest" rev-parse HEAD)" = "$rev"
echo "Using $repo at $rev"
if [[ $1 == evmu ]]; then
  git -C "$dest" submodule update --init --recursive --depth 1 --jobs 4
fi
