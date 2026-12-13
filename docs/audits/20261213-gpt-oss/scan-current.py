import subprocess, pathlib, hashlib, csv, json, ast, re, xml.etree.ElementTree as ET, tomllib, collections, yaml
root=pathlib.Path.cwd()
def git(repo,*args): return subprocess.check_output(['git','-C',str(repo),*args])
def group(path):
 if path.startswith('.github/'): return 'CI/CD'
 if path.startswith('android/app/src/test/'): return 'Android tests'
 if path.startswith('android/app/src/main/java/'):
  n=pathlib.Path(path).stem
  for k,patterns in [('Voice','Voice Speech Audio Capture NeuralVad NeuralEndpoint Whisper Transcript'),('Vision','Vision Face Eyes'),('OTA','Ota Module CanonicalJson PersistenceGuard'),('Online/auth','Online Supabase Plugin Connector Api Import Integration'),('UI','MainActivity Ui KnowledgeActivity AndroidActionRouter'),('Intelligence','Cognitive Model NativeEngine Session AnswerRouter SystemIntent SystemTool Evidence OfficialEvidenceReader Language SearchPolicy Verification ResearchTrace ResearchSpeech RuntimeSpec Device')]:
   if any(n.startswith(s) for s in patterns.split()):return k
  return 'Android other'
 if path.startswith('android/'):return 'Android build/native/resources'
 if path.startswith('brain/'):return 'Native inference / model'
 if path.startswith('supabase/'):return 'Supabase'
 if path.startswith('tests/'):return 'Test/evaluation'
 if path.startswith('scripts/'):return 'Scripts'
 if path.startswith('docs/'):return 'Docs/history'
 if path.startswith('hardware/'):return 'Hardware'
 if path.startswith('modules/'):return 'Modular content'
 return 'Project / metadata'
rows=[]; tree_summary={}
for name in ('Eleanor','Eleanor-ota'):
 repo=root/name; head=git(repo,'rev-parse','HEAD').decode().strip()
 files=git(repo,'ls-files','-z').decode().strip('\0').split('\0')
 tree={x.split('\t',1)[1]:x.split('\t',1)[0].split()[2] for x in git(repo,'ls-tree','-r','HEAD').decode().splitlines()}
 for path in files:
  p=repo/path; data=p.read_bytes(); sha=hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest(); issues=[]; check='UTF-8 + SHA Git'
  if sha!=tree[path]: issues.append('BLOB_MISMATCH')
  try: s=data.decode('utf-8')
  except UnicodeDecodeError: s='';issues.append('NON_UTF8')
  if b'\0' in data:issues.append('NUL')
  if data.lstrip().startswith((b'$(cat ',b'$(<',b'${cat ')): issues.append('SHELL_LITERAL_AT_START')
  suffix=p.suffix
  try:
   if suffix=='.json':json.loads(s);check+=' + JSON'
   elif suffix=='.py':ast.parse(s);check+=' + AST Python'
   elif suffix=='.xml':ET.fromstring(s);check+=' + XML'
   elif suffix=='.toml':tomllib.loads(s);check+=' + TOML'
   elif suffix in ('.yml','.yaml'):yaml.safe_load(s);check+=' + YAML'
   elif suffix=='.sh':
    res=subprocess.run(['bash','-n',str(p)],capture_output=True);check+=' + bash -n'
    if res.returncode: issues.append('BASH_SYNTAX')
   elif suffix=='.csv':
    list(csv.reader(s.splitlines(),strict=True));check+=' + CSV'
  except Exception as e:issues.append('PARSE_'+type(e).__name__)
  if 'truncated for brevity' in s:issues.append('TRUNCATION_MARKER')
  # Flags only; never print matched credentials. Review context separately.
  secrets=[]
  for rx,n in [(r'-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----','private_key_marker'),(r'\b(?:sk-or-v1-|sk-proj-|sb_secret_|ghp_|github_pat_)[A-Za-z0-9_-]{20,}','credential_pattern')]:
   if re.search(rx,s):secrets.append(n)
  if secrets:issues.extend(secrets)
  if suffix in ('.java','.cpp','.ts','.h') and s and not s.rstrip().endswith(('}',';','*/',';\n')):issues.append('NONSTANDARD_END_REVIEW')
  rows.append([name,head,group(path),path,sha,hashlib.sha256(data).hexdigest(),len(data),len(s.splitlines()),check,';'.join(issues) or 'none'])
 refs=git(repo,'for-each-ref','--format=%(refname) %(objectname)','refs/remotes/origin').decode().splitlines()
 tree_summary[name]={'head':head,'files':len(files),'branches':len([r for r in refs if not r.startswith('refs/remotes/origin/HEAD ')]),'commits':int(git(repo,'rev-list','--all','--count')),'refs':refs}
with open('audit-inventory.csv','w') as f:
 w=csv.writer(f,lineterminator="\n");w.writerow(['repository','commit','area','file','git_blob_sha1','sha256','bytes','lines','checks','flags']);w.writerows(rows)
pathlib.Path('audit-refs.json').write_text(json.dumps(tree_summary,indent=2))
print('FILES',len(rows),'BYTES',sum(r[6] for r in rows),'LINES',sum(r[7] for r in rows))
for name in tree_summary:
 sel=[r for r in rows if r[0]==name];print(name,'files',len(sel),'bytes',sum(r[6] for r in sel),'lines',sum(r[7] for r in sel),'branches',tree_summary[name]['branches'],'commits',tree_summary[name]['commits'])
 print(collections.Counter(r[2] for r in sel))
print('FLAGS')
for r in rows:
 if r[-1]!='none': print(r[0],r[3],r[-1])
