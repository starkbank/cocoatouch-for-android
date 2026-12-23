#!/bin/sh
set -eu

command -v gpg > /dev/null 2>&1 || { echo "gpg is required to run this test" >&2; exit 1; }

here=$(cd "$(dirname "$0")" && pwd)
script="$here/sign-central-bundle.sh"
verifier="$here/verify-central-bundle.sh"
realGpg=$(command -v gpg)
work=$(mktemp -d)
scenario=setup

# The signing script stops its own agents; the ones of this test live in k, v, d and s. Short homes keep the agent socket paths under the macOS limit.
cleanup() {
    for home in "$work/k" "$work/v" "$work/d" "$work/s"; do
        [ -d "$home" ] || continue
        gpgconf --homedir "$home" --kill all > /dev/null 2>&1 || true
    done
    rm -rf "$work"
}
trap cleanup EXIT
trap 'exit 1' INT TERM

version=1.2.3
dir=com/starkbank/cocoatouch/$version
artifacts="cocoatouch-1.2.3.aar cocoatouch-1.2.3.pom cocoatouch-1.2.3.module cocoatouch-1.2.3-sources.jar cocoatouch-1.2.3-javadoc.jar"
passphrase=SENTINEL_PASSPHRASE_VALUE
wrongPassphrase=SENTINEL_WRONG_PASSPHRASE_VALUE
unknownFingerprint=0123456789ABCDEF0123456789ABCDEF01234567

fail() {
    echo "FAIL $scenario: $1" >&2
    exit 1
}

pass() {
    echo "ok: $scenario"
}

mkdir -m 700 "$work/k" "$work/v"
# Two keys in the secret input: only --local-user makes the requested one sign.
for name in decoy test; do
    GNUPGHOME="$work/k" gpg --batch --pinentry-mode loopback --passphrase "$passphrase" --quick-generate-key "$name <$name@example.invalid>" ed25519 cert,sign never > "$work/setup.log" 2>&1 \
        || fail "key generation failed: $(cat "$work/setup.log")"
done
fingerprint=$(GNUPGHOME="$work/k" gpg --batch --with-colons --list-secret-keys test 2> /dev/null | awk -F: '$1 == "fpr" {print $10; exit}')
GNUPGHOME="$work/k" gpg --batch --pinentry-mode loopback --passphrase "$passphrase" --armor --export-secret-keys > "$work/key.asc" 2> /dev/null
GNUPGHOME="$work/k" gpg --batch --armor --export | GNUPGHOME="$work/v" gpg --batch --import > /dev/null 2>&1
GPG_PRIVATE_KEY=$(cat "$work/key.asc")
GPG_PASSPHRASE=$passphrase
export GPG_PRIVATE_KEY GPG_PASSPHRASE

stage() {
    rm -rf "$work/stage" "$work/bundle.zip"
    mkdir -p "$work/stage/$dir"
    for base in $artifacts; do
        echo "content of $base" > "$work/stage/$dir/$base"
        md5sum "$work/stage/$dir/$base" | cut -d ' ' -f 1 > "$work/stage/$dir/$base.md5"
        sha1sum "$work/stage/$dir/$base" | cut -d ' ' -f 1 > "$work/stage/$dir/$base.sha1"
    done
    cat > "$work/stage/$dir/cocoatouch-1.2.3.pom" <<POM
<project>
  <name>cocoatouch</name>
  <description>library</description>
  <url>https://example.com</url>
  <licenses><license><name>MIT</name><url>https://example.com/license</url></license></licenses>
  <developers><developer><id>x</id></developer></developers>
  <scm><url>https://example.com/scm</url></scm>
</project>
POM
    (cd "$work/stage" && zip -qry "$work/bundle.zip" .)
    cp "$work/bundle.zip" "$work/pristine.zip"
}

runSign() {
    expectedCode=$1
    shift
    code=0
    sh "$script" "$@" > "$work/out" 2> "$work/err" || code=$?
    [ "$code" -eq "$expectedCode" ] || fail "exit $code, expected $expectedCode: $(cat "$work/err")"
}

expectUnchanged() {
    cmp -s "$work/bundle.zip" "$work/pristine.zip" || fail "the zip changed"
}

expectRefusal() {
    message=$1
    shift
    runSign 1 "$@"
    grep -Fq -- "$message" "$work/err" || fail "stderr lacks: $message (was: $(cat "$work/err"))"
    [ ! -s "$work/out" ] || fail "stdout is not empty on a refusal: $(cat "$work/out")"
    expectUnchanged
}

