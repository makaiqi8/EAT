from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HTML = r'''<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>马上开饭 · 实时预览</title>
<style>
:root { color-scheme: dark; }
* { box-sizing: border-box; }
body { margin: 0; background: #0d0f12; color: #f5f2ed; font-family: sans-serif; overflow: hidden; }
header { height: 52px; display: flex; align-items: center; justify-content: space-between; padding: 0 14px; background: #171a1f; border-bottom: 1px solid #292e36; font-size: 13px; }
#status { color: #8edcb7; display: flex; align-items: center; gap: 6px; }
#status::before { content: ""; width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
main { height: calc(100vh - 52px); display: flex; align-items: center; justify-content: center; }
img { display: block; max-width: 100%; max-height: 100%; width: auto; height: auto; object-fit: contain; }
</style>
</head>
<body>
<header><span>马上开饭 · 实时预览</span><span id="status">正在接收画面</span></header>
<main><img id="phone" src="http://127.0.0.1:7183/" alt="安卓手机实时画面"></main>
<script>
const image = document.getElementById('phone');
const status = document.getElementById('status');
image.addEventListener('load', () => { status.textContent = '实时连接中'; });
image.addEventListener('error', () => {
  status.textContent = '连接中断，正在重试';
  setTimeout(() => { image.src = 'http://127.0.0.1:7183/?retry=' + Date.now(); }, 2000);
});
</script>
</body>
</html>'''

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == '/health':
            body = b'ok'
            content_type = 'text/plain; charset=utf-8'
        else:
            body = HTML.encode('utf-8')
            content_type = 'text/html; charset=utf-8'
        self.send_response(200)
        self.send_header('Content-Type', content_type)
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Cache-Control', 'no-store')
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *_):
        pass

server = ThreadingHTTPServer(('127.0.0.1', 7184), Handler)
print('PREVIEW_URL http://127.0.0.1:7184', flush=True)
server.serve_forever()
