import json
import os
from pathlib import Path
import select
import subprocess
import sys

ROOT = Path('/home/makaiqi/projects/EAT')
SERIAL = os.environ.get('ANDROID_SERIAL')
if not SERIAL:
    raise SystemExit('ANDROID_SERIAL is required; use only the currently authorized device')
OUT = ROOT / '.verification'
OUT.mkdir(exist_ok=True)
ENV = dict(os.environ)
ENV.update({
    'HOME': str(ROOT / '.home'),
    'TMPDIR': str(ROOT / '.tmp'),
    'PATH': f"{ROOT / '.toolchain/node-24/bin'}:{ROOT / '.toolchain/android-sdk/platform-tools'}:" + ENV.get('PATH', ''),
    'ADB_PATH': str(ROOT / '.toolchain/android-sdk/platform-tools/adb'),
    'ANDROID_SERIAL': SERIAL,
    'ADB_SERVER_SOCKET': 'tcp:5038',
    'ANDROID_ADB_SERVER_PORT': '5038',
    'SCRCPY_SERVER_PATH': str(ROOT / '.toolchain/scrcpy/scrcpy-server'),
    'SCRCPY_SERVER_VERSION': '3.3.4',
    'FFMPEG_PATH': '/usr/bin/ffmpeg',
    'FFPLAY_PATH': '/usr/bin/ffplay',
    'DISPLAY': '',
    'WAYLAND_DISPLAY': '',
    'SDL_VIDEODRIVER': '',
})
log_path = OUT / 'mcp-stream.log'
log = log_path.open('w', encoding='utf-8')
proc = subprocess.Popen(
    [str(ROOT / '.toolchain/node-24/bin/node'), str(ROOT / 'tools/scrcpy-mcp/dist/index.js')],
    cwd=ROOT / 'tools/scrcpy-mcp', env=ENV,
    stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=log,
)


def send(message):
    proc.stdin.write(json.dumps(message, separators=(',', ':')).encode() + bytes([10]))
    proc.stdin.flush()


def receive(timeout=90):
    if proc.poll() is not None:
        raise RuntimeError(f'MCP server exited with {proc.returncode}; see {log_path}')
    ready, _, _ = select.select([proc.stdout], [], [], timeout)
    if not ready:
        raise TimeoutError('MCP response timed out')
    line = proc.stdout.readline()
    if not line:
        raise RuntimeError('MCP stream closed while reading response')
    return json.loads(line)


def call(identifier, method, params=None):
    send({'jsonrpc': '2.0', 'id': identifier, 'method': method, **({'params': params} if params is not None else {})})
    while True:
        response = receive()
        if response.get('id') == identifier:
            return response


try:
    call(1, 'initialize', {
        'protocolVersion': '2025-06-18',
        'capabilities': {},
        'clientInfo': {'name': 'kimi-work-wsl', 'version': '1.0.0'},
    })
    send({'jsonrpc': '2.0', 'method': 'notifications/initialized'})
    response = call(2, 'tools/call', {
        'name': 'start_video_stream',
        'arguments': {'serial': ENV['ANDROID_SERIAL'], 'port': 7183},
    })
    if response.get('error') or response.get('result', {}).get('isError'):
        raise RuntimeError(json.dumps(response, ensure_ascii=False))
    result = response.get('result', {})
    structured = result.get('structuredContent', {})
    url = structured.get('url')
    if not url:
        raise RuntimeError(json.dumps(response, ensure_ascii=False))
    payload = {'status': 'started', 'url': url, 'serial': ENV['ANDROID_SERIAL'], 'response': structured}
    (OUT / 'scrcpy-stream.json').write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding='utf-8')
    print('STREAM_URL ' + url, flush=True)
    print('SCRCPY_MCP_STREAM_STARTED', flush=True)
    code = proc.wait()
    raise SystemExit(code)
except Exception as error:
    print(str(error), file=sys.stderr, flush=True)
    proc.terminate()
    try:
        proc.wait(timeout=5)
    except subprocess.TimeoutExpired:
        proc.kill()
    raise