expectNoSecretsIn() {
    ! grep -Fq -- "$passphrase" "$1" || fail "$2 has the passphrase"
    ! grep -Fq -- "$wrongPassphrase" "$1" || fail "$2 has the wrong passphrase"
    while IFS= read -r line; do
        [ "${#line}" -ge 20 ] || continue
        ! grep -Fq -- "$line" "$1" || fail "$2 has a line of the private key"
    done < "$work/key.asc"
}

signsEveryArtifactAndTheSignedBundlePassesTheVerifier() {
    scenario=signsEveryArtifactAndTheSignedBundlePassesTheVerifier
    stage
    sh "$verifier" "$work/bundle.zip" "$version" --unsigned > "$work/verify.out" 2>&1 || fail "the verifier rejected the input: $(cat "$work/verify.out")"
    runSign 0 "$work/bundle.zip" "$fingerprint" "$version"
    grep -Fxq "signed 5 files" "$work/out" || fail "stdout lacks the count: $(cat "$work/out")"
    rm -rf "$work/x"
    unzip -q "$work/bundle.zip" -d "$work/x"
    for base in $artifacts; do
        file="$work/x/$dir/$base"
        grep -Fxq "$dir/$base" "$work/out" || fail "stdout lacks $base"
        GNUPGHOME="$work/v" gpg --batch --status-fd 1 --verify "$file.asc" "$file" 2> /dev/null | grep -Fq "VALIDSIG $fingerprint" || fail "$base was not signed by the requested key"
        [ "$(cat "$file.asc.md5")" = "$(md5sum "$file.asc" | cut -d ' ' -f 1)" ] || fail "wrong or missing $base.asc.md5"
        [ "$(cat "$file.asc.sha1")" = "$(sha1sum "$file.asc" | cut -d ' ' -f 1)" ] || fail "wrong or missing $base.asc.sha1"
    done
    sh "$verifier" "$work/bundle.zip" "$version" > "$work/verify.out" 2>&1 || fail "the verifier rejected the signed bundle: $(cat "$work/verify.out")"
    pass
}

refusesAFingerprintThatIsNotInTheKey() {
    scenario=refusesAFingerprintThatIsNotInTheKey
    stage
    expectRefusal "::error::the imported key does not have the expected fingerprint" "$work/bundle.zip" "$unknownFingerprint" "$version"
    pass
}

# The fpr record after an ssb is a subkey: its fingerprint is not the key the secret is meant to hold.
refusesTheFingerprintOfASubkey() {
    scenario=refusesTheFingerprintOfASubkey
    stage
    mkdir -m 700 "$work/s"
    GNUPGHOME="$work/s" gpg --batch --pinentry-mode loopback --passphrase "$passphrase" --quick-generate-key "sub <sub@example.invalid>" ed25519 cert never > "$work/setup.log" 2>&1 \
        || fail "key generation failed: $(cat "$work/setup.log")"
    primary=$(GNUPGHOME="$work/s" gpg --batch --with-colons --list-secret-keys 2> /dev/null | awk -F: '$1 == "fpr" {print $10; exit}')
    GNUPGHOME="$work/s" gpg --batch --pinentry-mode loopback --passphrase "$passphrase" --quick-add-key "$primary" ed25519 sign never > "$work/setup.log" 2>&1 \
        || fail "subkey generation failed: $(cat "$work/setup.log")"
    subkey=$(GNUPGHOME="$work/s" gpg --batch --with-colons --list-secret-keys 2> /dev/null | awk -F: '$1 == "ssb" {seen = 1} $1 == "fpr" && seen {print $10; exit}')
    { [ -n "$subkey" ] && [ "$subkey" != "$primary" ]; } || fail "the test key has no subkey"
    secret=$GPG_PRIVATE_KEY
    GPG_PRIVATE_KEY=$(GNUPGHOME="$work/s" gpg --batch --pinentry-mode loopback --passphrase "$passphrase" --armor --export-secret-keys 2> /dev/null)
    expectRefusal "::error::the imported key does not have the expected fingerprint" "$work/bundle.zip" "$subkey" "$version"
    # The primary fingerprint of the same key, which has a subkey, is accepted.
    runSign 0 "$work/bundle.zip" "$primary" "$version"
    grep -Fq "signed 5 files" "$work/out" || fail "the primary fingerprint of a key with a subkey did not sign: $(cat "$work/out")"
    GPG_PRIVATE_KEY=$secret
    pass
}

