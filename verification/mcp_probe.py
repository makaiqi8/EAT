import json, os, select, subprocess, time
from pathlib import Path
root = Path('/home/makaiqi/projects/EAT')
env = dict(os.environ, HOME=str(root/'.home'), PATH=str(root/'.toolchain/node-24/bin')+':/usr/bin:/bin')
p = subprocess.Popen([str(root/'.toolchain/node-24/bin/node'), str(root/'tools/scrcpy-mcp/dist/index.js')], cwd=root/'tools/scrcpy-mcp', env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
body = json.dumps({'jsonrpc':'2.0','id':1,'method':'initialize','params':{'protocolVersion':'2024-11-05','capabilities':{},'clientInfo':{'name':'probe','version':'1'}}}).encode()
p.stdin.write(f'Content-Length: {len(body)}\r\n\r\n'.encode()+body)
p.stdin.flush()
ready,_,_=select.select([p.stdout],[],[],10)
if ready:
    print(os.read(p.stdout.fileno(),65536).decode('utf-8','replace'))
else:
    print('NO_INITIALIZE_RESPONSE')
p.terminate()
