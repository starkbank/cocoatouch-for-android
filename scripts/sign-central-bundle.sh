#!/bin/sh
set -eu

fail() {
    printf '%s\n' "::error::$1" >&2
    exit 1
}

isFingerprint() {
    [ "${#1}" -eq 40 ] || return 1
    case "$1" in
        *[!0-9A-Fa-f]*) return 1 ;;
    esac
    return 0
}

isVersion() {
    case "$1" in
        '' | *[!0-9A-Za-z.-]*) return 1 ;;
    esac
    return 0
}

[ "$#" -eq 3 ] || fail "usage: sign-central-bundle.sh <zip> <fingerprint> <version>"
zip=$1
fingerprint=$2
version=$3
isFingerprint "$fingerprint" || fail "the fingerprint must be 40 hexadecimal characters"
isVersion "$version" || fail "the version must be non-empty and use only letters, digits, dots and hyphens"
[ -f "$zip" ] || fail "the zip file does not exist"
[ -n "${GPG_PRIVATE_KEY-}" ] || fail "GPG_PRIVATE_KEY is missing or empty"
[ -n "${GPG_PASSPHRASE-}" ] || fail "GPG_PASSPHRASE is missing or empty"

# Unexported copies: every child process, the long-lived gpg-agent included, would otherwise inherit the secrets.
privateKey=$GPG_PRIVATE_KEY
passphrase=$GPG_PASSPHRASE
unset GPG_PRIVATE_KEY GPG_PASSPHRASE

versionDir="com/starkbank/cocoatouch/$version"
artifacts="cocoatouch-$version.aar cocoatouch-$version.pom cocoatouch-$version.module cocoatouch-$version-sources.jar cocoatouch-$version-javadoc.jar"

work=$(mktemp -d "${TMPDIR:-/tmp}/sign.XXXXXX")
gnupgHome="$work/g"
bundle="$work/bundle"
log="$work/gpg.log"
passFile="$work/pass"

# The agent caches the passphrase and would outlive the script, so it is stopped before its home is removed.
cleanup() {
    gpgconf --homedir "$gnupgHome" --kill all > /dev/null 2>&1 || true
    rm -rf "$work"
}
trap cleanup EXIT
trap 'exit 129' HUP
trap 'exit 130' INT
trap 'exit 143' TERM

# A fresh home per run: an agent that already cached the right passphrase would sign with a wrong one.
gpgHomed() {
    GNUPGHOME="$gnupgHome" gpg "$@"
}

failWithLog() {
    printf '%s\n' "::error::$1" >&2
    cat "$log" >&2
    exit 1
}

writeChecksums() {
    md5=$(md5sum "$1.asc") || fail "md5sum failed"
    sha1=$(sha1sum "$1.asc") || fail "sha1sum failed"
    printf '%s\n' "${md5%% *}" > "$1.asc.md5"
    printf '%s\n' "${sha1%% *}" > "$1.asc.sha1"
}

signFile() {
    gpgHomed --batch --yes --pinentry-mode loopback --passphrase-file "$passFile" --local-user "$fingerprint" --armor --detach-sign "$1" > "$log" 2>&1 \
        || failWithLog "signing failed for ${1#"$bundle"/}"
    writeChecksums "$1"
}

mkdir -m 700 "$gnupgHome"
(umask 077 && printf '%s' "$passphrase" > "$passFile")

# printf is a builtin, so the key never reaches a command line.
printf '%s\n' "$privateKey" | gpgHomed --batch --import > "$log" 2>&1 \
    || failWithLog "the private key could not be imported"

gpgHomed --batch --with-colons --list-secret-keys > "$work/secret.list" 2> "$log" \
    || failWithLog "the imported keys could not be listed"
# Only the fpr right after a sec is the primary key's; the ones after an ssb are subkeys.
expected=$(printf '%s' "$fingerprint" | tr 'a-f' 'A-F')
awk -F: '$1 == "sec" {primary = 1; next} $1 == "ssb" {primary = 0} $1 == "fpr" && primary {print $10; primary = 0}' "$work/secret.list" | tr 'a-f' 'A-F' | grep -Fxq "$expected" \
    || fail "the imported key does not have the expected fingerprint"

# Only the five known entries are read out of the zip, so nothing else in it can reach the signer or a path on disk.
mkdir -p "$bundle/$versionDir"
for artifact in $artifacts; do
    unzip -p "$zip" "$versionDir/$artifact" > "$bundle/$versionDir/$artifact" 2> /dev/null \
        || fail "the bundle is missing one of the five artifacts"
done

signatures=
for artifact in $artifacts; do
    signFile "$bundle/$versionDir/$artifact"
    for suffix in .asc .asc.md5 .asc.sha1; do
        signatures="$signatures $versionDir/$artifact$suffix"
    done
done

# The original is replaced only by a finished copy, so a failure leaves it byte for byte as it was.
cp "$zip" "$work/signed.zip" || fail "could not copy the zip file"
(cd "$bundle" && zip -q "$work/signed.zip" $signatures) || fail "could not add the signatures to the bundle"
mv "$work/signed.zip" "$zip"
for artifact in $artifacts; do
    echo "$versionDir/$artifact"
done
echo "signed 5 files"
