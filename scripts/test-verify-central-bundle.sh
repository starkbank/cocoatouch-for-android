#!/bin/sh
set -eu

here=$(cd "$(dirname "$0")" && pwd)
script="$here/verify-central-bundle.sh"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
dir=com/starkbank/cocoatouch/1.2.3
bases="cocoatouch-1.2.3.aar cocoatouch-1.2.3.pom cocoatouch-1.2.3.module cocoatouch-1.2.3-sources.jar cocoatouch-1.2.3-javadoc.jar"

writePom() {
    cat > "$1" <<POM
<project>
  <name>cocoatouch</name>
  <description>library</description>
  $projectUrl
  <licenses><license><name>MIT</name><url>https://example.com/license</url></license></licenses>
  <developers><developer><id>x</id></developer></developers>
  $scm
</project>
POM
}

stage() {
    rm -rf "$work/stage" "$work/bundle.zip"
    mkdir -p "$work/stage/$dir"
    projectUrl='<url>https://example.com</url>'
    scm='<scm><url>https://example.com/scm</url></scm>'
    for base in $bases; do
        case "$base" in
            *.pom) writePom "$work/stage/$dir/$base" ;;
            *) echo content > "$work/stage/$dir/$base" ;;
        esac
        for suffix in .md5 .sha1 .asc; do
            echo checksum > "$work/stage/$dir/$base$suffix"
        done
    done
}

repackPom() {
    writePom "$work/stage/$dir/cocoatouch-1.2.3.pom"
}

addSuffixes() {
    for base in $bases; do
        for suffix in "$@"; do
            echo checksum > "$work/stage/$dir/$base$suffix"
        done
    done
}

check() {
    scenario=$1
    expectedCode=$2
    expectedText=$3
    shift 3
    rm -f "$work/bundle.zip"
    (cd "$work/stage" && zip -qr "$work/bundle.zip" .)
    code=0
    sh "$script" "$work/bundle.zip" "$@" > "$work/out" 2>&1 || code=$?
    [ "$code" -eq "$expectedCode" ] || { echo "FAIL $scenario: exit $code, expected $expectedCode" >&2; cat "$work/out" >&2; exit 1; }
    grep -Fq "$expectedText" "$work/out" || { echo "FAIL $scenario: output lacks '$expectedText'" >&2; cat "$work/out" >&2; exit 1; }
    echo "ok: $scenario"
}

stage
check goodSigned 0 "bundle OK" 1.2.3

stage
find "$work/stage" -name '*.asc' -delete
check goodUnsigned 0 "bundle OK" 1.2.3 --unsigned

stage
rm "$work/stage/$dir/cocoatouch-1.2.3.aar.asc"
check missingSignature 1 "missing: $dir/cocoatouch-1.2.3.aar.asc" 1.2.3

stage
mkdir -p "$work/stage/com/starkbank/cocoatouch/0.0.0-ci"
echo stray > "$work/stage/com/starkbank/cocoatouch/0.0.0-ci/x"
check entryOutsideVersionDir 1 "outside $dir" 1.2.3

stage
scm=
repackPom
check pomWithoutScm 1 "missing: <scm>" 1.2.3

stage
projectUrl=
repackPom
check projectUrlMissing 1 "missing: <url>" 1.2.3

stage
check wrongVersionArgument 1 "outside com/starkbank/cocoatouch/9.9.9" 9.9.9

stage
echo stray > "$work/stage/::warning::first"
echo stray > "$work/stage/::warning::second"
check entryNamedLikeAWorkflowCommand 1 "outside $dir" 1.2.3
if grep -q '^::' "$work/out"; then
    echo "FAIL entryNamedLikeAWorkflowCommand: an entry name starts a line, so the runner would read it as a workflow command" >&2
    cat "$work/out" >&2
    exit 1
fi

stage
mkdir -p "$work/stage/com/other/x/1"
echo stray > "$work/stage/com/other/x/1/x-1.jar"
check extraArtifactUnderAnotherCoordinate 1 "outside $dir" 1.2.3

stage
echo stray > "$work/stage/$dir/STRAY.txt"
check strayFileInsideTheVersionDirectory 1 "unexpected in $dir:" 1.2.3
grep -Fxq "| $dir/STRAY.txt" "$work/out" || { echo "FAIL strayFileInsideTheVersionDirectory: the offender is not listed" >&2; cat "$work/out" >&2; exit 1; }

stage
check preExistingSignatureInUnsignedMode 1 "unexpected in $dir:" 1.2.3 --unsigned

stage
addSuffixes .sha256 .sha512
check checksumsOfEveryKindAreAcceptedSigned 0 "bundle OK" 1.2.3
find "$work/stage" -name '*.asc' -delete
check checksumsOfEveryKindAreAcceptedUnsigned 0 "bundle OK" 1.2.3 --unsigned

stage
addSuffixes .asc.md5 .asc.sha1
check signatureAndItsChecksumsAreAcceptedInSignedMode 0 "bundle OK" 1.2.3

stage
find "$work/stage" -name '*.asc' -delete
addSuffixes .asc.md5
check signedChecksumsRefusedInUnsignedMode 1 "unexpected in $dir:" 1.2.3 --unsigned

# zip(1) cannot write these entries, so Python's zipfile adds them to an otherwise valid bundle.
checkCrafted() {
    scenario=$1
    expectedText=$2
    kind=$3
    stage
    (cd "$work/stage" && zip -qr "$work/bundle.zip" .)
    python3 -W ignore -I - "$work/bundle.zip" "$kind" "$dir" <<'PY'
import sys, zipfile
path, kind, dirName = sys.argv[1:4]
z = zipfile.ZipFile(path, "a")
if kind == "dirEscape":
    z.writestr("../../etc/", "")
elif kind == "dirAbsolute":
    z.writestr("/abs/", "")
elif kind == "dirWithData":
    z.writestr(dirName + "/evil.jar/", "data")
elif kind == "duplicate":
    z.writestr(dirName + "/cocoatouch-1.2.3.aar", "second copy")
elif kind == "symlink":
    info = zipfile.ZipInfo(dirName + "/cocoatouch-1.2.3.aar.sha256")
    info.create_system = 3
    info.external_attr = 0o120777 << 16
    z.writestr(info, "/etc/passwd")
z.close()
PY
    code=0
    sh "$script" "$work/bundle.zip" 1.2.3 > "$work/out" 2>&1 || code=$?
    [ "$code" -eq 1 ] || { echo "FAIL $scenario: exit $code, expected 1" >&2; cat "$work/out" >&2; exit 1; }
    grep -Fq "$expectedText" "$work/out" || { echo "FAIL $scenario: output lacks '$expectedText'" >&2; cat "$work/out" >&2; exit 1; }
    ! grep -q '^::' "$work/out" || { echo "FAIL $scenario: a line starts with ::" >&2; cat "$work/out" >&2; exit 1; }
    echo "ok: $scenario"
}

checkCrafted directoryEntryThatEscapes "unexpected directory entries:" dirEscape
checkCrafted absoluteDirectoryEntry "unexpected directory entries:" dirAbsolute
checkCrafted directoryEntryThatCarriesData "unexpected directory entries:" dirWithData
checkCrafted duplicateEntry "duplicate entries:" duplicate
checkCrafted symlinkEntry "symlink entries:" symlink

echo "all bundle verifier scenarios passed"
