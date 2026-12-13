import subprocess, pathlib, hashlib, json, csv, collections
rows=[]
for repo in ['Eleanor','Eleanor-ota']:
 def git(*a):return subprocess.check_output(['git','-C',repo,*a])
 objs={l.split(' ',1)[0]:l.split(' ',1)[1] if ' ' in l else '' for l in git('rev-list','--objects','--all').decode().splitlines()}
 head={l.split('\t',1)[0].split()[2] for l in git('ls-tree','-r','HEAD').decode().splitlines()}
 checks=subprocess.run(['git','-C',repo,'cat-file','--batch-check=%(objectname) %(objecttype) %(objectsize)'],input=('\n'.join(objs)+'\n').encode(),capture_output=True,check=True)
 blobs=[l.split()[0] for l in checks.stdout.decode().splitlines() if l.split()[1]=='blob']
 p=subprocess.Popen(['git','-C',repo,'cat-file','--batch'],stdin=subprocess.PIPE,stdout=subprocess.PIPE)
 for h in blobs:
  p.stdin.write((h+'\n').encode());p.stdin.flush()
  b,t,n=p.stdout.readline().decode().strip().split();data=p.stdout.read(int(n));assert p.stdout.read(1)==b'\n'
  flags=[]
  if hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest()!=h:flags.append('HASH_MISMATCH')
  if data.lstrip().startswith((b'$(cat ',b'$(<',b'${cat ')):flags.append('SHELL_LITERAL_AT_START')
  if b'truncated for brevity' in data:flags.append('TRUNCATION_MARKER')
  if objs[h].endswith('.json'):
   try:json.loads(data)
   except Exception: flags.append('INVALID_JSON')
  rows.append([repo,h,objs[h],len(data),hashlib.sha256(data).hexdigest(),h in head,';'.join(flags) or 'none'])
 p.stdin.close();assert p.wait()==0
with open('audit-historical-blobs.csv','w') as f:
 w=csv.writer(f,lineterminator="\n");w.writerow(['repository','git_blob','example_path','bytes','sha256','current_head','flags']);w.writerows(rows)
for n in ['Eleanor','Eleanor-ota']:
 s=[r for r in rows if r[0]==n];print(n,len(s),sum(r[3] for r in s),collections.Counter(flag for r in s for flag in r[-1].split(';') if flag!='none'))
 for r in s:
  if 'SHELL_LITERAL' in r[-1] or 'HASH_MISMATCH' in r[-1]:print(r[1][:12],r[2],r[-1])
