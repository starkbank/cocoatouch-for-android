#!/bin/sh
set -eu

zip=${1:?usage: verify-central-bundle.sh <zip> <version> [--unsigned]}
version=${2:?usage: verify-central-bundle.sh <zip> <version> [--unsigned]}
unsigned=${3:-}
dir="com/starkbank/cocoatouch/$version"
listing=$(mktemp)
entries=$(mktemp)
trap 'rm -f "$listing" "$entries"' EXIT
unzip -Z1 "$zip" > "$entries"
grep -v '/$' "$entries" > "$listing" || true
status=0

# This is the one place that checks what the zip holds: the signer reads five names out of it and trusts nothing else, so
# whatever the build put in besides the artifacts (odd directories, repeated names, symlinks) has to stop here.
oddDirs=$(grep '/$' "$entries" | grep -vxF -e 'com/' -e 'com/starkbank/' -e 'com/starkbank/cocoatouch/' -e "$dir/" || true)
if [ -n "$oddDirs" ]; then
    echo "unexpected directory entries:"
    printf '%s\n' "$oddDirs" | sed 's/^/| /'
    status=1
fi
duplicates=$(sort "$entries" | uniq -d)
if [ -n "$duplicates" ]; then
    echo "duplicate entries:"
    printf '%s\n' "$duplicates" | sed 's/^/| /'
    status=1
fi
symlinks=$(unzip -Z "$zip" | grep '^l' || true)
if [ -n "$symlinks" ]; then
    echo "symlink entries:"
    printf '%s\n' "$symlinks" | sed 's/^/| /'
    status=1
fi

outside=$(awk -v prefix="$dir/" 'index($0, prefix) != 1' "$listing")
if [ -n "$outside" ]; then
    # The names come from the zip: each line is marked so that none can start with "::" and be read as a workflow command.
    echo "outside $dir:"
    printf '%s\n' "$outside" | sed 's/^/| /'
    status=1
fi

# The signer signs whatever the bundle holds: only the five artifacts and their checksums (and, once signed, their signatures) may be in the version directory.
allowedSuffixes=".md5 .sha1 .sha256 .sha512"
[ "$unsigned" = "--unsigned" ] || allowedSuffixes="$allowedSuffixes .asc .asc.md5 .asc.sha1"
bases="cocoatouch-$version.aar cocoatouch-$version.pom cocoatouch-$version.module cocoatouch-$version-sources.jar cocoatouch-$version-javadoc.jar"
allowed=
for base in $bases; do
    for suffix in "" $allowedSuffixes; do
        allowed="$allowed $base$suffix"
    done
done
unexpected=$(awk -v prefix="$dir/" -v allowed="$allowed" 'BEGIN { n = split(allowed, names, " "); for (i = 1; i <= n; i++) ok[prefix names[i]] } index($0, prefix) == 1 && !($0 in ok)' "$listing")
if [ -n "$unexpected" ]; then
    echo "unexpected in $dir:"
    printf '%s\n' "$unexpected" | sed 's/^/| /'
    status=1
fi

suffixes=".md5 .sha1"
[ "$unsigned" = "--unsigned" ] || suffixes="$suffixes .asc"
for base in $bases; do
    for suffix in "" $suffixes; do
        grep -Fxq "$dir/$base$suffix" "$listing" || { echo "missing: $dir/$base$suffix"; status=1; }
    done
done

pom=$(unzip -p "$zip" "$dir/cocoatouch-$version.pom" 2>/dev/null || true)
projectPom=$(printf '%s' "$pom" | sed '/<licenses>/,$d')
for tag in name description url; do
    printf '%s' "$projectPom" | grep -q "<$tag>" || { echo "missing: <$tag>"; status=1; }
done
for tag in licenses developers scm; do
    printf '%s' "$pom" | grep -q "<$tag>" || { echo "missing: <$tag>"; status=1; }
done

[ "$status" -eq 0 ] || exit 1
echo "bundle OK: $(wc -l < "$listing" | tr -d ' ') files"
