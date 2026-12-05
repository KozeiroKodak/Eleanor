"""Server-side adapter using an externally supplied authorized DB-API connection."""
class PostgresStore:
    def __init__(self, connection):
        self.connection = connection

    def read(self, key):
        with self.connection.cursor() as cursor:
            cursor.execute(
                "SELECT entry_key, content, sources FROM eleonor_memory.timeline WHERE entry_key = %s",
                (key,))
            row = cursor.fetchone()
        return None if row is None else dict(zip(("entry_key", "content", "sources"), row))

    def create_if_absent(self, key, payload):
        if key != payload["entry_key"]:
            raise ValueError("Event identity mismatch")
        try:
            with self.connection.cursor() as cursor:
                cursor.execute(
                    "INSERT INTO eleonor_memory.timeline "
                    "(entry_key, period, title, category, content, sources) "
                    "VALUES (%s, %s, %s, %s, %s, %s) "
                    "ON CONFLICT (entry_key) DO NOTHING",
                    tuple(payload[k] for k in ("entry_key", "period", "title", "category", "content", "sources")))
            self.connection.commit()
        except Exception:
            self.connection.rollback()
            raise
