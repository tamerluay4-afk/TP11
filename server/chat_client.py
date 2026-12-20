"""TP11 - Console client, to test the chat from a second computer.
Usage: python chat_client.py SERVER_IP [PORT] [NICKNAME]
"""
import socket
import sys
import threading

host = sys.argv[1] if len(sys.argv) > 1 else "127.0.0.1"
port = int(sys.argv[2]) if len(sys.argv) > 2 else 5000
nick = sys.argv[3] if len(sys.argv) > 3 else "PC"

s = socket.create_connection((host, port))
s.sendall((nick + "\n").encode("utf-8"))


def reader():
    for line in s.makefile("r", encoding="utf-8"):
        print(line.rstrip())
    print("Disconnected.")


threading.Thread(target=reader, daemon=True).start()
try:
    for line in sys.stdin:
        s.sendall(line.encode("utf-8"))
except KeyboardInterrupt:
    pass
s.close()
