"""Servidor de prueba: videos lentos (con reanudación), uno que falla dos veces y uno bloqueado."""
import http.server, os, re, socketserver, time
veces = {}
class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def do_HEAD(self): self.do_GET(True)
    def do_GET(self, head=False):
        n = self.path.strip("/").split("?")[0]; veces[n] = veces.get(n, 0) + 1
        code = 403 if n.startswith("bloqueado") else 503 if n.startswith("inestable") and veces[n] <= 1 else 0
        if code or not n.endswith(".mp4"):
            print(n, code or 404, flush=True); self.send_response(code or 404); self.send_header("Content-Length", "0"); self.end_headers(); return
        data = open("video.mp4", "rb").read(); a, b = 0, len(data) - 1
        m = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range", ""))
        if m: a = int(m[1]); b = int(m[2]) if m[2] else b
        print(n, "HEAD" if head else "GET", self.headers.get("Range"), flush=True)
        self.send_response(206 if m else 200); self.send_header("Content-Type", "video/mp4"); self.send_header("Accept-Ranges", "bytes")
        if m: self.send_header("Content-Range", f"bytes {a}-{b}/{len(data)}")
        self.send_header("Content-Length", str(b - a + 1)); self.end_headers()
        if head: return
        try:
            for i in range(a, b + 1, 40000):
                self.wfile.write(data[i:min(i + 40000, b + 1)]); time.sleep(0.12 if "lento" in n else 0)
        except (BrokenPipeError, ConnectionResetError): print(n, "cortado", flush=True); self.close_connection = True
    def log_message(self, *a): pass
class S(socketserver.ThreadingMixIn, http.server.HTTPServer): daemon_threads = True
S(("0.0.0.0", 8000), H).serve_forever()
