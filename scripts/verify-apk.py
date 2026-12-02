import struct, sys, zipfile, hashlib
with zipfile.ZipFile(sys.argv[1]) as z:
    vad=z.read("assets/ggml-silero-v5.1.2.bin")
    assert len(vad)==885098 and hashlib.sha256(vad).hexdigest()=="29940d98d42b91fbd05ce489f3ecf7c72f0a42f027e4875919a28fb4c04ea2cf","Silero asset inválido"
    expected={"arm64-v8a","armeabi-v7a","x86","x86_64"}
    libs=[n for n in z.namelist() if n.startswith("lib/") and n.endswith(".so")]
    assert {n.split("/")[1] for n in libs if n.endswith("/libeleanor.so")}==expected, libs
    for name in ("libvosk.so","libjnidispatch.so","libeleanor_whisper.so"):
        assert {n.split("/")[1] for n in libs if n.endswith("/"+name)}==expected, (name,libs)
    for n in libs:
        if n.split("/")[1] not in {"arm64-v8a","x86_64"}:continue
        data=z.read(n)
        assert data[:5]==b"\x7fELF\x02" and data[5]==1,n
        phoff=struct.unpack_from("<Q",data,32)[0]
        entsize,count=struct.unpack_from("<HH",data,54)
        for i in range(count):
            offset=phoff+i*entsize
            if struct.unpack_from("<I",data,offset)[0]==1:
                assert struct.unpack_from("<Q",data,offset+48)[0]>=16384,n
print("All four ABIs and 64-bit ELF page alignments OK")
