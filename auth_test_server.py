#!/usr/bin/env python3
"""Test auth server for Minecraft Relauncher.

Usage:
    python3 auth_test_server.py

Then configure PrismLauncher to launch mod, it will open browser to
http://localhost:3000?return=...  and this server will handle it.
"""
import http.server
import urllib.parse

PORT = 3000

PAGE = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>Minecraft Auth Test</title>
<style>
body { font-family: system-ui, sans-serif; text-align: center; padding: 80px 20px; }
h1 { font-size: 1.8em; margin-bottom: 8px; }
p { color: #555; margin-bottom: 32px; }
button {
    padding: 14px 40px; font-size: 18px; cursor: pointer;
    border: none; border-radius: 8px; background: #4a90d9; color: #fff;
}
button:hover { background: #357abd; }
button:disabled { opacity: .5; cursor: default; }
pre { background: #f5f5f5; padding: 12px; border-radius: 6px; display: inline-block; text-align: left; margin-top: 24px; }
</style>
</head>
<body>
<h1>Minecraft Auth Test</h1>
<p id="status">Loading...</p>
<button id="confirm">Confirm &amp; Authorize</button>
<pre id="debug"></pre>
<script>
const q = new URLSearchParams(window.location.search);
const ret = q.get('return');
const dbg = document.getElementById('debug');
const btn = document.getElementById('confirm');
const status = document.getElementById('status');

if (ret) {
  status.textContent = 'Return URL: ' + ret;
  dbg.textContent = 'Return: ' + ret;
  btn.onclick = function() {
    var sep = ret.indexOf('?') === -1 ? '?' : '&';
    var url = ret + sep + [
      'username=TestPlayer',
      'uuid=12345678-1234-1234-1234-123456789abc',
      'accessToken=test-token-12345',
      'userType=mojang',
      'userProperties=%7B%7D'
    ].join('&');
    dbg.textContent = 'Redirecting to:\\n' + url;
    window.location.href = url;
  };
} else {
  status.textContent = 'No return URL provided';
  btn.disabled = true;
  dbg.textContent = 'Add ?return=URL to the query string';
}
</script>
</body>
</html>"""

class Handler(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.end_headers()
        self.wfile.write(PAGE.encode("utf-8"))

if __name__ == "__main__":
    server = http.server.HTTPServer(("", PORT), Handler)
    print(f"Auth test server running on http://localhost:{PORT}")
    print(f"Expected by mod: http://localhost:{PORT}?return=...")
    server.serve_forever()
