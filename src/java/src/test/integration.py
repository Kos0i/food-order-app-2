"""Integration suite. Each method starts with its own new on-disk database."""
from concurrent.futures import ThreadPoolExecutor
from contextlib import redirect_stdout, closing
from io import StringIO
import json
from pathlib import Path
import sqlite3
import subprocess
import sys
import tempfile
import unittest
from urllib.request import urlopen, Request
from urllib.error import HTTPError

HERE = Path(__file__).resolve().parents[2]
sys.path.insert(0,str(HERE))
import run

class RestaurantChecks(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.db = Path(temp.name) / "test.db"
        run.initialize(self.db)

    def call(self, cmd, *args, at="2026-11-02 12:00", code=0):
        status, data = run.invoke(self.db,cmd,args,at)
        self.assertEqual(status,code,data)
        return data

    def sql(self, stmt, *args):
        with closing(sqlite3.connect(self.db)) as db:
            db.execute("PRAGMA foreign_keys=ON")
            rows = db.execute(stmt,args).fetchall()
            db.commit()
            return rows

    def value(self, stmt, *args):
        return self.sql(stmt,*args)[0][0]

    def fact(self, expected, actual):
        self.assertEqual(expected, actual)
        print("FACT", self._testMethodName.split("_")[1],
              json.dumps({"expected":expected,"actual":actual},ensure_ascii=False), flush=True)

    def test_01_registration(self):
        """Регистрация и повторное обращение с тем же Telegram ID."""
        a = self.call("register",3003,"Мария","1234567890")
        b = self.call("register",3003,"Мария С.","12345678901",at="2026-11-03 14:55")
        row = self.sql("SELECT name,registered_at,count(*) FROM clients WHERE telegram_id=3003")[0]
        self.fact([2,2,"Мария С.","2026-11-02 12:00",1], [a["client_id"],b["client_id"],*row])

    def test_02_register_limits(self):
        """Минимум/максимум длины имени и телефона, отказы за границами."""
        result = []
        for i,(name,phone,code) in enumerate([("А","1"*10,0),("Я"*50,"1"*15,0),("","1"*10,2),
                                              ("Я"*51,"1"*10,2),("А","1"*9,2),("А","1"*16,2)]):
            row = self.call("register",4000+i,name,phone,code=code)
            result.append("отказ" if "error" in row else "OK")
        self.fact(["OK","OK","отказ","отказ","отказ","отказ",3],result+[self.value("SELECT count(*) FROM clients")])

    def test_03_basket(self):
        """Объединение повторов и граничное количество порций."""
        result = []
        for specs,code in [(("1:1",),0),(("1:11","1:9"),0),(("1:11","1:10"),2),
                           (("1:0",),2),(("1:21",),2),((),2)]:
            data = self.call("create",2002,*specs,code=code)
            result.append(self.value("SELECT quantity FROM order_lines WHERE order_id=?",data["order_id"]) if code==0 else "отказ")
        self.fact([1,20,"отказ","отказ","отказ","отказ",9],result+[self.value("SELECT count(*) FROM orders")])

    def test_04_invalid_order(self):
        """Неизвестный клиент и заказ с тремя ошибочными строками."""
        a=self.call("create",9999,"1:1",code=2)["error"]
        b=self.call("create",2002,"99:1","7:1","3:0",code=2)["error"]
        self.fact([True,True,True,True,7,14],["не зарегистрирован" in a,"№99" in b,"недоступна" in b,
             "от 1 до 20" in b,self.value("SELECT count(*) FROM orders"),self.value("SELECT count(*) FROM order_lines")])

    def test_05_price(self):
        """Порог 2/3 порции и 4/5 доставок; последовательность двух скидок."""
        self.sql("DELETE FROM orders WHERE order_id=5")
        a=self.call("create",2002,"1:2")
        b=self.call("create",2002,"1:3")
        self.sql("UPDATE orders SET status_id=5,courier_id=1 WHERE order_id=6")
        c=self.call("create",2002,"1:3")
        self.fact([498,0,672.3,74.7,33.62,638.68,63868],
          [a["total_price"],a["volume_discount"],b["total_price"],c["volume_discount"],
           c["loyalty_discount"],c["total_price"],self.value("SELECT total_kop FROM orders WHERE order_id=?",c["order_id"])])

    def test_06_kitchen(self):
        """Две станции, пустая очередь, затем уже занятая кухня."""
        self.sql("DELETE FROM orders WHERE status_id IN (1,2,3)")
        a=self.call("create",2002,"1:2","3:1")
        b=self.call("create",2002,"5:1",at="2026-11-02 12:01")
        self.fact([28,24],[a["estimated_minutes"],b["estimated_minutes"]])

    def test_07_assign(self):
        """Неверный статус, назначение на границе одного свободного и повтор."""
        pre=self.call("assign",7,code=2)
        self.sql("UPDATE orders SET status_id=3,courier_id=1 WHERE order_id=7")
        self.call("create",2002,"5:1")
        self.sql("UPDATE orders SET status_id=3,courier_id=2 WHERE order_id=8")
        c=self.call("assign",6)
        repeat=self.call("assign",6,code=2)
        self.call("create",2002,"5:1")
        self.sql("UPDATE orders SET status_id=3 WHERE order_id=9")
        none=self.call("assign",9,code=2)
        self.fact([True,3,"курьер уже назначен","нет свободных курьеров",0,None],
            ["Готовится" in pre["error"],c["courier_id"],repeat["error"],none["error"],
             self.value("SELECT sum(is_free) FROM courier_availability"),
             self.value("SELECT courier_id FROM orders WHERE order_id=9")])

    def test_08_transitions(self):
        """Запрет пропуска этапа, неизвестного статуса и передачи без курьера."""
        a=self.call("update",7,"DELIVERED",code=2)
        b=self.call("update",7,"UNKNOWN",code=2)
        c=self.call("update",6,"ON_THE_WAY",code=2)
        self.fact([True,True,True,1,3],["недопустим" in a["error"],"неизвестный статус" in b["error"],
                  "не назначен" in c["error"],self.value("SELECT status_id FROM orders WHERE order_id=7"),
                  self.value("SELECT status_id FROM orders WHERE order_id=6")])

    def test_09_delivery(self):
        """Передача, завершение, освобождение сотрудника и запрет выхода из финала."""
        self.call("assign",6)
        busy=self.value("SELECT is_free FROM courier_availability WHERE courier_id=1")
        a=self.call("update",6,"ON_THE_WAY")
        b=self.call("update",6,"DELIVERED")
        c=self.call("update",6,"COOKING",code=2)
        self.fact([0,"ON_THE_WAY","DELIVERED",1,0,True],[busy,a["status"],b["status"],
            self.value("SELECT is_free FROM courier_availability WHERE courier_id=1"),
            self.call("status",6)["remaining_minutes"],"недопустим" in c["error"]])

    def test_10_status(self):
        """Номер отсутствует, расчёт до, точно в момент и после обещанного срока."""
        rest=[self.call("status",7,at="2026-11-02 "+t)["remaining_minutes"] for t in ["11:55","12:28","12:29","12:30"]]
        self.fact([34,1,0,0,"заказа №999 нет"],rest+[self.call("status",999,code=2)["error"]])

    def test_11_cancel(self):
        """Отмена до начала готовки, сохранение заказа в истории и нулевой остаток."""
        self.call("update",7,"CONFIRMED")
        a=self.call("update",7,"CANCELLED")
        b=self.call("update",6,"CANCELLED",code=2)
        self.fact(["CANCELLED",0,6,3,True],[a["status"],self.call("status",7)["remaining_minutes"],
              self.value("SELECT status_id FROM orders WHERE order_id=7"),
              self.value("SELECT status_id FROM orders WHERE order_id=6"),"недопустим" in b["error"]])

    def test_12_rollback(self):
        """Отказ второй строки после записи заголовка и первой строки."""
        self.sql("""CREATE TRIGGER stop_line BEFORE INSERT ON order_lines WHEN NEW.item_id=3
                    BEGIN SELECT RAISE(ABORT,'test: second line'); END""")
        a=self.call("create",2002,"1:1","3:1",code=3)
        self.fact(["ошибка базы данных или подключения",7,14,0],[a["error"],self.value("SELECT count(*) FROM orders"),
             self.value("SELECT count(*) FROM order_lines"),len(self.sql("PRAGMA foreign_key_check"))])

    def test_13_restart(self):
        """Сценарий КТ3. Каждый вызов, включая повторное чтение, запускает новую JVM."""
        with redirect_stdout(StringIO()):
            rows=run.demo(self.db)
        self.assertEqual([x[0] for x in rows],[0,2,2,2,0,0,0,0,0,2,2,2,0,0,0,0,0])
        b=self.call("status",8,at="2026-11-02 12:36")
        self.fact([17,999.3,49,406.6,56,39,24,"DELIVERED",0,99930,9,3],
           [len(rows),rows[4][1]["total_price"],rows[4][1]["estimated_minutes"],rows[5][1]["total_price"],
            rows[5][1]["estimated_minutes"],rows[8][1]["remaining_minutes"],rows[14][1]["remaining_minutes"],
            b["status"],b["remaining_minutes"],self.value("SELECT total_kop FROM orders WHERE order_id=8"),
            self.value("SELECT count(*) FROM orders"),self.value("SELECT count(*) FROM order_lines WHERE order_id=8")])

    def test_14_parallel(self):
        """Две JVM одновременно назначают курьера одному заказу."""
        with ThreadPoolExecutor(max_workers=2) as pool:
            outcomes=list(pool.map(lambda _: run.invoke(self.db,"assign",[6]),range(2)))
        self.fact([[0,2],1,2],[sorted(x[0] for x in outcomes),self.value("SELECT courier_id FROM orders WHERE order_id=6"),
               self.value("SELECT sum(is_free) FROM courier_availability")])

    def test_15_constraints(self):
        """СУБД сама отвергает неверный внешний ключ, дубликат и количество 21."""
        errors=[]
        for stmt in ["INSERT INTO order_lines VALUES(999,1,1,24900)",
                     "INSERT INTO order_lines VALUES(7,4,1,19900)",
                     "UPDATE order_lines SET quantity=21 WHERE order_id=7",
                     "DELETE FROM clients WHERE client_id=1"]:
            with self.assertRaises(sqlite3.IntegrityError) as error:
                self.sql(stmt)
            kind = error.exception.sqlite_errorname
            if stmt.startswith("DELETE"):
                self.assertIn(kind, ("SQLITE_CONSTRAINT_TRIGGER", "SQLITE_CONSTRAINT_FOREIGNKEY"))
                kind = "RESTRICT"
            errors.append(kind)
        self.sql("DELETE FROM orders WHERE order_id=7")
        self.fact(["SQLITE_CONSTRAINT_FOREIGNKEY","SQLITE_CONSTRAINT_PRIMARYKEY","SQLITE_CONSTRAINT_CHECK",
                   "RESTRICT",0],errors+[self.value("SELECT count(*) FROM order_lines WHERE order_id=7")])

    def test_16_menu_history(self):
        """Клиент видит только доступные блюда. Новая цена не меняет оплаченные строки."""
        menu=self.call("menu")["items"]
        a=self.call("create",2002,"1:1")
        self.sql("UPDATE menu_items SET price_kop=30000 WHERE item_id=1")
        self.fact([6,False,24900,23655],[len(menu),any(i["id"]=="7" for i in menu),
               self.value("SELECT unit_price_kop FROM order_lines WHERE order_id=?",a["order_id"]),
               self.value("SELECT total_kop FROM orders WHERE order_id=?",a["order_id"])])

    def test_17_http(self):
        """Четыре пути из api_client.py и ошибка ввода JSON через локальный HTTP."""
        proc=subprocess.Popen([sys.executable,str(HERE/"run.py"),"--db",str(self.db),"serve","0"],
                              stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,text=True)
        try:
            url=proc.stdout.readline().strip()
            def request(path,body=None):
                req=Request(url+path,data=None if body is None else json.dumps(body).encode(),
                            headers={"Content-Type":"application/json"})
                try:
                    with urlopen(req, timeout=15) as result:
                        return result.status,json.load(result)
                except HTTPError as exc:
                    return exc.code,json.load(exc)
            menu=request("/menu")[1]
            reg=request("/register",{"telegram_id":3003,"name":"Мария","phone":"1234567890"})
            items=[{"item_id":menu[0]["id"],"quantity":True}]
            bad=request("/order",{"telegram_id":3003,"items":items})
            items[0]["quantity"]=1
            added=request("/order",{"telegram_id":3003,"items":items})
            latest=request("/status?telegram_id=3003")
            miss=request("/status?telegram_id=4444")
            self.fact([6,200,400,200,8,"NEW",249,404,8],
                [len(menu),reg[0],bad[0],added[0],latest[1]["order_id"],latest[1]["status"],
                 latest[1]["total_price"],miss[0],self.value("SELECT count(*) FROM orders")])
        finally:
            proc.terminate()
            proc.wait(timeout=10)
            proc.stdout.close()

if __name__ == "__main__":
    run.build()
    unittest.main(verbosity=2)
