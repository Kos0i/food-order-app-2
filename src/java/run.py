"""Build and run the Java coursework on Linux, macOS or Windows."""
import argparse
from datetime import datetime
import json
from pathlib import Path
import shutil
import sqlite3
import subprocess
import sys

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
SCENARIO = HERE / "data/scenario.json"

def build():
    out = HERE / "out"
    out.mkdir(exist_ok=True)
    compiler = ["javac"] if shutil.which("javac") else ["java", "-m", "jdk.compiler/com.sun.tools.javac.Main"]
    subprocess.run([*compiler, "-encoding", "UTF-8", "-d", str(out), *sorted(HERE.glob("*.java"))], check=True)

def initialize(path):
    # Exclusive creation protects an existing demonstration or working database.
    with path.open("xb"):
        pass
    try:
        db = sqlite3.connect(path)
        try:
            for name in ("schema.sql", "seed.sql"):
                db.executescript((ROOT / "db" / name).read_text(encoding="utf-8"))
        finally:
            db.close()
    except Exception:
        path.unlink()
        raise

def invoke(path, op, args, at=None):
    if not path.is_file():
        raise ValueError(f"Файл БД отсутствует: {path}. Выполните init.")
    if not (HERE / "out/Main.class").is_file():
        raise ValueError("Сначала выполните build.")
    cmd = ["java", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
           "-cp", str(HERE / "out"), "Main", sys.executable, str(HERE / "sqlite_bridge.py"),
           str(path.resolve()), op, at or datetime.now().strftime("%Y-%m-%d %H:%M"), *map(str, args)]
    result = subprocess.run(cmd, encoding="utf-8", stdout=subprocess.PIPE)
    return result.returncode, json.loads(result.stdout)

def json_args(row):
    op = row["op"]
    if op == "register_client":
        return "register", [row["telegram_id"], row["name"], row["phone"]]
    if op == "create_order":
        return "create", [row["telegram_id"], *item_args(row["lines"])]
    if op == "assign_courier":
        return "assign", [row["order_id"]]
    if op == "update_status":
        return "update", [row["order_id"], row["status"]]
    if op == "get_status":
        return "status", [row["order_id"]]
    raise ValueError(f"Неизвестная операция {op}")

def item_args(lines):
    args = []
    for line in lines:
        quantity = line.get("quantity")
        # Preserve JSON types: "1", true and 1.0 are not integer quantities.
        qty = str(quantity) if type(quantity) is int else "?"
        args.append(f"{line.get('item_id')}:{qty}")
    return args

def demo(path, scenario=SCENARIO):
    rows = json.loads(scenario.read_text(encoding="utf-8"))
    results = []
    for index, row in enumerate(rows, start=1):
        op, args = json_args(row)
        code, record = invoke(path, op, args, row["at"])
        if code not in (0, 2):
            raise RuntimeError(f"Шаг {index}: {record}")
        print(f"[{index:02}] {op}  {json.dumps(record, ensure_ascii=False)}")
        results.append((code, record))
    return results

def inspect_db(path):
    with sqlite3.connect(path.resolve().as_uri() + "?mode=ro", uri=True) as db:
        statement = ""
        for line in (ROOT / "db/queries.sql").read_text(encoding="utf-8").splitlines(True):
            statement += line
            if sqlite3.complete_statement(statement):
                cur = db.execute(statement)
                print(" | ".join(x[0] for x in cur.description))
                rows = cur.fetchall()
                for row in rows:
                    print(" | ".join("—" if v is None else str(v) for v in row))
                if not rows:
                    print("(0 строк)")
                statement = ""

def main():
    parser = argparse.ArgumentParser(description="КТ4. Обработка заказов ресторана")
    parser.add_argument("--db", type=Path, default=HERE / "restaurant.db")
    parser.add_argument("--at", help="Дата и время операции в формате ГГГГ-ММ-ДД ЧЧ:ММ")
    parser.add_argument("command", choices=["build","init","demo","check","test","serve","register","menu","create","assign","update","status","latest"])
    parser.add_argument("values", nargs="*")
    ns = parser.parse_args()
    if ns.command == "build":
        build()
    elif ns.command == "init":
        initialize(ns.db)
    elif ns.command == "demo":
        demo(ns.db, Path(ns.values[0]) if ns.values else SCENARIO)
    elif ns.command == "check":
        inspect_db(ns.db)
    elif ns.command == "test":
        return subprocess.call([sys.executable, "-B", str(HERE / "src/test/integration.py")])
    elif ns.command == "serve":
        from bot_http import serve
        serve(ns.db, int(ns.values[0]) if ns.values else 8080)
    else:
        code, result = invoke(ns.db, ns.command, ns.values, ns.at)
        print(json.dumps(result, ensure_ascii=False))
        return code
    return 0

if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, sqlite3.Error, ValueError, RuntimeError) as exc:
        sys.exit(f"Ошибка: {exc}")
