"""Loopback HTTP adapter for the four routes used by the supplied Telegram bot."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from urllib.parse import parse_qs, urlsplit
from run import invoke, item_args

def serve(path, port=8080):
    class Handler(BaseHTTPRequestHandler):
        def respond(self, status, data):
            body = json.dumps(data, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type","application/json; charset=utf-8")
            self.send_header("Content-Length",str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def dispatch(self):
            route = urlsplit(self.path)
            if route.path not in ("/menu","/register","/order","/status"):
                return self.respond(404, {"error":"Маршрут не найден"})
            method = "POST" if route.path in ("/register","/order") else "GET"
            if self.command != method:
                return self.respond(405, {"error":"Неверный метод"})
            try:
                if method == "POST":
                    length = int(self.headers.get("Content-Length",0))
                    if not 0 < length <= 65536:
                        return self.respond(400, {"error":"Некорректный размер запроса"})
                    data = json.loads(self.rfile.read(length))
                if route.path == "/menu":
                    op, args = "menu", []
                elif route.path == "/register":
                    if not all(isinstance(data.get(k),str) for k in ("name","phone")):
                        raise ValueError("Имя и телефон должны быть строками")
                    op, args = "register", [data["telegram_id"],data["name"],data["phone"]]
                elif route.path == "/order":
                    op, args = "create",[data["telegram_id"],*item_args(data["items"])]
                else:
                    q = parse_qs(route.query)
                    if "order_id" in q:
                        op, args = "status", [q["order_id"][0]]
                    else:
                        op, args = "latest", [q["telegram_id"][0]]
                code, payload = invoke(path, op, args)
                if code == 0:
                    return self.respond(200, payload["items"] if op == "menu" else payload)
                missing = op in ("status","latest") and ("заказов нет" in payload["error"] or " нет" in payload["error"])
                return self.respond(500 if code == 3 else 404 if missing else 400, payload)
            except (KeyError,ValueError,TypeError,AttributeError) as exc:
                return self.respond(400, {"error":f"Некорректный запрос: {exc}"})
        do_POST = dispatch
        do_GET = dispatch

    with ThreadingHTTPServer(("127.0.0.1",port),Handler) as server:
        print(f"http://127.0.0.1:{server.server_port}", flush=True)
        server.serve_forever()
