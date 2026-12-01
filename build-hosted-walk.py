from pathlib import Path
import subprocess
from copy import copy
import zipfile
import hashlib
root=Path.cwd()
source=root/"numen/common/src/main/java"
build=root/"build-hosted-walk"
classes=build/"classes"
classes.mkdir(parents=True,exist_ok=True)
inputs=[
  "com/dwinovo/numen/task/move/MoveToTaskRecord.java",
  "com/dwinovo/numen/task/move/MoveToCompanionTask.java",
  "com/dwinovo/numen/tools/work/MoveApi.java"
]
staged=[]
for name in inputs:
    text=(source/name).read_text(encoding="utf-8")
    out=build/"src"/name.replace("/numen/","/numen/hosted/")
    out.parent.mkdir(parents=True,exist_ok=True)
    text=text.replace("com.dwinovo.numen.","com.dwinovo.numen.hosted.").replace("numen.move.","numen_hosted.move.")
    out.write_text(text,encoding="utf-8")
    staged.append(out)
server=Path("E:/MC/server")
hosted=server/"plugins/numen_hosted-1.21.1-0.1.5-hosted.2-880cd67f7836.jar"
api=server/"plugins/numen_hosted_api-1.21.1-0.1.5-hosted.2-8e13a2d3174c.jar"
assert hashlib.sha256(hosted.read_bytes()).hexdigest()=="be85eb1a78b252a524dc9a2724d6d2b8a0d65d2e508190d6df934c89e5fcfb2c"
cp=[hosted,api,server/"versions/1.21.1/paper-1.21.1.jar",*(server/"libraries").rglob("*.jar")]
arguments=["-encoding","UTF-8","--release","21","-proc:none","-cp",";".join(x.as_posix() for x in cp),"-d",classes.as_posix(),*(x.as_posix() for x in staged)]
javac=Path("E:/MC/jdk/jdk-21.0.12.1+1/bin/javac.exe")
args=build/"javac.txt"
args.write_text("\n".join(f'"{v}"' for v in arguments),encoding="utf-8")
subprocess.run([str(javac),"@"+str(args)],check=True)
overlays={p.relative_to(classes).as_posix():p.read_bytes() for p in classes.rglob("*.class") if "`$" not in p.name}
print("compiled",sorted(overlays))
with zipfile.ZipFile(hosted) as incoming:
    assert overlays.keys()<=set(incoming.namelist())
    descriptor=incoming.read("paper-plugin.yml")
    assert b"0.1.5-hosted.2" in descriptor
    overlays["paper-plugin.yml"]=descriptor.replace(b"0.1.5-hosted.2",b"0.1.5-hosted.2-walk-only",1)
    output=build/"numen_hosted-1.21.1-0.1.5-hosted.2-walk-only.jar"
    with zipfile.ZipFile(output,"w",compression=zipfile.ZIP_DEFLATED) as outgoing:
        for entry in incoming.infolist():
            outgoing.writestr(copy(entry),overlays[entry.filename] if entry.filename in overlays else incoming.read(entry))
    with zipfile.ZipFile(output) as packed:
        assert packed.testzip() is None
        assert {entry.filename for entry in incoming.infolist() if incoming.read(entry)!=packed.read(entry.filename)}==set(overlays)
    print(output,hashlib.sha256(output.read_bytes()).hexdigest())
