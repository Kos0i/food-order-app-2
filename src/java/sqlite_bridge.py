"""Binary transport for a single local SQLite connection. Contains no restaurant rules."""
import sqlite3
import struct
import sys
from pathlib import Path

reader, writer = sys.stdin.buffer, sys.stdout.buffer

def integer():
    return struct.unpack(">i", reader.read(4))[0]

def read_text():
    return reader.read(integer()).decode("utf-8")

def write_text(value):
    if value is None:
        writer.write(struct.pack(">i", -1))
        return
    encoded = str(value).encode("utf-8")
    writer.write(struct.pack(">i", len(encoded)) + encoded)

def serve():
    uri = Path(sys.argv[1]).resolve().as_uri() + "?mode=rw"
    db = sqlite3.connect(uri, uri=True, isolation_level=None, timeout=10)
    db.execute("PRAGMA foreign_keys=ON")
    try:
        while header := reader.read(4):
            sql = reader.read(struct.unpack(">i", header)[0]).decode("utf-8")
            params = []
            for _ in range(integer()):
                params.append(struct.unpack(">q", reader.read(8))[0] if reader.read(1) == b"\x01" else read_text())
            try:
                cur = db.execute(sql, params)
                rows = cur.fetchall()
                writer.write(b"\x00" + struct.pack(">ii", len(rows), len(cur.description or ())))
                for row in rows:
                    for value in row:
                        write_text(value)
            except sqlite3.Error as exc:
                writer.write(b"\x01")
                write_text(str(exc))
            writer.flush()
    finally:
        db.close()

if __name__ == "__main__":
    serve()
