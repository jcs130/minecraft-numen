"""Build the hosted pathing-memory overlay without installing it."""

import argparse
from copy import copy
import hashlib
import os
from pathlib import Path
import subprocess
import zipfile


BASE_SHA256 = "6b6dd7ebf5db68ba6afb9e85194c47945f954b96eb767cd27f06d7535f95d71d"
SOURCE = Path(__file__).resolve().parent / "numen/pathing/src/main/java/com/dwinovo/numen/pathing"
INPUTS = ("drive/Trip.java", "search/Searches.java", "search/TripMemory.java")
PACKAGE = "com/dwinovo/numen/hosted/pathing/"
PREVIOUS = b"0.1.5-hosted.2-walk-only"
VERSION = b"0.1.5-hosted.2-async-route-memory"


def digest(file):
    return hashlib.sha256(file.read_bytes()).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("server", "baseline", "api", "javac", "output"):
        parser.add_argument("--" + name, required=True, type=Path)
    args = parser.parse_args()
    if digest(args.baseline) != BASE_SHA256:
        raise ValueError("Unreviewed hosted base JAR")
    if args.output.resolve().is_relative_to(args.server.resolve()):
        raise ValueError("Build outside the server directory")
    args.output.mkdir(parents=True, exist_ok=False)
    classes = args.output / "classes"
    staged = []
    for name in INPUTS:
        target = args.output / "src" / PACKAGE / name
        target.parent.mkdir(parents=True, exist_ok=True)
        source = (SOURCE / name).read_text(encoding="utf-8")
        target.write_text(source.replace("com.dwinovo.numen.", "com.dwinovo.numen.hosted."), encoding="utf-8")
        staged.append(target)
    libraries = [args.baseline, args.api, args.server / "versions/1.21.1/paper-1.21.1.jar",
                 *(args.server / "libraries").rglob("*.jar")]
    flags = ["-encoding", "UTF-8", "--release", "21", "-proc:none", "-implicit:none",
             "-cp", os.pathsep.join(path.as_posix() for path in libraries), "-d", classes.as_posix()]
    args_file = args.output / "javac.args"
    args_file.write_text("\n".join(f'"{arg}"' for arg in flags + [path.as_posix() for path in staged]), encoding="utf-8")
    subprocess.run([str(args.javac), "@" + str(args_file)], check=True)
    overlays = {path.relative_to(classes).as_posix(): path.read_bytes() for path in classes.rglob("*.class")}
    owners = {PACKAGE + name.removesuffix(".java") for name in INPUTS}
    if {name.removesuffix(".class").split("$", 1)[0] for name in overlays} != owners:
        raise ValueError("Unexpected compiled pathing classes")
    output = args.output / ("numen_hosted-1.21.1-" + VERSION.decode() + ".jar")
    with zipfile.ZipFile(args.baseline) as incoming:
        descriptor = incoming.read("paper-plugin.yml")
        if descriptor.count(PREVIOUS) != 1:
            raise ValueError("Unexpected original hosted version")
        overlays["paper-plugin.yml"] = descriptor.replace(PREVIOUS, VERSION)
        source_names = set(incoming.namelist())
        additions = {PACKAGE + "drive/Trip$Planned.class", PACKAGE + "search/TripMemory$Learning.class"}
        if set(overlays) - source_names != additions:
            raise ValueError("Unexpected new hosted entries")
        with zipfile.ZipFile(output, "x", compression=zipfile.ZIP_DEFLATED) as outgoing:
            for entry in incoming.infolist():
                data = overlays[entry.filename] if entry.filename in overlays else incoming.read(entry)
                outgoing.writestr(copy(entry), data)
            for name in sorted(additions):
                outgoing.writestr(name, overlays[name])
        with zipfile.ZipFile(output) as packed:
            if packed.testzip() is not None or set(packed.namelist()) != source_names | additions:
                raise ValueError("Hosted archive corrupt or incomplete")
            changes = {name for name in source_names if incoming.read(name) != packed.read(name)}
            if not changes <= set(overlays) or not {owner + ".class" for owner in owners} <= changes:
                raise ValueError("Unexpected hosted entry change")
    print(f"{output} SHA-256 {digest(output)}")


if __name__ == "__main__":
    main()
