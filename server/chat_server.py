"""TP11 - Simple multi-client TCP chat server.
Protocol (UTF-8, one line = one message):
  1st line sent by a client = its nickname
  next lines = messages, broadcast to everybody as "nickname: message"
Run:  python chat_server.py
"""
import socket
import threading

HOST = "0.0.0.0"
PORT = 5000

clients = {}            # socket -> nickname
lock = threading.Lock()


def local_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80))   # no data is sent
        return s.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        s.close()


def broadcast(text):
    print(text)
    data = (text + "\n").encode("utf-8")
    with lock:
        for c in list(clients):
            try:
                c.sendall(data)
            except OSError:
                clients.pop(c, None)


def handle(conn, addr):
    nick = None
    try:
        f = conn.makefile("r", encoding="utf-8", newline="\n")
        nick = f.readline().strip() or addr[0]
        with lock:
            clients[conn] = nick
        broadcast(f"*** {nick} joined ***")
        for line in f:
            line = line.strip()
            if line:
                broadcast(f"{nick}: {line}")
    except OSError:
        pass
    finally:
        with lock:
            nick = clients.pop(conn, nick)
        try:
            conn.close()
        except OSError:
            pass
        if nick:
            broadcast(f"*** {nick} left ***")


def main():
    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind((HOST, PORT))
    srv.listen()
    print(f"Server running. Enter this address in the app: {local_ip()}  port {PORT}")
    while True:
        conn, addr = srv.accept()
        threading.Thread(target=handle, args=(conn, addr), daemon=True).start()


if __name__ == "__main__":
    main()
