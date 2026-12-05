import zipfile, re, sys
src, dst = sys.argv[1], sys.argv[2]
zin = zipfile.ZipFile(src)
zout = zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED)
names = zin.namelist()
order = sorted(names, key=lambda n: 0 if n == '[Content_Types].xml' else 1)
for n in order:
    if n.startswith('ppt/slides/') or n.startswith('ppt/notesSlides/'):
        continue
    data = zin.read(n)
    if n == '[Content_Types].xml':
        s = data.decode()
        s = re.sub(r'<Override [^>]*PartName="/ppt/(slides|notesSlides)/[^"]+"/>', '', s)
        if 'Extension="jpeg"' not in s:
            s = s.replace('<Default ContentType="image/png" Extension="png"/>', '<Default ContentType="image/png" Extension="png"/><Default ContentType="image/jpeg" Extension="jpeg"/>')
        data = s.encode()
    elif n == 'ppt/_rels/presentation.xml.rels':
        s = data.decode()
        s = re.sub(r'<Relationship [^>]*Target="slides/[^"]+"/>', '', s)
        data = s.encode()
    elif n == 'ppt/presentation.xml':
        s = data.decode()
        s = re.sub(r'<p:sldIdLst>.*?</p:sldIdLst>', '<p:sldIdLst></p:sldIdLst>', s)
        data = s.encode()
    zout.writestr(zin.getinfo(n), data) if False else zout.writestr(n, data)
zout.close()