failsOnAWrongPassphrase() {
    scenario=failsOnAWrongPassphrase
    stage
    (GPG_PASSPHRASE=$wrongPassphrase; expectRefusal "::error::signing failed" "$work/bundle.zip" "$fingerprint" "$version")
    pass
}

refusesEmptyKeyOrPassphrase() {
    scenario=refusesEmptyKeyOrPassphrase
    stage
    (GPG_PRIVATE_KEY=; expectRefusal "::error::GPG_PRIVATE_KEY is missing or empty" "$work/bundle.zip" "$fingerprint" "$version")
    (unset GPG_PRIVATE_KEY; expectRefusal "::error::GPG_PRIVATE_KEY is missing or empty" "$work/bundle.zip" "$fingerprint" "$version")
    (GPG_PASSPHRASE=; expectRefusal "::error::GPG_PASSPHRASE is missing or empty" "$work/bundle.zip" "$fingerprint" "$version")
    (unset GPG_PASSPHRASE; expectRefusal "::error::GPG_PASSPHRASE is missing or empty" "$work/bundle.zip" "$fingerprint" "$version")
    pass
}

refusesAMalformedFingerprintArgument() {
    scenario=refusesAMalformedFingerprintArgument
    stage
    for bad in "${fingerprint%?}" "0x$fingerprint"; do
        expectRefusal "::error::the fingerprint must be 40 hexadecimal characters" "$work/bundle.zip" "$bad" "$version"
    done
    pass
}

refusesAMalformedVersionArgument() {
    scenario=refusesAMalformedVersionArgument
    stage
    for bad in "1.2.3/.." '1.2.3;id'; do
        expectRefusal "::error::the version must be non-empty and use only letters, digits, dots and hyphens" "$work/bundle.zip" "$fingerprint" "$bad"
    done
    pass
}

refusesABundleMissingAnArtifact() {
    scenario=refusesABundleMissingAnArtifact
    for base in $artifacts; do
        stage
        zip -qd "$work/bundle.zip" "$dir/$base"
        cp "$work/bundle.zip" "$work/pristine.zip"
        expectRefusal "::error::the bundle is missing one of the five artifacts" "$work/bundle.zip" "$fingerprint" "$version"
    done
    pass
}

# The stub records what each gpg call receives, then runs the real one; the decoy home must stay empty because the script uses its own.
keepsTheSecretsOutOfArgvEnvAndOutput() {
    scenario=keepsTheSecretsOutOfArgvEnvAndOutput
    mkdir -m 700 "$work/stub" "$work/d"
    cat > "$work/stub/gpg" <<STUB
#!/bin/sh
printf '%s\n' "\$@" >> "$work/argv.log"
env >> "$work/env.log"
exec "$realGpg" "\$@"
STUB
    chmod +x "$work/stub/gpg"
    stage
    (PATH="$work/stub:$PATH"; GNUPGHOME="$work/d"; export GNUPGHOME
        runSign 0 "$work/bundle.zip" "$fingerprint" "$version"
        cat "$work/out" "$work/err" > "$work/all"; expectNoSecretsIn "$work/all" "the output"
        stage
        (GPG_PASSPHRASE=$wrongPassphrase; runSign 1 "$work/bundle.zip" "$fingerprint" "$version")
        cat "$work/out" "$work/err" > "$work/all"; expectNoSecretsIn "$work/all" "the output of a failed signing"
        stage
        runSign 1 "$work/bundle.zip" "$unknownFingerprint" "$version"
        cat "$work/out" "$work/err" > "$work/all"; expectNoSecretsIn "$work/all" "the output of a refused fingerprint")
    grep -Fxq -- --detach-sign "$work/argv.log" || fail "the stub did not see the signing"
    grep -q '^PATH=' "$work/env.log" || fail "the stub did not record an environment"
    expectNoSecretsIn "$work/argv.log" "a command line"
    expectNoSecretsIn "$work/env.log" "a child environment"
    [ -z "$(ls -A "$work/d")" ] || fail "the caller's GNUPGHOME was touched"
    pass
}

signsEveryArtifactAndTheSignedBundlePassesTheVerifier
refusesAFingerprintThatIsNotInTheKey
refusesTheFingerprintOfASubkey
failsOnAWrongPassphrase
refusesEmptyKeyOrPassphrase
refusesAMalformedFingerprintArgument
refusesAMalformedVersionArgument
refusesABundleMissingAnArtifact
keepsTheSecretsOutOfArgvEnvAndOutput
echo "all sign bundle scenarios passed"
