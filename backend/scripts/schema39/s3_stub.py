"""Loopback object storage for schema39 API tests."""

from hashlib import sha256
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit


ROOT = Path(__file__).resolve().parents[2] / "target" / "schema39-lab" / "object-store"


class Storage(BaseHTTPRequestHandler):
    def object_file(self):
        path = urlsplit(self.path).path
        if not path.startswith(("/schema39-18039/", "/schema39-18040/")):
            self.send_error(404)
            return None
        return ROOT / sha256(path.encode()).hexdigest()

    def reply(self, status, data=b""):
        self.send_response(status)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_PUT(self):
        file = self.object_file()
        if file is None:
            return
        size = int(self.headers.get("Content-Length", "0"))
        if not 0 < size <= 20_000_000:
            self.send_error(400)
            return
        with file.open("wb") as handle:
            handle.write(self.rfile.read(size))
        self.reply(200)

    def do_GET(self):
        file = self.object_file()
        if file is None:
            return
        if file.is_file():
            self.reply(200, file.read_bytes())
        else:
            self.send_error(404)

    def do_DELETE(self):
        file = self.object_file()
        if file is not None:
            file.unlink(missing_ok=True)
            self.reply(204)


if __name__ == "__main__":
    ROOT.mkdir(parents=True, exist_ok=True)
    with ThreadingHTTPServer(("127.0.0.1", 19139), Storage) as server:
        print("Schema39 object storage listening on 127.0.0.1:19139", flush=True)
        server.serve_forever()
